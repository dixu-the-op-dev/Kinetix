package com.kinetix.app.ui.overlay

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.camera.view.PreviewView
import com.kinetix.app.MainActivity
import com.kinetix.app.agent.AgentRuntimeState
import com.kinetix.app.agent.PendingConfirmation
import com.kinetix.app.data.prefs.KinetixPreferences
import com.kinetix.app.gesture.HandPoint
import com.kinetix.app.gesture.HandSkeletonView
import com.kinetix.app.service.KinetixAccessibilityService
import com.kinetix.app.ui.components.JarvisState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Manages all system-wide floating overlays:
 * 1) Draggable Top-Center Jarvis Voice Pill (with animated mini pixel robot)
 * 2) Draggable & Resizable Bottom-Right Hand-Gesture Mini-Tab (CameraX + 21-pt skeleton)
 * 3) EMA-smoothed Floating Cursor Dot + Animated Pinch/AI Tap Ripple Ring
 * 4) Compact Floating Confirm / Cancel Safety Banner
 *
 * Prefers TYPE_ACCESSIBILITY_OVERLAY when AccessibilityService is connected,
 * automatically falling back to TYPE_APPLICATION_OVERLAY otherwise.
 */
object OverlayController {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var pillView: LinearLayout? = null
    private var pillParams: WindowManager.LayoutParams? = null
    private var pillStatusText: TextView? = null
    private var pillTitleRow: View? = null
    private var pillStopBtn: View? = null
    private var pillEqualizer: DynamicIslandEqualizerView? = null
    private var pillRobotView: MiniPixelJarvisView? = null
    private var pillWindowManager: WindowManager? = null
    private var pillExpanded: Boolean = false
    private var pillAnimator: ValueAnimator? = null

    private var miniTabContainer: FrameLayout? = null
    private var miniTabParams: WindowManager.LayoutParams? = null
    private var miniTabWindowManager: WindowManager? = null
    private var miniTabPreview: PreviewView? = null
    private var miniTabSkeleton: HandSkeletonView? = null
    private var miniTabBadge: TextView? = null
    private var miniTabCollapsed = false
    private var savedExpandedW = 140f
    private var savedExpandedH = 185f

    private var cursorView: View? = null
    private var cursorParams: WindowManager.LayoutParams? = null
    private var cursorWindowManager: WindowManager? = null

    private var confirmBanner: View? = null
    private var confirmWindowManager: WindowManager? = null

    private fun resolveWindowHost(context: Context): Pair<WindowManager, Int>? {
        val accService = KinetixAccessibilityService.instance
        if (accService != null) {
            val wm = accService.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            return wm to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        }
        if (Settings.canDrawOverlays(context)) {
            val wm = context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            return wm to type
        }
        return null
    }

    private fun dp(context: Context, value: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        ).roundToInt()
    }

    private fun createIslandBg(context: Context, strokeColorHex: String): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(context, 999f).toFloat()
            setColor(Color.parseColor("#FA000000")) // True OLED iOS Dynamic Island black
            setStroke(dp(context, 1f), Color.parseColor(strokeColorHex))
        }
    }

    // -------------------------------------------------------------------------
    // 1. iOS DYNAMIC ISLAND VOICE BAR (Morphs compact ↔ expanded)
    // -------------------------------------------------------------------------
    @SuppressLint("ClickableViewAccessibility")
    fun showVoicePill(
        context: Context,
        prefs: KinetixPreferences,
        onTapSummon: () -> Unit,
        onStopDismiss: () -> Unit
    ) {
        mainHandler.post {
            if (pillView != null) return@post
            val (wm, winType) = resolveWindowHost(context) ?: return@post
            val appCtx = KinetixAccessibilityService.instance ?: context.applicationContext

            val container = LinearLayout(appCtx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(appCtx, 10f), dp(appCtx, 6f), dp(appCtx, 10f), dp(appCtx, 6f))
                background = createIslandBg(appCtx, "#2EFFFFFF")
                elevation = dp(appCtx, 14f).toFloat()
            }

            val robot = MiniPixelJarvisView(appCtx).apply {
                layoutParams = LinearLayout.LayoutParams(dp(appCtx, 26f), dp(appCtx, 26f)).apply {
                    marginEnd = dp(appCtx, 9f)
                }
            }

            val textCol = LinearLayout(appCtx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val titleRow = LinearLayout(appCtx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                visibility = View.GONE
            }
            val title = TextView(appCtx).apply {
                text = "KINETIX"
                setTextColor(Color.parseColor("#AAFFFFFF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                letterSpacing = 0.16f
            }
            titleRow.addView(title)

            val status = TextView(appCtx).apply {
                text = AgentRuntimeState.statusLabel.value
                setTextColor(Color.parseColor("#F5FAFF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            textCol.addView(titleRow)
            textCol.addView(status)

            val equalizer = DynamicIslandEqualizerView(appCtx).apply {
                layoutParams = LinearLayout.LayoutParams(dp(appCtx, 26f), dp(appCtx, 20f)).apply {
                    marginStart = dp(appCtx, 6f)
                }
            }

            val stopBtn = TextView(appCtx).apply {
                text = "✕"
                setTextColor(Color.parseColor("#9AA4B2"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.CENTER
                visibility = View.GONE
                layoutParams = LinearLayout.LayoutParams(dp(appCtx, 24f), dp(appCtx, 24f)).apply {
                    marginStart = dp(appCtx, 6f)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#24FFFFFF"))
                }
                setOnClickListener {
                    onStopDismiss()
                    hideVoicePill()
                }
            }

            container.addView(robot)
            container.addView(textCol)
            container.addView(equalizer)
            container.addView(stopBtn)

            val metrics = appCtx.resources.displayMetrics
            val compactW = dp(appCtx, 174f)
            val compactH = dp(appCtx, 40f)
            val params = WindowManager.LayoutParams(
                compactW,
                compactH,
                winType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = ((metrics.widthPixels - compactW) / 2).coerceAtLeast(16)
                y = dp(appCtx, 12f)
            }

            scope.launch {
                val s = prefs.settings.first()
                if (s.pillX >= 0) {
                    params.x = s.pillX.coerceIn(0, (metrics.widthPixels - compactW).coerceAtLeast(0))
                    params.y = s.pillY.coerceIn(8, (metrics.heightPixels - dp(appCtx, 80f)).coerceAtLeast(8))
                    runCatching { pillWindowManager?.updateViewLayout(container, params) }
                }
            }

            // Drag + single-tap summon + long-press open app
            var initialX = 0
            var initialY = 0
            var touchX = 0f
            var touchY = 0f
            var downAt = 0L
            var dragged = false
            val longPressRunnable = Runnable {
                if (!dragged) {
                    val launch = Intent(appCtx, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    runCatching { appCtx.startActivity(launch) }
                }
            }

            container.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        downAt = System.currentTimeMillis()
                        dragged = false
                        mainHandler.postDelayed(longPressRunnable, 550L)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchX).roundToInt()
                        val dy = (event.rawY - touchY).roundToInt()
                        if (abs(dx) > 10 || abs(dy) > 10) {
                            dragged = true
                            mainHandler.removeCallbacks(longPressRunnable)
                            params.x = (initialX + dx).coerceIn(0, (metrics.widthPixels - params.width).coerceAtLeast(0))
                            params.y = (initialY + dy).coerceIn(0, (metrics.heightPixels - params.height).coerceAtLeast(0))
                            runCatching { wm.updateViewLayout(container, params) }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        mainHandler.removeCallbacks(longPressRunnable)
                        if (dragged) {
                            scope.launch { prefs.savePillPosition(params.x, params.y) }
                        } else if (System.currentTimeMillis() - downAt < 500L) {
                            onTapSummon()
                        }
                        true
                    }
                    else -> false
                }
            }

            runCatching {
                wm.addView(container, params)
                pillView = container
                pillParams = params
                pillStatusText = status
                pillTitleRow = titleRow
                pillStopBtn = stopBtn
                pillEqualizer = equalizer
                pillRobotView = robot
                pillWindowManager = wm
                pillExpanded = false
            }
        }
    }

    fun updateVoicePill(state: JarvisState, label: String, rms: Float) {
        mainHandler.post {
            val container = pillView ?: return@post
            val params = pillParams ?: return@post
            val wm = pillWindowManager ?: return@post
            val ctx = container.context
            val metrics = ctx.resources.displayMetrics

            val shouldExpand = state != JarvisState.IDLE
            val strokeHex = when (state) {
                JarvisState.LISTENING -> "#8800E5FF"
                JarvisState.THINKING -> "#6638BDF8"
                JarvisState.EXECUTING -> "#7700E5FF"
                JarvisState.ERROR -> "#88FBBF24"
                JarvisState.SUCCESS -> "#8834D399"
                JarvisState.IDLE -> "#2EFFFFFF"
            }
            val textColorHex = when (state) {
                JarvisState.ERROR -> "#FBBF24"
                JarvisState.SUCCESS -> "#34D399"
                JarvisState.LISTENING, JarvisState.EXECUTING -> "#00E5FF"
                JarvisState.THINKING -> "#38BDF8"
                JarvisState.IDLE -> "#E2E8F0"
            }
            container.background = createIslandBg(ctx, strokeHex)
            pillStatusText?.text = label
            pillStatusText?.setTextColor(Color.parseColor(textColorHex))
            pillTitleRow?.visibility = if (shouldExpand) View.VISIBLE else View.GONE
            pillStopBtn?.visibility = if (shouldExpand) View.VISIBLE else View.GONE
            pillRobotView?.updateState(state, rms)
            pillEqualizer?.update(active = shouldExpand, rms = rms, colorHex = textColorHex)

            if (shouldExpand != pillExpanded) {
                pillExpanded = shouldExpand
                val targetW = dp(ctx, if (shouldExpand) 292f else 174f)
                val targetH = dp(ctx, if (shouldExpand) 52f else 40f)
                val startW = params.width
                val startH = params.height
                val centerX = params.x + startW / 2
                pillAnimator?.cancel()
                pillAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = 280L
                    interpolator = DecelerateInterpolator(1.6f)
                    addUpdateListener { anim ->
                        val f = anim.animatedValue as Float
                        val curW = (startW + (targetW - startW) * f).roundToInt()
                        val curH = (startH + (targetH - startH) * f).roundToInt()
                        params.width = curW
                        params.height = curH
                        params.x = (centerX - curW / 2).coerceIn(8, (metrics.widthPixels - curW - 8).coerceAtLeast(8))
                        runCatching { wm.updateViewLayout(container, params) }
                    }
                    start()
                }
            }
        }
    }

    fun hideVoicePill() {
        mainHandler.post {
            pillAnimator?.cancel()
            pillAnimator = null
            pillView?.let { v -> runCatching { pillWindowManager?.removeView(v) } }
            pillView = null
            pillParams = null
            pillStatusText = null
            pillTitleRow = null
            pillStopBtn = null
            pillEqualizer = null
            pillRobotView = null
            pillWindowManager = null
            pillExpanded = false
        }
    }

    // -------------------------------------------------------------------------
    // 2. DRAGGABLE & RESIZABLE HAND-GESTURE MINI-TAB (BOTTOM-RIGHT DEFAULT)
    // -------------------------------------------------------------------------
    @SuppressLint("ClickableViewAccessibility")
    fun showGestureMiniTab(
        context: Context,
        prefs: KinetixPreferences,
        onReadyPreview: (PreviewView) -> Unit,
        onClose: () -> Unit
    ) {
        mainHandler.post {
            if (miniTabContainer != null) {
                miniTabPreview?.let(onReadyPreview)
                return@post
            }
            val (wm, winType) = resolveWindowHost(context) ?: return@post
            val appCtx = KinetixAccessibilityService.instance ?: context.applicationContext
            val metrics = appCtx.resources.displayMetrics

            val root = FrameLayout(appCtx).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(appCtx, 18f).toFloat()
                    setColor(Color.parseColor("#DD14181F"))
                    setStroke(dp(appCtx, 1f), Color.parseColor("#44FFFFFF"))
                }
                clipToOutline = true
                elevation = dp(appCtx, 12f).toFloat()
            }

            val preview = PreviewView(appCtx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }

            val skeleton = HandSkeletonView(appCtx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }

            // Top drag bar + collapse chevron
            val topBar = LinearLayout(appCtx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(appCtx, 8f), dp(appCtx, 4f), dp(appCtx, 6f), dp(appCtx, 4f))
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(appCtx, 26f),
                    Gravity.TOP
                )
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#880B0D10"))
                }
            }

            val dragPill = View(appCtx).apply {
                layoutParams = LinearLayout.LayoutParams(dp(appCtx, 34f), dp(appCtx, 4f)).apply {
                    gravity = Gravity.CENTER_VERTICAL
                }
                background = GradientDrawable().apply {
                    cornerRadius = dp(appCtx, 4f).toFloat()
                    setColor(Color.parseColor("#88FFFFFF"))
                }
            }
            val spacer = View(appCtx).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            }
            val collapseBtn = TextView(appCtx).apply {
                text = "⌄"
                setTextColor(Color.parseColor("#38BDF8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(appCtx, 22f), dp(appCtx, 22f))
            }
            val closeBtn = TextView(appCtx).apply {
                text = "✕"
                setTextColor(Color.parseColor("#9AA4B2"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(appCtx, 20f), dp(appCtx, 20f))
                setOnClickListener {
                    onClose()
                    hideGestureMiniTab()
                }
            }
            topBar.addView(dragPill)
            topBar.addView(spacer)
            topBar.addView(collapseBtn)
            topBar.addView(closeBtn)

            // Active gesture badge (bottom-left)
            val badge = TextView(appCtx).apply {
                text = "Hand Ready"
                setTextColor(Color.parseColor("#00E5FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setPadding(dp(appCtx, 7f), dp(appCtx, 3f), dp(appCtx, 7f), dp(appCtx, 3f))
                background = GradientDrawable().apply {
                    cornerRadius = dp(appCtx, 10f).toFloat()
                    setColor(Color.parseColor("#CC0B0D10"))
                    setStroke(dp(appCtx, 1f), Color.parseColor("#5500E5FF"))
                }
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.START
                ).apply {
                    setMargins(dp(appCtx, 6f), 0, 0, dp(appCtx, 6f))
                }
            }

            // Corner Resize Grip (bottom-right diagonal icon)
            val resizeGrip = TextView(appCtx).apply {
                text = "⤢"
                setTextColor(Color.parseColor("#E0F2FE"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(dp(appCtx, 26f), dp(appCtx, 26f), Gravity.BOTTOM or Gravity.END)
                background = GradientDrawable().apply {
                    cornerRadius = dp(appCtx, 10f).toFloat()
                    setColor(Color.parseColor("#880284C7"))
                }
            }

            // Collapsed floating icon (shown when shrunk)
            val collapsedIcon = TextView(appCtx).apply {
                text = "✋"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                gravity = Gravity.CENTER
                visibility = View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }

            root.addView(preview)
            root.addView(skeleton)
            root.addView(topBar)
            root.addView(badge)
            root.addView(resizeGrip)
            root.addView(collapsedIcon)

            val defaultW = dp(appCtx, savedExpandedW)
            val defaultH = dp(appCtx, savedExpandedH)
            val params = WindowManager.LayoutParams(
                defaultW,
                defaultH,
                winType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (metrics.widthPixels - defaultW - dp(appCtx, 14f)).coerceAtLeast(12)
                y = (metrics.heightPixels - defaultH - dp(appCtx, 96f)).coerceAtLeast(80)
            }

            // Restore persisted position & size from DataStore
            scope.launch {
                val s = prefs.settings.first()
                savedExpandedW = s.miniTabWidthDp.coerceIn(110f, 220f)
                savedExpandedH = s.miniTabHeightDp.coerceIn(145f, 290f)
                params.width = dp(appCtx, savedExpandedW)
                params.height = dp(appCtx, savedExpandedH)
                if (s.miniTabX >= 0) {
                    params.x = s.miniTabX.coerceIn(0, (metrics.widthPixels - params.width).coerceAtLeast(0))
                } else {
                    params.x = (metrics.widthPixels - params.width - dp(appCtx, 14f)).coerceAtLeast(12)
                }
                if (s.miniTabY >= 0) {
                    params.y = s.miniTabY.coerceIn(24, (metrics.heightPixels - params.height).coerceAtLeast(24))
                } else {
                    params.y = (metrics.heightPixels - params.height - dp(appCtx, 96f)).coerceAtLeast(80)
                }
                runCatching { wm.updateViewLayout(root, params) }
            }

            // Collapse / expand toggle
            fun setCollapsed(collapsed: Boolean) {
                miniTabCollapsed = collapsed
                if (collapsed) {
                    preview.visibility = View.GONE
                    skeleton.visibility = View.GONE
                    topBar.visibility = View.GONE
                    badge.visibility = View.GONE
                    resizeGrip.visibility = View.GONE
                    collapsedIcon.visibility = View.VISIBLE
                    params.width = dp(appCtx, 48f)
                    params.height = dp(appCtx, 48f)
                } else {
                    preview.visibility = View.VISIBLE
                    skeleton.visibility = View.VISIBLE
                    topBar.visibility = View.VISIBLE
                    badge.visibility = View.VISIBLE
                    resizeGrip.visibility = View.VISIBLE
                    collapsedIcon.visibility = View.GONE
                    params.width = dp(appCtx, savedExpandedW)
                    params.height = dp(appCtx, savedExpandedH)
                }
                params.x = params.x.coerceIn(0, (metrics.widthPixels - params.width).coerceAtLeast(0))
                params.y = params.y.coerceIn(24, (metrics.heightPixels - params.height).coerceAtLeast(24))
                runCatching { wm.updateViewLayout(root, params) }
            }

            collapseBtn.setOnClickListener { setCollapsed(true) }
            collapsedIcon.setOnClickListener { setCollapsed(false) }

            // Drag handle listener
            var dragStartX = 0
            var dragStartY = 0
            var touchStartX = 0f
            var touchStartY = 0f
            topBar.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        dragStartX = params.x
                        dragStartY = params.y
                        touchStartX = event.rawX
                        touchStartY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchStartX).roundToInt()
                        val dy = (event.rawY - touchStartY).roundToInt()
                        params.x = (dragStartX + dx).coerceIn(0, (metrics.widthPixels - params.width).coerceAtLeast(0))
                        params.y = (dragStartY + dy).coerceIn(24, (metrics.heightPixels - params.height).coerceAtLeast(24))
                        runCatching { wm.updateViewLayout(root, params) }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        scope.launch {
                            prefs.saveMiniTabBounds(params.x, params.y, savedExpandedW, savedExpandedH)
                        }
                        true
                    }
                    else -> false
                }
            }

            // Corner Resize Grip listener (maintaining ~140:185 aspect ratio)
            var resizeStartW = 0
            var resizeStartRawX = 0f
            var resizeStartRawY = 0f
            val aspectRatio = 185f / 140f
            resizeGrip.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        resizeStartW = params.width
                        resizeStartRawX = event.rawX
                        resizeStartRawY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val delta = ((event.rawX - resizeStartRawX) + (event.rawY - resizeStartRawY)) * 0.5f
                        val newW = (resizeStartW + delta).roundToInt()
                            .coerceIn(dp(appCtx, 110f), dp(appCtx, 220f))
                        val newH = (newW * aspectRatio).roundToInt()
                            .coerceIn(dp(appCtx, 145f), dp(appCtx, 290f))
                        params.width = newW
                        params.height = newH
                        params.x = params.x.coerceIn(0, (metrics.widthPixels - newW).coerceAtLeast(0))
                        params.y = params.y.coerceIn(24, (metrics.heightPixels - newH).coerceAtLeast(24))
                        savedExpandedW = newW / appCtx.resources.displayMetrics.density
                        savedExpandedH = newH / appCtx.resources.displayMetrics.density
                        runCatching { wm.updateViewLayout(root, params) }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        scope.launch {
                            prefs.saveMiniTabBounds(params.x, params.y, savedExpandedW, savedExpandedH)
                        }
                        true
                    }
                    else -> false
                }
            }

            runCatching {
                wm.addView(root, params)
                miniTabContainer = root
                miniTabParams = params
                miniTabWindowManager = wm
                miniTabPreview = preview
                miniTabSkeleton = skeleton
                miniTabBadge = badge
                onReadyPreview(preview)
            }
        }
    }

    fun updateMiniTabFrame(points: List<HandPoint>, badgeText: String, isPinching: Boolean) {
        mainHandler.post {
            if (miniTabCollapsed) return@post
            miniTabSkeleton?.updateLandmarks(points, isPinching)
            miniTabBadge?.text = badgeText.ifEmpty { if (points.isEmpty()) "No Hand" else "Tracking" }
        }
    }

    fun hideGestureMiniTab() {
        mainHandler.post {
            miniTabContainer?.let { v -> runCatching { miniTabWindowManager?.removeView(v) } }
            miniTabContainer = null
            miniTabParams = null
            miniTabWindowManager = null
            miniTabPreview = null
            miniTabSkeleton = null
            miniTabBadge = null
            miniTabCollapsed = false
        }
    }

    // -------------------------------------------------------------------------
    // 3. FLOATING CURSOR DOT + ANIMATED TAP RIPPLE
    // -------------------------------------------------------------------------
    fun updateCursor(context: Context, normX: Float?, normY: Float?) {
        mainHandler.post {
            if (normX == null || normY == null) {
                cursorView?.let { v -> runCatching { cursorWindowManager?.removeView(v) } }
                cursorView = null
                cursorParams = null
                cursorWindowManager = null
                return@post
            }
            val appCtx = KinetixAccessibilityService.instance ?: context.applicationContext
            val metrics = appCtx.resources.displayMetrics
            val sizePx = dp(appCtx, 16f)
            val screenX = (normX.coerceIn(0f, 1f) * metrics.widthPixels - sizePx / 2f).roundToInt()
            val screenY = (normY.coerceIn(0f, 1f) * metrics.heightPixels - sizePx / 2f).roundToInt()

            if (cursorView == null) {
                val (wm, winType) = resolveWindowHost(context) ?: return@post
                val dot = View(appCtx).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor("#AA00E5FF"))
                        setStroke(dp(appCtx, 2f), Color.WHITE)
                    }
                }
                val params = WindowManager.LayoutParams(
                    sizePx, sizePx, winType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = screenX
                    y = screenY
                }
                runCatching {
                    wm.addView(dot, params)
                    cursorView = dot
                    cursorParams = params
                    cursorWindowManager = wm
                }
            } else {
                cursorParams?.let { p ->
                    p.x = screenX
                    p.y = screenY
                    runCatching { cursorWindowManager?.updateViewLayout(cursorView, p) }
                }
            }
        }
    }

    fun showTapRipple(context: Context, screenX: Float, screenY: Float) {
        mainHandler.post {
            val (wm, winType) = resolveWindowHost(context) ?: return@post
            val appCtx = KinetixAccessibilityService.instance ?: context.applicationContext
            val sizePx = dp(appCtx, 72f)
            val ripple = TapRippleView(appCtx)
            val params = WindowManager.LayoutParams(
                sizePx, sizePx, winType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (screenX - sizePx / 2f).roundToInt()
                y = (screenY - sizePx / 2f).roundToInt()
            }
            if (runCatching { wm.addView(ripple, params) }.isSuccess) {
                ripple.animateRipple {
                    runCatching { wm.removeView(ripple) }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // 4. FLOATING CONFIRM / CANCEL SAFETY BANNER
    // -------------------------------------------------------------------------
    fun showConfirmationBanner(context: Context, confirmation: PendingConfirmation) {
        mainHandler.post {
            hideConfirmationBanner()
            val (wm, winType) = resolveWindowHost(context) ?: return@post
            val appCtx = KinetixAccessibilityService.instance ?: context.applicationContext

            val card = LinearLayout(appCtx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(appCtx, 16f), dp(appCtx, 14f), dp(appCtx, 16f), dp(appCtx, 14f))
                background = GradientDrawable().apply {
                    cornerRadius = dp(appCtx, 20f).toFloat()
                    setColor(Color.parseColor("#F214181F"))
                    setStroke(dp(appCtx, 1f), Color.parseColor("#88FBBF24"))
                }
                elevation = dp(appCtx, 16f).toFloat()
            }
            val title = TextView(appCtx).apply {
                text = "⚠ ${confirmation.title}"
                setTextColor(Color.parseColor("#FBBF24"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            }
            val desc = TextView(appCtx).apply {
                text = confirmation.description
                setTextColor(Color.parseColor("#E2E8F0"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dp(appCtx, 4f), 0, dp(appCtx, 10f))
            }
            val btnRow = LinearLayout(appCtx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            val cancelBtn = TextView(appCtx).apply {
                text = "Cancel"
                setTextColor(Color.parseColor("#CBD5E1"))
                setPadding(dp(appCtx, 14f), dp(appCtx, 8f), dp(appCtx, 14f), dp(appCtx, 8f))
                background = GradientDrawable().apply {
                    cornerRadius = dp(appCtx, 14f).toFloat()
                    setColor(Color.parseColor("#22FFFFFF"))
                }
                setOnClickListener {
                    hideConfirmationBanner()
                    confirmation.onCancel()
                }
            }
            val confirmBtn = TextView(appCtx).apply {
                text = "Confirm"
                setTextColor(Color.parseColor("#06131A"))
                setPadding(dp(appCtx, 16f), dp(appCtx, 8f), dp(appCtx, 16f), dp(appCtx, 8f))
                background = GradientDrawable().apply {
                    cornerRadius = dp(appCtx, 14f).toFloat()
                    setColor(Color.parseColor("#00E5FF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(appCtx, 10f) }
                setOnClickListener {
                    hideConfirmationBanner()
                    confirmation.onConfirm()
                }
            }
            btnRow.addView(cancelBtn)
            btnRow.addView(confirmBtn)
            card.addView(title)
            card.addView(desc)
            card.addView(btnRow)

            val params = WindowManager.LayoutParams(
                dp(appCtx, 310f),
                WindowManager.LayoutParams.WRAP_CONTENT,
                winType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(appCtx, 120f)
            }
            runCatching {
                wm.addView(card, params)
                confirmBanner = card
                confirmWindowManager = wm
            }
        }
    }

    fun hideConfirmationBanner() {
        mainHandler.post {
            confirmBanner?.let { v -> runCatching { confirmWindowManager?.removeView(v) } }
            confirmBanner = null
            confirmWindowManager = null
        }
    }

    fun removeAllOverlays() {
        hideVoicePill()
        hideGestureMiniTab()
        hideConfirmationBanner()
        cursorView?.let { v -> runCatching { cursorWindowManager?.removeView(v) } }
        cursorView = null
        cursorWindowManager = null
    }
}

private class TapRippleView(context: Context) : View(context) {
    private var progress = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        color = Color.parseColor("#00E5FF")
    }

    fun animateRipple(onDone: () -> Unit) {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420L
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    onDone()
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = (width * 0.14f) + (width * 0.34f * progress)
        paint.alpha = ((1f - progress) * 230).roundToInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, r, paint)
    }
}

/**
 * Compact 12x12 pixelated Jarvis robot rendered inside the floating top-center pill.
 */
private class MiniPixelJarvisView(context: Context) : View(context) {
    private var state: JarvisState = JarvisState.IDLE
    private var rms: Float = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun updateState(newState: JarvisState, audioRms: Float) {
        state = newState
        rms = audioRms
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val px = minOf(width, height) / 12f
        val core = when (state) {
            JarvisState.ERROR -> Color.parseColor("#FBBF24")
            JarvisState.SUCCESS -> Color.parseColor("#34D399")
            else -> Color.parseColor("#00E5FF")
        }
        val body = if (state == JarvisState.ERROR) Color.parseColor("#F59E0B") else Color.parseColor("#38BDF8")
        val visor = Color.parseColor("#07111B")

        fun rect(x: Int, y: Int, w: Int, h: Int, c: Int) {
            paint.color = c
            canvas.drawRect(x * px, y * px, (x + w) * px, (y + h) * px, paint)
        }

        // Antenna
        rect(5, 0, 2, 2, core)
        // Head
        rect(2, 2, 8, 6, body)
        rect(1, 4, 1, 2, core)
        rect(10, 4, 1, 2, core)
        // Visor
        rect(3, 3, 6, 4, visor)
        // Eyes
        rect(4, 4, 1, 2, core)
        rect(7, 4, 1, 2, core)
        // Reactive mouth bar
        if (state == JarvisState.LISTENING && rms > 0.25f) {
            rect(5, 6, 2, 1, core)
        }
        // Body
        rect(3, 9, 6, 3, body)
        rect(5, 10, 2, 1, core)
    }
}

/**
 * Compact 5-bar iOS Dynamic Island audio equalizer reactive to speech RMS.
 */
private class DynamicIslandEqualizerView(context: Context) : View(context) {
    private var active: Boolean = false
    private var rms: Float = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E5FF")
        style = Paint.Style.FILL
    }
    private val weights = floatArrayOf(0.42f, 0.78f, 1.0f, 0.72f, 0.38f)

    fun update(active: Boolean, rms: Float, colorHex: String) {
        this.active = active
        this.rms = rms.coerceIn(0.15f, 1f)
        paint.color = Color.parseColor(colorHex)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = weights.size
        val barW = width / (count * 1.9f)
        val gap = (width - barW * count) / (count - 1).coerceAtLeast(1)
        val midY = height / 2f
        val maxHalf = height * 0.44f
        val phase = (System.currentTimeMillis() % 900L) / 900f

        for (i in 0 until count) {
            val anim = if (active) {
                (kotlin.math.sin((phase + i * 0.18f) * Math.PI * 2.0).toFloat() * 0.35f + 0.65f)
            } else 0.25f
            val halfH = (maxHalf * weights[i] * (if (active) rms else 0.35f) * anim)
                .coerceAtLeast(barW * 0.55f)
            val left = i * (barW + gap)
            canvas.drawRoundRect(
                left, midY - halfH, left + barW, midY + halfH,
                barW / 2f, barW / 2f, paint
            )
        }
        if (active) {
            postInvalidateDelayed(65L)
        }
    }
}

package com.kinetix.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.media.AudioManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.kinetix.app.KinetixApp
import com.kinetix.app.agent.AgentRuntimeState
import com.kinetix.app.agent.CompactedUiSnapshot
import com.kinetix.app.agent.RawUiNode
import com.kinetix.app.agent.UiTreeCompactor
import com.kinetix.app.ai.AgentAction
import com.kinetix.app.ai.AgentActionType
import com.kinetix.app.ui.overlay.OverlayController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class CapturedUiScreen(
    val packageName: String,
    val snapshot: CompactedUiSnapshot,
    val nodeBounds: Map<Int, Rect>,
    val nodeLabels: Map<Int, String>
)

/**
 * Core AccessibilityService providing:
 * - Compact UI tree capture (passwords strictly excluded)
 * - Gesture dispatch (tap, long press, scroll) with animated cyan tap ripples
 * - Media play/pause key dispatch for Closed Fist gesture
 * - Preferred host for TYPE_ACCESSIBILITY_OVERLAY floating overlays
 */
class KinetixAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        AgentRuntimeState.setAccessibilityConnected(true)

        val app = application as? KinetixApp ?: return
        serviceScope.launch {
            val s = app.preferences.settings.first()
            if (s.floatingPillEnabled) {
                OverlayController.showVoicePill(
                    context = this@KinetixAccessibilityService,
                    prefs = app.preferences,
                    onTapSummon = { app.startOneShotVoiceListen() },
                    onStopDismiss = { app.orchestrator.stop() }
                )
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Event-driven updates handled on demand during agent loop to minimize CPU/RAM usage.
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
        AgentRuntimeState.setAccessibilityConnected(false)
        OverlayController.removeAllOverlays()
        serviceScope.cancel()
    }

    fun captureUiSnapshot(): CapturedUiScreen {
        val root = rootInActiveWindow ?: return CapturedUiScreen(
            packageName = "",
            snapshot = UiTreeCompactor.compact(emptyList()),
            nodeBounds = emptyMap(),
            nodeLabels = emptyMap()
        )
        val pkg = root.packageName?.toString().orEmpty()
        val rawNodes = mutableListOf<RawUiNode>()
        val rawRects = mutableListOf<Rect>()

        fun traverse(node: AccessibilityNodeInfo?) {
            if (node == null || rawNodes.size >= 220) return
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val isVisible = node.isVisibleToUser && rect.width() > 0 && rect.height() > 0
            rawNodes.add(
                RawUiNode(
                    text = node.text?.toString(),
                    contentDescription = node.contentDescription?.toString(),
                    className = node.className?.toString(),
                    viewId = node.viewIdResourceName,
                    isVisible = isVisible,
                    isEnabled = node.isEnabled,
                    isClickable = node.isClickable,
                    isEditable = node.isEditable,
                    isScrollable = node.isScrollable,
                    isPassword = node.isPassword,
                    left = rect.left,
                    top = rect.top,
                    right = rect.right,
                    bottom = rect.bottom
                )
            )
            rawRects.add(rect)
            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) {
                    traverse(child)
                    @Suppress("DEPRECATION")
                    child.recycle()
                }
            }
        }

        traverse(root)
        @Suppress("DEPRECATION")
        root.recycle()

        val compacted = UiTreeCompactor.compact(rawNodes)
        val boundsMap = mutableMapOf<Int, Rect>()
        val labelsMap = mutableMapOf<Int, String>()
        for (node in compacted.nodes) {
            if (node.bounds.size == 4) {
                boundsMap[node.id] = Rect(node.bounds[0], node.bounds[1], node.bounds[2], node.bounds[3])
            }
            val label = node.text ?: node.desc ?: node.cls
            labelsMap[node.id] = label
        }

        return CapturedUiScreen(
            packageName = pkg,
            snapshot = compacted,
            nodeBounds = boundsMap,
            nodeLabels = labelsMap
        )
    }

    fun executeAgentAction(action: AgentAction, nodeBounds: Map<Int, Rect>): Boolean {
        return when (action.actionType) {
            AgentActionType.OPEN_APP -> {
                val pkg = action.packageName ?: return false
                val launch = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                } ?: return false
                runCatching { startActivity(launch) }.isSuccess
            }
            AgentActionType.CLICK_NODE -> {
                val rect = action.nodeId?.let { nodeBounds[it] } ?: return false
                dispatchTap(rect.exactCenterX(), rect.exactCenterY())
            }
            AgentActionType.TYPE_TEXT -> {
                val text = action.text ?: return false
                val rect = action.nodeId?.let { nodeBounds[it] }
                if (rect != null) {
                    dispatchTap(rect.exactCenterX(), rect.exactCenterY())
                }
                typeTextIntoFocusedNode(text)
            }
            AgentActionType.SCROLL -> {
                val down = action.direction != "UP"
                dispatchScroll(down)
            }
            AgentActionType.PRESS_BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            AgentActionType.PRESS_HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            AgentActionType.WAIT -> true
            AgentActionType.DONE, AgentActionType.FAIL -> true
        }
    }

    fun dispatchTap(x: Float, y: Float): Boolean {
        val safeX = x.coerceAtLeast(1f)
        val safeY = y.coerceAtLeast(1f)
        OverlayController.showTapRipple(this, safeX, safeY)
        AgentRuntimeState.emitTapRipple(safeX, safeY)
        val path = Path().apply { moveTo(safeX, safeY) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun dispatchLongPress(x: Float, y: Float): Boolean {
        val safeX = x.coerceAtLeast(1f)
        val safeY = y.coerceAtLeast(1f)
        OverlayController.showTapRipple(this, safeX, safeY)
        val path = Path().apply { moveTo(safeX, safeY) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 620L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun dispatchScroll(scrollDown: Boolean): Boolean {
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels * 0.5f
        val startY = if (scrollDown) metrics.heightPixels * 0.72f else metrics.heightPixels * 0.30f
        val endY = if (scrollDown) metrics.heightPixels * 0.28f else metrics.heightPixels * 0.74f
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 280L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun dispatchMediaPlayPause(): Boolean {
        return runCatching {
            val am = getSystemService(AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            true
        }.getOrDefault(false)
    }

    private fun typeTextIntoFocusedNode(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findEditableNode(root)
        val ok = if (target != null) {
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            val result = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            @Suppress("DEPRECATION")
            target.recycle()
            result
        } else {
            false
        }
        @Suppress("DEPRECATION")
        root.recycle()
        return ok
    }

    private fun findEditableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && focused.isEditable && !focused.isPassword) return focused
        @Suppress("DEPRECATION")
        focused?.recycle()

        fun dfs(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null) return null
            if (node.isEditable && node.isVisibleToUser && !node.isPassword) return node
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                val hit = dfs(child)
                if (hit != null) return hit
                @Suppress("DEPRECATION")
                child.recycle()
            }
            return null
        }
        return dfs(root)
    }

    companion object {
        @Volatile
        var instance: KinetixAccessibilityService? = null
            private set
    }
}

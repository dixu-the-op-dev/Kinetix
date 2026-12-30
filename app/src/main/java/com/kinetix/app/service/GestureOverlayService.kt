package com.kinetix.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.kinetix.app.KinetixApp
import com.kinetix.app.MainActivity
import com.kinetix.app.R
import com.kinetix.app.agent.AgentRuntimeState
import com.kinetix.app.gesture.GestureClassifier
import com.kinetix.app.gesture.GestureConfig
import com.kinetix.app.gesture.GestureType
import com.kinetix.app.gesture.HandLandmarkerHelper
import com.kinetix.app.ui.overlay.OverlayController
import kotlinx.coroutines.launch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Low-RAM foreground camera service driving the floating bottom-right hand-gesture mini-tab
 * and dispatching Pinch/Scroll/Back/Play-Pause actions via KinetixAccessibilityService.
 * Uses CameraX 320x240, STRATEGY_KEEP_ONLY_LATEST, FPS cap, and auto-pauses on ACTION_SCREEN_OFF.
 */
class GestureOverlayService : LifecycleService() {

    private lateinit var cameraExecutor: ExecutorService
    private var handLandmarker: HandLandmarkerHelper? = null
    private val classifier = GestureClassifier()
    private var cameraProvider: ProcessCameraProvider? = null
    private var previewViewRef: PreviewView? = null
    private var fpsCap: Int = 15
    private var lastFrameMs: Long = 0L
    private var isPausedForScreenOff = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isPausedForScreenOff = true
                    unbindCamera()
                }
                Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> {
                    if (isPausedForScreenOff) {
                        isPausedForScreenOff = false
                        previewViewRef?.let { bindCamera(it) }
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        cameraExecutor = Executors.newSingleThreadExecutor()
        AgentRuntimeState.setGestureRunning(true)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)

        val app = application as? KinetixApp
        if (app != null) {
            lifecycleScope.launch {
                app.preferences.settings.collect { s ->
                    fpsCap = s.gestureFpsCap.coerceIn(10, 30)
                    classifier.updateConfig(
                        GestureConfig(
                            pinchThreshold = s.pinchThreshold,
                            scrollSensitivity = s.scrollSensitivity,
                            pinchTapEnabled = s.pinchTapEnabled,
                            pinchHoldEnabled = s.pinchHoldEnabled,
                            twoFingerScrollEnabled = s.twoFingerScrollEnabled,
                            openPalmBackEnabled = s.openPalmBackEnabled,
                            fistPlayPauseEnabled = s.fistPlayPauseEnabled,
                            indexCursorEnabled = s.indexCursorEnabled
                        )
                    )
                }
            }
        }

        handLandmarker = HandLandmarkerHelper(
            context = this,
            onResult = { points, ts ->
                val result = classifier.process(points, ts)
                val cursor = if (result.cursorX != null && result.cursorY != null) {
                    result.cursorX to result.cursorY
                } else null
                AgentRuntimeState.updateHandFrame(points, result.badge, result.isPinching, cursor)
                OverlayController.updateMiniTabFrame(points, result.badge.badge, result.isPinching)
                OverlayController.updateCursor(this, result.cursorX, result.cursorY)
                dispatchGestureAction(result.triggered, result.cursorX, result.cursorY)
            },
            onError = { message ->
                AgentRuntimeState.setModelError(message)
            }
        )

        if (app != null) {
            OverlayController.showGestureMiniTab(
                context = this,
                prefs = app.preferences,
                onReadyPreview = { previewView ->
                    previewViewRef = previewView
                    if (!isPausedForScreenOff) bindCamera(previewView)
                },
                onClose = { stopSelf() }
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun bindCamera(previewView: PreviewView) {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            cameraProvider = provider
            runCatching { provider.unbindAll() }

            val resolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(Size(320, 240), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                )
                .build()

            val preview = Preview.Builder()
                .setResolutionSelector(resolutionSelector)
                .build()
                .also { it.setSurfaceProvider(previewView.surfaceProvider) }

            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(resolutionSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
                .also { imageAnalysis ->
                    imageAnalysis.setAnalyzer(cameraExecutor) { proxy ->
                        val now = System.currentTimeMillis()
                        val minInterval = 1000L / fpsCap.coerceAtLeast(10)
                        if (now - lastFrameMs >= minInterval && !isPausedForScreenOff) {
                            lastFrameMs = now
                            handLandmarker?.detectLiveStream(proxy, now)
                        }
                        proxy.close()
                    }
                }

            val selector = if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            runCatching {
                provider.bindToLifecycle(this, selector, preview, analysis)
            }.onFailure { err ->
                AgentRuntimeState.setModelError("Camera bind failed: ${err.message}")
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun dispatchGestureAction(type: GestureType, normX: Float?, normY: Float?) {
        val acc = KinetixAccessibilityService.instance ?: return
        val metrics = resources.displayMetrics
        when (type) {
            GestureType.PINCH_TAP -> {
                if (normX != null && normY != null) {
                    acc.dispatchTap(normX * metrics.widthPixels, normY * metrics.heightPixels)
                }
            }
            GestureType.PINCH_HOLD -> {
                if (normX != null && normY != null) {
                    acc.dispatchLongPress(normX * metrics.widthPixels, normY * metrics.heightPixels)
                }
            }
            GestureType.SCROLL_DOWN -> acc.dispatchScroll(scrollDown = true)
            GestureType.SCROLL_UP -> acc.dispatchScroll(scrollDown = false)
            GestureType.OPEN_PALM_BACK -> acc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
            GestureType.CLOSED_FIST_PLAY_PAUSE -> acc.dispatchMediaPlayPause()
            GestureType.NONE, GestureType.CURSOR -> Unit
        }
    }

    private fun unbindCamera() {
        runCatching { cameraProvider?.unbindAll() }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        unbindCamera()
        handLandmarker?.close()
        handLandmarker = null
        OverlayController.hideGestureMiniTab()
        OverlayController.updateCursor(this, null, null)
        AgentRuntimeState.setGestureRunning(false)
        AgentRuntimeState.updateHandFrame(emptyList(), GestureType.NONE, false, null)
        cameraExecutor.shutdown()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_gesture),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 2, Intent(this, GestureOverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("KINETIX Hand Gestures")
            .setContentText("Floating mini-tab tracking active (320×240)")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "kinetix_gesture_channel"
        private const val NOTIFICATION_ID = 1002
        const val ACTION_STOP = "com.kinetix.app.action.STOP_GESTURE"

        fun start(context: Context) {
            val intent = Intent(context, GestureOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GestureOverlayService::class.java))
        }
    }
}

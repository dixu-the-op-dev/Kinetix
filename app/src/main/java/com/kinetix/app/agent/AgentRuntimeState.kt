package com.kinetix.app.agent

import com.kinetix.app.gesture.GestureType
import com.kinetix.app.gesture.HandPoint
import com.kinetix.app.ui.components.JarvisState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlanStepUi(
    val index: Int,
    val label: String,
    val action: String,
    val status: StepStatus = StepStatus.ACTIVE
)

enum class StepStatus { PENDING, ACTIVE, DONE, FAILED }

data class PendingConfirmation(
    val title: String,
    val description: String,
    val onConfirm: () -> Unit,
    val onCancel: () -> Unit
)

data class TapRippleEvent(
    val x: Float,
    val y: Float,
    val id: Long = System.nanoTime()
)

/**
 * Process-wide reactive state hub shared by Compose UI, AccessibilityService,
 * WakeWordService, GestureOverlayService, and OverlayController.
 * Holds NO Activity/View references to guarantee zero memory leaks.
 */
object AgentRuntimeState {
    private val _jarvisState = MutableStateFlow(JarvisState.IDLE)
    val jarvisState = _jarvisState.asStateFlow()

    private val _statusLabel = MutableStateFlow("Ready")
    val statusLabel = _statusLabel.asStateFlow()

    private val _audioRms = MutableStateFlow(0f)
    val audioRms = _audioRms.asStateFlow()

    private val _liveTranscript = MutableStateFlow("")
    val liveTranscript = _liveTranscript.asStateFlow()

    private val _activeSteps = MutableStateFlow<List<PlanStepUi>>(emptyList())
    val activeSteps = _activeSteps.asStateFlow()

    private val _isAccessibilityConnected = MutableStateFlow(false)
    val isAccessibilityConnected = _isAccessibilityConnected.asStateFlow()

    private val _isWakeWordRunning = MutableStateFlow(false)
    val isWakeWordRunning = _isWakeWordRunning.asStateFlow()

    private val _isGestureRunning = MutableStateFlow(false)
    val isGestureRunning = _isGestureRunning.asStateFlow()

    private val _handLandmarks = MutableStateFlow<List<HandPoint>>(emptyList())
    val handLandmarks = _handLandmarks.asStateFlow()

    private val _activeGesture = MutableStateFlow(GestureType.NONE)
    val activeGesture = _activeGesture.asStateFlow()

    private val _isPinching = MutableStateFlow(false)
    val isPinching = _isPinching.asStateFlow()

    private val _modelErrorBanner = MutableStateFlow<String?>(null)
    val modelErrorBanner = _modelErrorBanner.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation = _pendingConfirmation.asStateFlow()

    private val _cursorPosition = MutableStateFlow<Pair<Float, Float>?>(null)
    val cursorPosition = _cursorPosition.asStateFlow()

    private val _tapRipples = MutableSharedFlow<TapRippleEvent>(extraBufferCapacity = 8)
    val tapRipples = _tapRipples.asSharedFlow()

    private val _voiceTrigger = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val voiceTrigger = _voiceTrigger.asSharedFlow()

    fun setJarvisState(state: JarvisState, label: String) {
        _jarvisState.value = state
        _statusLabel.value = label
    }

    fun setAudioRms(rms: Float) {
        _audioRms.value = rms.coerceIn(0f, 1f)
    }

    fun setTranscript(text: String) {
        _liveTranscript.value = text
    }

    fun setSteps(steps: List<PlanStepUi>) {
        _activeSteps.value = steps
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _isAccessibilityConnected.value = connected
    }

    fun setWakeWordRunning(running: Boolean) {
        _isWakeWordRunning.value = running
    }

    fun setGestureRunning(running: Boolean) {
        _isGestureRunning.value = running
    }

    fun updateHandFrame(points: List<HandPoint>, gesture: GestureType, pinching: Boolean, cursor: Pair<Float, Float>?) {
        _handLandmarks.value = points
        _activeGesture.value = gesture
        _isPinching.value = pinching
        _cursorPosition.value = cursor
    }

    fun setModelError(message: String?) {
        _modelErrorBanner.value = message
    }

    fun setPendingConfirmation(confirmation: PendingConfirmation?) {
        _pendingConfirmation.value = confirmation
    }

    fun emitTapRipple(x: Float, y: Float) {
        _tapRipples.tryEmit(TapRippleEvent(x, y))
    }

    fun emitVoiceCommand(command: String) {
        _voiceTrigger.tryEmit(command)
    }
}

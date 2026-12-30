package com.kinetix.app.gesture

import kotlin.math.hypot

data class HandPoint(val x: Float, val y: Float, val z: Float = 0f)

enum class GestureType(val badge: String) {
    NONE(""),
    CURSOR("Cursor"),
    PINCH_TAP("Pinch"),
    PINCH_HOLD("Long Press"),
    SCROLL_DOWN("Scroll ↓"),
    SCROLL_UP("Scroll ↑"),
    OPEN_PALM_BACK("Back"),
    CLOSED_FIST_PLAY_PAUSE("Play/Pause")
}

data class GestureConfig(
    val pinchThreshold: Float = 0.055f,
    val scrollSensitivity: Float = 1.0f,
    val pinchTapEnabled: Boolean = true,
    val pinchHoldEnabled: Boolean = true,
    val twoFingerScrollEnabled: Boolean = true,
    val openPalmBackEnabled: Boolean = true,
    val fistPlayPauseEnabled: Boolean = true,
    val indexCursorEnabled: Boolean = true,
    val emaAlpha: Float = 0.35f,
    val tapCooldownMs: Long = 450L,
    val scrollCooldownMs: Long = 500L,
    val pinchHoldDurationMs: Long = 600L,
    val palmHoldDurationMs: Long = 700L,
    val fistCooldownMs: Long = 900L
)

data class GestureFrameResult(
    val triggered: GestureType = GestureType.NONE,
    val badge: GestureType = GestureType.NONE,
    val cursorX: Float? = null,
    val cursorY: Float? = null,
    val isPinching: Boolean = false
)

/**
 * Pure-JVM 21-point hand landmark gesture classifier with EMA cursor smoothing,
 * pinch/long-press hold detection, two-finger scroll delta, and cooldown debouncing.
 */
class GestureClassifier(private var config: GestureConfig = GestureConfig()) {

    private var smoothX: Float? = null
    private var smoothY: Float? = null

    private var pinchStartMs: Long? = null
    private var pinchHoldFired = false
    private var lastTapMs = 0L

    private var lastTwoFingerY: Float? = null
    private var lastScrollMs = 0L

    private var palmStartMs: Long? = null
    private var palmFired = false

    private var lastFistMs = 0L

    fun updateConfig(newConfig: GestureConfig) {
        config = newConfig
    }

    fun reset() {
        smoothX = null
        smoothY = null
        pinchStartMs = null
        pinchHoldFired = false
        lastTwoFingerY = null
        palmStartMs = null
        palmFired = false
    }

    fun process(landmarks: List<HandPoint>, timestampMs: Long): GestureFrameResult {
        if (landmarks.size < 21) {
            reset()
            return GestureFrameResult()
        }

        val wrist = landmarks[0]
        val thumbTip = landmarks[4]
        val indexMcp = landmarks[5]
        val indexPip = landmarks[6]
        val indexTip = landmarks[8]
        val middlePip = landmarks[10]
        val middleTip = landmarks[12]
        val ringPip = landmarks[14]
        val ringTip = landmarks[16]
        val pinkyPip = landmarks[18]
        val pinkyTip = landmarks[20]

        // Mirror X so front-facing camera matches user's natural hand direction
        val rawX = (1f - indexTip.x).coerceIn(0f, 1f)
        val rawY = indexTip.y.coerceIn(0f, 1f)

        val emaX = smoothX?.let { it + config.emaAlpha * (rawX - it) } ?: rawX
        val emaY = smoothY?.let { it + config.emaAlpha * (rawY - it) } ?: rawY
        smoothX = emaX
        smoothY = emaY

        val pinchDist = hypot(thumbTip.x - indexTip.x, thumbTip.y - indexTip.y)
        val isPinching = pinchDist < config.pinchThreshold

        val indexExtended = indexTip.y < indexPip.y
        val middleExtended = middleTip.y < middlePip.y
        val ringExtended = ringTip.y < ringPip.y
        val pinkyExtended = pinkyTip.y < pinkyPip.y
        val thumbExtended = hypot(thumbTip.x - indexMcp.x, thumbTip.y - indexMcp.y) > 0.08f

        val allOpen = indexExtended && middleExtended && ringExtended && pinkyExtended && thumbExtended
        val allCurled = !indexExtended && !middleExtended && !ringExtended && !pinkyExtended &&
            hypot(indexTip.x - wrist.x, indexTip.y - wrist.y) < hypot(indexPip.x - wrist.x, indexPip.y - wrist.y) * 1.15f

        var triggered = GestureType.NONE
        var badge = if (config.indexCursorEnabled) GestureType.CURSOR else GestureType.NONE

        // 1. Pinch / Pinch Hold
        if (isPinching) {
            badge = GestureType.PINCH_TAP
            if (pinchStartMs == null) {
                pinchStartMs = timestampMs
                pinchHoldFired = false
            } else {
                val held = timestampMs - (pinchStartMs ?: timestampMs)
                if (config.pinchHoldEnabled && !pinchHoldFired && held >= config.pinchHoldDurationMs) {
                    pinchHoldFired = true
                    triggered = GestureType.PINCH_HOLD
                    badge = GestureType.PINCH_HOLD
                    lastTapMs = timestampMs
                }
            }
            lastTwoFingerY = null
            palmStartMs = null
            palmFired = false
        } else {
            if (pinchStartMs != null && !pinchHoldFired && config.pinchTapEnabled) {
                if (timestampMs - lastTapMs >= config.tapCooldownMs) {
                    triggered = GestureType.PINCH_TAP
                    badge = GestureType.PINCH_TAP
                    lastTapMs = timestampMs
                }
            }
            pinchStartMs = null
            pinchHoldFired = false
        }

        // 2. Two-Finger Scroll (index + middle up, ring + pinky curled)
        val twoFingersUp = indexExtended && middleExtended && !ringExtended && !pinkyExtended && !isPinching
        if (triggered == GestureType.NONE && config.twoFingerScrollEnabled && twoFingersUp) {
            val fingerGap = hypot(indexTip.x - middleTip.x, indexTip.y - middleTip.y)
            if (fingerGap < 0.09f) {
                val avgY = (indexTip.y + middleTip.y) / 2f
                val prevY = lastTwoFingerY
                val threshold = (0.045f / config.scrollSensitivity.coerceIn(0.4f, 2.0f))
                if (prevY != null && timestampMs - lastScrollMs >= config.scrollCooldownMs) {
                    val dy = avgY - prevY
                    if (dy > threshold) {
                        triggered = GestureType.SCROLL_DOWN
                        badge = GestureType.SCROLL_DOWN
                        lastScrollMs = timestampMs
                        lastTwoFingerY = avgY
                    } else if (dy < -threshold) {
                        triggered = GestureType.SCROLL_UP
                        badge = GestureType.SCROLL_UP
                        lastScrollMs = timestampMs
                        lastTwoFingerY = avgY
                    }
                } else if (prevY == null) {
                    lastTwoFingerY = avgY
                }
            } else {
                lastTwoFingerY = null
            }
        } else {
            lastTwoFingerY = null
        }

        // 3. Open Palm Hold -> Back
        if (triggered == GestureType.NONE && config.openPalmBackEnabled && allOpen && !isPinching) {
            if (palmStartMs == null) {
                palmStartMs = timestampMs
                palmFired = false
            } else if (!palmFired && timestampMs - (palmStartMs ?: timestampMs) >= config.palmHoldDurationMs) {
                palmFired = true
                triggered = GestureType.OPEN_PALM_BACK
                badge = GestureType.OPEN_PALM_BACK
            }
        } else {
            palmStartMs = null
            palmFired = false
        }

        // 4. Closed Fist -> Play / Pause
        if (triggered == GestureType.NONE && config.fistPlayPauseEnabled && allCurled && !isPinching) {
            if (timestampMs - lastFistMs >= config.fistCooldownMs) {
                triggered = GestureType.CLOSED_FIST_PLAY_PAUSE
                badge = GestureType.CLOSED_FIST_PLAY_PAUSE
                lastFistMs = timestampMs
            }
        }

        return GestureFrameResult(
            triggered = triggered,
            badge = badge,
            cursorX = if (config.indexCursorEnabled) emaX else null,
            cursorY = if (config.indexCursorEnabled) emaY else null,
            isPinching = isPinching
        )
    }

    companion object {
        val HAND_CONNECTIONS: List<Pair<Int, Int>> = listOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 4,         // Thumb
            0 to 5, 5 to 6, 6 to 7, 7 to 8,         // Index
            5 to 9, 9 to 10, 10 to 11, 11 to 12,    // Middle
            9 to 13, 13 to 14, 14 to 15, 15 to 16,  // Ring
            13 to 17, 0 to 17, 17 to 18, 18 to 19, 19 to 20 // Pinky + palm
        )
    }
}

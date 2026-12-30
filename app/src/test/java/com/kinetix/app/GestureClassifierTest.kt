package com.kinetix.app

import com.kinetix.app.gesture.GestureClassifier
import com.kinetix.app.gesture.GestureConfig
import com.kinetix.app.gesture.GestureType
import com.kinetix.app.gesture.HandPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureClassifierTest {

    private fun baseHand(): MutableList<HandPoint> = MutableList(21) { i ->
        when (i) {
            0 -> HandPoint(0.5f, 0.85f) // wrist
            1 -> HandPoint(0.45f, 0.78f)
            2 -> HandPoint(0.40f, 0.70f)
            3 -> HandPoint(0.36f, 0.62f)
            4 -> HandPoint(0.32f, 0.55f) // thumb tip
            5 -> HandPoint(0.46f, 0.62f) // index mcp
            6 -> HandPoint(0.46f, 0.50f) // index pip
            7 -> HandPoint(0.46f, 0.40f)
            8 -> HandPoint(0.46f, 0.30f) // index tip
            9 -> HandPoint(0.52f, 0.60f)
            10 -> HandPoint(0.52f, 0.48f) // middle pip
            11 -> HandPoint(0.52f, 0.38f)
            12 -> HandPoint(0.52f, 0.28f) // middle tip
            13 -> HandPoint(0.58f, 0.62f)
            14 -> HandPoint(0.58f, 0.52f) // ring pip
            15 -> HandPoint(0.58f, 0.60f)
            16 -> HandPoint(0.58f, 0.68f) // ring tip curled
            17 -> HandPoint(0.64f, 0.66f)
            18 -> HandPoint(0.64f, 0.58f) // pinky pip
            19 -> HandPoint(0.64f, 0.66f)
            20 -> HandPoint(0.64f, 0.72f) // pinky tip curled
            else -> HandPoint(0.5f, 0.5f)
        }
    }

    @Test
    fun pinchReleaseTriggersTapAndRespectsCooldown() {
        val classifier = GestureClassifier(GestureConfig(pinchThreshold = 0.06f, tapCooldownMs = 450L))
        val pinched = baseHand().apply {
            this[4] = HandPoint(0.45f, 0.40f)
            this[8] = HandPoint(0.46f, 0.41f)
        }
        val open = baseHand()

        classifier.process(pinched, 1000L)
        val released = classifier.process(open, 1120L)
        assertEquals(GestureType.PINCH_TAP, released.triggered)

        // Second quick pinch inside 450ms cooldown should NOT fire tap
        classifier.process(pinched, 1200L)
        val suppressed = classifier.process(open, 1280L)
        assertEquals(GestureType.NONE, suppressed.triggered)
    }

    @Test
    fun pinchHoldTriggersLongPress() {
        val classifier = GestureClassifier(GestureConfig(pinchHoldDurationMs = 600L))
        val pinched = baseHand().apply {
            this[4] = HandPoint(0.45f, 0.40f)
            this[8] = HandPoint(0.46f, 0.41f)
        }
        classifier.process(pinched, 1000L)
        val holdResult = classifier.process(pinched, 1650L)
        assertEquals(GestureType.PINCH_HOLD, holdResult.triggered)
    }

    @Test
    fun twoFingerMoveDownTriggersScrollDown() {
        val classifier = GestureClassifier(GestureConfig(scrollCooldownMs = 500L, scrollSensitivity = 1.0f))
        val start = baseHand().apply {
            this[8] = HandPoint(0.48f, 0.30f)
            this[12] = HandPoint(0.51f, 0.30f)
        }
        val movedDown = baseHand().apply {
            this[8] = HandPoint(0.48f, 0.42f)
            this[12] = HandPoint(0.51f, 0.42f)
            this[6] = HandPoint(0.48f, 0.50f)
            this[10] = HandPoint(0.51f, 0.50f)
        }
        classifier.process(start, 1000L)
        val scroll = classifier.process(movedDown, 1600L)
        assertEquals(GestureType.SCROLL_DOWN, scroll.triggered)
    }

    @Test
    fun openPalmHoldTriggersBack() {
        val classifier = GestureClassifier(GestureConfig(palmHoldDurationMs = 700L))
        val palm = baseHand().apply {
            this[16] = HandPoint(0.58f, 0.32f) // ring extended
            this[20] = HandPoint(0.64f, 0.36f) // pinky extended
            this[4] = HandPoint(0.28f, 0.55f)  // thumb extended
        }
        classifier.process(palm, 2000L)
        val back = classifier.process(palm, 2750L)
        assertEquals(GestureType.OPEN_PALM_BACK, back.triggered)
    }

    @Test
    fun closedFistTriggersPlayPause() {
        val classifier = GestureClassifier(GestureConfig(fistCooldownMs = 900L))
        val fist = baseHand().apply {
            this[6] = HandPoint(0.46f, 0.62f)
            this[8] = HandPoint(0.46f, 0.72f)
            this[10] = HandPoint(0.52f, 0.62f)
            this[12] = HandPoint(0.52f, 0.72f)
            this[14] = HandPoint(0.58f, 0.62f)
            this[16] = HandPoint(0.58f, 0.72f)
            this[18] = HandPoint(0.64f, 0.62f)
            this[20] = HandPoint(0.64f, 0.72f)
            this[4] = HandPoint(0.46f, 0.62f)
        }
        val result = classifier.process(fist, 2000L)
        assertEquals(GestureType.CLOSED_FIST_PLAY_PAUSE, result.triggered)
    }

    @Test
    fun emaCursorSmoothingMovesGradually() {
        val classifier = GestureClassifier(GestureConfig(emaAlpha = 0.5f))
        val first = baseHand().apply { this[8] = HandPoint(0.2f, 0.2f) }
        val second = baseHand().apply { this[8] = HandPoint(0.6f, 0.6f) }

        val r1 = classifier.process(first, 100L)
        val r2 = classifier.process(second, 150L)
        assertNotNull(r1.cursorX)
        assertNotNull(r2.cursorX)
        // Mirrored X: 0.2 -> 0.8, 0.6 -> 0.4, EMA(0.5) => 0.6
        assertEquals(0.6f, r2.cursorX!!, 0.01f)
        assertTrue(r2.cursorY!! in 0.39f..0.41f)
    }
}

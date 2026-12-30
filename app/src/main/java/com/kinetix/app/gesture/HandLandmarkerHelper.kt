package com.kinetix.app.gesture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.io.Closeable

/**
 * Low-RAM MediaPipe 21-point HandLandmarker wrapper (numHands = 1, LIVE_STREAM).
 * Handles missing model asset gracefully without crashing.
 */
class HandLandmarkerHelper(
    private val context: Context,
    private val onResult: (List<HandPoint>, Long) -> Unit,
    private val onError: (String) -> Unit
) : Closeable {

    private var handLandmarker: HandLandmarker? = null
    @Volatile
    var isModelAvailable: Boolean = false
        private set

    init {
        setup()
    }

    private fun setup() {
        val assetExists = runCatching {
            context.assets.open(MODEL_ASSET).use { true }
        }.getOrDefault(false)

        if (!assetExists) {
            isModelAvailable = false
            onError("Missing hand_landmarker.task asset. Place it in app/src/main/assets/ to enable tracking.")
            return
        }

        runCatching {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(MODEL_ASSET)
                .build()
            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setNumHands(1)
                .setMinHandDetectionConfidence(0.5f)
                .setMinHandPresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setResultListener { result: HandLandmarkerResult, _ ->
                    val firstHand = result.landmarks().firstOrNull()
                    if (firstHand != null && firstHand.size >= 21) {
                        val points = firstHand.map { HandPoint(it.x(), it.y(), it.z()) }
                        onResult(points, result.timestampMs())
                    } else {
                        onResult(emptyList(), result.timestampMs())
                    }
                }
                .setErrorListener { e ->
                    onError(e.message ?: "MediaPipe hand tracking error")
                }
                .build()

            handLandmarker = HandLandmarker.createFromOptions(context, options)
            isModelAvailable = true
        }.onFailure { err ->
            isModelAvailable = false
            onError("HandLandmarker init failed: ${err.message}")
        }
    }

    fun detectLiveStream(imageProxy: ImageProxy, frameTimestampMs: Long) {
        val landmarker = handLandmarker ?: return
        runCatching {
            val bitmap = imageProxy.toBitmap()
            val matrix = Matrix().apply {
                postRotate(imageProxy.imageInfo.rotationDegrees.toFloat())
            }
            val rotated = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, matrix, false
            )
            if (rotated !== bitmap) {
                bitmap.recycle()
            }
            val mpImage = BitmapImageBuilder(rotated).build()
            landmarker.detectAsync(mpImage, frameTimestampMs)
        }.onFailure {
            // Drop frame silently to preserve stability on low-RAM devices
        }
    }

    override fun close() {
        runCatching { handLandmarker?.close() }
        handLandmarker = null
    }

    companion object {
        const val MODEL_ASSET = "hand_landmarker.task"
    }
}

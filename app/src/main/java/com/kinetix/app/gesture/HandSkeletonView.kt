package com.kinetix.app.gesture

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/**
 * Lightweight native View drawing the crisp 21-point white-and-cyan hand exoskeleton.
 * Used inside the floating gesture mini-tab overlay for zero-allocation 60 FPS rendering.
 */
class HandSkeletonView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var landmarks: List<HandPoint> = emptyList()
    private var isPinching: Boolean = false

    private val bonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC00E5FF")
        strokeWidth = 3.5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val boneCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#DDFFFFFF")
        strokeWidth = 1.6f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val jointGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#5500E5FF")
        style = Paint.Style.FILL
    }
    private val jointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val pinchRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF00E5FF")
        strokeWidth = 4f
        style = Paint.Style.STROKE
    }

    fun updateLandmarks(points: List<HandPoint>, pinching: Boolean) {
        landmarks = points
        isPinching = pinching
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pts = landmarks
        if (pts.size < 21) return

        val w = width.toFloat()
        val h = height.toFloat()

        // Mirror X horizontally to match front camera preview
        fun px(p: HandPoint): Float = (1f - p.x) * w
        fun py(p: HandPoint): Float = p.y * h

        for ((a, b) in GestureClassifier.HAND_CONNECTIONS) {
            val pa = pts[a]
            val pb = pts[b]
            canvas.drawLine(px(pa), py(pa), px(pb), py(pb), bonePaint)
            canvas.drawLine(px(pa), py(pa), px(pb), py(pb), boneCorePaint)
        }

        for (i in pts.indices) {
            val x = px(pts[i])
            val y = py(pts[i])
            val isTip = i == 4 || i == 8 || i == 12 || i == 16 || i == 20
            val r = if (isTip) 6f else 4.2f
            canvas.drawCircle(x, y, r * 2.1f, jointGlowPaint)
            canvas.drawCircle(x, y, r, jointPaint)
        }

        if (isPinching) {
            val cx = (px(pts[4]) + px(pts[8])) / 2f
            val cy = (py(pts[4]) + py(pts[8])) / 2f
            canvas.drawCircle(cx, cy, 18f, pinchRingPaint)
        }
    }
}

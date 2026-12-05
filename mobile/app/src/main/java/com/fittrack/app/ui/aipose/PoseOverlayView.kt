package com.fittrack.app.ui.aipose

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/**
 * Lightweight skeleton overlay drawn atop PreviewView using normalized [0..1]
 * keypoints streamed from pose-worker over WebSocket.
 */
class PoseOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var keypoints: Map<String, Pair<Float, Float>> = emptyMap()
    private var isGoodForm: Boolean = true

    private val bonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#22C55E")
    }

    private val jointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val connections = listOf(
        "11" to "12",
        "11" to "13",
        "13" to "15",
        "12" to "14",
        "14" to "16",
        "11" to "23",
        "12" to "24",
        "23" to "24",
        "23" to "25",
        "25" to "27",
        "24" to "26",
        "26" to "28"
    )

    fun updateKeypoints(points: Map<String, Pair<Float, Float>>, goodForm: Boolean) {
        keypoints = points
        isGoodForm = goodForm
        val strokeColor = if (goodForm) "#22C55E" else "#F59E0B"
        bonePaint.color = Color.parseColor(strokeColor)
        invalidate()
    }

    fun clear() {
        if (keypoints.isEmpty()) return
        keypoints = emptyMap()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (keypoints.isEmpty() || width <= 0 || height <= 0) return

        val w = width.toFloat()
        val h = height.toFloat()

        for ((aKey, bKey) in connections) {
            val a = keypoints[aKey] ?: continue
            val b = keypoints[bKey] ?: continue
            canvas.drawLine(a.first * w, a.second * h, b.first * w, b.second * h, bonePaint)
        }

        for ((_, pt) in keypoints) {
            val cx = pt.first * w
            val cy = pt.second * h
            canvas.drawCircle(cx, cy, 10f, bonePaint)
            canvas.drawCircle(cx, cy, 5f, jointPaint)
        }
    }
}

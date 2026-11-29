package com.fittrack.app.ui.views

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import kotlin.math.max

class MiniSparklineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var values: List<Float> = emptyList()
    private var lineColor: Int = Color.parseColor("#2563EB")

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val linePath = Path()
    private val areaPath = Path()

    fun setData(points: List<Float>, color: Int) {
        values = points
        lineColor = color
        linePaint.color = color
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val safe = when {
            values.isEmpty() -> listOf(0f, 0f)
            values.size == 1 -> listOf(values[0], values[0])
            else -> values
        }

        val minVal = safe.minOrNull() ?: 0f
        val maxVal = safe.maxOrNull() ?: 0f
        val span = max(1f, maxVal - minVal)
        val padY = 4f

        val pts = safe.mapIndexed { idx, v ->
            val x = (idx.toFloat() / max(1, safe.size - 1)) * w
            val y = h - padY - ((v - minVal) / span) * (h - padY * 2f)
            PointF(x, y)
        }

        linePath.reset()
        areaPath.reset()
        linePath.moveTo(pts[0].x, pts[0].y)
        areaPath.moveTo(pts[0].x, pts[0].y)

        for (i in 0 until pts.size - 1) {
            val p0 = pts[max(0, i - 1)]
            val p1 = pts[i]
            val p2 = pts[i + 1]
            val p3 = pts[minOf(pts.size - 1, i + 2)]
            val cp1x = p1.x + (p2.x - p0.x) / 6f
            val cp1y = p1.y + (p2.y - p0.y) / 6f
            val cp2x = p2.x - (p3.x - p1.x) / 6f
            val cp2y = p2.y - (p3.y - p1.y) / 6f
            linePath.cubicTo(cp1x, cp1y, cp2x, cp2y, p2.x, p2.y)
            areaPath.cubicTo(cp1x, cp1y, cp2x, cp2y, p2.x, p2.y)
        }

        areaPath.lineTo(w, h)
        areaPath.lineTo(0f, h)
        areaPath.close()

        val alphaTop = Color.argb(60, Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor))
        val alphaBot = Color.argb(0, Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor))
        areaPaint.shader = LinearGradient(0f, 0f, 0f, h, alphaTop, alphaBot, Shader.TileMode.CLAMP)

        canvas.drawPath(areaPath, areaPaint)
        canvas.drawPath(linePath, linePaint)
    }
}

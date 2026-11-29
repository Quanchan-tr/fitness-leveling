package com.fittrack.app.ui.views

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

class AdminAreaChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    data class Point(val label: String, val value: Float)

    private var data: List<Point> = emptyList()
    private var unit: String = "buổi"
    private var selectedIndex: Int? = null

    private val density = resources.displayMetrics.density

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        strokeWidth = 1f * density
        pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
    }

    private val baselinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        strokeWidth = 1f * density
    }

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2563EB")
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val axisTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textSize = 10f * density
        typeface = Typeface.MONOSPACE
    }

    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2563EB")
        alpha = 110
        strokeWidth = 1.25f * density
        pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
    }

    private val dotOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2563EB")
        alpha = 45
        style = Paint.Style.FILL
    }

    private val dotInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2563EB")
        style = Paint.Style.FILL
    }

    private val dotStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }

    private val tooltipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EE0F172A")
        style = Paint.Style.FILL
    }

    private val tooltipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 11f * density
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textSize = 13f * density
        textAlign = Paint.Align.CENTER
    }

    private val linePath = Path()
    private val areaPath = Path()
    private var cachedPoints: List<PointF> = emptyList()

    fun setData(points: List<Pair<String, Float>>, metricUnit: String) {
        data = points.map { Point(it.first, it.second) }
        unit = metricUnit
        selectedIndex = null
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (data.isEmpty() || cachedPoints.isEmpty()) return false
        when (event.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                var closest = 0
                var minDist = Float.MAX_VALUE
                cachedPoints.forEachIndexed { idx, pt ->
                    val d = kotlin.math.abs(event.x - pt.x)
                    if (d < minDist) {
                        minDist = d
                        closest = idx
                    }
                }
                if (selectedIndex != closest) {
                    selectedIndex = closest
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (data.isEmpty()) {
            canvas.drawText("Chưa có dữ liệu chuỗi thời gian", w / 2f, h / 2f, emptyPaint)
            return
        }

        val padL = 32f * density
        val padR = 14f * density
        val padT = 36f * density
        val padB = 30f * density
        val plotW = w - padL - padR
        val plotH = h - padT - padB

        val maxVal = max(1f, data.maxOf { it.value })

        // Gridlines & Y-axis labels
        axisTextPaint.textAlign = Paint.Align.RIGHT
        val steps = listOf(0f, 0.5f, 1f)
        for (ratio in steps) {
            val y = padT + plotH - ratio * plotH
            canvas.drawLine(padL, y, w - padR, y, if (ratio == 0f) baselinePaint else gridPaint)
            val labelVal = (maxVal * ratio).roundToInt().toString()
            canvas.drawText(labelVal, padL - 6f * density, y + 3.5f * density, axisTextPaint)
        }

        // Compute spline points
        val pts = data.mapIndexed { idx, p ->
            val x = if (data.size == 1) padL + plotW / 2f else padL + (idx.toFloat() / (data.size - 1)) * plotW
            val y = padT + plotH - (p.value / maxVal) * plotH
            PointF(x, y)
        }
        cachedPoints = pts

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

        val bottomY = padT + plotH
        areaPath.lineTo(pts.last().x, bottomY)
        areaPath.lineTo(pts.first().x, bottomY)
        areaPath.close()

        areaPaint.shader = LinearGradient(
            0f, padT, 0f, bottomY,
            Color.parseColor("#3D2563EB"),
            Color.parseColor("#032563EB"),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(areaPath, areaPaint)
        canvas.drawPath(linePath, linePaint)

        // X-axis labels (max ~6 labels to stay crisp on phone)
        axisTextPaint.textAlign = Paint.Align.CENTER
        val step = max(1, (data.size + 5) / 6)
        data.forEachIndexed { idx, p ->
            if (idx == 0 || idx == data.size - 1 || idx % step == 0) {
                canvas.drawText(p.label, pts[idx].x, h - 8f * density, axisTextPaint)
            }
        }

        // Small points if sparse
        if (pts.size <= 14) {
            pts.forEachIndexed { idx, pt ->
                if (idx != selectedIndex) {
                    canvas.drawCircle(pt.x, pt.y, 3f * density, dotStrokePaint)
                    canvas.drawCircle(pt.x, pt.y, 2.5f * density, dotInnerPaint)
                }
            }
        }

        // Active cursor & floating dark-glass tooltip
        val sel = selectedIndex
        if (sel != null && sel in pts.indices) {
            val pt = pts[sel]
            val item = data[sel]
            canvas.drawLine(pt.x, padT, pt.x, bottomY, cursorPaint)
            canvas.drawCircle(pt.x, pt.y, 9f * density, dotOuterPaint)
            canvas.drawCircle(pt.x, pt.y, 4.5f * density, dotInnerPaint)
            canvas.drawCircle(pt.x, pt.y, 4.5f * density, dotStrokePaint)

            val valueStr = if (item.value % 1f == 0f) {
                item.value.toInt().toString()
            } else {
                String.format(Locale.US, "%.1f", item.value)
            }
            val labelText = "${item.label}: $valueStr $unit"
            val textW = tooltipTextPaint.measureText(labelText)
            val boxW = textW + 20f * density
            val boxH = 26f * density
            val boxLeft = (pt.x - boxW / 2f).coerceIn(4f * density, w - boxW - 4f * density)
            val boxTop = 4f * density
            val rect = RectF(boxLeft, boxTop, boxLeft + boxW, boxTop + boxH)
            canvas.drawRoundRect(rect, 8f * density, 8f * density, tooltipBgPaint)
            canvas.drawText(labelText, boxLeft + 10f * density, boxTop + 17f * density, tooltipTextPaint)
        }
    }
}

package com.fittrack.app.ui.views

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.util.MotionHelper
import java.util.Locale

class WeightTrendChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val dataPoints = mutableListOf<Pair<String, Float>>()
    private var unitSuffix = "kg"
    private var animProgress = 1f
    private var chartAnimator: ValueAnimator? = null

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun sp(v: Float): Float = v * resources.displayMetrics.scaledDensity

    private val lineColor = ContextCompat.getColor(context, R.color.primary_blue)
    private val labelColor = ContextCompat.getColor(context, R.color.chart_label)
    private val gridColor = ContextCompat.getColor(context, R.color.chart_grid)
    private val surfaceColor = ContextCompat.getColor(context, R.color.surface)
    private val emptyColor = ContextCompat.getColor(context, R.color.text_muted)

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.5f)
        color = lineColor
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val pointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = surfaceColor
    }

    private val pointBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        color = lineColor
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = labelColor
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gridColor
        strokeWidth = dp(1f)
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }

    private val emptyStatePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = emptyColor
        textSize = sp(12f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    fun setData(points: List<Pair<String, Float>>, unit: String = "kg") {
        dataPoints.clear()
        dataPoints.addAll(points)
        unitSuffix = unit
        chartAnimator?.cancel()
        if (points.size >= 2 && MotionHelper.isMotionEnabled()) {
            animProgress = 0f
            chartAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 440L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    animProgress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            animProgress = 1f
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        chartAnimator?.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()

        if (dataPoints.size < 2) {
            canvas.drawText(
                "Chưa đủ dữ liệu (Cần ít nhất 2 lần ghi nhận)",
                w / 2f,
                h / 2f + dp(4f),
                emptyStatePaint
            )
            return
        }

        val paddingLeft = dp(24f)
        val paddingRight = dp(24f)
        val paddingTop = dp(20f)
        val paddingBottom = dp(24f)

        val plotW = w - paddingLeft - paddingRight
        val plotH = h - paddingTop - paddingBottom

        val minVal = dataPoints.minOf { it.second } - 0.5f
        val maxVal = dataPoints.maxOf { it.second } + 0.5f
        val valRange = if (maxVal == minVal) 1f else (maxVal - minVal)

        val gridY1 = paddingTop
        val gridY2 = paddingTop + plotH / 2f
        val gridY3 = paddingTop + plotH

        canvas.drawLine(paddingLeft, gridY1, w - paddingRight, gridY1, gridPaint)
        canvas.drawLine(paddingLeft, gridY2, w - paddingRight, gridY2, gridPaint)
        canvas.drawLine(paddingLeft, gridY3, w - paddingRight, gridY3, gridPaint)

        val pointsX = FloatArray(dataPoints.size)
        val pointsY = FloatArray(dataPoints.size)

        val stepX = plotW / (dataPoints.size - 1)

        for (i in dataPoints.indices) {
            pointsX[i] = paddingLeft + i * stepX
            val normalizedY = (dataPoints[i].second - minVal) / valRange
            val targetY = paddingTop + plotH * (1f - normalizedY)
            pointsY[i] = gridY3 - (gridY3 - targetY) * animProgress
        }

        val fillPath = Path().apply {
            moveTo(pointsX[0], pointsY[0])
            for (i in 1 until dataPoints.size) {
                val midX = (pointsX[i - 1] + pointsX[i]) / 2f
                cubicTo(midX, pointsY[i - 1], midX, pointsY[i], pointsX[i], pointsY[i])
            }
            lineTo(pointsX.last(), gridY3)
            lineTo(pointsX.first(), gridY3)
            close()
        }

        val topFill = Color.argb((68 * animProgress).toInt(), Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor))
        val botFill = Color.argb(6, Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor))
        fillPaint.shader = LinearGradient(
            0f, paddingTop, 0f, gridY3,
            topFill,
            botFill,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(fillPath, fillPaint)

        val linePath = Path().apply {
            moveTo(pointsX[0], pointsY[0])
            for (i in 1 until dataPoints.size) {
                val midX = (pointsX[i - 1] + pointsX[i]) / 2f
                cubicTo(midX, pointsY[i - 1], midX, pointsY[i], pointsX[i], pointsY[i])
            }
        }
        canvas.drawPath(linePath, linePaint)

        val pointRadius = dp(4f)
        val valueOffset = dp(8f)
        val labelY = h - dp(5f)

        for (i in dataPoints.indices) {
            val px = pointsX[i]
            val py = pointsY[i]

            canvas.drawCircle(px, py, pointRadius, pointPaint)
            canvas.drawCircle(px, py, pointRadius, pointBorderPaint)

            if (animProgress > 0.7f) {
                val valueStr = String.format(Locale.US, "%.1f%s", dataPoints[i].second, unitSuffix)
                canvas.drawText(valueStr, px, py - valueOffset, textPaint)
            }

            canvas.drawText(dataPoints[i].first, px, labelY, textPaint)
        }
    }
}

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

class WorkoutStatsBarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val barData = mutableListOf<Pair<String, Float>>()
    private var metricUnit = "phút"
    var rotateLabels: Boolean = false
        set(value) {
            field = value
            invalidate()
        }
    private var animProgress = 1f
    private var chartAnimator: ValueAnimator? = null

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun sp(v: Float): Float = v * resources.displayMetrics.scaledDensity

    private val primaryColor = ContextCompat.getColor(context, R.color.primary)
    private val primaryDark = ContextCompat.getColor(context, R.color.primary_variant)
    private val blueColor = ContextCompat.getColor(context, R.color.primary_blue)
    private val blueDark = ContextCompat.getColor(context, R.color.primary_blue_dark)

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.chart_label)
        textSize = sp(10.5f)
        textAlign = Paint.Align.CENTER
    }

    private val valTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.chart_value)
        textSize = sp(10f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val emptyStatePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_muted)
        textSize = sp(12f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    fun setData(bars: List<Pair<String, Float>>, unit: String = "phút") {
        barData.clear()
        barData.addAll(bars)
        metricUnit = unit
        chartAnimator?.cancel()
        if (bars.any { it.second > 0f } && MotionHelper.isMotionEnabled()) {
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

        val hasData = barData.any { it.second > 0f }
        if (!hasData || barData.isEmpty()) {
            canvas.drawText(
                "Chưa có dữ liệu buổi tập trong 12 tuần qua",
                w / 2f,
                h / 2f + dp(4f),
                emptyStatePaint
            )
            return
        }

<<<<<<< HEAD
        val paddingLeft = if (rotateLabels) 44f else 30f
        val paddingRight = 30f
        val paddingTop = 40f
        val paddingBottom = if (rotateLabels) 84f else 45f
=======
        val paddingLeft = dp(12f)
        val paddingRight = dp(12f)
        val paddingTop = dp(18f)
        val paddingBottom = dp(20f)
>>>>>>> 63a80ea6d4be8ef10d3d972eb1b6d29a246a8899

        val plotW = w - paddingLeft - paddingRight
        val plotH = h - paddingTop - paddingBottom

        val maxVal = maxOf(1f, barData.maxOf { it.second })
        val count = barData.size
        val slotW = plotW / count
        val barW = maxOf(dp(5f), slotW * 0.45f)
        val corner = dp(3f)

        for (i in barData.indices) {
            val (label, value) = barData[i]
            val centerX = paddingLeft + i * slotW + slotW / 2f

            val normalizedH = (value / maxVal) * plotH * animProgress
            val barBottom = paddingTop + plotH
            val barTop = barBottom - normalizedH

            val isPeak = value == maxVal
            barPaint.shader = LinearGradient(
                centerX, barTop, centerX, barBottom,
                if (isPeak) primaryColor else blueColor,
                if (isPeak) primaryDark else blueDark,
                Shader.TileMode.CLAMP
            )

            val rect = RectF(
                centerX - barW / 2f,
                barTop,
                centerX + barW / 2f,
                barBottom
            )
            canvas.drawRoundRect(rect, corner, corner, barPaint)

            if (value > 0f && animProgress > 0.75f) {
                val formattedVal = if (value >= 1000f) {
                    String.format(Locale.US, "%.1fk", value / 1000f)
                } else if (value >= 100f) {
                    value.toInt().toString()
                } else {
                    String.format(Locale.US, "%.0f", value)
                }
                canvas.drawText(formattedVal, centerX, barTop - dp(4f), valTextPaint)
            }

<<<<<<< HEAD
            // Week / date label below bar
            if (rotateLabels) {
                labelPaint.textSize = 20f
                labelPaint.textAlign = Paint.Align.RIGHT
                canvas.save()
                val pivotX = centerX + 4f
                val pivotY = barBottom + 14f
                canvas.rotate(-45f, pivotX, pivotY)
                canvas.drawText(label, pivotX, pivotY, labelPaint)
                canvas.restore()
            } else {
                labelPaint.textSize = 24f
                labelPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(label, centerX, h - 10f, labelPaint)
            }
=======
            canvas.drawText(label, centerX, h - dp(4f), labelPaint)
>>>>>>> 63a80ea6d4be8ef10d3d972eb1b6d29a246a8899
        }
    }
}

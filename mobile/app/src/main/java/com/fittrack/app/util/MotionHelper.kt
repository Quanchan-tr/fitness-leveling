package com.fittrack.app.util

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.animation.doOnEnd

/**
 * Shared native motion helpers following Material 3 durations (150-300ms)
 * and respecting the system's Reduce Motion / Animator scale setting.
 */
object MotionHelper {

    fun isMotionEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()

    @SuppressLint("ClickableViewAccessibility")
    fun attachPressScale(vararg views: View, scale: Float = 0.97f) {
        val listener = View.OnTouchListener { v, event ->
            if (!isMotionEnabled() || !v.isEnabled) return@OnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate()
                        .scaleX(scale)
                        .scaleY(scale)
                        .setDuration(90L)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(140L)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
            }
            false
        }
        views.forEach { it.setOnTouchListener(listener) }
    }

    fun animateProgress(bar: ProgressBar, target: Int, durationMs: Long = 420L) {
        val clamped = target.coerceIn(0, bar.max)
        if (!isMotionEnabled()) {
            bar.progress = clamped
            return
        }
        val start = bar.progress
        if (start == clamped) return
        ObjectAnimator.ofInt(bar, "progress", start, clamped).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator()
            start()
        }
    }

    fun crossfade(show: View, hide: View, durationMs: Long = 180L) {
        if (!isMotionEnabled()) {
            hide.visibility = View.GONE
            show.alpha = 1f
            show.visibility = View.VISIBLE
            return
        }
        if (show.visibility == View.VISIBLE && hide.visibility != View.VISIBLE) return

        hide.animate().cancel()
        show.animate().cancel()

        if (hide.visibility == View.VISIBLE) {
            hide.animate()
                .alpha(0f)
                .setDuration(durationMs / 2)
                .withEndAction {
                    hide.visibility = View.GONE
                    hide.alpha = 1f
                }
                .start()
        }

        show.alpha = 0f
        show.visibility = View.VISIBLE
        show.animate()
            .alpha(1f)
            .setDuration(durationMs)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    fun pop(view: View, peakScale: Float = 1.18f) {
        if (!isMotionEnabled()) return
        view.animate().cancel()
        view.animate()
            .scaleX(peakScale)
            .scaleY(peakScale)
            .setDuration(110L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(140L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            .start()
    }

    fun animateCounter(
        tv: TextView,
        target: Int,
        format: (Int) -> String,
        durationMs: Long = 520L
    ) {
        if (!isMotionEnabled() || target <= 0) {
            tv.text = format(target)
            return
        }
        ValueAnimator.ofInt(0, target).apply {
            duration = durationMs
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                tv.text = format(anim.animatedValue as Int)
            }
            doOnEnd {
                tv.text = format(target)
            }
            start()
        }
    }
}

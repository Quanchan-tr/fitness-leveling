package com.fittrack.app.util

import android.content.Intent
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.HorizontalScrollView
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import com.fittrack.app.R
import com.fittrack.app.ui.BottomNavTab
import com.fittrack.app.ui.community.CommunityActivity
import com.fittrack.app.ui.dashboard.DashboardActivity
import com.fittrack.app.ui.metrics.BodyMetricsActivity
import com.fittrack.app.ui.profile.UserProfileActivity
import com.fittrack.app.ui.workout.WorkoutsActivity
import com.google.android.material.slider.Slider
import kotlin.math.abs

object SwipeTabNavigationHelper {

    private val orderedTabs = listOf(
        BottomNavTab.DASHBOARD to DashboardActivity::class.java,
        BottomNavTab.WORKOUTS to WorkoutsActivity::class.java,
        BottomNavTab.METRICS to BodyMetricsActivity::class.java,
        BottomNavTab.COMMUNITY to CommunityActivity::class.java,
        BottomNavTab.PROFILE to UserProfileActivity::class.java
    )

    fun attach(
        activity: AppCompatActivity,
        targetView: View,
        currentTab: BottomNavTab
    ) {
        val currentIdx = orderedTabs.indexOfFirst { it.first == currentTab }
        if (currentIdx < 0) return

        var downBlockedByChild = false
        val detector = GestureDetector(
            activity,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onFling(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    velocityX: Float,
                    velocityY: Float
                ): Boolean {
                    if (downBlockedByChild || e1 == null) return false
                    val dx = e2.x - e1.x
                    val dy = e2.y - e1.y
                    if (abs(dx) < 140f || abs(dx) <= abs(dy) * 1.4f || abs(velocityX) < 350f) {
                        return false
                    }

                    if (dx < 0 && currentIdx + 1 < orderedTabs.size) {
                        val nextCls = orderedTabs[currentIdx + 1].second
                        navigateWithSlide(activity, nextCls, moveForward = true)
                        return true
                    } else if (dx > 0 && currentIdx - 1 >= 0) {
                        val prevCls = orderedTabs[currentIdx - 1].second
                        navigateWithSlide(activity, prevCls, moveForward = false)
                        return true
                    }
                    return false
                }
            }
        )

        targetView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downBlockedByChild = isInsideInteractiveHorizontalChild(
                        targetView,
                        event.rawX,
                        event.rawY
                    )
                }
            }
            if (!downBlockedByChild) {
                detector.onTouchEvent(event)
            }
            false
        }
    }

    private fun navigateWithSlide(
        activity: AppCompatActivity,
        targetClass: Class<out AppCompatActivity>,
        moveForward: Boolean
    ) {
        val intent = Intent(activity, targetClass).apply {
            addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        activity.startActivity(intent)
        @Suppress("DEPRECATION")
        if (moveForward) {
            activity.overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
        } else {
            activity.overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
        }
    }

    private fun isInsideInteractiveHorizontalChild(root: View, rawX: Float, rawY: Float): Boolean {
        val hit = findDeepestHitInteractive(root, rawX.toInt(), rawY.toInt())
        return hit
    }

    private fun findDeepestHitInteractive(view: View, rawX: Int, rawY: Int): Boolean {
        if (view.visibility != View.VISIBLE) return false
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        val inside = rawX >= loc[0] && rawX <= loc[0] + view.width &&
            rawY >= loc[1] && rawY <= loc[1] + view.height
        if (!inside) return false

        if (view is WebView || view is Slider || view is SeekBar || view is HorizontalScrollView) {
            return true
        }
        if (view is RecyclerView && (view.canScrollHorizontally(-1) || view.canScrollHorizontally(1))) {
            return true
        }

        if (view is ViewGroup) {
            for (i in view.childCount - 1 downTo 0) {
                if (findDeepestHitInteractive(view.getChildAt(i), rawX, rawY)) {
                    return true
                }
            }
        }
        return false
    }
}

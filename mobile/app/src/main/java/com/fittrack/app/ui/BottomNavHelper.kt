package com.fittrack.app.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.fittrack.app.R
import com.fittrack.app.databinding.LayoutBottomNavBinding
import com.fittrack.app.ui.community.CommunityActivity
import com.fittrack.app.ui.dashboard.DashboardActivity
import com.fittrack.app.ui.metrics.BodyMetricsActivity
import com.fittrack.app.ui.profile.UserProfileActivity
import com.fittrack.app.ui.workout.WorkoutsActivity
import com.fittrack.app.util.MotionHelper
import com.fittrack.app.util.WindowInsetsHelper

enum class BottomNavTab {
    DASHBOARD,
    WORKOUTS,
    METRICS,
    COMMUNITY,
    PROFILE
}

fun LayoutBottomNavBinding.setupBottomNav(
    activity: AppCompatActivity,
    activeTab: BottomNavTab
) {
    // Tag-safe inset protection (prevents double-padding when WindowInsetsHelper is also attached)
    val initialBottomPadding = (root.getTag(R.id.tag_initial_padding_bottom) as? Int)
        ?: root.paddingBottom.also { root.setTag(R.id.tag_initial_padding_bottom, it) }

    ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
        val navInsets = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
        view.updatePadding(bottom = initialBottomPadding + navInsets.bottom)
        insets
    }

    val activeColor = ContextCompat.getColor(activity, R.color.nav_active)
    val inactiveColor = ContextCompat.getColor(activity, R.color.nav_inactive)
    val activeLift = -WindowInsetsHelper.dpToPx(activity, 1.5f).toFloat()

    fun applyTabStyle(
        dotIndicator: View,
        icon: ImageView,
        label: TextView,
        isActive: Boolean
    ) {
        val color = if (isActive) activeColor else inactiveColor
        dotIndicator.visibility = if (isActive) View.VISIBLE else View.INVISIBLE
        icon.setColorFilter(color)
        label.setTextColor(color)
        label.typeface = if (isActive) Typeface.DEFAULT_BOLD else Typeface.DEFAULT

        if (isActive && MotionHelper.isMotionEnabled()) {
            icon.animate().translationY(activeLift).scaleX(1.06f).scaleY(1.06f).setDuration(180L).start()
        } else {
            icon.translationY = if (isActive) activeLift else 0f
            icon.scaleX = if (isActive) 1.06f else 1f
            icon.scaleY = if (isActive) 1.06f else 1f
        }
    }

    applyTabStyle(dotIndicatorDashboard, ivNavIconDashboard, tvNavLabelDashboard, activeTab == BottomNavTab.DASHBOARD)
    applyTabStyle(dotIndicatorWorkouts, ivNavIconWorkouts, tvNavLabelWorkouts, activeTab == BottomNavTab.WORKOUTS)
    applyTabStyle(dotIndicatorMetrics, ivNavIconMetrics, tvNavLabelMetrics, activeTab == BottomNavTab.METRICS)
    applyTabStyle(dotIndicatorCommunity, ivNavIconCommunity, tvNavLabelCommunity, activeTab == BottomNavTab.COMMUNITY)
    applyTabStyle(dotIndicatorProfile, ivNavIconProfile, tvNavLabelProfile, activeTab == BottomNavTab.PROFILE)

    MotionHelper.attachPressScale(
        navItemDashboard,
        navItemWorkouts,
        navItemMetrics,
        navItemCommunity,
        navItemProfile,
        scale = 0.94f
    )

    fun navigateTo(targetTab: BottomNavTab) {
        if (activeTab == targetTab) return
        val intent = Intent(activity, MainHubActivity::class.java).apply {
            putExtra(MainHubActivity.EXTRA_TAB, targetTab.name)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        activity.startActivity(intent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(
                Activity.OVERRIDE_TRANSITION_OPEN,
                R.anim.fade_through_in,
                R.anim.fade_through_out
            )
        } else {
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(R.anim.fade_through_in, R.anim.fade_through_out)
        }
    }

    navItemDashboard.setOnClickListener {
        navigateTo(BottomNavTab.DASHBOARD)
    }
    navItemWorkouts.setOnClickListener {
        navigateTo(BottomNavTab.WORKOUTS)
    }
    navItemMetrics.setOnClickListener {
        navigateTo(BottomNavTab.METRICS)
    }
    navItemCommunity.setOnClickListener {
        navigateTo(BottomNavTab.COMMUNITY)
    }
    navItemProfile.setOnClickListener {
        navigateTo(BottomNavTab.PROFILE)
    }

    val isSecondaryRootHub = activity is WorkoutsActivity ||
        activity is BodyMetricsActivity ||
        activity is CommunityActivity ||
        activity is UserProfileActivity

    // Standard Android pattern: Back on secondary root hubs returns smoothly to Dashboard; sub-activities pop normally
    if (isSecondaryRootHub &&
        activeTab != BottomNavTab.DASHBOARD &&
        activity.getTagRegisteredBackCallback() != true
    ) {
        activity.markBackCallbackRegistered()
        activity.onBackPressedDispatcher.addCallback(
            activity,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    navigateTo(BottomNavTab.DASHBOARD)
                }
            }
        )
    }
}

private fun AppCompatActivity.getTagRegisteredBackCallback(): Boolean {
    return window?.decorView?.getTag(R.id.tag_back_callback_registered) == "back_cb_ok"
}

private fun AppCompatActivity.markBackCallbackRegistered() {
    window?.decorView?.setTag(R.id.tag_back_callback_registered, "back_cb_ok")
}

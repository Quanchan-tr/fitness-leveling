package com.fittrack.app.ui

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.fittrack.app.R
import com.fittrack.app.databinding.ActivityMainHubBinding
import com.fittrack.app.ui.community.CommunityFragment
import com.fittrack.app.ui.dashboard.DashboardFragment
import com.fittrack.app.ui.metrics.BodyMetricsFragment
import com.fittrack.app.ui.profile.UserProfileFragment
import com.fittrack.app.ui.workout.WorkoutsFragment
import com.fittrack.app.util.MotionHelper
import com.fittrack.app.util.WindowInsetsHelper

class MainHubActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TAB = "EXTRA_TAB"
        const val EXTRA_SUB_TAB = "DEFAULT_TAB"
        const val EXTRA_SHARE_CONTENT = "SHARE_CONTENT"
        const val EXTRA_HIGHLIGHT_POST = "HIGHLIGHT_POST_CONTENT"
    }

    private lateinit var binding: ActivityMainHubBinding
    private var currentActiveTab: BottomNavTab = BottomNavTab.DASHBOARD
    private var pendingMetricsSubTab: String? = null
    private var pendingCommunityShare: Pair<String?, String?>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainHubBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupBottomNavInsets()
        setupViewPager()
        setupBottomNavClicks()
        setupBackNavigation()

        handleNavigationIntent(intent, smoothScroll = false)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNavigationIntent(intent, smoothScroll = true)
    }

    private fun setupBottomNavInsets() {
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        val navRoot = binding.bottomNavigation.root
        val initialBottomPadding = (navRoot.getTag(R.id.tag_initial_padding_bottom) as? Int)
            ?: navRoot.paddingBottom.also { navRoot.setTag(R.id.tag_initial_padding_bottom, it) }

        ViewCompat.setOnApplyWindowInsetsListener(navRoot) { view, insets ->
            val navInsets = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            view.updatePadding(bottom = initialBottomPadding + navInsets.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(navRoot)
    }

    private fun setupViewPager() {
        binding.viewPagerHub.adapter = MainHubPagerAdapter(this)
        binding.viewPagerHub.offscreenPageLimit = 4
        binding.viewPagerHub.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val tab = BottomNavTab.entries.getOrElse(position) { BottomNavTab.DASHBOARD }
                currentActiveTab = tab
                updateBottomNavVisuals(tab)
                flushPendingTabActions(tab)
            }
        })
        updateBottomNavVisuals(BottomNavTab.DASHBOARD)
    }

    private fun setupBottomNavClicks() {
        val nav = binding.bottomNavigation
        MotionHelper.attachPressScale(
            nav.navItemDashboard,
            nav.navItemWorkouts,
            nav.navItemMetrics,
            nav.navItemCommunity,
            nav.navItemProfile,
            scale = 0.94f
        )

        nav.navItemDashboard.setOnClickListener { binding.viewPagerHub.setCurrentItem(BottomNavTab.DASHBOARD.ordinal, true) }
        nav.navItemWorkouts.setOnClickListener { binding.viewPagerHub.setCurrentItem(BottomNavTab.WORKOUTS.ordinal, true) }
        nav.navItemMetrics.setOnClickListener { binding.viewPagerHub.setCurrentItem(BottomNavTab.METRICS.ordinal, true) }
        nav.navItemCommunity.setOnClickListener { binding.viewPagerHub.setCurrentItem(BottomNavTab.COMMUNITY.ordinal, true) }
        nav.navItemProfile.setOnClickListener { binding.viewPagerHub.setCurrentItem(BottomNavTab.PROFILE.ordinal, true) }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (binding.viewPagerHub.currentItem != BottomNavTab.DASHBOARD.ordinal) {
                        binding.viewPagerHub.setCurrentItem(BottomNavTab.DASHBOARD.ordinal, true)
                    } else {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        )
    }

    fun navigateToTab(
        tab: BottomNavTab,
        subTab: String? = null,
        shareContent: String? = null,
        highlightPost: String? = null,
        smoothScroll: Boolean = true
    ) {
        if (tab == BottomNavTab.METRICS && !subTab.isNullOrBlank()) {
            pendingMetricsSubTab = subTab
        }
        if (tab == BottomNavTab.COMMUNITY && (!shareContent.isNullOrBlank() || !highlightPost.isNullOrBlank())) {
            pendingCommunityShare = shareContent to highlightPost
        }

        if (binding.viewPagerHub.currentItem != tab.ordinal) {
            binding.viewPagerHub.setCurrentItem(tab.ordinal, smoothScroll)
        }
        updateBottomNavVisuals(tab)
        flushPendingTabActions(tab)
    }

    fun consumePendingMetricsSubTab(): String? {
        val value = pendingMetricsSubTab
        pendingMetricsSubTab = null
        return value
    }

    fun consumePendingCommunityShare(): Pair<String?, String?>? {
        val value = pendingCommunityShare
        pendingCommunityShare = null
        return value
    }

    private fun flushPendingTabActions(tab: BottomNavTab) {
        if (tab == BottomNavTab.METRICS) {
            val subTab = pendingMetricsSubTab ?: return
            val fragment = findTabFragment<BodyMetricsFragment>(BottomNavTab.METRICS)
            if (fragment != null && fragment.view != null) {
                pendingMetricsSubTab = null
                fragment.applyRequestedSubTab(subTab)
            }
        } else if (tab == BottomNavTab.COMMUNITY) {
            val share = pendingCommunityShare ?: return
            val fragment = findTabFragment<CommunityFragment>(BottomNavTab.COMMUNITY)
            if (fragment != null && fragment.view != null) {
                pendingCommunityShare = null
                fragment.handlePendingShare(share.first, share.second)
            }
        }
    }

    private inline fun <reified T : Fragment> findTabFragment(tab: BottomNavTab): T? {
        val byTag = supportFragmentManager.findFragmentByTag("f${tab.ordinal}") as? T
        if (byTag != null) return byTag
        return supportFragmentManager.fragments.filterIsInstance<T>().firstOrNull()
    }

    private fun handleNavigationIntent(intent: Intent?, smoothScroll: Boolean) {
        if (intent == null) return
        val tabName = intent.getStringExtra(EXTRA_TAB)
        val tabOrdinal = intent.getIntExtra(EXTRA_TAB, -1)
        val subTab = intent.getStringExtra(EXTRA_SUB_TAB) ?: intent.getStringExtra("INITIAL_TAB")
        val shareContent = intent.getStringExtra(EXTRA_SHARE_CONTENT)
        val highlightPost = intent.getStringExtra(EXTRA_HIGHLIGHT_POST)

        val resolvedTab = when {
            !tabName.isNullOrBlank() -> BottomNavTab.entries.firstOrNull { it.name.equals(tabName, ignoreCase = true) }
            tabOrdinal in BottomNavTab.entries.indices -> BottomNavTab.entries[tabOrdinal]
            !subTab.isNullOrBlank() -> BottomNavTab.METRICS
            !shareContent.isNullOrBlank() || !highlightPost.isNullOrBlank() -> BottomNavTab.COMMUNITY
            else -> null
        }

        if (resolvedTab != null) {
            navigateToTab(
                tab = resolvedTab,
                subTab = subTab,
                shareContent = shareContent,
                highlightPost = highlightPost,
                smoothScroll = smoothScroll
            )
        }
    }

    private fun updateBottomNavVisuals(activeTab: BottomNavTab) {
        val nav = binding.bottomNavigation
        val activeColor = ContextCompat.getColor(this, R.color.nav_active)
        val inactiveColor = ContextCompat.getColor(this, R.color.nav_inactive)
        val activeLift = -WindowInsetsHelper.dpToPx(this, 1.5f).toFloat()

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
                icon.animate().cancel()
                icon.translationY = if (isActive) activeLift else 0f
                icon.scaleX = if (isActive) 1.06f else 1f
                icon.scaleY = if (isActive) 1.06f else 1f
            }
        }

        applyTabStyle(nav.dotIndicatorDashboard, nav.ivNavIconDashboard, nav.tvNavLabelDashboard, activeTab == BottomNavTab.DASHBOARD)
        applyTabStyle(nav.dotIndicatorWorkouts, nav.ivNavIconWorkouts, nav.tvNavLabelWorkouts, activeTab == BottomNavTab.WORKOUTS)
        applyTabStyle(nav.dotIndicatorMetrics, nav.ivNavIconMetrics, nav.tvNavLabelMetrics, activeTab == BottomNavTab.METRICS)
        applyTabStyle(nav.dotIndicatorCommunity, nav.ivNavIconCommunity, nav.tvNavLabelCommunity, activeTab == BottomNavTab.COMMUNITY)
        applyTabStyle(nav.dotIndicatorProfile, nav.ivNavIconProfile, nav.tvNavLabelProfile, activeTab == BottomNavTab.PROFILE)
    }

    private class MainHubPagerAdapter(activity: FragmentActivity) : FragmentStateAdapter(activity) {
        override fun getItemCount(): Int = BottomNavTab.entries.size

        override fun createFragment(position: Int): Fragment {
            return when (BottomNavTab.entries.getOrElse(position) { BottomNavTab.DASHBOARD }) {
                BottomNavTab.DASHBOARD -> DashboardFragment()
                BottomNavTab.WORKOUTS -> WorkoutsFragment()
                BottomNavTab.METRICS -> BodyMetricsFragment()
                BottomNavTab.COMMUNITY -> CommunityFragment()
                BottomNavTab.PROFILE -> UserProfileFragment()
            }
        }
    }
}

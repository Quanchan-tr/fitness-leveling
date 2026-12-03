package com.fittrack.app.util

import android.app.Activity
import android.content.Context
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.fittrack.app.R
import kotlin.math.roundToInt

/**
 * Standardized system insets handler for Modern Android.
 * Prevents headers from overlapping status bars/display cutouts and keeps
 * bottom navigation / bottom sheets / forms clear of gesture bars and IME.
 */
object WindowInsetsHelper {

    fun dpToPx(context: Context, dp: Float): Int {
        return (dp * context.resources.displayMetrics.density).roundToInt()
    }

    private fun getOrStoreInitialTop(view: View): Int {
        val existing = view.getTag(R.id.tag_initial_padding_top) as? Int
        if (existing != null) return existing
        val current = view.paddingTop
        view.setTag(R.id.tag_initial_padding_top, current)
        return current
    }

    private fun getOrStoreInitialBottom(view: View): Int {
        val existing = view.getTag(R.id.tag_initial_padding_bottom) as? Int
        if (existing != null) return existing
        val current = view.paddingBottom
        view.setTag(R.id.tag_initial_padding_bottom, current)
        return current
    }

    fun applySystemInsets(
        activity: Activity,
        rootView: View,
        headerView: View? = null,
        bottomNavView: View? = null,
        includeIme: Boolean = false
    ) {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)

        val initialHeaderTop = headerView?.let { getOrStoreInitialTop(it) } ?: 0
        val initialNavBottom = bottomNavView?.let { getOrStoreInitialBottom(it) } ?: 0
        val initialRootTop = if (headerView == null) getOrStoreInitialTop(rootView) else 0
        val initialRootBottom = if (bottomNavView == null) getOrStoreInitialBottom(rootView) else 0

        ViewCompat.setOnApplyWindowInsetsListener(rootView) { _, insets ->
            val topMask = WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            val bottomMask = if (includeIme) {
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.ime()
            } else {
                WindowInsetsCompat.Type.navigationBars()
            }

            val topInset = insets.getInsets(topMask).top
            val bottomInset = insets.getInsets(bottomMask).bottom

            if (headerView != null) {
                headerView.updatePadding(top = (initialHeaderTop + topInset).coerceAtLeast(topInset))
            } else {
                rootView.updatePadding(top = (initialRootTop + topInset).coerceAtLeast(topInset))
            }

            if (bottomNavView != null) {
                bottomNavView.updatePadding(bottom = initialNavBottom + bottomInset)
            } else {
                rootView.updatePadding(bottom = initialRootBottom + bottomInset)
            }

            insets
        }
        ViewCompat.requestApplyInsets(rootView)
    }

    fun applyBottomSheetInsets(
        activity: Activity,
        rootOverlay: View,
        sheetCard: View
    ) {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        val initialSheetBottom = getOrStoreInitialBottom(sheetCard)
        val initialRootTop = getOrStoreInitialTop(rootOverlay)

        ViewCompat.setOnApplyWindowInsetsListener(rootOverlay) { _, insets ->
            val statusTop = insets.getInsets(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            ).top
            val bottomInset = insets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.ime()
            ).bottom

            rootOverlay.updatePadding(top = (initialRootTop + statusTop).coerceAtLeast(statusTop))
            sheetCard.updatePadding(bottom = initialSheetBottom + bottomInset)
            insets
        }
        ViewCompat.requestApplyInsets(rootOverlay)
    }

    /**
     * Applies only top status-bar / display-cutout padding to a Fragment's header,
     * leaving bottom navigation bar padding to the hosting MainHubActivity.
     */
    fun applyTopHeaderInsets(headerView: View) {
        val initialHeaderTop = getOrStoreInitialTop(headerView)
        ViewCompat.setOnApplyWindowInsetsListener(headerView) { view, insets ->
            val topMask = WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            val topInset = insets.getInsets(topMask).top
            view.updatePadding(top = (initialHeaderTop + topInset).coerceAtLeast(topInset))
            insets
        }
        ViewCompat.requestApplyInsets(headerView)
    }
}

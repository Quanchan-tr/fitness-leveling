package com.fittrack.app.ui.onboarding

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.fittrack.app.R

/**
 * Standardizes high-contrast selected/unselected visual states across Onboarding screens:
 * - Selected: solid FitTrack orange background + crisp white text (never black text on orange).
 * - Unselected: default card/transparent background + restored theme-aware text colors.
 */
object OnboardingStyleHelper {

    fun applySelectableCardStyle(card: View, isSelected: Boolean) {
        val ctx = card.context
        card.background = ContextCompat.getDrawable(
            ctx,
            if (isSelected) R.drawable.bg_card_selected_orange else R.drawable.bg_card_selectable
        )
        card.isSelected = isSelected
        applyTextContrastRecursive(card, isSelected)
    }

    fun applySegmentToggleStyle(selectedView: TextView, unselectedView: TextView) {
        val ctx = selectedView.context
        selectedView.background = ContextCompat.getDrawable(ctx, R.drawable.bg_segment_selected_orange)
        selectedView.setTextColor(ContextCompat.getColor(ctx, R.color.white))
        selectedView.isSelected = true

        unselectedView.background = null
        unselectedView.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
        unselectedView.isSelected = false
    }

    private fun applyTextContrastRecursive(view: View, isSelected: Boolean) {
        if (view is TextView) {
            val savedColors = (view.getTag(R.id.tag_onboarding_orig_text_color) as? ColorStateList)
                ?: view.textColors.also { view.setTag(R.id.tag_onboarding_orig_text_color, it) }

            if (isSelected) {
                view.setTextColor(Color.WHITE)
            } else {
                view.setTextColor(savedColors)
            }
            return
        }

        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                applyTextContrastRecursive(view.getChildAt(i), isSelected)
            }
        }
    }
}

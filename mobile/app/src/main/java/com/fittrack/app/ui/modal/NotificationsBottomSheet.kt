package com.fittrack.app.ui.modal

import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.data.session.AppNotificationLocal
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.SheetNotificationsBinding
import com.fittrack.app.util.WindowInsetsHelper
import com.google.android.material.bottomsheet.BottomSheetDialog

object NotificationsBottomSheet {

    fun show(activity: AppCompatActivity, onChanged: () -> Unit) {
        val session = SessionManager.getInstance(activity)
        val dialog = BottomSheetDialog(activity)
        val binding = SheetNotificationsBinding.inflate(activity.layoutInflater)
        dialog.setContentView(binding.root)

        fun render() {
            val items = session.getNotifications()
            binding.llNotificationsList.removeAllViews()
            if (items.isEmpty()) {
                binding.llNotificationsList.visibility = View.GONE
                binding.layoutNotificationsEmpty.visibility = View.VISIBLE
                binding.btnMarkAllRead.isEnabled = false
                binding.btnMarkAllRead.alpha = 0.45f
            } else {
                binding.llNotificationsList.visibility = View.VISIBLE
                binding.layoutNotificationsEmpty.visibility = View.GONE
                val hasUnread = items.any { !it.read }
                binding.btnMarkAllRead.isEnabled = hasUnread
                binding.btnMarkAllRead.alpha = if (hasUnread) 1f else 0.45f
                items.forEach { item ->
                    binding.llNotificationsList.addView(buildNotificationRow(activity, item))
                }
            }
        }

        binding.btnMarkAllRead.setOnClickListener {
            session.markAllNotificationsRead()
            render()
            onChanged()
        }

        binding.btnClearNotifications.setOnClickListener {
            session.clearNotifications()
            render()
            onChanged()
        }

        dialog.setOnDismissListener { onChanged() }
        render()
        dialog.show()
    }

    private fun buildNotificationRow(
        activity: AppCompatActivity,
        item: AppNotificationLocal
    ): View {
        val pad = WindowInsetsHelper.dpToPx(activity, 12f)
        val gap = WindowInsetsHelper.dpToPx(activity, 10f)
        val marginBottom = WindowInsetsHelper.dpToPx(activity, 8f)
        val iconBoxSize = WindowInsetsHelper.dpToPx(activity, 36f)
        val iconPad = WindowInsetsHelper.dpToPx(activity, 8f)
        val dotSize = WindowInsetsHelper.dpToPx(activity, 8f)

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ContextCompat.getDrawable(activity, R.drawable.bg_card_selectable)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = marginBottom
            }
        }

        val (iconRes, iconTintRes) = when (item.category) {
            "workout" -> R.drawable.ic_dumbbell_solid to R.color.primary
            "water" -> R.drawable.ic_water_drop to R.color.primary_blue
            "metrics" -> R.drawable.ic_chart_line_solid to R.color.success
            else -> R.drawable.ic_bell_solid to R.color.text_secondary
        }

        val iconView = ImageView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(iconBoxSize, iconBoxSize)
            background = ContextCompat.getDrawable(activity, R.drawable.bg_icon_container_white)
            setPadding(iconPad, iconPad, iconPad, iconPad)
            setImageResource(iconRes)
            setColorFilter(ContextCompat.getColor(activity, iconTintRes))
            contentDescription = item.title
        }

        val textCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = gap
                marginEnd = gap
            }
        }

        val titleRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val tvTitle = TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = item.title
            textSize = 13.5f
            typeface = if (item.read) Typeface.DEFAULT else Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(activity, R.color.text_dark))
        }

        val tvTime = TextView(activity).apply {
            text = item.timeLabel
            textSize = 11f
            setTextColor(ContextCompat.getColor(activity, R.color.text_muted))
        }

        val tvMsg = TextView(activity).apply {
            text = item.message
            textSize = 12f
            setTextColor(ContextCompat.getColor(activity, R.color.text_secondary))
            setPadding(0, WindowInsetsHelper.dpToPx(activity, 2f), 0, 0)
        }

        titleRow.addView(tvTitle)
        titleRow.addView(tvTime)
        textCol.addView(titleRow)
        textCol.addView(tvMsg)

        row.addView(iconView)
        row.addView(textCol)

        if (!item.read) {
            val dot = View(activity).apply {
                layoutParams = LinearLayout.LayoutParams(dotSize, dotSize)
                background = ContextCompat.getDrawable(activity, R.drawable.bg_notification_dot)
            }
            row.addView(dot)
        }

        return row
    }
}

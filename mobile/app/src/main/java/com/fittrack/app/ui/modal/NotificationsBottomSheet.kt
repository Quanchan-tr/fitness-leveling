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
import com.fittrack.app.util.FitTrackDialogHelper
import com.fittrack.app.util.WindowInsetsHelper
import com.google.android.material.bottomsheet.BottomSheetDialog

object NotificationsBottomSheet {

    fun show(activity: AppCompatActivity, onChanged: () -> Unit) {
        val session = SessionManager.getInstance(activity)
        val dialog = BottomSheetDialog(activity, R.style.ThemeOverlay_FitTrack_BottomSheet)
        val binding = SheetNotificationsBinding.inflate(activity.layoutInflater)
        dialog.setContentView(binding.root)

        var isSelectionMode = false
        val selectedIds = linkedSetOf<String>()

        lateinit var render: () -> Unit

        fun updateSelectionBar() {
            if (isSelectionMode && selectedIds.isNotEmpty()) {
                binding.layoutNotificationSelectBar.visibility = View.VISIBLE
                binding.tvNotificationSelectCount.text = "Đã chọn ${selectedIds.size} thông báo"
            } else {
                isSelectionMode = false
                selectedIds.clear()
                binding.layoutNotificationSelectBar.visibility = View.GONE
            }
        }

        render = {
            val items = session.getNotifications()
            binding.llNotificationsList.removeAllViews()
            updateSelectionBar()

            if (items.isEmpty()) {
                binding.llNotificationsList.visibility = View.GONE
                binding.layoutNotificationsEmpty.visibility = View.VISIBLE
                binding.btnClearNotifications.isEnabled = false
                binding.btnClearNotifications.alpha = 0.35f
            } else {
                binding.llNotificationsList.visibility = View.VISIBLE
                binding.layoutNotificationsEmpty.visibility = View.GONE
                binding.btnClearNotifications.isEnabled = true
                binding.btnClearNotifications.alpha = 1f
                items.forEachIndexed { index, item ->
                    if (index > 0) {
                        binding.llNotificationsList.addView(View(activity).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                WindowInsetsHelper.dpToPx(activity, 1f)
                            )
                            setBackgroundColor(ContextCompat.getColor(activity, R.color.divider))
                        })
                    }
                    val isSelected = isSelectionMode && item.id in selectedIds
                    val row = buildNotificationRow(
                        activity = activity,
                        item = item,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected
                    )
                    row.setOnClickListener {
                        if (isSelectionMode) {
                            if (item.id in selectedIds) selectedIds.remove(item.id) else selectedIds.add(item.id)
                            if (selectedIds.isEmpty()) isSelectionMode = false
                            render()
                        } else if (!item.read) {
                            session.markNotificationRead(item.id)
                            render()
                            onChanged()
                        }
                    }
                    row.setOnLongClickListener {
                        if (!isSelectionMode) {
                            isSelectionMode = true
                        }
                        selectedIds.add(item.id)
                        render()
                        true
                    }
                    binding.llNotificationsList.addView(row)
                }
            }
        }

        binding.btnNotificationSelectCancel.setOnClickListener {
            isSelectionMode = false
            selectedIds.clear()
            render()
        }

        binding.btnNotificationDeleteSelected.setOnClickListener {
            if (selectedIds.isEmpty()) return@setOnClickListener
            val toDelete = selectedIds.toSet()
            session.deleteNotificationsByIds(toDelete)
            isSelectionMode = false
            selectedIds.clear()
            render()
            onChanged()
        }

        binding.btnClearNotifications.setOnClickListener {
            if (session.getNotifications().isEmpty()) return@setOnClickListener
            FitTrackDialogHelper.showConfirmDialog(
                context = activity,
                title = "Xóa tất cả thông báo?",
                message = "Toàn bộ thông báo hiện có sẽ bị xóa vĩnh viễn. Bạn có chắc chắn không?",
                positiveText = "Xóa tất cả",
                negativeText = "Hủy",
                isDestructive = true
            ) {
                isSelectionMode = false
                selectedIds.clear()
                session.clearNotifications()
                render()
                onChanged()
            }
        }

        dialog.setOnDismissListener { onChanged() }
        render()
        dialog.show()
    }

    private fun buildNotificationRow(
        activity: AppCompatActivity,
        item: AppNotificationLocal,
        isSelectionMode: Boolean,
        isSelected: Boolean
    ): View {
        val padH = WindowInsetsHelper.dpToPx(activity, 16f)
        val padV = WindowInsetsHelper.dpToPx(activity, 12f)
        val gap = WindowInsetsHelper.dpToPx(activity, 10f)
        val iconBoxSize = WindowInsetsHelper.dpToPx(activity, 36f)
        val iconPad = WindowInsetsHelper.dpToPx(activity, 8f)
        val dotSize = WindowInsetsHelper.dpToPx(activity, 8f)
        val checkSize = WindowInsetsHelper.dpToPx(activity, 20f)

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            if (isSelected) {
                setBackgroundColor(ContextCompat.getColor(activity, R.color.primary_light))
            } else if (!item.read) {
                setBackgroundColor(ContextCompat.getColor(activity, R.color.primary_soft))
            } else {
                val outValue = android.util.TypedValue()
                activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
                setBackgroundResource(outValue.resourceId)
            }
            setPadding(padH, padV, padH, padV)
            isClickable = true
            isFocusable = true
            isLongClickable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val (iconRes, iconTintRes) = when (item.category) {
            "workout" -> R.drawable.ic_dumbbell_solid to R.color.primary
            "water" -> R.drawable.ic_water_drop to R.color.primary_blue
            "metrics" -> R.drawable.ic_chart_line_solid to R.color.success
            else -> R.drawable.ic_bell_solid to R.color.text_secondary
        }

        val iconView = ImageView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(iconBoxSize, iconBoxSize)
            background = ContextCompat.getDrawable(
                activity,
                R.drawable.bg_icon_container_white
            )
            setPadding(iconPad, iconPad, iconPad, iconPad)
            setImageResource(iconRes)
            setColorFilter(
                ContextCompat.getColor(
                    activity,
                    if (isSelected) R.color.primary else iconTintRes
                )
            )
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

        val titleColor = ContextCompat.getColor(
            activity,
            if (isSelected) R.color.primary else R.color.text_dark
        )
        val timeColor = ContextCompat.getColor(
            activity,
            if (isSelected || !item.read) R.color.primary else R.color.text_muted
        )
        val msgColor = ContextCompat.getColor(
            activity,
            if (!item.read) R.color.text_dark else R.color.text_secondary
        )

        val tvTitle = TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = item.title
            textSize = 13.5f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            typeface = if (!item.read) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextColor(titleColor)
        }

        val tvTime = TextView(activity).apply {
            text = item.timeLabel
            textSize = 11f
            typeface = if (!item.read) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setTextColor(timeColor)
        }

        val tvMsg = TextView(activity).apply {
            text = item.message
            textSize = 12f
            setTextColor(msgColor)
            setPadding(0, WindowInsetsHelper.dpToPx(activity, 2f), 0, 0)
        }

        titleRow.addView(tvTitle)
        titleRow.addView(tvTime)
        textCol.addView(titleRow)
        textCol.addView(tvMsg)

        row.addView(iconView)
        row.addView(textCol)

        if (isSelectionMode) {
            val checkIcon = ImageView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(checkSize, checkSize)
                setImageResource(if (isSelected) R.drawable.ic_check_solid else R.drawable.ic_check)
                setColorFilter(
                    ContextCompat.getColor(
                        activity,
                        if (isSelected) R.color.primary else R.color.text_muted
                    )
                )
            }
            row.addView(checkIcon)
        } else if (!item.read) {
            val dot = View(activity).apply {
                layoutParams = LinearLayout.LayoutParams(dotSize, dotSize)
                background = ContextCompat.getDrawable(activity, R.drawable.bg_notification_dot)
            }
            row.addView(dot)
        }

        return row
    }
}

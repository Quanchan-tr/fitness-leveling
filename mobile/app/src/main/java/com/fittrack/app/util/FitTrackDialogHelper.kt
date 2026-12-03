package com.fittrack.app.util

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.google.android.material.button.MaterialButton

/**
 * Unified rounded-card dialog system so all confirmations, inputs, pickers, and action sheets
 * across FitTrack share one cohesive visual style (bg_modal_card_white + orange pill CTAs).
 */
object FitTrackDialogHelper {

    fun showConfirmDialog(
        context: Context,
        title: String,
        message: String,
        positiveText: String = "Xác nhận",
        negativeText: String = "Hủy",
        isDestructive: Boolean = false,
        onConfirm: () -> Unit
    ) {
        val root = createCardRoot(context)
        root.addView(createTitleView(context, title))
        root.addView(createMessageView(context, message))

        val dialog = buildTransparentDialog(context, root)
        val btnRow = createButtonRow(context)

        val btnCancel = createSecondaryButton(context, negativeText).apply {
            layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(context, 44f), 1f)
            setOnClickListener { dialog.dismiss() }
        }
        val btnOk = createPrimaryButton(context, positiveText, isDestructive).apply {
            layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(context, 44f), 1.2f).apply {
                marginStart = WindowInsetsHelper.dpToPx(context, 10f)
            }
            setOnClickListener {
                dialog.dismiss()
                onConfirm()
            }
        }

        btnRow.addView(btnCancel)
        btnRow.addView(btnOk)
        root.addView(btnRow)
        dialog.show()
    }

    fun showInputDialog(
        context: Context,
        title: String,
        hint: String = "",
        initialValue: String = "",
        inputType: Int = InputType.TYPE_CLASS_TEXT,
        positiveText: String = "Lưu",
        negativeText: String = "Hủy",
        onConfirm: (String) -> Unit
    ) {
        val root = createCardRoot(context)
        root.addView(createTitleView(context, title))

        val input = EditText(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 14f) }
            background = ContextCompat.getDrawable(context, R.drawable.bg_tag_chip)
            val padH = WindowInsetsHelper.dpToPx(context, 14f)
            val padV = WindowInsetsHelper.dpToPx(context, 12f)
            setPadding(padH, padV, padH, padV)
            this.hint = hint
            this.inputType = inputType
            setTextColor(ContextCompat.getColor(context, R.color.text_dark))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_muted))
            textSize = 14f
            if (initialValue.isNotEmpty()) {
                setText(initialValue)
                setSelection(initialValue.length)
            }
        }
        root.addView(input)

        val dialog = buildTransparentDialog(context, root)
        val btnRow = createButtonRow(context)

        val btnCancel = createSecondaryButton(context, negativeText).apply {
            layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(context, 44f), 1f)
            setOnClickListener { dialog.dismiss() }
        }
        val btnOk = createPrimaryButton(context, positiveText).apply {
            layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(context, 44f), 1.2f).apply {
                marginStart = WindowInsetsHelper.dpToPx(context, 10f)
            }
            setOnClickListener {
                val value = input.text?.toString().orEmpty()
                dialog.dismiss()
                onConfirm(value)
            }
        }

        btnRow.addView(btnCancel)
        btnRow.addView(btnOk)
        root.addView(btnRow)
        dialog.show()
    }

    fun showSingleChoiceDialog(
        context: Context,
        title: String,
        items: List<String>,
        selectedIndex: Int = -1,
        neutralText: String? = null,
        onNeutral: (() -> Unit)? = null,
        closeText: String = "Đóng",
        onSelected: (Int) -> Unit
    ) {
        val root = createCardRoot(context)
        root.addView(createTitleView(context, title))

        val dialog = buildTransparentDialog(context, root)

        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        items.forEachIndexed { index, label ->
            val isSelected = index == selectedIndex
            val row = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 8f) }
                text = label
                textSize = 14f
                typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                background = ContextCompat.getDrawable(
                    context,
                    if (isSelected) R.drawable.bg_card_selected_orange else R.drawable.bg_card_selectable
                )
                setTextColor(
                    ContextCompat.getColor(
                        context,
                        if (isSelected) R.color.white else R.color.text_dark
                    )
                )
                val pH = WindowInsetsHelper.dpToPx(context, 14f)
                val pV = WindowInsetsHelper.dpToPx(context, 12f)
                setPadding(pH, pV, pH, pV)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    dialog.dismiss()
                    onSelected(index)
                }
            }
            listContainer.addView(row)
        }

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 8f) }
            addView(listContainer)
        }
        root.addView(scroll)

        val btnRow = createButtonRow(context)
        if (!neutralText.isNullOrBlank() && onNeutral != null) {
            val btnNeutral = createPrimaryButton(context, neutralText).apply {
                layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(context, 44f), 1.2f)
                setOnClickListener {
                    dialog.dismiss()
                    onNeutral()
                }
            }
            val btnClose = createSecondaryButton(context, closeText).apply {
                layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(context, 44f), 1f).apply {
                    marginStart = WindowInsetsHelper.dpToPx(context, 10f)
                }
                setOnClickListener { dialog.dismiss() }
            }
            btnRow.addView(btnNeutral)
            btnRow.addView(btnClose)
        } else {
            val btnClose = createSecondaryButton(context, closeText).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    WindowInsetsHelper.dpToPx(context, 44f)
                )
                setOnClickListener { dialog.dismiss() }
            }
            btnRow.addView(btnClose)
        }
        root.addView(btnRow)
        dialog.show()
    }

    fun showMultiChoiceDialog(
        context: Context,
        title: String,
        items: List<String>,
        initiallySelected: Set<Int>,
        positiveText: String = "Áp dụng",
        clearText: String? = "Bỏ chọn hết",
        negativeText: String = "Hủy",
        onConfirm: (Set<Int>) -> Unit
    ) {
        val root = createCardRoot(context)
        root.addView(createTitleView(context, title))

        val pending = initiallySelected.toMutableSet()
        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val rowPairs = mutableListOf<Triple<LinearLayout, TextView, CheckBox>>()

        fun syncRow(row: LinearLayout, tv: TextView, cb: CheckBox, checked: Boolean) {
            cb.isChecked = checked
            row.background = ContextCompat.getDrawable(
                context,
                if (checked) R.drawable.bg_card_selected_orange else R.drawable.bg_card_selectable
            )
            tv.setTextColor(ContextCompat.getColor(context, if (checked) R.color.white else R.color.text_dark))
            tv.typeface = if (checked) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            cb.buttonTintList = ContextCompat.getColorStateList(
                context,
                if (checked) R.color.white else R.color.primary
            )
        }

        items.forEachIndexed { idx, label ->
            val checked = idx in pending
            val row = LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 6f) }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val pH = WindowInsetsHelper.dpToPx(context, 12f)
                val pV = WindowInsetsHelper.dpToPx(context, 8f)
                setPadding(pH, pV, pH, pV)
                isClickable = true
                isFocusable = true
            }
            val tv = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = label
                textSize = 13.5f
            }
            val cb = CheckBox(context).apply {
                isClickable = false
                isFocusable = false
            }
            syncRow(row, tv, cb, checked)
            row.setOnClickListener {
                val next = !(idx in pending)
                if (next) pending.add(idx) else pending.remove(idx)
                syncRow(row, tv, cb, next)
            }
            row.addView(tv)
            row.addView(cb)
            listContainer.addView(row)
            rowPairs.add(Triple(row, tv, cb))
        }

        val maxHeightPx = WindowInsetsHelper.dpToPx(context, 340f)
        val scroll = object : ScrollView(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                super.onMeasure(
                    widthMeasureSpec,
                    MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST)
                )
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 10f) }
            addView(listContainer)
        }
        root.addView(scroll)

        val dialog = buildTransparentDialog(context, root)
        val btnRow = createButtonRow(context)

        if (!clearText.isNullOrBlank()) {
            val btnClear = createSecondaryButton(context, clearText).apply {
                layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(context, 42f), 1f)
                textSize = 12f
                setOnClickListener {
                    pending.clear()
                    rowPairs.forEach { (r, t, c) -> syncRow(r, t, c, false) }
                }
            }
            btnRow.addView(btnClear)
        }

        val btnCancel = createSecondaryButton(context, negativeText).apply {
            layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(context, 42f), 0.9f).apply {
                if (!clearText.isNullOrBlank()) marginStart = WindowInsetsHelper.dpToPx(context, 6f)
            }
            textSize = 12f
            setOnClickListener { dialog.dismiss() }
        }
        val btnApply = createPrimaryButton(context, positiveText).apply {
            layoutParams = LinearLayout.LayoutParams(0, WindowInsetsHelper.dpToPx(context, 42f), 1.1f).apply {
                marginStart = WindowInsetsHelper.dpToPx(context, 6f)
            }
            textSize = 12.5f
            setOnClickListener {
                dialog.dismiss()
                onConfirm(pending.toSet())
            }
        }

        btnRow.addView(btnCancel)
        btnRow.addView(btnApply)
        root.addView(btnRow)
        dialog.show()
    }

    fun showActionSheetDialog(
        context: Context,
        title: String,
        subtitle: String? = null,
        actions: List<Pair<String, () -> Unit>>,
        destructiveIndices: Set<Int> = emptySet(),
        closeText: String = "Đóng"
    ) {
        val root = createCardRoot(context)
        root.addView(createTitleView(context, title))
        if (!subtitle.isNullOrBlank()) {
            root.addView(createMessageView(context, subtitle, topDp = 4f))
        }

        val dialog = buildTransparentDialog(context, root)

        actions.forEachIndexed { idx, (label, onClick) ->
            val isDestructive = idx in destructiveIndices
            val btn = MaterialButton(
                context,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
            ).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    WindowInsetsHelper.dpToPx(context, 46f)
                ).apply {
                    topMargin = WindowInsetsHelper.dpToPx(context, if (idx == 0) 14f else 8f)
                }
                text = label
                isAllCaps = false
                textSize = 14f
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                val pH = WindowInsetsHelper.dpToPx(context, 16f)
                setPadding(pH, 0, pH, 0)
                setTextColor(
                    ContextCompat.getColor(
                        context,
                        if (isDestructive) R.color.error else R.color.text_dark
                    )
                )
                strokeColor = ContextCompat.getColorStateList(context, R.color.border_card)
                cornerRadius = WindowInsetsHelper.dpToPx(context, 12f)
                setOnClickListener {
                    dialog.dismiss()
                    onClick()
                }
            }
            root.addView(btn)
        }

        val btnClose = createPrimaryButton(context, closeText).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                WindowInsetsHelper.dpToPx(context, 44f)
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 14f) }
            setOnClickListener { dialog.dismiss() }
        }
        root.addView(btnClose)
        dialog.show()
    }

    private fun createCardRoot(context: Context): LinearLayout {
        val pad = WindowInsetsHelper.dpToPx(context, 20f)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_modal_card_white)
            setPadding(pad, pad, pad, pad)
        }
    }

    private fun createTitleView(context: Context, title: String): TextView {
        return TextView(context).apply {
            text = title
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, R.color.text_dark))
        }
    }

    private fun createMessageView(context: Context, message: String, topDp: Float = 8f): TextView {
        return TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, topDp) }
            text = message
            textSize = 13.5f
            setLineSpacing(0f, 1.2f)
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
        }
    }

    private fun createButtonRow(context: Context): LinearLayout {
        return LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 18f) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
    }

    private fun createPrimaryButton(
        context: Context,
        label: String,
        isDestructive: Boolean = false
    ): MaterialButton {
        return MaterialButton(context).apply {
            text = label
            isAllCaps = false
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, R.color.white))
            backgroundTintList = ContextCompat.getColorStateList(
                context,
                if (isDestructive) R.color.error else R.color.primary
            )
            cornerRadius = WindowInsetsHelper.dpToPx(context, 12f)
            elevation = 0f
            stateListAnimator = null
        }
    }

    private fun createSecondaryButton(context: Context, label: String): MaterialButton {
        return MaterialButton(
            context,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = label
            isAllCaps = false
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, R.color.text_dark))
            strokeColor = ContextCompat.getColorStateList(context, R.color.border_card)
            cornerRadius = WindowInsetsHelper.dpToPx(context, 12f)
            elevation = 0f
            stateListAnimator = null
        }
    }

    private fun buildTransparentDialog(context: Context, view: View): AlertDialog {
        return AlertDialog.Builder(context)
            .setView(view)
            .create()
            .apply {
                window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            }
    }
}

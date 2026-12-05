package com.fittrack.app.ui.community

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.data.models.CommunityMealSnapshotDto
import com.fittrack.app.data.models.CommunityMediaItemDto
import com.fittrack.app.data.models.CommunityWorkoutSnapshotDto
import com.fittrack.app.data.models.RoutineExerciseLocal
import com.fittrack.app.data.models.RoutineSetLocal
import com.fittrack.app.util.WindowInsetsHelper
import com.fittrack.app.util.loadUrl
import com.google.android.material.button.MaterialButton
import java.util.Locale

object CommunityAttachmentDetailHelper {

    fun renderMediaCollage(
        container: FrameLayout,
        items: List<CommunityMediaItemDto>,
        onItemClick: (Int) -> Unit
    ) {
        container.removeAllViews()
        if (items.isEmpty()) {
            container.visibility = View.GONE
            return
        }
        container.visibility = View.VISIBLE
        val ctx = container.context
        val gap = WindowInsetsHelper.dpToPx(ctx, 2f)

        fun buildTile(
            item: CommunityMediaItemDto,
            index: Int,
            extraOverlayCount: Int = 0
        ): FrameLayout {
            val tile = FrameLayout(ctx).apply {
                setBackgroundColor(ContextCompat.getColor(ctx, R.color.surface_secondary))
                isClickable = true
                isFocusable = true
                setOnClickListener { onItemClick(index) }
            }
            val iv = ImageView(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            iv.loadUrl(item.url)
            tile.addView(iv)

            val isVideo = item.type.equals("video", ignoreCase = true) ||
                item.url.substringBefore('?').lowercase().let {
                    it.endsWith(".mp4") || it.endsWith(".mov") || it.endsWith(".webm") || it.endsWith(".mkv")
                }
            if (isVideo) {
                val playSize = WindowInsetsHelper.dpToPx(ctx, 44f)
                val playPad = WindowInsetsHelper.dpToPx(ctx, 13f)
                val playIv = ImageView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(playSize, playSize, Gravity.CENTER)
                    background = ContextCompat.getDrawable(ctx, R.drawable.bg_media_overlay_circle)
                    setPadding(playPad, playPad, playPad, playPad)
                    setImageResource(R.drawable.ic_play_solid)
                    setColorFilter(ContextCompat.getColor(ctx, R.color.on_dark_primary))
                }
                tile.addView(playIv)
            }

            if (extraOverlayCount > 0) {
                val scrim = FrameLayout(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(Color.parseColor("#880F172A"))
                }
                val tvMore = TextView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER
                    )
                    text = "+$extraOverlayCount"
                    setTextColor(Color.WHITE)
                    textSize = 22f
                    typeface = Typeface.DEFAULT_BOLD
                }
                scrim.addView(tvMore)
                tile.addView(scrim)
            }
            return tile
        }

        when (items.size) {
            1 -> {
                val tile = buildTile(items[0], 0).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        WindowInsetsHelper.dpToPx(ctx, 240f)
                    )
                }
                container.addView(tile)
            }
            2 -> {
                val row = LinearLayout(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        WindowInsetsHelper.dpToPx(ctx, 200f)
                    )
                    orientation = LinearLayout.HORIZONTAL
                }
                val t0 = buildTile(items[0], 0).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        marginEnd = gap / 2
                    }
                }
                val t1 = buildTile(items[1], 1).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        marginStart = gap / 2
                    }
                }
                row.addView(t0)
                row.addView(t1)
                container.addView(row)
            }
            3 -> {
                val row = LinearLayout(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        WindowInsetsHelper.dpToPx(ctx, 240f)
                    )
                    orientation = LinearLayout.HORIZONTAL
                }
                val left = buildTile(items[0], 0).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.15f).apply {
                        marginEnd = gap / 2
                    }
                }
                val rightCol = LinearLayout(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        marginStart = gap / 2
                    }
                    orientation = LinearLayout.VERTICAL
                }
                val rTop = buildTile(items[1], 1).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                        bottomMargin = gap / 2
                    }
                }
                val rBot = buildTile(items[2], 2).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                        topMargin = gap / 2
                    }
                }
                rightCol.addView(rTop)
                rightCol.addView(rBot)
                row.addView(left)
                row.addView(rightCol)
                container.addView(row)
            }
            else -> {
                val col = LinearLayout(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        WindowInsetsHelper.dpToPx(ctx, 240f)
                    )
                    orientation = LinearLayout.VERTICAL
                }
                val topRow = LinearLayout(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                        bottomMargin = gap / 2
                    }
                    orientation = LinearLayout.HORIZONTAL
                }
                val botRow = LinearLayout(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                        topMargin = gap / 2
                    }
                    orientation = LinearLayout.HORIZONTAL
                }
                val extra = items.size - 4
                topRow.addView(buildTile(items[0], 0).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        marginEnd = gap / 2
                    }
                })
                topRow.addView(buildTile(items[1], 1).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        marginStart = gap / 2
                    }
                })
                botRow.addView(buildTile(items[2], 2).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        marginEnd = gap / 2
                    }
                })
                botRow.addView(buildTile(items[3], 3, extraOverlayCount = extra).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        marginStart = gap / 2
                    }
                })
                col.addView(topRow)
                col.addView(botRow)
                container.addView(col)
            }
        }
    }

    fun renderAttachmentCards(
        container: LinearLayout,
        workout: CommunityWorkoutSnapshotDto?,
        meal: CommunityMealSnapshotDto?,
        onWorkoutClick: (CommunityWorkoutSnapshotDto) -> Unit,
        onMealClick: (CommunityMealSnapshotDto) -> Unit
    ) {
        container.removeAllViews()
        if (workout == null && meal == null) {
            container.visibility = View.GONE
            return
        }
        container.visibility = View.VISIBLE
        val ctx = container.context

        if (workout != null) {
            val exCount = workout.exercises.size
            val totalSets = workout.exercises.sumOf { it.sets.size }
            val metaParts = mutableListOf<String>()
            if (exCount > 0) metaParts.add("$exCount bài tập")
            if (totalSets > 0) metaParts.add("$totalSets hiệp")
            workout.durationMin?.takeIf { it > 0 }?.let { metaParts.add("$it phút") }
            workout.totalVolumeKg?.takeIf { it > 0 }?.let {
                metaParts.add(String.format(Locale.US, "%,.0f kg", it))
            }

            val card = buildSummaryCard(
                ctx = ctx,
                iconRes = R.drawable.ic_dumbbell_solid,
                iconTintRes = R.color.primary,
                title = "Buổi tập: ${workout.title}",
                subtitle = metaParts.joinToString(" • ").ifBlank { "Nhấn để xem chi tiết buổi tập" },
                topMarginDp = 0
            ) { onWorkoutClick(workout) }
            container.addView(card)
        }

        if (meal != null) {
            val itemsCount = meal.items.size
            val title = meal.title?.takeIf { it.isNotBlank() }
                ?: if (itemsCount == 1) "Bữa ăn: ${meal.items.first().foodName}" else "Bữa ăn ($itemsCount món)"
            val subtitle = String.format(
                Locale.US,
                "%d kcal • Đạm %.0fg • Carb %.0fg • Béo %.0fg",
                meal.totalCalories,
                meal.totalProtein,
                meal.totalCarbs,
                meal.totalFat
            )
            val card = buildSummaryCard(
                ctx = ctx,
                iconRes = R.drawable.ic_utensils_solid,
                iconTintRes = R.color.success,
                title = title,
                subtitle = subtitle,
                topMarginDp = if (workout != null) 8 else 0
            ) { onMealClick(meal) }
            container.addView(card)
        }
    }

    private fun buildSummaryCard(
        ctx: Context,
        iconRes: Int,
        iconTintRes: Int,
        title: String,
        subtitle: String,
        topMarginDp: Int,
        onClick: () -> Unit
    ): LinearLayout {
        val padH = WindowInsetsHelper.dpToPx(ctx, 12f)
        val padV = WindowInsetsHelper.dpToPx(ctx, 10f)
        return LinearLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (topMarginDp > 0) topMargin = WindowInsetsHelper.dpToPx(ctx, topMarginDp.toFloat())
            }
            background = ContextCompat.getDrawable(ctx, R.drawable.bg_card_selectable)
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, padV, padH, padV)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }

            val iconBoxSize = WindowInsetsHelper.dpToPx(ctx, 34f)
            val iconPad = WindowInsetsHelper.dpToPx(ctx, 8f)
            addView(ImageView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(iconBoxSize, iconBoxSize)
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_tag_chip)
                setPadding(iconPad, iconPad, iconPad, iconPad)
                setImageResource(iconRes)
                setColorFilter(ContextCompat.getColor(ctx, iconTintRes))
            })

            val col = LinearLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = WindowInsetsHelper.dpToPx(ctx, 10f)
                    marginEnd = WindowInsetsHelper.dpToPx(ctx, 8f)
                }
                orientation = LinearLayout.VERTICAL
            }
            col.addView(TextView(ctx).apply {
                text = title
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
            })
            col.addView(TextView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = WindowInsetsHelper.dpToPx(ctx, 2f) }
                text = subtitle
                textSize = 11.5f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            })
            addView(col)

            addView(TextView(ctx).apply {
                text = "Chi tiết ›"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(ctx, R.color.primary))
            })
        }
    }

    fun showWorkoutDetailDialog(
        context: Context,
        snapshot: CommunityWorkoutSnapshotDto,
        onSaveRoutine: ((CommunityWorkoutSnapshotDto) -> Unit)? = null
    ) {
        val pad = WindowInsetsHelper.dpToPx(context, 20f)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_modal_card_white)
            setPadding(pad, pad, pad, pad)
        }

        root.addView(TextView(context).apply {
            text = snapshot.title
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, R.color.text_dark))
        })

        val metaParts = mutableListOf<String>()
        snapshot.date?.takeIf { it.isNotBlank() }?.let { metaParts.add(it) }
        snapshot.durationMin?.takeIf { it > 0 }?.let { metaParts.add("$it phút") }
        snapshot.totalVolumeKg?.takeIf { it > 0 }?.let {
            metaParts.add(String.format(Locale.US, "Tổng tải: %,.0f kg", it))
        }
        metaParts.add("${snapshot.exercises.size} bài tập")

        root.addView(TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 4f) }
            text = metaParts.joinToString(" • ")
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
        })

        root.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                WindowInsetsHelper.dpToPx(context, 1f)
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 12f) }
            setBackgroundColor(ContextCompat.getColor(context, R.color.divider))
        })

        val listCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        if (snapshot.exercises.isEmpty()) {
            listCol.addView(TextView(context).apply {
                setPadding(0, WindowInsetsHelper.dpToPx(context, 16f), 0, WindowInsetsHelper.dpToPx(context, 16f))
                text = "Không có danh sách bài tập chi tiết."
                textSize = 13f
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            })
        } else {
            snapshot.exercises.forEachIndexed { idx, ex ->
                if (idx > 0) {
                    listCol.addView(View(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            WindowInsetsHelper.dpToPx(context, 1f)
                        )
                        setBackgroundColor(ContextCompat.getColor(context, R.color.divider))
                    })
                }
                val exBlock = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, WindowInsetsHelper.dpToPx(context, 10f), 0, WindowInsetsHelper.dpToPx(context, 10f))
                }
                exBlock.addView(TextView(context).apply {
                    text = "${idx + 1}. ${ex.name}"
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(ContextCompat.getColor(context, R.color.text_dark))
                })
                val sub = listOfNotNull(
                    ex.targetMuscle?.takeIf { it.isNotBlank() },
                    ex.equipment?.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                if (sub.isNotBlank()) {
                    exBlock.addView(TextView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 2f) }
                        text = sub
                        textSize = 11.5f
                        setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                    })
                }
                ex.sets.forEachIndexed { sIdx, s ->
                    val setNum = if (s.setNumber > 0) s.setNumber else (sIdx + 1)
                    val wText = s.weightKg?.takeIf { it > 0 }?.let {
                        if (it % 1.0 == 0.0) "${it.toInt()} kg" else String.format(Locale.US, "%.1f kg", it)
                    }
                    val repText = when {
                        (s.reps ?: 0) > 0 -> "${s.reps} reps"
                        (s.durationSec ?: 0) > 0 -> "${s.durationSec} giây"
                        else -> "Hoàn thành"
                    }
                    val line = if (wText != null) "Hiệp $setNum: $wText × $repText" else "Hiệp $setNum: $repText"
                    exBlock.addView(TextView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 3f) }
                        text = "  • $line"
                        textSize = 12.5f
                        setTextColor(ContextCompat.getColor(context, R.color.text_dark))
                    })
                }
                listCol.addView(exBlock)
            }
        }

        val maxH = WindowInsetsHelper.dpToPx(context, 340f)
        val scroll = object : ScrollView(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST))
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 6f) }
            addView(listCol)
        }
        root.addView(scroll)

        val dialog = AlertDialog.Builder(context).setView(root).create().apply {
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        val btnRow = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 14f) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }

        val btnClose = MaterialButton(
            context,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = "Đóng"
            isAllCaps = false
            textSize = 13f
            minHeight = WindowInsetsHelper.dpToPx(context, 40f)
            setTextColor(ContextCompat.getColor(context, R.color.text_dark))
            strokeColor = ContextCompat.getColorStateList(context, R.color.border_card)
            cornerRadius = WindowInsetsHelper.dpToPx(context, 8f)
            setOnClickListener { dialog.dismiss() }
        }
        btnRow.addView(btnClose)

        if (onSaveRoutine != null) {
            val btnSave = MaterialButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = WindowInsetsHelper.dpToPx(context, 8f) }
                text = "Lưu buổi tập về lịch của tôi"
                isAllCaps = false
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                minHeight = WindowInsetsHelper.dpToPx(context, 40f)
                setTextColor(ContextCompat.getColor(context, R.color.on_primary))
                backgroundTintList = ContextCompat.getColorStateList(context, R.color.primary)
                cornerRadius = WindowInsetsHelper.dpToPx(context, 8f)
                setOnClickListener {
                    dialog.dismiss()
                    onSaveRoutine(snapshot)
                }
            }
            btnRow.addView(btnSave)
        }

        root.addView(btnRow)
        dialog.show()
    }

    fun showMealDetailDialog(context: Context, snapshot: CommunityMealSnapshotDto) {
        val pad = WindowInsetsHelper.dpToPx(context, 20f)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_modal_card_white)
            setPadding(pad, pad, pad, pad)
        }

        root.addView(TextView(context).apply {
            text = snapshot.title?.takeIf { it.isNotBlank() } ?: "Chi tiết bữa ăn (${snapshot.items.size} món)"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, R.color.text_dark))
        })

        root.addView(TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 8f) }
            background = ContextCompat.getDrawable(context, R.drawable.bg_card_selectable)
            val pH = WindowInsetsHelper.dpToPx(context, 12f)
            val pV = WindowInsetsHelper.dpToPx(context, 10f)
            setPadding(pH, pV, pH, pV)
            text = String.format(
                Locale.US,
                "Tổng: %d kcal  •  Đạm %.1fg  •  Carb %.1fg  •  Béo %.1fg",
                snapshot.totalCalories,
                snapshot.totalProtein,
                snapshot.totalCarbs,
                snapshot.totalFat
            )
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, R.color.primary))
        })

        root.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                WindowInsetsHelper.dpToPx(context, 1f)
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 12f) }
            setBackgroundColor(ContextCompat.getColor(context, R.color.divider))
        })

        val listCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        snapshot.items.forEachIndexed { idx, item ->
            if (idx > 0) {
                listCol.addView(View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        WindowInsetsHelper.dpToPx(context, 1f)
                    )
                    setBackgroundColor(ContextCompat.getColor(context, R.color.divider))
                })
            }
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, WindowInsetsHelper.dpToPx(context, 10f), 0, WindowInsetsHelper.dpToPx(context, 10f))
            }
            row.addView(TextView(context).apply {
                text = "${idx + 1}. ${item.foodName}"
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(context, R.color.text_dark))
            })
            val mealLabel = when (item.mealType?.lowercase(Locale.ROOT)) {
                "breakfast" -> "Bữa sáng"
                "lunch" -> "Bữa trưa"
                "dinner" -> "Bữa tối"
                "snack" -> "Bữa phụ"
                else -> null
            }
            val prefix = if (mealLabel != null) "$mealLabel • " else ""
            row.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 2f) }
                text = String.format(
                    Locale.US,
                    "%s%d kcal • P: %.1fg • C: %.1fg • F: %.1fg",
                    prefix,
                    item.calories,
                    item.proteinGrams,
                    item.carbsGrams,
                    item.fatGrams
                )
                textSize = 12f
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            })
            listCol.addView(row)
        }

        val maxH = WindowInsetsHelper.dpToPx(context, 320f)
        val scroll = object : ScrollView(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST))
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 6f) }
            addView(listCol)
        }
        root.addView(scroll)

        val dialog = AlertDialog.Builder(context).setView(root).create().apply {
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        val btnRow = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(context, 14f) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val btnClose = MaterialButton(
            context,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = "Đóng"
            isAllCaps = false
            textSize = 13f
            minHeight = WindowInsetsHelper.dpToPx(context, 40f)
            setTextColor(ContextCompat.getColor(context, R.color.text_dark))
            strokeColor = ContextCompat.getColorStateList(context, R.color.border_card)
            cornerRadius = WindowInsetsHelper.dpToPx(context, 8f)
            setOnClickListener { dialog.dismiss() }
        }
        btnRow.addView(btnClose)
        root.addView(btnRow)
        dialog.show()
    }

    fun toRoutineExercises(snapshot: CommunityWorkoutSnapshotDto): List<RoutineExerciseLocal> {
        return snapshot.exercises.mapIndexed { idx, ex ->
            val sets = if (ex.sets.isNotEmpty()) {
                ex.sets.mapIndexed { sIdx, s ->
                    RoutineSetLocal(
                        setNumber = if (s.setNumber > 0) s.setNumber else (sIdx + 1),
                        weightKg = s.weightKg?.toFloat(),
                        reps = s.reps ?: s.durationSec
                    )
                }.toMutableList()
            } else {
                mutableListOf(
                    RoutineSetLocal(1, 20f, 10),
                    RoutineSetLocal(2, 20f, 10),
                    RoutineSetLocal(3, 20f, 10)
                )
            }
            val firstSet = sets.firstOrNull()
            RoutineExerciseLocal(
                exerciseId = ex.exerciseId?.takeIf { it.isNotBlank() } ?: "shared_${idx}_${ex.name.hashCode()}",
                name = ex.name,
                targetMuscle = ex.targetMuscle?.takeIf { it.isNotBlank() } ?: "Toàn thân",
                equipment = ex.equipment?.takeIf { it.isNotBlank() } ?: "Tự do",
                setsCount = sets.size,
                reps = firstSet?.reps ?: 10,
                weightKg = firstSet?.weightKg ?: 20f,
                sets = sets
            )
        }
    }
}

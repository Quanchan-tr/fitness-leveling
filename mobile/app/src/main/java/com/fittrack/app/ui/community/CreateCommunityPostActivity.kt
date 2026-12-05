package com.fittrack.app.ui.community

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.CommunityMealItemDto
import com.fittrack.app.data.models.CommunityMealSnapshotDto
import com.fittrack.app.data.models.CommunityMediaItemDto
import com.fittrack.app.data.models.CommunityWorkoutExerciseDto
import com.fittrack.app.data.models.CommunityWorkoutSetDto
import com.fittrack.app.data.models.CommunityWorkoutSnapshotDto
import com.fittrack.app.data.models.CreatePostRequest
import com.fittrack.app.data.models.NutritionLogDto
import com.fittrack.app.data.models.WorkoutRoutineDto
import com.fittrack.app.data.models.extractRoutineExercises
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityCommunityCreatePostBinding
import com.fittrack.app.ui.BaseActivity
import com.fittrack.app.util.WindowInsetsHelper
import com.fittrack.app.util.loadAvatar
import com.fittrack.app.util.normalizeMediaUrl
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.util.Locale
import java.util.UUID

class CreateCommunityPostActivity : BaseActivity() {

    companion object {
        const val EXTRA_PREFILL_CONTENT = "EXTRA_PREFILL_CONTENT"
        private const val MAX_MEDIA_BYTES = 25L * 1024L * 1024L
        private const val MAX_IMAGES = 6
    }

    private lateinit var binding: ActivityCommunityCreatePostBinding
    private lateinit var session: SessionManager

    private val selectedImageUris = mutableListOf<Uri>()
    private var selectedVideoUri: Uri? = null

    private var attachedWorkout: CommunityWorkoutSnapshotDto? = null
    private var attachedMeal: CommunityMealSnapshotDto? = null

    private val pickMultipleMediaLauncher = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_IMAGES)
    ) { uris ->
        if (uris.isNotEmpty()) {
            handlePickedMediaList(uris)
        }
    }

    private val fallbackMediaLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) {
            handlePickedMediaList(uris)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCommunityCreatePostBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.applySystemInsets(
            this,
            binding.root,
            binding.layoutHeader,
            binding.layoutBottomToolbar,
            includeIme = true
        )

        session = SessionManager.getInstance(this)
        bindUserHeader()

        val prefill = intent.getStringExtra(EXTRA_PREFILL_CONTENT)
        if (!prefill.isNullOrBlank()) {
            binding.etPostContent.setText(prefill)
            binding.etPostContent.setSelection(prefill.length)
        }

        setupListeners()
    }

    private fun bindUserHeader() {
        binding.tvComposerAuthor.text = session.userName.ifBlank { "Người dùng FitTrack" }
        binding.tvComposerLevel.text = "Cấp ${session.userLevel}"
        binding.ivComposerAvatar.loadAvatar(session.userAvatarUrl)
    }

    private fun openMediaPicker() {
        try {
            pickMultipleMediaLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
            )
        } catch (_: Exception) {
            fallbackMediaLauncher.launch("image/*")
        }
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finish() }

        binding.btnPickMedia.setOnClickListener { openMediaPicker() }

        binding.btnRemoveMedia.setOnClickListener {
            selectedVideoUri = null
            binding.flMediaPreview.visibility = View.GONE
            binding.ivMediaPreview.setImageDrawable(null)
            binding.llVideoBadge.visibility = View.GONE
        }

        binding.btnRemoveWorkoutAttachment.setOnClickListener {
            attachedWorkout = null
            refreshAttachmentUi()
        }

        binding.btnRemoveMealAttachment.setOnClickListener {
            attachedMeal = null
            refreshAttachmentUi()
        }

        binding.btnAttachWorkout.setOnClickListener {
            showWorkoutPickerDialog()
        }

        binding.btnAttachMeal.setOnClickListener {
            if (!session.isLoggedIn) {
                Toast.makeText(this, "Vui lòng đăng nhập để đính kèm bữa ăn đã ghi nhận.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            showMealPickerDialog()
        }

        binding.btnSubmitPost.setOnClickListener { submitPost() }
    }

    private fun refreshAttachmentUi() {
        val w = attachedWorkout
        if (w == null) {
            binding.layoutWorkoutAttachment.visibility = View.GONE
        } else {
            binding.layoutWorkoutAttachment.visibility = View.VISIBLE
            binding.tvWorkoutAttachmentTitle.text = "Buổi tập: ${w.title}"
            val setsCount = w.exercises.sumOf { it.sets.size }
            val parts = mutableListOf<String>()
            if (w.exercises.isNotEmpty()) parts.add("${w.exercises.size} bài tập")
            if (setsCount > 0) parts.add("$setsCount hiệp")
            w.durationMin?.takeIf { it > 0 }?.let { parts.add("$it phút") }
            w.totalVolumeKg?.takeIf { it > 0 }?.let { parts.add(String.format(Locale.US, "%,.0f kg", it)) }
            binding.tvWorkoutAttachmentMeta.text = parts.joinToString(" • ").ifBlank { "Đã chọn buổi tập" }
        }

        val m = attachedMeal
        if (m == null) {
            binding.layoutMealAttachment.visibility = View.GONE
        } else {
            binding.layoutMealAttachment.visibility = View.VISIBLE
            val count = m.items.size
            binding.tvMealAttachmentTitle.text = m.title?.takeIf { it.isNotBlank() }
                ?: if (count == 1) "Bữa ăn: ${m.items.first().foodName}" else "Bữa ăn ($count món)"
            binding.tvMealAttachmentMeta.text = String.format(
                Locale.US,
                "%d kcal • P: %.0fg • C: %.0fg • F: %.0fg",
                m.totalCalories,
                m.totalProtein,
                m.totalCarbs,
                m.totalFat
            )
        }
    }

    private fun handlePickedMediaList(uris: List<Uri>) {
        val validUris = mutableListOf<Uri>()
        for (u in uris) {
            val size = queryFileSize(u)
            if (size > MAX_MEDIA_BYTES) {
                Toast.makeText(this, "Có tệp vượt quá giới hạn 25 MB và đã được bỏ qua.", Toast.LENGTH_SHORT).show()
                continue
            }
            validUris.add(u)
        }
        if (validUris.isEmpty()) return

        val videoUris = validUris.filter { contentResolver.getType(it).orEmpty().startsWith("video/", ignoreCase = true) }
        val imageUris = validUris.filter { !contentResolver.getType(it).orEmpty().startsWith("video/", ignoreCase = true) }

        if (videoUris.isNotEmpty()) {
            if (validUris.size > 1 || selectedImageUris.isNotEmpty()) {
                Toast.makeText(this, "Chỉ hỗ trợ tối đa 6 ảnh hoặc 1 video cho mỗi bài viết.", Toast.LENGTH_SHORT).show()
            }
            val videoUri = videoUris.first()
            selectedImageUris.clear()
            selectedVideoUri = videoUri
            renderImageStrip()
            showVideoPreview(videoUri)
            return
        }

        selectedVideoUri = null
        binding.flMediaPreview.visibility = View.GONE
        binding.ivMediaPreview.setImageDrawable(null)
        binding.llVideoBadge.visibility = View.GONE

        val remainingSlots = MAX_IMAGES - selectedImageUris.size
        if (remainingSlots <= 0) {
            Toast.makeText(this, "Bạn đã chọn tối đa $MAX_IMAGES ảnh.", Toast.LENGTH_SHORT).show()
            return
        }

        val toAdd = imageUris.filter { it !in selectedImageUris }.take(remainingSlots)
        if (imageUris.size > remainingSlots) {
            Toast.makeText(this, "Chỉ giữ tối đa $MAX_IMAGES ảnh cho mỗi bài viết.", Toast.LENGTH_SHORT).show()
        }
        selectedImageUris.addAll(toAdd)
        renderImageStrip()
    }

    private fun showVideoPreview(uri: Uri) {
        binding.flMediaPreview.visibility = View.VISIBLE
        binding.llVideoBadge.visibility = View.VISIBLE
        lifecycleScope.launch {
            val previewBitmap = withContext(Dispatchers.IO) {
                try {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(this@CreateCommunityPostActivity, uri)
                        retriever.getFrameAtTime(0)
                    } finally {
                        retriever.release()
                    }
                } catch (_: Exception) {
                    null
                }
            }
            binding.ivMediaPreview.setImageBitmap(previewBitmap)
        }
    }

    private fun renderImageStrip() {
        val strip = binding.llMediaStrip
        strip.removeAllViews()
        if (selectedImageUris.isEmpty()) {
            binding.hsMediaStrip.visibility = View.GONE
            return
        }
        binding.hsMediaStrip.visibility = View.VISIBLE

        val tileSize = WindowInsetsHelper.dpToPx(this, 104f)
        val gap = WindowInsetsHelper.dpToPx(this, 8f)
        val closeSize = WindowInsetsHelper.dpToPx(this, 24f)
        val closePad = WindowInsetsHelper.dpToPx(this, 5f)
        val closeMargin = WindowInsetsHelper.dpToPx(this, 6f)

        selectedImageUris.forEachIndexed { idx, uri ->
            val card = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(tileSize, tileSize).apply {
                    marginEnd = gap
                }
                background = ContextCompat.getDrawable(this@CreateCommunityPostActivity, R.drawable.bg_card_selectable)
                clipToOutline = true
            }

            val iv = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            card.addView(iv)

            lifecycleScope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    runCatching { decodeSampledBitmap(uri, maxDim = 480) }.getOrNull()
                }
                if (bmp != null) iv.setImageBitmap(bmp)
            }

            val btnRemove = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(closeSize, closeSize, Gravity.TOP or Gravity.END).apply {
                    topMargin = closeMargin
                    marginEnd = closeMargin
                }
                background = ContextCompat.getDrawable(this@CreateCommunityPostActivity, R.drawable.bg_media_overlay_circle)
                setPadding(closePad, closePad, closePad, closePad)
                setImageResource(R.drawable.ic_close)
                setColorFilter(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.on_dark_primary))
                setOnClickListener {
                    selectedImageUris.removeAt(idx)
                    renderImageStrip()
                }
            }
            card.addView(btnRemove)
            strip.addView(card)
        }

        if (selectedImageUris.size < MAX_IMAGES) {
            val addTile = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(tileSize, tileSize)
                background = ContextCompat.getDrawable(this@CreateCommunityPostActivity, R.drawable.bg_card_selectable)
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setOnClickListener { openMediaPicker() }
            }
            addTile.addView(ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 22f),
                    WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 22f)
                )
                setImageResource(R.drawable.ic_image_solid)
                setColorFilter(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.primary))
            })
            addTile.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 4f) }
                text = "+ Thêm (${selectedImageUris.size}/$MAX_IMAGES)"
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.primary))
            })
            strip.addView(addTile)
        }
    }

    // ── Center Dialog: Workout Picker (Saved Routines only) ──
    private fun showWorkoutPickerDialog() {
        val pad = WindowInsetsHelper.dpToPx(this, 20f)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(this@CreateCommunityPostActivity, R.drawable.bg_modal_card_white)
            setPadding(pad, pad, pad, pad)
        }

        root.addView(TextView(this).apply {
            text = "Chọn buổi tập đính kèm"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.text_dark))
        })

        root.addView(TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 3f) }
            text = "Lịch tập đã lưu của bạn"
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.text_secondary))
        })

        // Crisp divider separating header from content
        root.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 1f)
            ).apply { topMargin = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 12f) }
            setBackgroundColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.divider))
        })

        val listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val maxH = WindowInsetsHelper.dpToPx(this, 320f)
        val scroll = object : ScrollView(this) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST))
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 4f) }
            addView(listContainer)
        }
        root.addView(scroll)

        val dialog = AlertDialog.Builder(this).setView(root).create().apply {
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        val btnRow = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 14f) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        btnRow.addView(MaterialButton(
            this,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = "Hủy"
            isAllCaps = false
            textSize = 13f
            minHeight = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 40f)
            setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.text_dark))
            strokeColor = ContextCompat.getColorStateList(this@CreateCommunityPostActivity, R.color.border_card)
            cornerRadius = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 8f)
            setOnClickListener { dialog.dismiss() }
        })
        root.addView(btnRow)

        val selectableBg = resolveSelectableBg()
        val routines = session.getUserRoutinesList()
        if (routines.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                setPadding(16, WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 24f), 16, WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 24f))
                gravity = Gravity.CENTER
                text = "Bạn chưa có lịch tập nào được lưu."
                textSize = 13f
                setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.text_secondary))
            })
        } else {
            routines.forEachIndexed { idx, routine ->
                if (idx > 0) {
                    listContainer.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 1f)
                        )
                        setBackgroundColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.divider))
                    })
                }
                val exercises = extractRoutineExercises(routine.routineData)
                val setsCount = exercises.sumOf { ex -> maxOf(ex.sets.size, ex.setsCount) }
                val sub = "${exercises.size} bài tập • $setsCount hiệp • ~${routine.estimatedMinutes} phút"
                val row = LinearLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    orientation = LinearLayout.VERTICAL
                    setPadding(
                        WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 10f),
                        WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 12f),
                        WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 10f),
                        WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 12f)
                    )
                    setBackgroundResource(selectableBg)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        attachedWorkout = buildSnapshotFromRoutine(routine)
                        refreshAttachmentUi()
                        dialog.dismiss()
                    }
                }
                row.addView(TextView(this).apply {
                    text = routine.title
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.text_dark))
                })
                row.addView(TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 3f) }
                    text = sub
                    textSize = 12f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.text_secondary))
                })
                listContainer.addView(row)
            }
        }

        dialog.show()
    }

    // ── Center Dialog: Meal Picker (Tap = Quick 1, Long-press = Multi-select) ──
    private fun showMealPickerDialog() {
        lifecycleScope.launch {
            val logs = try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CreateCommunityPostActivity).getNutritionLogs(perPage = 50)
                }
                res.body()?.data.orEmpty()
            } catch (_: Exception) {
                Toast.makeText(this@CreateCommunityPostActivity, "Không thể tải nhật ký dinh dưỡng.", Toast.LENGTH_SHORT).show()
                return@launch
            }

            if (logs.isEmpty()) {
                Toast.makeText(this@CreateCommunityPostActivity, "Bạn chưa ghi nhận bữa ăn nào.", Toast.LENGTH_SHORT).show()
                return@launch
            }

            val pad = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 20f)
            val root = LinearLayout(this@CreateCommunityPostActivity).apply {
                orientation = LinearLayout.VERTICAL
                background = ContextCompat.getDrawable(this@CreateCommunityPostActivity, R.drawable.bg_modal_card_white)
                setPadding(pad, pad, pad, pad)
            }

            root.addView(TextView(this@CreateCommunityPostActivity).apply {
                text = "Chọn bữa ăn đã ghi nhận"
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.text_dark))
            })

            val tvSub = TextView(this@CreateCommunityPostActivity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 3f) }
                text = "Chạm 1 lần để chọn nhanh • Ấn giữ để chọn nhiều món"
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.text_secondary))
            }
            root.addView(tvSub)

            root.addView(View(this@CreateCommunityPostActivity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 1f)
                ).apply { topMargin = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 12f) }
                setBackgroundColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.divider))
            })

            val listContainer = LinearLayout(this@CreateCommunityPostActivity).apply {
                orientation = LinearLayout.VERTICAL
            }

            val dialog = AlertDialog.Builder(this@CreateCommunityPostActivity).setView(root).create().apply {
                window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            }

            val selectedIndices = linkedSetOf<Int>()
            var multiSelectMode = false
            val rowControls = mutableListOf<Triple<LinearLayout, TextView, CheckBox>>()
            val selectableBg = resolveSelectableBg()

            val btnConfirmMulti = MaterialButton(this@CreateCommunityPostActivity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 8f) }
                text = "Xác nhận"
                isAllCaps = false
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                minHeight = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 40f)
                setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.on_primary))
                backgroundTintList = ContextCompat.getColorStateList(this@CreateCommunityPostActivity, R.color.primary)
                cornerRadius = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 8f)
                visibility = View.GONE
            }

            fun syncSelectionUi() {
                rowControls.forEachIndexed { idx, (row, tvTitle, cb) ->
                    val checked = idx in selectedIndices
                    cb.visibility = if (multiSelectMode) View.VISIBLE else View.GONE
                    cb.isChecked = checked
                    if (multiSelectMode && checked) {
                        row.setBackgroundColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.primary_soft))
                        tvTitle.setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.primary))
                    } else {
                        row.setBackgroundResource(selectableBg)
                        tvTitle.setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.text_dark))
                    }
                }
                btnConfirmMulti.visibility = if (multiSelectMode) View.VISIBLE else View.GONE
                btnConfirmMulti.isEnabled = selectedIndices.isNotEmpty()
                btnConfirmMulti.text = "Xác nhận (${selectedIndices.size} món)"
                if (multiSelectMode) {
                    tvSub.text = "Đang chọn nhiều món (${selectedIndices.size}) • Chạm để thêm/bỏ"
                }
            }

            val itemsToShow = logs.take(30)
            itemsToShow.forEachIndexed { idx, log ->
                if (idx > 0) {
                    listContainer.addView(View(this@CreateCommunityPostActivity).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 1f)
                        )
                        setBackgroundColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.divider))
                    })
                }

                val row = LinearLayout(this@CreateCommunityPostActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(
                        WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 10f),
                        WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 12f),
                        WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 10f),
                        WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 12f)
                    )
                    setBackgroundResource(selectableBg)
                    isClickable = true
                    isFocusable = true
                }

                val textCol = LinearLayout(this@CreateCommunityPostActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    orientation = LinearLayout.VERTICAL
                }

                val tvTitle = TextView(this@CreateCommunityPostActivity).apply {
                    text = log.foodName
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.text_dark))
                }
                val mealLabel = when (log.mealType.lowercase(Locale.ROOT)) {
                    "breakfast" -> "Sáng"
                    "lunch" -> "Trưa"
                    "dinner" -> "Tối"
                    else -> "Phụ"
                }
                val datePart = log.logDate?.take(10)?.let { " • $it" }.orEmpty()
                val tvMeta = TextView(this@CreateCommunityPostActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 3f) }
                    text = String.format(
                        Locale.US,
                        "%d kcal • P: %.0fg • C: %.0fg • F: %.0fg • %s%s",
                        log.calories,
                        log.proteinGrams,
                        log.carbsGrams,
                        log.fatGrams,
                        mealLabel,
                        datePart
                    )
                    textSize = 12f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.text_secondary))
                }
                textCol.addView(tvTitle)
                textCol.addView(tvMeta)

                val cb = CheckBox(this@CreateCommunityPostActivity).apply {
                    isClickable = false
                    isFocusable = false
                    visibility = View.GONE
                }

                row.addView(textCol)
                row.addView(cb)

                row.setOnClickListener {
                    if (!multiSelectMode) {
                        attachedMeal = buildSnapshotFromMeals(listOf(log))
                        refreshAttachmentUi()
                        dialog.dismiss()
                    } else {
                        if (idx in selectedIndices) selectedIndices.remove(idx) else selectedIndices.add(idx)
                        syncSelectionUi()
                    }
                }

                row.setOnLongClickListener {
                    if (!multiSelectMode) {
                        multiSelectMode = true
                        selectedIndices.clear()
                    }
                    if (idx in selectedIndices) selectedIndices.remove(idx) else selectedIndices.add(idx)
                    syncSelectionUi()
                    true
                }

                rowControls.add(Triple(row, tvTitle, cb))
                listContainer.addView(row)
            }

            val maxH = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 330f)
            val scroll = object : ScrollView(this@CreateCommunityPostActivity) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST))
                }
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 4f) }
                addView(listContainer)
            }
            root.addView(scroll)

            val btnRow = LinearLayout(this@CreateCommunityPostActivity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 14f) }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
            }
            val btnCancel = MaterialButton(
                this@CreateCommunityPostActivity,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
            ).apply {
                text = "Hủy"
                isAllCaps = false
                textSize = 13f
                minHeight = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 40f)
                setTextColor(ContextCompat.getColor(this@CreateCommunityPostActivity, R.color.text_dark))
                strokeColor = ContextCompat.getColorStateList(this@CreateCommunityPostActivity, R.color.border_card)
                cornerRadius = WindowInsetsHelper.dpToPx(this@CreateCommunityPostActivity, 8f)
                setOnClickListener { dialog.dismiss() }
            }
            btnConfirmMulti.setOnClickListener {
                val chosen = selectedIndices.mapNotNull { itemsToShow.getOrNull(it) }
                if (chosen.isNotEmpty()) {
                    attachedMeal = buildSnapshotFromMeals(chosen)
                    refreshAttachmentUi()
                    dialog.dismiss()
                }
            }
            btnRow.addView(btnCancel)
            btnRow.addView(btnConfirmMulti)
            root.addView(btnRow)

            dialog.show()
        }
    }

    private fun buildSnapshotFromRoutine(routine: WorkoutRoutineDto): CommunityWorkoutSnapshotDto {
        val exercises = extractRoutineExercises(routine.routineData).map { ex ->
            val sets = if (ex.sets.isNotEmpty()) {
                ex.sets.map { s ->
                    CommunityWorkoutSetDto(
                        setNumber = s.setNumber,
                        weightKg = s.weightKg?.toDouble(),
                        reps = s.reps
                    )
                }
            } else {
                (1..maxOf(1, ex.setsCount)).map { sNum ->
                    CommunityWorkoutSetDto(
                        setNumber = sNum,
                        weightKg = ex.weightKg.toDouble(),
                        reps = ex.reps
                    )
                }
            }
            CommunityWorkoutExerciseDto(
                exerciseId = ex.exerciseId,
                name = ex.name,
                targetMuscle = ex.targetMuscle,
                equipment = ex.equipment,
                sets = sets
            )
        }
        val totalVol = exercises.sumOf { ex ->
            ex.sets.sumOf { s -> (s.weightKg ?: 0.0) * (s.reps ?: 0) }
        }
        return CommunityWorkoutSnapshotDto(
            source = "routine",
            id = routine.id,
            title = routine.title,
            durationMin = routine.estimatedMinutes,
            totalVolumeKg = if (totalVol > 0) totalVol else null,
            exercises = exercises
        )
    }

    private fun buildSnapshotFromMeals(logs: List<NutritionLogDto>): CommunityMealSnapshotDto {
        val items = logs.map { log ->
            CommunityMealItemDto(
                id = log.id,
                foodName = log.foodName,
                mealType = log.mealType,
                logDate = log.logDate?.take(10),
                calories = log.calories,
                proteinGrams = log.proteinGrams,
                carbsGrams = log.carbsGrams,
                fatGrams = log.fatGrams
            )
        }
        val totalCal = items.sumOf { it.calories }
        val totalP = items.sumOf { it.proteinGrams }
        val totalC = items.sumOf { it.carbsGrams }
        val totalF = items.sumOf { it.fatGrams }
        val title = if (items.size == 1) "Bữa ăn: ${items.first().foodName}" else "Bữa ăn (${items.size} món)"
        return CommunityMealSnapshotDto(
            title = title,
            totalCalories = totalCal,
            totalProtein = totalP,
            totalCarbs = totalC,
            totalFat = totalF,
            items = items
        )
    }

    private fun resolveSelectableBg(): Int {
        val out = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
        return out.resourceId
    }

    private fun decodeSampledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val origMax = maxOf(bounds.outWidth, bounds.outHeight)
        if (origMax <= 0) return null

        var sampleSize = 1
        while (origMax / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }

    private fun queryFileSize(uri: Uri): Long {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0) cursor.getLong(idx) else -1L
                } else -1L
            } ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }

    private fun submitPost() {
        val rawText = binding.etPostContent.text.toString().trim()
        val hasMedia = selectedVideoUri != null || selectedImageUris.isNotEmpty()
        if (rawText.isEmpty() && attachedWorkout == null && attachedMeal == null && !hasMedia) {
            Toast.makeText(
                this,
                "Vui lòng nhập nội dung, chọn ảnh/video hoặc đính kèm buổi tập/bữa ăn.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (!session.isLoggedIn) {
            Toast.makeText(this, "Vui lòng đăng nhập để đăng bài lên Cộng đồng.", Toast.LENGTH_SHORT).show()
            return
        }

        setSubmittingState(true, uploadingMedia = hasMedia)
        lifecycleScope.launch {
            try {
                val uploadedItems = mutableListOf<CommunityMediaItemDto>()

                val videoUri = selectedVideoUri
                if (videoUri != null) {
                    binding.tvUploadProgress.text = "Đang tải video lên máy chủ..."
                    val res = uploadSelectedMedia(videoUri, forceVideo = true)
                    if (res.isFailure) {
                        val msg = res.exceptionOrNull()?.message ?: "Không thể tải video lên máy chủ."
                        Toast.makeText(this@CreateCommunityPostActivity, msg, Toast.LENGTH_SHORT).show()
                        setSubmittingState(false, uploadingMedia = false)
                        return@launch
                    }
                    val dto = res.getOrNull()!!
                    uploadedItems.add(CommunityMediaItemDto(url = dto.url, type = dto.mediaType))
                } else if (selectedImageUris.isNotEmpty()) {
                    val total = selectedImageUris.size
                    for ((idx, imgUri) in selectedImageUris.withIndex()) {
                        binding.tvUploadProgress.text = "Đang tải ảnh ${idx + 1}/$total lên máy chủ..."
                        val res = uploadSelectedMedia(imgUri, forceVideo = false)
                        if (res.isFailure) {
                            val msg = res.exceptionOrNull()?.message ?: "Không thể tải ảnh lên máy chủ."
                            Toast.makeText(this@CreateCommunityPostActivity, msg, Toast.LENGTH_SHORT).show()
                            setSubmittingState(false, uploadingMedia = false)
                            return@launch
                        }
                        val dto = res.getOrNull()!!
                        uploadedItems.add(CommunityMediaItemDto(url = dto.url, type = dto.mediaType))
                    }
                }

                binding.tvUploadProgress.text = "Đang đăng bài viết..."
                val firstMedia = uploadedItems.firstOrNull()
                val postRes = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CreateCommunityPostActivity).createCommunityPost(
                        idempotencyKey = UUID.randomUUID().toString(),
                        request = CreatePostRequest(
                            content = rawText,
                            mediaUrl = firstMedia?.url,
                            mediaType = firstMedia?.type,
                            mediaItems = uploadedItems.takeIf { it.isNotEmpty() },
                            workoutLogId = null,
                            workoutSnapshot = attachedWorkout,
                            mealSnapshot = attachedMeal
                        )
                    )
                }

                if (postRes.isSuccessful) {
                    Toast.makeText(this@CreateCommunityPostActivity, "Đã đăng bài viết thành công!", Toast.LENGTH_SHORT).show()
                    setResult(Activity.RESULT_OK)
                    finish()
                } else {
                    Toast.makeText(
                        this@CreateCommunityPostActivity,
                        "Không thể đăng bài viết (${postRes.code()}).",
                        Toast.LENGTH_SHORT
                    ).show()
                    setSubmittingState(false, uploadingMedia = false)
                }
            } catch (e: Exception) {
                Toast.makeText(
                    this@CreateCommunityPostActivity,
                    "Lỗi kết nối máy chủ: ${e.message ?: "không xác định"}",
                    Toast.LENGTH_SHORT
                ).show()
                setSubmittingState(false, uploadingMedia = false)
            }
        }
    }

    private suspend fun uploadSelectedMedia(
        uri: Uri,
        forceVideo: Boolean
    ): Result<com.fittrack.app.data.models.CommunityMediaUploadDto> =
        withContext(Dispatchers.IO) {
            var tempFile: File? = null
            try {
                val mimeType = contentResolver.getType(uri)
                    ?: if (forceVideo) "video/mp4" else "image/jpeg"
                val isVideo = forceVideo || mimeType.startsWith("video/", ignoreCase = true)
                val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.lowercase()
                val allowedExts = listOf("jpg", "jpeg", "png", "webp", "gif", "mp4", "mov", "webm")
                val isGif = !isVideo && (extFromMime == "gif" || mimeType.contains("gif", ignoreCase = true))
                val needsJpegTranscode = !isVideo && !isGif && (
                    mimeType.contains("heic", ignoreCase = true) ||
                        mimeType.contains("heif", ignoreCase = true) ||
                        extFromMime !in listOf("jpg", "jpeg", "png", "webp")
                    )

                val uploadMime: String
                val ext: String
                if (needsJpegTranscode) {
                    val bitmap = decodeNormalizedBitmap(uri, maxDim = 1920)
                        ?: return@withContext Result.failure(IllegalStateException("Không thể đọc định dạng ảnh đã chọn."))
                    tempFile = File.createTempFile("community_upload_", ".jpg", cacheDir)
                    tempFile.outputStream().use { dst ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, dst)
                    }
                    bitmap.recycle()
                    ext = "jpg"
                    uploadMime = "image/jpeg"
                } else {
                    ext = when {
                        extFromMime in allowedExts -> extFromMime!!
                        mimeType.contains("mp4") -> "mp4"
                        mimeType.contains("quicktime") -> "mov"
                        mimeType.contains("webm") -> "webm"
                        mimeType.contains("png") -> "png"
                        mimeType.contains("webp") -> "webp"
                        mimeType.contains("gif") -> "gif"
                        isVideo -> "mp4"
                        else -> "jpg"
                    }
                    uploadMime = mimeType
                    tempFile = File.createTempFile("community_upload_", ".$ext", cacheDir)
                    var totalBytes = 0L
                    val input = contentResolver.openInputStream(uri)
                        ?: return@withContext Result.failure(IllegalStateException("Không thể đọc tệp đã chọn."))
                    input.use { src ->
                        tempFile.outputStream().use { dst ->
                            val buffer = ByteArray(8192)
                            while (true) {
                                val read = src.read(buffer)
                                if (read < 0) break
                                totalBytes += read
                                if (totalBytes > MAX_MEDIA_BYTES) {
                                    return@withContext Result.failure(IllegalStateException("Tệp vượt quá giới hạn 25 MB."))
                                }
                                dst.write(buffer, 0, read)
                            }
                        }
                    }
                }

                val part = MultipartBody.Part.createFormData(
                    "file",
                    "community_${System.currentTimeMillis()}.$ext",
                    tempFile.asRequestBody(uploadMime.toMediaTypeOrNull())
                )
                val res = ApiClient.getService(this@CreateCommunityPostActivity).uploadCommunityMedia(part)
                val body = res.body()?.data
                if (res.isSuccessful && body != null && body.url.isNotBlank()) {
                    val safeUrl = normalizeMediaUrl(body.url) ?: body.url
                    Result.success(body.copy(url = safeUrl))
                } else {
                    Result.failure(IllegalStateException("Tải tệp lên thất bại (${res.code()})"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                tempFile?.delete()
            }
        }

    private fun decodeNormalizedBitmap(uri: Uri, maxDim: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val src = android.graphics.ImageDecoder.createSource(contentResolver, uri)
                android.graphics.ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val longest = maxOf(w, h)
                    if (longest > maxDim && longest > 0) {
                        val scale = maxDim.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            maxOf(1, (w * scale).toInt()),
                            maxOf(1, (h * scale).toInt())
                        )
                    }
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }
        return decodeSampledBitmap(uri, maxDim)
    }

    private fun setSubmittingState(submitting: Boolean, uploadingMedia: Boolean) {
        binding.btnSubmitPost.isEnabled = !submitting
        binding.btnPickMedia.isEnabled = !submitting
        binding.btnAttachWorkout.isEnabled = !submitting
        binding.btnAttachMeal.isEnabled = !submitting
        binding.llUploadProgress.visibility = if (submitting) View.VISIBLE else View.GONE
        binding.tvUploadProgress.text = if (uploadingMedia) {
            "Đang tải ảnh/video lên máy chủ..."
        } else {
            "Đang đăng bài viết..."
        }
    }
}

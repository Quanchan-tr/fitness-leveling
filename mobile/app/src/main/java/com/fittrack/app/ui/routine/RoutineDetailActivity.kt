package com.fittrack.app.ui.routine

import com.fittrack.app.ui.BaseActivity
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.CreateRoutineRequest
import com.fittrack.app.data.models.ExerciseDto
import com.fittrack.app.data.models.RoutineExerciseLocal
import com.fittrack.app.data.models.WorkoutRoutineDto
import com.fittrack.app.data.models.extractRoutineExercises
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityRoutineDetailBinding
import com.fittrack.app.ui.aipose.AiPoseCoachActivity
import com.fittrack.app.ui.modal.ExerciseDetailBottomSheet
import com.fittrack.app.ui.workout.ActiveWorkoutActivity
import com.fittrack.app.util.FitTrackDialogHelper
import com.fittrack.app.util.WindowInsetsHelper
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

class RoutineDetailActivity : BaseActivity() {

    private lateinit var binding: ActivityRoutineDetailBinding
    private lateinit var sessionManager: SessionManager

    private var routineId: String = ""
    private var currentRoutine: WorkoutRoutineDto? = null
    private var currentExercises: List<RoutineExerciseLocal> = emptyList()
    private val exerciseCatalogById = mutableMapOf<String, ExerciseDto>()
    private var hasLoadedOnce = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRoutineDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.applySystemInsets(
            this,
            binding.root,
            binding.layoutHeader,
            binding.layoutBottomCta
        )

        sessionManager = SessionManager.getInstance(this)
        routineId = intent.getStringExtra("ROUTINE_ID").orEmpty()
        val initialTitle = intent.getStringExtra("ROUTINE_TITLE").orEmpty()
        if (initialTitle.isNotBlank()) {
            binding.tvRoutineName.text = initialTitle
        }

        binding.btnBack.setOnClickListener {
            finish()
        }

        binding.btnShare.setOnClickListener {
            showActionsDialog()
        }

        binding.btnAiPoseCheck.setOnClickListener {
            startActivity(Intent(this, AiPoseCoachActivity::class.java))
        }

        binding.btnStartWorkoutNow.setOnClickListener {
            if (currentExercises.isEmpty()) {
                Toast.makeText(
                    this,
                    "Buổi tập chưa có bài tập nào. Hãy nhấn ⋯ để thêm bài tập.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            launchActiveWorkout(0)
        }

        loadRoutineAndExercises()
    }

    override fun onResume() {
        super.onResume()
        if (hasLoadedOnce) {
            loadRoutineAndExercises()
        }
        hasLoadedOnce = true
    }

    private fun loadRoutineAndExercises() {
        val localRoutines = sessionManager.getUserRoutinesList()
        val localMatch = localRoutines.find { it.id == routineId }
        if (localMatch != null) {
            currentRoutine = localMatch
            bindRoutine(localMatch)
        }

        lifecycleScope.launch {
            try {
                val api = ApiClient.getService(this@RoutineDetailActivity)
                val (routineRes, exercisesRes) = withContext(Dispatchers.IO) {
                    val r = api.getRoutineDetail(routineId)
                    val e = if (exerciseCatalogById.isEmpty()) api.getExercises(perPage = 2000) else null
                    Pair(r, e)
                }

                if (exercisesRes?.isSuccessful == true && exercisesRes.body()?.data != null) {
                    exercisesRes.body()?.data?.forEach { dto ->
                        exerciseCatalogById[dto.id] = dto
                    }
                }

                if (routineRes.isSuccessful && routineRes.body()?.data != null) {
                    val matched = routineRes.body()!!.data!!
                    currentRoutine = matched
                    bindRoutine(matched)
                } else if (currentRoutine == null) {
                    val errMsg = com.fittrack.app.util.ApiErrorParser.extractMessage(
                        routineRes,
                        "Không thể tải chi tiết lịch tập (${routineRes.code()})."
                    )
                    Toast.makeText(this@RoutineDetailActivity, errMsg, Toast.LENGTH_SHORT).show()
                    showEmptyRoutineState()
                }
            } catch (e: Exception) {
                if (currentRoutine == null) {
                    Toast.makeText(
                        this@RoutineDetailActivity,
                        "Lỗi kết nối máy chủ khi tải lịch tập.",
                        Toast.LENGTH_SHORT
                    ).show()
                    showEmptyRoutineState()
                }
            }
        }
    }

    private fun bindRoutine(routine: WorkoutRoutineDto) {
        binding.tvRoutineName.text = routine.title
        val isToday = isScheduledToday(routine.scheduleDays)
        val dayLabels = formatScheduleDays(routine.scheduleDays)
        if (isToday) {
            binding.tvRoutineTag.visibility = View.VISIBLE
            binding.tvRoutineTag.text = getString(R.string.routine_today_tag)
            binding.tvRoutineTag.setBackgroundColor(ContextCompat.getColor(this, R.color.error_bg))
            binding.tvRoutineTag.setTextColor(ContextCompat.getColor(this, R.color.error))
        } else if (dayLabels.isNotBlank()) {
            binding.tvRoutineTag.visibility = View.VISIBLE
            binding.tvRoutineTag.text = dayLabels
            binding.tvRoutineTag.setBackgroundColor(ContextCompat.getColor(this, R.color.primary_light))
            binding.tvRoutineTag.setTextColor(ContextCompat.getColor(this, R.color.primary))
        } else {
            binding.tvRoutineTag.visibility = View.GONE
        }

        val desc = routine.description?.trim().orEmpty()
        if (desc.isNotBlank()) {
            binding.llAiAdviceBox.visibility = View.VISIBLE
            binding.tvAiAdvice.text = desc
        } else {
            binding.llAiAdviceBox.visibility = View.GONE
        }

        val extracted = extractRoutineExercises(routine.routineData)
        currentExercises = extracted
        val isRestDay = (routine.routineData?.get("is_rest_day") as? Boolean) == true

        if (isRestDay && extracted.isEmpty()) {
            binding.tvRoutineStats.text = "Ngày nghỉ phục hồi${if (dayLabels.isNotBlank()) " • $dayLabels" else ""}"
            binding.llDynamicExercises.removeAllViews()
            binding.tvRoutineEmpty.visibility = View.VISIBLE
            binding.tvRoutineEmpty.text = "Đây là ngày nghỉ phục hồi cơ bắp theo kế hoạch của bạn."
            binding.btnStartWorkoutNow.isEnabled = false
            binding.btnStartWorkoutNow.alpha = 0.5f
            return
        }

        if (extracted.isEmpty()) {
            showEmptyRoutineState(dayLabels)
            return
        }

        val totalSets = extracted.sumOf { it.sets.size }
        val scheduleSuffix = if (dayLabels.isNotBlank()) " • $dayLabels" else ""
        binding.tvRoutineStats.text = "${extracted.size} bài tập • $totalSets hiệp$scheduleSuffix"
        binding.btnStartWorkoutNow.isEnabled = true
        binding.btnStartWorkoutNow.alpha = 1f
        binding.tvRoutineEmpty.visibility = View.GONE

        renderExerciseCards(extracted)
    }

    private fun showEmptyRoutineState(dayLabels: String = "") {
        currentExercises = emptyList()
        val suffix = if (dayLabels.isNotBlank()) " • $dayLabels" else ""
        binding.tvRoutineStats.text = "0 bài tập$suffix"
        binding.llDynamicExercises.removeAllViews()
        binding.tvRoutineEmpty.visibility = View.VISIBLE
        binding.tvRoutineEmpty.text =
            "Buổi tập này chưa có bài tập nào. Hãy nhấn nút ⋯ ở góc trên để thêm bài tập."
        binding.btnStartWorkoutNow.isEnabled = false
        binding.btnStartWorkoutNow.alpha = 0.5f
    }

    private fun renderExerciseCards(exercises: List<RoutineExerciseLocal>) {
        binding.llDynamicExercises.removeAllViews()
        binding.llDynamicExercises.visibility = View.VISIBLE

        exercises.forEachIndexed { index, ex ->
            if (index > 0) {
                binding.llDynamicExercises.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dpToPx(1))
                    setBackgroundColor(ContextCompat.getColor(this@RoutineDetailActivity, R.color.divider))
                })
            }

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(ContextCompat.getColor(this@RoutineDetailActivity, R.color.surface))
                val outValue = android.util.TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
                foreground = ContextCompat.getDrawable(this@RoutineDetailActivity, outValue.resourceId)
                val padH = dpToPx(16)
                val padV = dpToPx(12)
                setPadding(padH, padV, padH, padV)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                isClickable = true
                isFocusable = true
            }

            val iconView = ImageView(this).apply {
                val size = dpToPx(34)
                layoutParams = LinearLayout.LayoutParams(size, size)
                setBackgroundResource(R.drawable.bg_avatar_circle_border)
                val iconPad = dpToPx(7)
                setPadding(iconPad, iconPad, iconPad, iconPad)
                setImageResource(R.drawable.ic_dumbbell_solid)
                setColorFilter(ContextCompat.getColor(this@RoutineDetailActivity, R.color.primary))
            }

            val textContainer = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                lp.marginStart = dpToPx(12)
                lp.marginEnd = dpToPx(8)
                layoutParams = lp
            }

            val tvName = TextView(this).apply {
                text = ex.name
                textSize = 14f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@RoutineDetailActivity, R.color.text_dark))
            }

            val setSummary = buildSetSummaryText(ex)
            val tvMeta = TextView(this).apply {
                text = "${ex.targetMuscle.ifBlank { "Toàn thân" }} • $setSummary"
                textSize = 11.5f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(ContextCompat.getColor(this@RoutineDetailActivity, R.color.text_muted))
                setPadding(0, dpToPx(2), 0, 0)
            }

            textContainer.addView(tvName)
            textContainer.addView(tvMeta)

            val tvArrow = TextView(this).apply {
                text = "Chi tiết"
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@RoutineDetailActivity, R.color.primary))
                compoundDrawablePadding = dpToPx(4)
                setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_arrow_forward, 0)
            }

            card.addView(iconView)
            card.addView(textContainer)
            card.addView(tvArrow)

            card.setOnClickListener {
                val catalogDto = exerciseCatalogById[ex.exerciseId]
                val dto = catalogDto ?: ExerciseDto(
                    id = ex.exerciseId,
                    name = ex.name,
                    muscleGroup = ex.targetMuscle.takeIf { it.isNotBlank() },
                    targetMuscle = ex.targetMuscle.takeIf { it.isNotBlank() },
                    secondaryMuscles = null,
                    equipment = ex.equipment.takeIf { it.isNotBlank() },
                    category = null,
                    gifUrl = ex.gifUrl,
                    description = ex.note.takeIf { it.isNotBlank() }
                )
                ExerciseDetailBottomSheet.newInstance(dto, index)
                    .show(supportFragmentManager, "exercise_detail_$index")
            }

            binding.llDynamicExercises.addView(card)
        }
    }

    private fun buildSetSummaryText(ex: RoutineExerciseLocal): String {
        val count = ex.sets.size
        val firstWithValues = ex.sets.firstOrNull { (it.reps ?: 0) > 0 || (it.weightKg ?: 0f) > 0f }
        if (firstWithValues == null) {
            return "$count hiệp (chưa nhập mức tạ)"
        }
        val repText = firstWithValues.reps?.takeIf { it > 0 }?.let { "$it reps" } ?: ""
        val weightText = firstWithValues.weightKg?.takeIf { it > 0f }?.let { w ->
            if (w % 1f == 0f) "${w.toInt()} kg" else String.format(Locale.US, "%.1f kg", w)
        } ?: ""
        val detail = listOf(repText, weightText).filter { it.isNotBlank() }.joinToString(" × ")
        return if (detail.isNotBlank()) "$count hiệp ($detail)" else "$count hiệp"
    }

    private fun showActionsDialog() {
        FitTrackDialogHelper.showAnchoredPopupMenu(
            context = this,
            anchor = binding.btnShare,
            actions = listOf(
                "Đổi tên lịch tập" to { showRenameDialog() },
                "Chỉnh sửa lịch tập" to { openEditRoutine() },
                "Xóa lịch tập" to { showDeleteConfirmDialog() }
            ),
            destructiveIndices = setOf(2)
        )
    }

    private fun showDeleteConfirmDialog() {
        val routine = currentRoutine
        if (routine == null || routineId.isBlank()) {
            Toast.makeText(this, "Không thể xóa lịch tập chưa lưu trên máy chủ.", Toast.LENGTH_SHORT).show()
            return
        }

        FitTrackDialogHelper.showConfirmDialog(
            context = this,
            title = "Xác nhận xóa",
            message = "Bạn có chắc chắn muốn xóa lịch tập \"${routine.title}\" không?",
            positiveText = "Xóa",
            negativeText = "Hủy",
            isDestructive = true
        ) {
            deleteRoutineOnServer(routine)
        }
    }

    private fun deleteRoutineOnServer(routine: WorkoutRoutineDto) {
        lifecycleScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@RoutineDetailActivity).deleteRoutine(routine.id)
                }
                if (response.isSuccessful) {
                    val updated = sessionManager.getUserRoutinesList()
                        .filterNot { it.id == routine.id }
                    sessionManager.saveUserRoutines(updated)
                    Toast.makeText(
                        this@RoutineDetailActivity,
                        "Đã xóa \"${routine.title}\"",
                        Toast.LENGTH_SHORT
                    ).show()
                    setResult(Activity.RESULT_OK)
                    finish()
                } else {
                    Toast.makeText(
                        this@RoutineDetailActivity,
                        "Không thể xóa (${response.code()})",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                Toast.makeText(
                    this@RoutineDetailActivity,
                    "Lỗi kết nối mạng: ${e.message ?: "không xác định"}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun showRenameDialog() {
        val routine = currentRoutine
        if (routine == null || routineId.isBlank()) {
            Toast.makeText(this, "Không thể đổi tên lịch tập chưa lưu trên máy chủ.", Toast.LENGTH_SHORT).show()
            return
        }

        FitTrackDialogHelper.showInputDialog(
            context = this,
            title = "Đổi tên lịch tập",
            hint = "Nhập tên buổi tập mới",
            initialValue = routine.title,
            positiveText = "Lưu",
            negativeText = "Hủy"
        ) { rawTitle ->
            val newTitle = rawTitle.trim()
            if (newTitle.isBlank()) {
                Toast.makeText(this, "Tên lịch tập không được để trống.", Toast.LENGTH_SHORT).show()
            } else {
                renameRoutineOnServer(routine, newTitle)
            }
        }
    }

    private fun renameRoutineOnServer(routine: WorkoutRoutineDto, newTitle: String) {
        lifecycleScope.launch {
            try {
                val request = CreateRoutineRequest(
                    title = newTitle,
                    description = routine.description,
                    targetSplit = routine.targetSplit ?: "custom",
                    scheduleDays = routine.scheduleDays ?: emptyList(),
                    routineData = routine.routineData,
                    isActive = routine.isActive ?: true
                )
                val response = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@RoutineDetailActivity)
                        .updateRoutine(routine.id, request)
                }
                if (response.isSuccessful && response.body()?.data != null) {
                    val updated = response.body()?.data ?: routine.copy(title = newTitle)
                    currentRoutine = updated
                    binding.tvRoutineName.text = updated.title

                    val cached = sessionManager.getUserRoutinesList().toMutableList()
                    val idx = cached.indexOfFirst { it.id == updated.id }
                    if (idx >= 0) {
                        cached[idx] = updated
                        sessionManager.saveUserRoutines(cached)
                    }
                    setResult(Activity.RESULT_OK)
                    Toast.makeText(this@RoutineDetailActivity, "Đã đổi tên lịch tập.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(
                        this@RoutineDetailActivity,
                        "Lỗi máy chủ (${response.code()}): không thể đổi tên.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                Toast.makeText(
                    this@RoutineDetailActivity,
                    "Lỗi kết nối mạng: ${e.message ?: "không xác định"}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun openEditRoutine() {
        val routine = currentRoutine
        val intent = Intent(this, CreateRoutineActivity::class.java).apply {
            if (routine != null) {
                putExtra("ROUTINE_ID", routine.id)
                putExtra("ROUTINE_TITLE", routine.title)
                putExtra("ROUTINE_DESC", routine.description ?: "")
                putExtra("ROUTINE_DAYS_JSON", Gson().toJson(routine.scheduleDays ?: emptyList<String>()))
                putExtra("ROUTINE_EXERCISES_JSON", Gson().toJson(currentExercises))
                val isRest = (routine.routineData?.get("is_rest_day") as? Boolean) == true
                putExtra("ROUTINE_IS_REST_DAY", isRest)
            }
        }
        startActivity(intent)
    }

    private fun launchActiveWorkout(startIndex: Int) {
        val intent = Intent(this, ActiveWorkoutActivity::class.java).apply {
            putExtra("ROUTINE_ID", routineId)
            putExtra("ROUTINE_TITLE", binding.tvRoutineName.text.toString())
            putExtra("START_EXERCISE_INDEX", startIndex)
        }
        startActivity(intent)
    }

    private fun isScheduledToday(days: List<String>?): Boolean {
        if (days.isNullOrEmpty()) return false
        val cal = Calendar.getInstance()
        val isoToday = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
        val todayTokens = when (isoToday) {
            1 -> setOf("1", "mon", "monday", "t2")
            2 -> setOf("2", "tue", "tuesday", "t3")
            3 -> setOf("3", "wed", "wednesday", "t4")
            4 -> setOf("4", "thu", "thursday", "t5")
            5 -> setOf("5", "fri", "friday", "t6")
            6 -> setOf("6", "sat", "saturday", "t7")
            else -> setOf("7", "sun", "sunday", "cn")
        }
        return days.any { it.trim().lowercase(Locale.ROOT) in todayTokens }
    }

    private fun formatScheduleDays(days: List<String>?): String {
        if (days.isNullOrEmpty()) return ""
        return days.mapNotNull { raw ->
            when (raw.trim().lowercase(Locale.ROOT)) {
                "1", "mon", "monday", "t2" -> "Thứ 2"
                "2", "tue", "tuesday", "t3" -> "Thứ 3"
                "3", "wed", "wednesday", "t4" -> "Thứ 4"
                "4", "thu", "thursday", "t5" -> "Thứ 5"
                "5", "fri", "friday", "t6" -> "Thứ 6"
                "6", "sat", "saturday", "t7" -> "Thứ 7"
                "7", "sun", "sunday", "cn" -> "Chủ nhật"
                else -> null
            }
        }.distinct().joinToString(", ")
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()
}

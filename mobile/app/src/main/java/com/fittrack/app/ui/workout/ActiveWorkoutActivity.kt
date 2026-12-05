package com.fittrack.app.ui.workout

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.CountDownTimer
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.data.models.extractRoutineExercises
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityActiveWorkoutBinding
import com.fittrack.app.ui.modal.AiCalibrationModalActivity
import com.fittrack.app.ui.modal.WorkoutSummaryModalActivity
import com.fittrack.app.util.FitTrackDialogHelper
import com.fittrack.app.util.MotionHelper
import com.fittrack.app.util.RestAlarmPlayer
import com.fittrack.app.util.WindowInsetsHelper
import com.fittrack.app.util.WorkoutExerciseHelper
import com.fittrack.app.util.loadUrl
import com.google.gson.Gson

data class ActiveWorkoutSet(
    var setNum: Int,
    var weightKg: Float? = null,
    var reps: Int? = null,
    var isCompleted: Boolean = false,
    var exerciseId: String? = null
)

data class ActiveExerciseItem(
    val name: String,
    val target: String,
    val imageUrl: String,
    val steps: List<String>,
    val defaultSets: List<ActiveWorkoutSet>,
    val exerciseId: String? = null,
    val equipment: String = ""
)

class ActiveWorkoutActivity : BaseActivity() {

    private lateinit var binding: ActivityActiveWorkoutBinding
    private lateinit var session: SessionManager

    private var restTimeSeconds: Int = 60
    private var restTimer: CountDownTimer? = null
    private var isTimerRunning: Boolean = false
    private var isTimerPaused: Boolean = false
    private var isBetweenExerciseRestMode: Boolean = false
    private var remainingRestMs: Long = 0L
    private var totalRestRunMs: Long = 0L
    private val sessionStartMs: Long = System.currentTimeMillis()

    private var currentExerciseIndex = 0
    private var currentRoutineId: String? = null
    private var workoutExercises = mutableListOf<ActiveExerciseItem>()

    private val completedSetsHistory = mutableListOf<ActiveWorkoutSet>()
    private val setsList = mutableListOf<ActiveWorkoutSet>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityActiveWorkoutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        WindowInsetsHelper.applySystemInsets(
            this,
            binding.root,
            binding.layoutHeader,
            binding.layoutBottomActions,
            includeIme = true
        )

        session = SessionManager.getInstance(this)
        restTimeSeconds = session.defaultRestSeconds

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    confirmExit()
                }
            }
        )

        // Mark active workout session
        session.isWorkoutActive = true
        val routineId = intent.getStringExtra("ROUTINE_ID").orEmpty()
        currentRoutineId = routineId.takeIf { it.isNotBlank() }
        val routineTitle = intent.getStringExtra("ROUTINE_TITLE") ?: "Buổi tập hôm nay"
        session.activeWorkoutName = routineTitle

        // Load real exercises from routine cache or server routine data
        val savedRoutineExercises = if (routineId.isNotBlank()) {
            session.getRoutineExercises(routineId).ifEmpty {
                session.getUserRoutinesList()
                    .find { it.id == routineId }
                    ?.let { extractRoutineExercises(it.routineData) }
                    .orEmpty()
            }
        } else {
            emptyList()
        }
        if (savedRoutineExercises.isNotEmpty()) {
            workoutExercises = savedRoutineExercises.map { ex ->
                val sets = if (ex.sets.isNotEmpty()) {
                    ex.sets.mapIndexed { idx, s ->
                        ActiveWorkoutSet(idx + 1, s.weightKg, s.reps, false, ex.exerciseId)
                    }
                } else {
                    (1..ex.setsCount.coerceAtLeast(1)).map { idx ->
                        ActiveWorkoutSet(
                            idx,
                            ex.weightKg.takeIf { it > 0f },
                            ex.reps.takeIf { it > 0 },
                            false,
                            ex.exerciseId
                        )
                    }
                }
                ActiveExerciseItem(
                    name = ex.name,
                    target = ex.targetMuscle.ifBlank { "Cơ bắp toàn thân" },
                    imageUrl = ex.gifUrl?.takeIf { it.isNotBlank() }
                        ?: session.getCustomExerciseMediaPath(ex.exerciseId).orEmpty(),
                    steps = if (ex.instructions.isNotEmpty()) ex.instructions else listOf(
                        "Thực hiện bài tập với tư thế chuẩn, giữ vững trọng tâm cơ thể.",
                        "Hít thở đều đặn và kiểm soát chuyển động cơ bắp suốt hiệp tập."
                    ),
                    defaultSets = sets,
                    exerciseId = ex.exerciseId,
                    equipment = ex.equipment
                )
            }.toMutableList()
        }

        // Check if single custom exercise is passed
        val customName = intent.getStringExtra("EXERCISE_NAME")
        if (!customName.isNullOrBlank()) {
            val customExId = intent.getStringExtra("EXERCISE_ID")
            val customTarget = intent.getStringExtra("EXERCISE_TARGET") ?: "Cơ bắp toàn thân"
            val customEquipment = intent.getStringExtra("EXERCISE_EQUIPMENT").orEmpty()
            val customImg = intent.getStringExtra("EXERCISE_IMAGE").orEmpty().ifBlank {
                customExId?.let { session.getCustomExerciseMediaPath(it) }.orEmpty()
            }
            val customSteps = intent.getStringArrayListExtra("EXERCISE_STEPS") ?: arrayListOf()
            val singleItem = ActiveExerciseItem(
                name = customName,
                target = customTarget,
                imageUrl = customImg,
                steps = if (customSteps.isNotEmpty()) customSteps else listOf(
                    "Thực hiện bài tập với tư thế chuẩn, giữ vững trọng tâm cơ thể.",
                    "Hít thở đều đặn và kiểm soát chuyển động cơ bắp suốt hiệp tập."
                ),
                defaultSets = listOf(
                    ActiveWorkoutSet(1, null, null, false, customExId)
                ),
                exerciseId = customExId,
                equipment = customEquipment
            )
            workoutExercises = mutableListOf(singleItem)
            session.activeWorkoutName = customName
        }

        if (workoutExercises.isEmpty()) {
            session.isWorkoutActive = false
            Toast.makeText(this, "Chưa có bài tập nào trong buổi tập này.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // Determine starting exercise index
        val startIndex = intent.getIntExtra("START_EXERCISE_INDEX", 0)
        val validIndex = startIndex.coerceIn(0, workoutExercises.size - 1)
        loadExercise(validIndex)

        // Setup Rest Timer
        setupTimer()

        binding.btnAddSet.setOnClickListener {
            val last = setsList.lastOrNull()
            val nextWeight = last?.weightKg
            val nextReps = last?.reps
            val exId = workoutExercises.getOrNull(currentExerciseIndex)?.exerciseId
            setsList.add(ActiveWorkoutSet(setsList.size + 1, nextWeight, nextReps, false, exId))
            renderSets()
        }

        // Navigation & Quit actions
        binding.btnBack.setOnClickListener {
            confirmExit()
        }

        binding.btnQuit.setOnClickListener {
            confirmExit()
        }

        binding.btnAiCheckForm.setOnClickListener {
            startActivity(Intent(this, AiCalibrationModalActivity::class.java))
        }

        binding.btnNextExercise.setOnClickListener {
            handleNextExerciseClick()
        }
    }

    private fun loadExercise(index: Int) {
        currentExerciseIndex = index
        val ex = workoutExercises[index]

        val displayTitle = intent.getStringExtra("ROUTINE_TITLE") ?: intent.getStringExtra("EXERCISE_NAME") ?: "Buổi tập thể lực"
        binding.tvTitle.text = displayTitle
        binding.tvCurrentExerciseName.text = ex.name
        binding.tvTargetInfo.text = ex.target
        binding.tvExerciseStatus.text = "Bài tập ${index + 1}/${workoutExercises.size}"

        binding.ivActiveExerciseImage.loadUrl(ex.imageUrl, R.drawable.ic_dumbbell_solid)
        renderSteps(ex.steps)

        setsList.clear()
        ex.defaultSets.forEach { setsList.add(it.copy(exerciseId = it.exerciseId ?: ex.exerciseId)) }
        renderSets()

        if (index < workoutExercises.size - 1) {
            binding.btnNextExercise.text = "Chuyển sang bài tiếp theo"
        } else {
            binding.btnNextExercise.text = "Hoàn thành buổi tập"
        }
    }

    private fun handleNextExerciseClick() {
        val completedCount = setsList.count { it.isCompleted }
        if (completedCount == 0) {
            val message = if (currentExerciseIndex < workoutExercises.size - 1) {
                "Bạn chưa đánh dấu hoàn thành hiệp tập nào ở bài này. Bạn có chắc muốn chuyển sang bài tiếp theo không?"
            } else {
                "Bạn chưa đánh dấu hoàn thành hiệp tập nào. Bạn có chắc muốn hoàn thành buổi tập không?"
            }
            FitTrackDialogHelper.showConfirmDialog(
                context = this,
                title = "Chưa ghi nhận hiệp tập",
                message = message,
                positiveText = "Tiếp tục chuyển",
                negativeText = "Ở lại tập tiếp"
            ) {
                proceedToNextOrFinish()
            }
        } else {
            proceedToNextOrFinish()
        }
    }

    private fun proceedToNextOrFinish() {
        completedSetsHistory.addAll(setsList.filter { it.isCompleted })

        if (currentExerciseIndex < workoutExercises.size - 1) {
            loadExercise(currentExerciseIndex + 1)
            startRestTimer(session.defaultBetweenExerciseRestSeconds, isTransition = true)
        } else {
            finishWorkout()
        }
    }

    private fun setupTimer() {
        isBetweenExerciseRestMode = false
        updateTimerUiIdle()

        MotionHelper.attachPressScale(
            binding.btnEditRestDuration,
            binding.btnTriggerRest,
            binding.btnSkipRest,
            binding.btnStopRestAlarm,
            binding.btnExtendRest30,
            binding.btnNextExercise
        )

        binding.tvRestTimer.setOnClickListener {
            showRestDurationPicker()
        }

        binding.btnEditRestDuration.setOnClickListener {
            showRestDurationPicker()
        }

        binding.btnTriggerRest.setOnClickListener {
            dismissRestAlarmBanner()
            when {
                isTimerRunning -> pauseRestTimer()
                isTimerPaused && remainingRestMs > 0L -> resumeRestTimer()
                else -> {
                    val durationSec = if (isBetweenExerciseRestMode) {
                        session.defaultBetweenExerciseRestSeconds
                    } else {
                        restTimeSeconds
                    }
                    startRestTimer(durationSec, isTransition = isBetweenExerciseRestMode)
                }
            }
        }

        binding.btnSkipRest.setOnClickListener {
            stopRestTimer()
        }

        binding.btnStopRestAlarm.setOnClickListener {
            dismissRestAlarmBanner()
        }

        binding.btnExtendRest30.setOnClickListener {
            dismissRestAlarmBanner()
            startRestTimer(30, isTransition = isBetweenExerciseRestMode)
        }
    }

    private fun updateTimerUiIdle() {
        binding.tvRestModeLabel.text = if (isBetweenExerciseRestMode) "Nghỉ chuyển bài" else "Nghỉ giữa hiệp"
        val idleSec = if (isBetweenExerciseRestMode) session.defaultBetweenExerciseRestSeconds else restTimeSeconds
        updateTimerDisplay(idleSec)
        binding.pbRestCountdown.progress = 0
        binding.btnTriggerRest.text = "Bắt đầu nghỉ"
        binding.btnSkipRest.isEnabled = false
        binding.btnSkipRest.alpha = 0.5f
    }

    private fun showRestDurationPicker() {
        val secondsList = listOf(15, 30, 45, 60, 90, 120, 150, 180)
        val labels = secondsList.map { sec ->
            if (sec >= 60 && sec % 60 == 0) "$sec giây (${sec / 60} phút)" else "$sec giây"
        }
        val currentSec = if (isBetweenExerciseRestMode) session.defaultBetweenExerciseRestSeconds else restTimeSeconds
        val title = if (isBetweenExerciseRestMode) "Thời gian nghỉ chuyển bài" else "Thời gian nghỉ giữa hiệp"

        FitTrackDialogHelper.showSingleChoiceDialog(
            context = this,
            title = title,
            items = labels,
            selectedIndex = secondsList.indexOf(currentSec),
            closeText = "Đóng"
        ) { which ->
            val picked = secondsList[which]
            if (isBetweenExerciseRestMode) {
                session.defaultBetweenExerciseRestSeconds = picked
            } else {
                restTimeSeconds = picked
                session.defaultRestSeconds = picked
            }
            stopRestTimer()
        }
    }

    private fun updateTimerDisplay(totalSeconds: Int) {
        val m = totalSeconds / 60
        val s = totalSeconds % 60
        binding.tvRestTimer.text = String.format(java.util.Locale.US, "%02d:%02d", m, s)
    }

    private fun startRestTimer(seconds: Int, isTransition: Boolean = false) {
        restTimer?.cancel()
        restTimer = null
        dismissRestAlarmBanner()
        isBetweenExerciseRestMode = isTransition
        isTimerRunning = true
        isTimerPaused = false
        binding.tvRestModeLabel.text = if (isTransition) "Nghỉ chuyển bài" else "Nghỉ giữa hiệp"
        binding.btnTriggerRest.text = "Tạm dừng"
        binding.btnSkipRest.isEnabled = true
        binding.btnSkipRest.alpha = 1f

        val totalMs = (seconds * 1000L).coerceAtLeast(1000L)
        totalRestRunMs = totalMs
        remainingRestMs = totalMs
        binding.pbRestCountdown.progress = 1000
        runCountDown(totalMs)
    }

    private fun pauseRestTimer() {
        restTimer?.cancel()
        restTimer = null
        isTimerRunning = false
        isTimerPaused = true
        binding.btnTriggerRest.text = "Tiếp tục"
        binding.btnSkipRest.isEnabled = true
        binding.btnSkipRest.alpha = 1f
    }

    private fun resumeRestTimer() {
        val resumeMs = remainingRestMs.coerceAtLeast(1000L)
        isTimerRunning = true
        isTimerPaused = false
        binding.btnTriggerRest.text = "Tạm dừng"
        binding.btnSkipRest.isEnabled = true
        binding.btnSkipRest.alpha = 1f
        runCountDown(resumeMs)
    }

    private fun runCountDown(millisToRun: Long) {
        val denominator = totalRestRunMs.coerceAtLeast(millisToRun).toFloat()
        restTimer = object : CountDownTimer(millisToRun, 250) {
            override fun onTick(millisUntilFinished: Long) {
                remainingRestMs = millisUntilFinished
                val secLeft = ((millisUntilFinished + 999) / 1000).toInt()
                updateTimerDisplay(secLeft)
                val progress = ((millisUntilFinished.toFloat() / denominator) * 1000f).toInt().coerceIn(0, 1000)
                binding.pbRestCountdown.progress = progress
            }

            override fun onFinish() {
                isTimerRunning = false
                isTimerPaused = false
                remainingRestMs = 0L
                updateTimerUiIdle()
                showRestAlarmBanner()
                RestAlarmPlayer.startAlarm(this@ActiveWorkoutActivity) {
                    runOnUiThread { dismissRestAlarmBanner() }
                }
            }
        }.start()
    }

    private fun showRestAlarmBanner() {
        binding.cardRestAlarmBanner.visibility = View.VISIBLE
        if (MotionHelper.isMotionEnabled()) {
            binding.cardRestAlarmBanner.alpha = 0f
            binding.cardRestAlarmBanner.animate().alpha(1f).setDuration(180L).start()
            MotionHelper.pop(binding.ivAlarmRinging, 1.25f)
        }
    }

    private fun dismissRestAlarmBanner() {
        RestAlarmPlayer.stopAlarm()
        binding.cardRestAlarmBanner.visibility = View.GONE
    }

    private fun stopRestTimer() {
        restTimer?.cancel()
        restTimer = null
        isTimerRunning = false
        isTimerPaused = false
        remainingRestMs = 0L
        dismissRestAlarmBanner()
        updateTimerUiIdle()
    }

    private fun renderSets() {
        binding.llSetsContainer.removeAllViews()
        val currentEx = workoutExercises.getOrNull(currentExerciseIndex)
        val isBodyweight = WorkoutExerciseHelper.isBodyweightExercise(currentEx?.equipment, currentEx?.name)
        binding.tvColHeaderKg.visibility = if (isBodyweight) View.GONE else View.VISIBLE

        val padV = WindowInsetsHelper.dpToPx(this, 10f)
        val padH = WindowInsetsHelper.dpToPx(this, 8f)
        val rowMarginTop = WindowInsetsHelper.dpToPx(this, 8f)
        val setColWidth = WindowInsetsHelper.dpToPx(this, 44f)
        val doneBtnWidth = WindowInsetsHelper.dpToPx(this, 82f)
        val doneBtnHeight = WindowInsetsHelper.dpToPx(this, 36f)
        val checkSize = WindowInsetsHelper.dpToPx(this, 42f)

        setsList.forEach { setItem ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(padH, padV, padH, padV)
                background = ContextCompat.getDrawable(
                    this@ActiveWorkoutActivity,
                    if (setItem.isCompleted) R.drawable.bg_set_row_completed else R.drawable.bg_set_row_default
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = rowMarginTop
                }
            }

            val tvSetNum = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(setColWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
                gravity = Gravity.CENTER
                text = "${setItem.setNum}"
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(this@ActiveWorkoutActivity, R.color.text_dark))
            }

            val tvWeight = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                gravity = Gravity.CENTER
                minHeight = checkSize
                visibility = if (isBodyweight) View.GONE else View.VISIBLE
                val w = setItem.weightKg
                text = if (w != null) {
                    val formatted = if (w % 1f == 0f) "${w.toInt()}" else String.format(java.util.Locale.US, "%.1f", w)
                    "$formatted kg"
                } else {
                    "Nhập kg"
                }
                textSize = 14f
                setTextColor(
                    ContextCompat.getColor(
                        this@ActiveWorkoutActivity,
                        if (w != null) R.color.text_dark else R.color.text_muted
                    )
                )
                setOnClickListener {
                    promptEditWeight(setItem)
                }
            }

            val tvReps = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                gravity = Gravity.CENTER
                minHeight = checkSize
                val r = setItem.reps
                text = if (r != null) "$r reps" else "Nhập reps"
                textSize = 14f
                setTextColor(
                    ContextCompat.getColor(
                        this@ActiveWorkoutActivity,
                        if (r != null) R.color.text_dark else R.color.text_muted
                    )
                )
                setOnClickListener {
                    promptEditReps(setItem)
                }
            }

            val btnDone = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(doneBtnWidth, doneBtnHeight)
                gravity = Gravity.CENTER
                text = if (setItem.isCompleted) "✓ Xong" else "Xong"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                background = ContextCompat.getDrawable(
                    this@ActiveWorkoutActivity,
                    if (setItem.isCompleted) R.drawable.bg_primary_button else R.drawable.bg_tag_chip
                )
                setTextColor(
                    ContextCompat.getColor(
                        this@ActiveWorkoutActivity,
                        if (setItem.isCompleted) R.color.white else R.color.text_dark
                    )
                )
                contentDescription = "Hoàn thành hiệp ${setItem.setNum}"

                setOnClickListener { view ->
                    setItem.isCompleted = !setItem.isCompleted
                    if (setItem.isCompleted) {
                        startRestTimer(restTimeSeconds, isTransition = false)
                    }
                    renderSets()
                    MotionHelper.pop(view)
                }
            }

            row.addView(tvSetNum)
            if (!isBodyweight) row.addView(tvWeight)
            row.addView(tvReps)
            row.addView(btnDone)
            binding.llSetsContainer.addView(row)
        }
    }

    private fun promptEditWeight(setItem: ActiveWorkoutSet) {
        val current = setItem.weightKg?.let {
            if (it % 1f == 0f) it.toInt().toString() else it.toString()
        }.orEmpty()
        FitTrackDialogHelper.showInputDialog(
            context = this,
            title = "Mức tạ (kg) - Hiệp ${setItem.setNum}",
            hint = "Nhập kg (vd: 20)",
            initialValue = current,
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL,
            positiveText = "Lưu",
            negativeText = "Hủy"
        ) { rawInput ->
            val raw = rawInput.trim().replace(',', '.')
            setItem.weightKg = if (raw.isEmpty()) null else raw.toFloatOrNull()?.coerceAtLeast(0f) ?: setItem.weightKg
            renderSets()
        }
    }

    private fun promptEditReps(setItem: ActiveWorkoutSet) {
        val current = setItem.reps?.toString().orEmpty()
        FitTrackDialogHelper.showInputDialog(
            context = this,
            title = "Số lần lặp (reps) - Hiệp ${setItem.setNum}",
            hint = "Nhập reps (vd: 10)",
            initialValue = current,
            inputType = InputType.TYPE_CLASS_NUMBER,
            positiveText = "Lưu",
            negativeText = "Hủy"
        ) { rawInput ->
            val raw = rawInput.trim()
            setItem.reps = if (raw.isEmpty()) null else raw.toIntOrNull()?.coerceAtLeast(1) ?: setItem.reps
            renderSets()
        }
    }

    private fun renderSteps(steps: List<String>) {
        binding.llActiveInstructionsContainer.removeAllViews()
        val marginTopPx = WindowInsetsHelper.dpToPx(this, 10f)
        val badgeSizePx = WindowInsetsHelper.dpToPx(this, 24f)
        val badgeRightPx = WindowInsetsHelper.dpToPx(this, 10f)
        steps.forEachIndexed { index, stepText ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = marginTopPx
                }
            }

            val numBadge = TextView(this).apply {
                text = "${index + 1}"
                setTextColor(ContextCompat.getColor(this@ActiveWorkoutActivity, R.color.white))
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = ContextCompat.getDrawable(this@ActiveWorkoutActivity, R.drawable.bg_badge_level)
                layoutParams = LinearLayout.LayoutParams(badgeSizePx, badgeSizePx).apply {
                    rightMargin = badgeRightPx
                }
            }

            val stepTv = TextView(this).apply {
                text = stepText
                setTextColor(ContextCompat.getColor(this@ActiveWorkoutActivity, R.color.text_dark))
                textSize = 13.5f
                setLineSpacing(0f, 1.25f)
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            }

            row.addView(numBadge)
            row.addView(stepTv)
            binding.llActiveInstructionsContainer.addView(row)
        }
    }

    private fun confirmExit() {
        FitTrackDialogHelper.showConfirmDialog(
            context = this,
            title = "Dừng buổi tập?",
            message = "Bạn có chắc chắn muốn thoát buổi tập hiện tại? Tiến trình buổi tập sẽ bị hủy.",
            positiveText = "Thoát buổi tập",
            negativeText = "Tiếp tục tập",
            isDestructive = true
        ) {
            stopRestTimer()
            session.isWorkoutActive = false
            finish()
        }
    }

    private fun finishWorkout() {
        stopRestTimer()
        session.isWorkoutActive = false

        val totalVolumeKg = completedSetsHistory.sumOf { ((it.weightKg ?: 0f) * (it.reps ?: 0)).toDouble() }.toInt()
        val totalSetsCount = completedSetsHistory.size
        val elapsedSec = ((System.currentTimeMillis() - sessionStartMs) / 1000L).coerceIn(1L, 86400L).toInt()
        val elapsedMin = (elapsedSec / 60).coerceAtLeast(1)
        val workoutTitle = session.activeWorkoutName
        val formattedVol = String.format(java.util.Locale.US, "%,d", totalVolumeKg).replace(",", ".")
        val shareText = "Vừa hoàn thành $workoutTitle: $totalSetsCount hiệp, tổng khối lượng $formattedVol kg trong $elapsedMin phút!"

        val intent = Intent(this, WorkoutSummaryModalActivity::class.java).apply {
            putExtra("TOTAL_TIME", "$elapsedMin phút")
            putExtra("DURATION_SEC", elapsedSec)
            currentRoutineId?.let { putExtra("ROUTINE_ID", it) }
            putExtra("TOTAL_VOLUME", "$formattedVol kg")
            putExtra("TOTAL_SETS", "$totalSetsCount hiệp")
            putExtra("ROUTINE_TITLE", workoutTitle)
            putExtra("COMPLETED_SETS_JSON", Gson().toJson(completedSetsHistory))
            putExtra("SHARE_CONTENT", shareText)
        }
        startActivity(intent)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopRestTimer()
    }
}

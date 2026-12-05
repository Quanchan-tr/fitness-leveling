package com.fittrack.app.ui.modal

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.AddWorkoutSetRequest
import com.fittrack.app.data.models.CompleteWorkoutLogRequest
import com.fittrack.app.data.models.CreateWorkoutLogRequest
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityModalWorkoutSummaryBinding
import com.fittrack.app.ui.community.CommunityActivity
import com.fittrack.app.ui.workout.ActiveWorkoutSet
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class WorkoutSummaryModalActivity : BaseActivity() {

    private lateinit var binding: ActivityModalWorkoutSummaryBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityModalWorkoutSummaryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applyBottomSheetInsets(
            this,
            binding.rootContainer,
            binding.cardModal
        )
        com.fittrack.app.util.MotionHelper.attachPressScale(
            binding.btnShareCommunity,
            binding.btnCloseModal
        )

        setupListeners()
        bindSummaryData()
        syncWorkoutCompletion()
    }

    private fun bindSummaryData() {
        val totalTime = intent.getStringExtra("TOTAL_TIME") ?: "0 phút"
        val totalVolume = intent.getStringExtra("TOTAL_VOLUME") ?: "0 kg"
        val totalSets = intent.getStringExtra("TOTAL_SETS") ?: "0 hiệp"
        val workoutTitle = intent.getStringExtra("ROUTINE_TITLE") ?: "Buổi tập thể lực"

        val timeNum = Regex("\\d+").find(totalTime)?.value?.toIntOrNull() ?: 0
        val volNum = totalVolume.replace(".", "").replace(",", "")
            .let { Regex("\\d+").find(it)?.value?.toIntOrNull() } ?: 0
        val setsNum = Regex("\\d+").find(totalSets)?.value?.toIntOrNull() ?: 0

        com.fittrack.app.util.MotionHelper.animateCounter(binding.tvSummaryTime, timeNum, { "$it phút" }, 460L)
        com.fittrack.app.util.MotionHelper.animateCounter(
            binding.tvSummaryVolume,
            volNum,
            { String.format(Locale.US, "%,d kg", it).replace(",", ".") },
            600L
        )
        com.fittrack.app.util.MotionHelper.animateCounter(binding.tvSummaryForm, setsNum, { "$it hiệp" }, 460L)
        com.fittrack.app.util.MotionHelper.pop(binding.ivSummaryTrophy, 1.25f)

        SessionManager.getInstance(this).pushNotification(
            title = "Hoàn thành buổi tập",
            message = "$workoutTitle • $totalSets, $totalVolume trong $totalTime",
            category = "workout"
        )
    }

    private fun syncWorkoutCompletion() {
        val session = SessionManager.getInstance(this)
        if (!session.isLoggedIn) {
            Toast.makeText(this, "Vui lòng đăng nhập để lưu kết quả tập luyện", Toast.LENGTH_SHORT).show()
            return
        }

        val existingLogId = intent.getStringExtra("WORKOUT_LOG_ID")
        val routineId = intent.getStringExtra("ROUTINE_ID")?.takeIf { it.isNotBlank() }
        val durationSec = intent.getIntExtra("DURATION_SEC", -1).takeIf { it > 0 }
        val workoutTitle = intent.getStringExtra("ROUTINE_TITLE") ?: "Buổi tập luyện trên Mobile App"
        val setsJson = intent.getStringExtra("COMPLETED_SETS_JSON")
        val completedSets: List<ActiveWorkoutSet> = if (!setsJson.isNullOrBlank()) {
            try {
                val type = object : TypeToken<List<ActiveWorkoutSet>>() {}.type
                Gson().fromJson<List<ActiveWorkoutSet>>(setsJson, type).orEmpty()
            } catch (_: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
        val uuidRegex = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

        lifecycleScope.launch {
            try {
                val startXp = session.userXp
                val completionData = withContext(Dispatchers.IO) {
                    val api = ApiClient.getService(this@WorkoutSummaryModalActivity)
                    val logId = if (!existingLogId.isNullOrBlank()) {
                        existingLogId
                    } else {
                        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                        val createRes = api.createWorkoutLog(
                            idempotencyKey = UUID.randomUUID().toString(),
                            request = CreateWorkoutLogRequest(
                                logDate = today,
                                notes = workoutTitle,
                                routineId = routineId?.takeIf { uuidRegex.matches(it) },
                                durationSec = durationSec
                            )
                        )
                        if (createRes.isSuccessful) createRes.body()?.data?.id else null
                    }

                    if (!logId.isNullOrBlank()) {
                        var setSyncFailed = false
                        completedSets.forEach { set ->
                            val exId = set.exerciseId
                            val enteredReps = set.reps
                            if (!exId.isNullOrBlank() && uuidRegex.matches(exId) && enteredReps != null && enteredReps > 0) {
                                val setRes = api.addWorkoutSet(
                                    idempotencyKey = UUID.randomUUID().toString(),
                                    id = logId,
                                    request = AddWorkoutSetRequest(
                                        exerciseId = exId,
                                        setNumber = set.setNum.coerceAtLeast(1),
                                        reps = enteredReps,
                                        weightKg = (set.weightKg ?: 0f).toDouble().coerceAtLeast(0.0)
                                    )
                                )
                                if (!setRes.isSuccessful) {
                                    setSyncFailed = true
                                }
                            }
                        }
                        if (setSyncFailed) return@withContext null

                        val compRes = api.completeWorkoutLog(
                            id = logId,
                            request = CompleteWorkoutLogRequest(
                                routineId = routineId?.takeIf { uuidRegex.matches(it) },
                                durationSec = durationSec,
                                notes = workoutTitle
                            )
                        )
                        if (compRes.isSuccessful) compRes.body()?.data else null
                    } else {
                        null
                    }
                }

                if (completionData != null) {
                    val gam = completionData.gamification
                    val earnedXp = when {
                        gam != null && gam.xpEarned > 0 -> gam.xpEarned
                        gam != null && gam.xp > startXp -> gam.xp - startXp
                        (completionData.log?.totalXpEarned ?: 0) > 0 -> completionData.log!!.totalXpEarned
                        else -> 0
                    }
                    if (gam != null) {
                        session.userXp = gam.xp
                        session.userLevel = gam.level
                        session.userStreak = gam.currentStreak
                    }
                    val xpSuffix = if (earnedXp > 0) " +$earnedXp XP" else ""
                    Toast.makeText(
                        this@WorkoutSummaryModalActivity,
                        "✓ Đã lưu buổi tập!$xpSuffix",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        this@WorkoutSummaryModalActivity,
                        "Không thể xác nhận hoàn tất buổi tập với máy chủ",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (_: Exception) {
                Toast.makeText(
                    this@WorkoutSummaryModalActivity,
                    "Lỗi đồng bộ buổi tập. Vui lòng kiểm tra kết nối mạng.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun setupListeners() {
        binding.btnClose.setOnClickListener {
            finish()
        }

        binding.btnCloseModal.setOnClickListener {
            finish()
        }

        binding.rootContainer.setOnClickListener {
            finish()
        }

        binding.cardModal.setOnClickListener {
            // Prevent dismiss when tapping inside
        }

        binding.btnShareCommunity.setOnClickListener {
            Toast.makeText(this, getString(com.fittrack.app.R.string.toast_open_community), Toast.LENGTH_SHORT).show()
            val shareText = intent.getStringExtra("SHARE_CONTENT")
                ?: "Vừa hoàn thành buổi tập (${binding.tvSummaryForm.text}, ${binding.tvSummaryVolume.text}, ${binding.tvSummaryTime.text})!"
            startActivity(Intent(this, CommunityActivity::class.java).apply {
                putExtra("SHARE_CONTENT", shareText)
            })
            finish()
        }
    }
}

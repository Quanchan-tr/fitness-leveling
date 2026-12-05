package com.fittrack.app.ui.onboarding

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.GenerateAiPlanRequest
import com.fittrack.app.data.models.UpdateProfileRequest
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityOnboardingLoadingBinding
import com.fittrack.app.ui.BottomNavTab
import com.fittrack.app.ui.MainHubActivity
import com.fittrack.app.util.WindowInsetsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class OnboardingLoadingActivity : BaseActivity() {

    private lateinit var binding: ActivityOnboardingLoadingBinding
    private lateinit var session: SessionManager
    private var currentPercent = 0
    private var syncJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingLoadingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        WindowInsetsHelper.applySystemInsets(this, binding.root)

        session = SessionManager.getInstance(this)
        updateProgress(0, "Đang khởi tạo hồ sơ của bạn...")

        binding.btnRetryOnboarding.setOnClickListener {
            runOnboardingSync()
        }
        binding.btnSkipDashboard.setOnClickListener {
            navigateToDashboard()
        }

        runOnboardingSync()
    }

    private fun updateProgress(percent: Int, statusText: String) {
        currentPercent = percent.coerceIn(0, 100)
        binding.progressCircular.progress = currentPercent
        binding.tvProgressPercent.text = "$currentPercent%"
        binding.tvStatus.text = statusText
    }

    private suspend fun animateProgressTo(targetPercent: Int, statusText: String, stepDelayMs: Long = 18L) {
        val clamped = targetPercent.coerceIn(0, 100)
        binding.tvStatus.text = statusText
        if (clamped <= currentPercent) {
            updateProgress(clamped, statusText)
            return
        }
        for (p in (currentPercent + 1)..clamped) {
            updateProgress(p, statusText)
            delay(stepDelayMs)
        }
    }

    private fun runOnboardingSync() {
        syncJob?.cancel()
        binding.layoutErrorActions.visibility = View.GONE
        updateProgress(0, "Đang phân tích hồ sơ thể chất...")

        val normalizedGoal = OnboardingInputValidator.normalizeGoalForApi(session.obGoal)
        val normalizedEquipment = OnboardingInputValidator.normalizeEquipmentForApi(session.obEquipment)
        val exactWeightKg = OnboardingInputValidator.roundOneDecimal(session.obWeightKg)
        val exactHeightCm = OnboardingInputValidator.roundOneDecimal(session.obHeightCm)

        session.userGender = session.obGender
        session.userBirthDate = session.obBirthDate
        session.userWeightKg = exactWeightKg
        session.userHeightCm = exactHeightCm
        session.userGoal = normalizedGoal

        syncJob = lifecycleScope.launch {
            if (!session.isLoggedIn) {
                animateProgressTo(45, "Đang thiết lập hồ sơ mục tiêu...", 14L)
                animateProgressTo(99, "Đang hoàn tất thiết lập cá nhân...", 14L)
                updateProgress(100, "Thiết lập thành công! Chào mừng đến với FitTrack")
                delay(700L)
                navigateToDashboard()
                return@launch
            }

            try {
                val api = ApiClient.getService(this@OnboardingLoadingActivity)
                val workoutPreferences = mapOf(
                    "experience" to session.obExperience,
                    "days_per_week" to session.obFrequency,
                    "duration_minutes" to session.obWorkoutTime,
                    "equipment" to normalizedEquipment,
                    "focus_muscles" to listOf(session.obFocusMuscle)
                )

                val tickerJob = launch {
                    animateProgressTo(42, "Đang đồng bộ hồ sơ cá nhân lên máy chủ...", 26L)
                }

                val profileRes = withContext(Dispatchers.IO) {
                    api.updateProfile(
                        UpdateProfileRequest(
                            name = session.userName,
                            weightKg = exactWeightKg,
                            heightCm = exactHeightCm,
                            goal = normalizedGoal,
                            gender = session.obGender,
                            birthDate = session.obBirthDate,
                            workoutPreferences = workoutPreferences
                        )
                    )
                }
                tickerJob.cancel()

                if (!profileRes.isSuccessful) {
                    updateProgress(currentPercent.coerceAtLeast(15), "Không thể đồng bộ hồ sơ (${profileRes.code()}). Vui lòng thử lại.")
                    binding.layoutErrorActions.visibility = View.VISIBLE
                    return@launch
                }

                animateProgressTo(55, "Đang khởi tạo lịch tập đề xuất từ AI...", 16L)
                val aiTickerJob = launch {
                    animateProgressTo(95, "Đang hoàn thiện lịch tập phù hợp với bạn...", 28L)
                }
                try {
                    withContext(Dispatchers.IO) {
                        api.generateExercisePlan(
                            idempotencyKey = UUID.randomUUID().toString(),
                            request = GenerateAiPlanRequest(
                                goal = normalizedGoal,
                                splitType = "auto",
                                daysPerWeek = session.obFrequency,
                                durationMinutes = session.obWorkoutTime,
                                equipment = normalizedEquipment,
                                experience = session.obExperience,
                                focusMuscles = listOf(session.obFocusMuscle),
                                autoSave = true
                            )
                        )
                    }
                } catch (_: Exception) {
                    // Plan generation is optional during onboarding; profile saved cleanly
                }
                aiTickerJob.cancel()

                animateProgressTo(99, "Đang hoàn tất thiết lập...", 16L)
                updateProgress(100, "Thiết lập thành công! Sẵn sàng tập luyện")
                delay(700L)
                navigateToDashboard()
            } catch (e: Exception) {
                updateProgress(0, "Lỗi kết nối mạng: ${e.localizedMessage ?: "vui lòng thử lại"}")
                binding.layoutErrorActions.visibility = View.VISIBLE
            }
        }
    }

    private fun navigateToDashboard() {
        val intent = Intent(this, MainHubActivity::class.java).apply {
            putExtra(MainHubActivity.EXTRA_TAB, BottomNavTab.DASHBOARD.name)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}

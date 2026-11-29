package com.fittrack.app.ui.dashboard

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.RoutineExerciseLocal
import com.fittrack.app.data.models.WorkoutRoutineDto
import com.fittrack.app.data.models.extractRoutineExercises
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityDashboardBinding
import com.fittrack.app.ui.BottomNavTab
import com.fittrack.app.ui.admin.AdminDashboardActivity
import com.fittrack.app.ui.character.CharacterViewerActivity
import com.fittrack.app.ui.metrics.BodyMetricsActivity
import com.fittrack.app.ui.modal.DailyQuestsModalActivity
import com.fittrack.app.ui.modal.NotificationsBottomSheet
import com.fittrack.app.ui.modal.WardrobeModalActivity
import com.fittrack.app.ui.profile.UserProfileActivity
import com.fittrack.app.ui.routine.CreateRoutineActivity
import com.fittrack.app.ui.routine.RoutineDetailActivity
import com.fittrack.app.ui.setupBottomNav
import com.fittrack.app.ui.workout.ActiveWorkoutActivity
import com.fittrack.app.util.MotionHelper
import com.fittrack.app.util.WindowInsetsHelper
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DashboardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDashboardBinding
    private lateinit var session: SessionManager
    private var todayRoutineId: String = ""
    private var todayRoutineTitle: String = ""
    private var isAvatarWebViewReady = false
    private var pendingAvatarJs: String? = null

    private val wardrobeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val shirt = result.data?.getStringExtra("SELECTED_SHIRT_COLOR") ?: "#FF5722"
            val shorts = result.data?.getStringExtra("SELECTED_SHORTS_COLOR") ?: "#1E293B"
            val headband = result.data?.getStringExtra("SELECTED_HEADBAND_COLOR") ?: "none"
            val shoes = result.data?.getStringExtra("SELECTED_SHOE_COLOR") ?: "#FF5722"
            val hair = result.data?.getStringExtra("SELECTED_HAIR_COLOR") ?: "#2D1E18"
            val specialType = result.data?.getStringExtra("SELECTED_SPECIAL_TYPE") ?: "none"
            val specialColor = result.data?.getStringExtra("SELECTED_SPECIAL_COLOR") ?: ""
            binding.webview3dCharacter.evaluateJavascript(
                "setOutfit('$shirt', '$shorts', '$headband', '$shoes', '$hair', '$specialType', '$specialColor')",
                null
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.applySystemInsets(
            this,
            binding.root,
            binding.layoutHeader,
            binding.bottomNavigation.root
        )

        session = SessionManager.getInstance(this)

        setup3DCharacter()
        bindCachedUserData()
        renderEmptyTodayWorkout()
        setupInteractions()
        setupBottomNav()

        fetchFreshDataFromBackend()
    }

    override fun onResume() {
        super.onResume()
        bindCachedUserData()
        checkFloatingWorkoutBar()
        updateNotificationBadge()
        fetchFreshDataFromBackend()
    }

    private fun updateNotificationBadge() {
        val unread = session.unreadNotificationsCount()
        binding.viewNotificationDot.visibility = if (unread > 0) View.VISIBLE else View.GONE
    }

    private fun checkFloatingWorkoutBar() {
        if (session.isWorkoutActive) {
            binding.layoutFloatingWorkout.visibility = View.VISIBLE
            binding.tvFloatingWorkoutSubtitle.text = session.activeWorkoutName
        } else {
            binding.layoutFloatingWorkout.visibility = View.GONE
        }
    }

    private fun bindCachedUserData() {
        binding.tvUserName.text = session.userName
        binding.tvLevelBadge.text = "Cấp ${session.userLevel}"
        binding.tvStreakBadge.text = "Chuỗi ${session.userStreak} ngày"

        val currentXp = session.userXp
        val maxXp = maxOf(200, session.userLevel * 200)
        binding.tvXpProgress.text = "XP: $currentXp / $maxXp"
        binding.progressLevelXp.max = maxXp
        MotionHelper.animateProgress(binding.progressLevelXp, currentXp)

        binding.btnAdminConsole.visibility = if (session.isAdmin) View.VISIBLE else View.GONE

        updateNotificationBadge()
        bindHydration()
        bindNutritionEnergy()
    }

    private fun bindNutritionEnergy() {
        session.checkAndResetDailyNutrition()
        val cals = session.loggedCalories
        val targetCals = 2200
        binding.tvEnergyVal.text = "$cals kcal"
        binding.pbEnergy.max = targetCals
        MotionHelper.animateProgress(binding.pbEnergy, minOf(cals, targetCals))
    }

    private fun bindHydration() {
        val currentWater = session.waterLoggedMl
        val targetWater = 2500
        val waterLiters = currentWater / 1000f
        binding.tvWaterVal.text = String.format(Locale.US, "%.1fL / %.1fL", waterLiters, targetWater / 1000f)
        binding.pbWater.max = targetWater
        MotionHelper.animateProgress(binding.pbWater, minOf(currentWater, targetWater))
    }

    private fun renderTodayRoutine(routine: WorkoutRoutineDto, exercises: List<RoutineExerciseLocal>) {
        todayRoutineId = routine.id
        todayRoutineTitle = routine.title
        binding.tvWorkoutName.text = routine.title
        binding.tvStatusReady.text = getString(R.string.dashboard_status_ready)
        binding.tvStatusReady.setTextColor(ContextCompat.getColor(this, R.color.live_green))
        binding.btnEnterWorkoutNow.text = getString(R.string.dashboard_enter_workout_cta)

        binding.llTodayExercisesDynamic.removeAllViews()
        if (exercises.isEmpty()) {
            binding.tvTodayExercisesCount.text = "Chưa có bài tập"
            binding.tvTodayWorkoutDuration.text = "Nhấn để thêm bài"
            binding.tvTodayWorkoutEmpty.visibility = View.VISIBLE
            binding.tvTodayWorkoutEmpty.text = "Lịch tập này chưa có bài tập chi tiết. Nhấn để xem và chỉnh sửa."
            binding.llTodayExercisesDynamic.visibility = View.GONE
            return
        }

        binding.tvTodayWorkoutEmpty.visibility = View.GONE
        binding.llTodayExercisesDynamic.visibility = View.VISIBLE
        binding.tvTodayExercisesCount.text = "${exercises.size} bài tập"
        val estimatedMin = (exercises.size * 10).coerceIn(20, 90)
        binding.tvTodayWorkoutDuration.text = "~$estimatedMin phút"

        val preview = exercises.take(3)
        val topGap = WindowInsetsHelper.dpToPx(this, 8f)
        val tagPadH = WindowInsetsHelper.dpToPx(this, 8f)
        val tagPadV = WindowInsetsHelper.dpToPx(this, 3f)
        val textGap = WindowInsetsHelper.dpToPx(this, 10f)

        preview.forEachIndexed { idx, ex ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx > 0) topMargin = topGap
                }
            }

            val tag = TextView(this).apply {
                text = "Bài ${idx + 1}"
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(this@DashboardActivity, R.color.primary))
                background = ContextCompat.getDrawable(this@DashboardActivity, R.drawable.bg_tag_chip)
                setPadding(tagPadH, tagPadV, tagPadH, tagPadV)
            }

            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = textGap
                }
            }

            val title = TextView(this).apply {
                text = ex.name
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(this@DashboardActivity, R.color.text_dark))
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }

            val weightPart = if (ex.weightKg > 0f) " • ${ex.weightKg} kg" else ""
            val sub = TextView(this).apply {
                text = "${ex.setsCount} hiệp × ${ex.reps} reps$weightPart"
                textSize = 11.5f
                setTextColor(ContextCompat.getColor(this@DashboardActivity, R.color.text_slate))
            }

            col.addView(title)
            col.addView(sub)
            row.addView(tag)
            row.addView(col)
            binding.llTodayExercisesDynamic.addView(row)
        }

        if (exercises.size > 3) {
            val tvMore = TextView(this).apply {
                text = "+${exercises.size - 3} bài tập khác"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(this@DashboardActivity, R.color.primary))
                setPadding(0, topGap, 0, 0)
            }
            binding.llTodayExercisesDynamic.addView(tvMore)
        }
    }

    private fun renderEmptyTodayWorkout() {
        todayRoutineId = ""
        todayRoutineTitle = ""
        binding.tvWorkoutName.text = "Chưa có lịch tập hôm nay"
        binding.tvStatusReady.text = "Chưa xếp lịch"
        binding.tvStatusReady.setTextColor(ContextCompat.getColor(this, R.color.text_muted))
        binding.tvTodayExercisesCount.text = "0 bài tập"
        binding.tvTodayWorkoutDuration.text = "--"
        binding.llTodayExercisesDynamic.removeAllViews()
        binding.llTodayExercisesDynamic.visibility = View.GONE
        binding.tvTodayWorkoutEmpty.visibility = View.VISIBLE
        binding.tvTodayWorkoutEmpty.text = "Bạn chưa tạo lịch tập nào. Hãy tạo lịch tập đầu tiên để bắt đầu theo dõi buổi tập hôm nay."
        binding.btnEnterWorkoutNow.text = "Tạo lịch tập mới"
    }

    private fun fetchFreshDataFromBackend() {
        if (!session.isLoggedIn) return

        val apiService = ApiClient.getService(this)

        lifecycleScope.launch {
            // 1. Fetch User Profile and Gamification
            try {
                val profileRes = withContext(Dispatchers.IO) { apiService.getMe() }
                if (profileRes.isSuccessful && profileRes.body()?.data != null) {
                    val profile = profileRes.body()!!.data!!
                    val gamification = profile.gamification

                    val level = gamification?.level ?: session.userLevel
                    val xp = gamification?.xp ?: session.userXp
                    val streak = gamification?.currentStreak ?: session.userStreak

                    session.saveUserSession(
                        token = session.authToken.orEmpty(),
                        id = profile.id,
                        name = profile.name,
                        email = profile.email,
                        level = level,
                        xp = xp,
                        streak = streak,
                        role = profile.role
                    )

                    bindCachedUserData()
                }
            } catch (_: Exception) {
            }

            // 2. Fetch Active Workout Routines & Real Exercises
            try {
                val routinesRes = withContext(Dispatchers.IO) { apiService.getRoutines() }
                val routines = routinesRes.body()?.data.orEmpty()
                if (routinesRes.isSuccessful && routines.isNotEmpty()) {
                    val firstRoutine = routines.first()
                    var exercises = extractRoutineExercises(firstRoutine.routineData)
                    if (exercises.isEmpty()) {
                        exercises = session.getRoutineExercises(firstRoutine.id)
                    }
                    if (exercises.isEmpty()) {
                        val detailRes = try {
                            withContext(Dispatchers.IO) { apiService.getRoutineDetail(firstRoutine.id) }
                        } catch (_: Exception) {
                            null
                        }
                        val detailDto = detailRes?.body()?.data
                        if (detailRes?.isSuccessful == true && detailDto != null) {
                            exercises = extractRoutineExercises(detailDto.routineData)
                        }
                    }
                    if (exercises.isNotEmpty()) {
                        session.saveRoutineExercises(firstRoutine.id, exercises)
                    }
                    renderTodayRoutine(firstRoutine, exercises)
                } else if (routinesRes.isSuccessful) {
                    renderEmptyTodayWorkout()
                }
            } catch (_: Exception) {
            }

            // 3. Sync 3D Avatar Customization
            try {
                val avatarRes = withContext(Dispatchers.IO) { apiService.getAvatarConfig() }
                val data = avatarRes.body()?.data
                if (avatarRes.isSuccessful && data != null) {
                    val eq = data.equipped
                    val shirt = eq["TOP"]?.colorHex ?: "#FF5722"
                    val pants = eq["BOTTOM"]?.colorHex ?: "#1E293B"
                    val head = eq["HEADWEAR"]?.colorHex ?: "none"
                    val shoes = eq["SHOES"]?.colorHex ?: "#FF5722"
                    val hair = eq["HAIR"]?.colorHex ?: "#2D1E18"
                    val specialItem = eq["SPECIAL"]
                    val special = if (specialItem != null) {
                        if (specialItem.name.contains("Cánh", ignoreCase = true)) "wings" else "blink"
                    } else "none"
                    val specialColor = specialItem?.colorHex ?: ""

                    val js = "setOutfit('$shirt', '$pants', '$head', '$shoes', '$hair', '$special', '$specialColor')"
                    pendingAvatarJs = js
                    if (isAvatarWebViewReady) {
                        binding.webview3dCharacter.evaluateJavascript(js, null)
                    }
                }
            } catch (_: Exception) {
            }

            // 4. Fetch Nutrition Logs for Real Energy & Calo (Today only)
            try {
                val nutRes = withContext(Dispatchers.IO) { apiService.getNutritionLogs() }
                if (nutRes.isSuccessful && nutRes.body()?.data != null) {
                    val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val logs = nutRes.body()!!.data!!.filter {
                        it.logDate.isNullOrBlank() || it.logDate.startsWith(todayStr)
                    }
                    val totalCalories = logs.sumOf { it.calories }
                    session.loggedCalories = totalCalories
                    binding.tvEnergyVal.text = "$totalCalories kcal"
                    MotionHelper.animateProgress(binding.pbEnergy, minOf(totalCalories, binding.pbEnergy.max))
                }
            } catch (_: Exception) {}

            // 5. Fetch Body Metrics for Weight Trend Chart
            try {
                val metricsRes = withContext(Dispatchers.IO) { apiService.getBodyMetrics() }
                if (metricsRes.isSuccessful && metricsRes.body()?.data?.isNotEmpty() == true) {
                    val list = metricsRes.body()!!.data!!.reversed()
                    val points = list.map { Pair(it.logDate?.takeLast(5) ?: "Gần đây", it.weightKg.toFloat()) }
                    binding.chartWeightTrendHome.setData(points, unit = "kg")
                }
            } catch (_: Exception) {}
        }
    }

    private fun setup3DCharacter() {
        binding.webview3dCharacter.apply {
            setBackgroundColor(0)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    isAvatarWebViewReady = true
                    val js = pendingAvatarJs
                    if (js != null) {
                        evaluateJavascript(js, null)
                    } else {
                        evaluateJavascript("setSpecialEffect('none', '')", null)
                    }
                }
            }
            loadUrl("file:///android_asset/character3d.html")
        }
    }

    private fun setupInteractions() {
        MotionHelper.attachPressScale(
            binding.btnRotateAvatar,
            binding.btnOutfitAvatar,
            binding.btnExpandCharacter,
            binding.btnEnterWorkoutNow,
            binding.btnOpenDailyQuests,
            binding.btnAddWater250,
            binding.btnAddWater500
        )

        binding.ivHeaderAvatar.setOnClickListener {
            startActivity(Intent(this, UserProfileActivity::class.java))
        }

        binding.btnAdminConsole.setOnClickListener {
            startActivity(Intent(this, AdminDashboardActivity::class.java))
        }

        binding.btnRotateAvatar.setOnClickListener {
            binding.webview3dCharacter.evaluateJavascript("toggleAutoRotate()", null)
        }

        binding.flCharacterFrame.setOnClickListener {
            startActivity(Intent(this, CharacterViewerActivity::class.java))
        }

        binding.btnNotification.setOnClickListener {
            NotificationsBottomSheet.show(this) {
                updateNotificationBadge()
            }
        }

        binding.btnExpandCharacter.setOnClickListener {
            startActivity(Intent(this, CharacterViewerActivity::class.java))
        }

        binding.btnOutfitAvatar.setOnClickListener {
            wardrobeLauncher.launch(Intent(this, WardrobeModalActivity::class.java))
        }

        val openTodayRoutine = {
            if (todayRoutineId.isNotBlank()) {
                startActivity(Intent(this, RoutineDetailActivity::class.java).apply {
                    putExtra("ROUTINE_ID", todayRoutineId)
                    putExtra("ROUTINE_TITLE", todayRoutineTitle)
                })
            } else {
                startActivity(Intent(this, CreateRoutineActivity::class.java))
            }
        }

        binding.btnEnterWorkoutNow.setOnClickListener { openTodayRoutine() }
        binding.cardTodayWorkout.setOnClickListener { openTodayRoutine() }

        binding.btnOpenDailyQuests.setOnClickListener {
            startActivity(Intent(this, DailyQuestsModalActivity::class.java))
        }

        val openActiveWorkout = {
            startActivity(Intent(this, ActiveWorkoutActivity::class.java).apply {
                if (todayRoutineId.isNotBlank()) putExtra("ROUTINE_ID", todayRoutineId)
                if (todayRoutineTitle.isNotBlank()) putExtra("ROUTINE_TITLE", todayRoutineTitle)
            })
        }

        binding.layoutFloatingWorkout.setOnClickListener { openActiveWorkout() }
        binding.tvFloatingContinue.setOnClickListener { openActiveWorkout() }

        binding.btnCloseFloatingWorkout.setOnClickListener {
            session.isWorkoutActive = false
            binding.layoutFloatingWorkout.visibility = View.GONE
        }

        binding.cardWeightTrendHome.setOnClickListener {
            startActivity(Intent(this, BodyMetricsActivity::class.java).apply {
                putExtra("INITIAL_TAB", "METRICS")
            })
        }

        val handleWaterAdd: (Int, View) -> Unit = { ml, btnView ->
            val prev = session.waterLoggedMl
            val total = session.addWater(ml)
            MotionHelper.pop(btnView)
            bindHydration()
            if (prev < 2500 && total >= 2500) {
                session.pushNotification(
                    title = "Đạt mục tiêu nước hôm nay",
                    message = "Bạn đã uống đủ ${total} ml / 2.500 ml nước.",
                    category = "water"
                )
                updateNotificationBadge()
            }
            Snackbar.make(binding.root, "+${ml} ml nước • Tổng hôm nay: ${total} / 2.500 ml", Snackbar.LENGTH_SHORT).show()
        }

        binding.btnAddWater250.setOnClickListener { v -> handleWaterAdd(250, v) }
        binding.btnAddWater500.setOnClickListener { v -> handleWaterAdd(500, v) }
    }

    private fun setupBottomNav() {
        binding.bottomNavigation.setupBottomNav(this, BottomNavTab.DASHBOARD)
    }
}

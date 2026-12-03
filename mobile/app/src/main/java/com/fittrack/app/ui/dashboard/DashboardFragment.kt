package com.fittrack.app.ui.dashboard

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.RoutineExerciseLocal
import com.fittrack.app.data.models.WorkoutRoutineDto
import com.fittrack.app.data.models.extractRoutineExercises
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityDashboardBinding
import com.fittrack.app.ui.BottomNavTab
import com.fittrack.app.ui.MainHubActivity
import com.fittrack.app.ui.admin.AdminDashboardActivity
import com.fittrack.app.ui.character.CharacterViewerActivity
import com.fittrack.app.ui.modal.DailyQuestsModalActivity
import com.fittrack.app.ui.modal.NotificationsBottomSheet
import com.fittrack.app.ui.modal.WardrobeModalActivity
import com.fittrack.app.ui.routine.CreateRoutineActivity
import com.fittrack.app.ui.routine.RoutineDetailActivity
import com.fittrack.app.ui.workout.ActiveWorkoutActivity
import com.fittrack.app.util.AiScheduleHelper
import com.fittrack.app.util.AvatarOutfitBridge
import com.fittrack.app.util.GamificationProgressHelper
import com.fittrack.app.util.MotionHelper
import com.fittrack.app.util.NutritionCalculator
import com.fittrack.app.util.WindowInsetsHelper
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DashboardFragment : Fragment() {

    private var _binding: ActivityDashboardBinding? = null
    private val binding get() = _binding!!

    private lateinit var session: SessionManager
    private var todayRoutineId: String = ""
    private var todayRoutineTitle: String = ""
    private var isAvatarWebViewReady = false
    private var pendingAvatarJs: String? = null
    private var lastDashboardFetchAtMs = 0L

    private val wardrobeLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val outfitJson = result.data?.getStringExtra("AVATAR_OUTFIT_JSON")
            if (!outfitJson.isNullOrBlank()) {
                session.cachedAvatarOutfitJson = outfitJson
                val js = "window.applyModularOutfit && window.applyModularOutfit($outfitJson);"
                pendingAvatarJs = js
                if (isAvatarWebViewReady && _binding != null) {
                    binding.webview3dCharacter.evaluateJavascript(js, null)
                }
            } else {
                fetchFreshDataFromBackend()
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ActivityDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.bottomNavigation.root.visibility = View.GONE
        WindowInsetsHelper.applyTopHeaderInsets(binding.layoutHeader)

        session = SessionManager.getInstance(requireContext())

        setup3DCharacter()
        bindCachedUserData()
        renderEmptyTodayWorkout()
        setupInteractions()
        setupRefresh()

        fetchFreshDataFromBackend()
    }

    override fun onResume() {
        super.onResume()
        if (_binding == null || !isAdded) return
        bindCachedUserData()
        checkFloatingWorkoutBar()
        updateNotificationBadge()
        if (System.currentTimeMillis() - lastDashboardFetchAtMs > 20_000L) {
            fetchFreshDataFromBackend()
        }
    }

    override fun onDestroyView() {
        _binding?.webview3dCharacter?.destroy()
        isAvatarWebViewReady = false
        _binding = null
        super.onDestroyView()
    }

    private fun updateNotificationBadge() {
        val b = _binding ?: return
        val unread = session.unreadNotificationsCount()
        b.viewNotificationDot.visibility = if (unread > 0) View.VISIBLE else View.GONE
    }

    private fun checkFloatingWorkoutBar() {
        val b = _binding ?: return
        if (session.isWorkoutActive) {
            b.layoutFloatingWorkout.visibility = View.VISIBLE
            b.tvFloatingWorkoutSubtitle.text = session.activeWorkoutName
        } else {
            b.layoutFloatingWorkout.visibility = View.GONE
        }
    }

    private fun bindCachedUserData() {
        val b = _binding ?: return
        b.tvUserName.text = session.userName
        b.tvStreakBadge.text = "Chuỗi ${session.userStreak} ngày"

        val prog = GamificationProgressHelper.calculateProgress(
            totalXp = session.userXp,
            reportedLevel = session.userLevel
        )
        b.tvLevelBadge.text = "Cấp ${prog.level}"
        b.tvXpProgress.text = "XP: ${prog.totalXp} / ${prog.nextLevelXp}"
        b.progressLevelXp.max = prog.xpRequiredForLevel
        MotionHelper.animateProgress(b.progressLevelXp, prog.xpIntoLevel)

        b.btnAdminConsole.visibility = if (session.isAdmin) View.VISIBLE else View.GONE

        updateNotificationBadge()
        bindHydration()
        bindNutritionEnergy()
    }

    private fun bindNutritionEnergy() {
        val b = _binding ?: return
        session.checkAndResetDailyNutrition()
        val cals = session.loggedCalories
        val targets = NutritionCalculator.calculateDailyTargets(
            weightKg = session.userWeightKg.takeIf { it > 20.0 } ?: 65.0,
            heightCm = session.userHeightCm.takeIf { it > 80.0 } ?: 170.0,
            ageYears = NutritionCalculator.parseAgeYears(session.userBirthDate),
            gender = session.userGender.ifBlank { session.obGender },
            goal = session.userGoal
        )
        val targetCals = targets.calories.coerceAtLeast(1)
        b.tvEnergyVal.text = "$cals kcal"
        b.tvEnergyTarget.text = "Mục tiêu: ${String.format(Locale.US, "%,d", targetCals).replace(',', '.')} kcal"
        b.pbEnergy.max = targetCals
        MotionHelper.animateProgress(b.pbEnergy, minOf(cals, targetCals))
    }

    private fun bindHydration() {
        val b = _binding ?: return
        val currentWater = session.waterLoggedMl
        val targetWater = 2500
        val waterLiters = currentWater / 1000f
        b.tvWaterVal.text = String.format(Locale.US, "%.1fL / %.1fL", waterLiters, targetWater / 1000f)
        b.pbWater.max = targetWater
        MotionHelper.animateProgress(b.pbWater, minOf(currentWater, targetWater))
    }

    private fun renderTodayRoutine(routine: WorkoutRoutineDto, exercises: List<RoutineExerciseLocal>) {
        val b = _binding ?: return
        val ctx = context ?: return
        todayRoutineId = routine.id
        todayRoutineTitle = routine.title
        b.tvWorkoutName.text = routine.title
        b.tvStatusReady.visibility = View.VISIBLE
        b.tvStatusReady.text = getString(R.string.dashboard_status_ready)
        b.tvStatusReady.setTextColor(ContextCompat.getColor(ctx, R.color.live_green))
        b.llTodayWorkoutMeta.visibility = View.VISIBLE
        b.dividerTodayWorkout.visibility = View.VISIBLE
        b.btnEnterWorkoutNow.text = getString(R.string.dashboard_enter_workout_cta)

        b.llTodayExercisesDynamic.removeAllViews()
        if (exercises.isEmpty()) {
            b.tvTodayExercisesCount.text = "Chưa có bài tập"
            b.tvTodayWorkoutDuration.text = "Nhấn để thêm bài"
            b.tvTodayWorkoutEmpty.visibility = View.VISIBLE
            b.tvTodayWorkoutEmpty.text = "Lịch tập này chưa có bài tập chi tiết. Nhấn để xem và chỉnh sửa."
            b.llTodayExercisesDynamic.visibility = View.GONE
            return
        }

        b.tvTodayWorkoutEmpty.visibility = View.GONE
        b.llTodayExercisesDynamic.visibility = View.VISIBLE
        b.tvTodayExercisesCount.text = "${exercises.size} bài tập"
        val estimatedMin = (exercises.size * 10).coerceIn(20, 90)
        b.tvTodayWorkoutDuration.text = "~$estimatedMin phút"

        val preview = exercises.take(3)
        val topGap = WindowInsetsHelper.dpToPx(ctx, 8f)
        val tagPadH = WindowInsetsHelper.dpToPx(ctx, 8f)
        val tagPadV = WindowInsetsHelper.dpToPx(ctx, 3f)
        val textGap = WindowInsetsHelper.dpToPx(ctx, 10f)

        preview.forEachIndexed { idx, ex ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx > 0) topMargin = topGap
                }
            }

            val tag = TextView(ctx).apply {
                text = "Bài ${idx + 1}"
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(ctx, R.color.primary))
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_tag_chip)
                setPadding(tagPadH, tagPadV, tagPadH, tagPadV)
            }

            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = textGap
                }
            }

            val title = TextView(ctx).apply {
                text = ex.name
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }

            val weightPart = if (ex.weightKg > 0f) " • ${ex.weightKg} kg" else ""
            val sub = TextView(ctx).apply {
                text = "${ex.setsCount} hiệp × ${ex.reps} reps$weightPart"
                textSize = 11.5f
                setTextColor(ContextCompat.getColor(ctx, R.color.text_slate))
            }

            col.addView(title)
            col.addView(sub)
            row.addView(tag)
            row.addView(col)
            b.llTodayExercisesDynamic.addView(row)
        }

        if (exercises.size > 3) {
            val tvMore = TextView(ctx).apply {
                text = "+${exercises.size - 3} bài tập khác"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(ctx, R.color.primary))
                setPadding(0, topGap, 0, 0)
            }
            b.llTodayExercisesDynamic.addView(tvMore)
        }
    }

    private fun renderEmptyTodayWorkout() {
        val b = _binding ?: return
        todayRoutineId = ""
        todayRoutineTitle = ""
        b.tvWorkoutName.text = "Chưa có buổi tập hôm nay"
        b.tvStatusReady.visibility = View.GONE
        b.llTodayWorkoutMeta.visibility = View.GONE
        b.dividerTodayWorkout.visibility = View.GONE
        b.llTodayExercisesDynamic.removeAllViews()
        b.llTodayExercisesDynamic.visibility = View.GONE
        b.tvTodayWorkoutEmpty.visibility = View.GONE
        b.btnEnterWorkoutNow.text = "Tạo lịch mới"
    }

    private fun fetchFreshDataFromBackend() {
        val b = _binding ?: return
        if (!session.isLoggedIn) {
            b.swipeRefreshDashboard.isRefreshing = false
            return
        }

        lastDashboardFetchAtMs = System.currentTimeMillis()
        val apiService = ApiClient.getService(requireContext())

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val profileRes = withContext(Dispatchers.IO) { apiService.getMe() }
                if (!isAdded || _binding == null) return@launch
                if (profileRes.isSuccessful && profileRes.body()?.data != null) {
                    val profile = profileRes.body()!!.data!!
                    session.hydrateFromUserProfile(profile)
                    bindCachedUserData()
                }
            } catch (_: Exception) {
            }

            try {
                val routinesRes = withContext(Dispatchers.IO) { apiService.getRoutines() }
                if (!isAdded || _binding == null) return@launch
                val routines = routinesRes.body()?.data.orEmpty()
                if (routinesRes.isSuccessful) {
                    session.saveUserRoutines(routines)
                    val todayServerDay = when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
                        Calendar.MONDAY -> "monday"
                        Calendar.TUESDAY -> "tuesday"
                        Calendar.WEDNESDAY -> "wednesday"
                        Calendar.THURSDAY -> "thursday"
                        Calendar.FRIDAY -> "friday"
                        Calendar.SATURDAY -> "saturday"
                        else -> "sunday"
                    }
                    val todaysNonRest = routines.firstOrNull { routine ->
                        val isRest = (routine.routineData?.get("is_rest_day") as? Boolean) == true
                        val days = routine.scheduleDays.orEmpty().mapNotNull {
                            AiScheduleHelper.normalizeToServerDay(it)
                        }
                        !isRest && todayServerDay in days
                    }

                    if (todaysNonRest != null) {
                        var exercises = extractRoutineExercises(todaysNonRest.routineData)
                        if (exercises.isEmpty()) {
                            exercises = session.getRoutineExercises(todaysNonRest.id)
                        }
                        if (exercises.isEmpty()) {
                            val detailRes = try {
                                withContext(Dispatchers.IO) { apiService.getRoutineDetail(todaysNonRest.id) }
                            } catch (_: Exception) {
                                null
                            }
                            if (!isAdded || _binding == null) return@launch
                            val detailDto = detailRes?.body()?.data
                            if (detailRes?.isSuccessful == true && detailDto != null) {
                                exercises = extractRoutineExercises(detailDto.routineData)
                            }
                        }
                        if (exercises.isNotEmpty()) {
                            session.saveRoutineExercises(todaysNonRest.id, exercises)
                        }
                        renderTodayRoutine(todaysNonRest, exercises)
                    } else {
                        renderEmptyTodayWorkout()
                    }
                }
            } catch (_: Exception) {
            }

            try {
                val avatarRes = withContext(Dispatchers.IO) { apiService.getAvatarConfig() }
                if (!isAdded || _binding == null) return@launch
                val data = avatarRes.body()?.data
                if (avatarRes.isSuccessful && data != null) {
                    val payload = AvatarOutfitBridge.buildModularOutfitPayload(data)
                    session.cachedAvatarOutfitJson = com.google.gson.Gson().toJson(payload)
                    val js = AvatarOutfitBridge.toJsCall(data)
                    pendingAvatarJs = js
                    if (isAvatarWebViewReady) {
                        binding.webview3dCharacter.evaluateJavascript(js, null)
                    }
                }
            } catch (_: Exception) {
            }

            try {
                val nutRes = withContext(Dispatchers.IO) { apiService.getNutritionLogs() }
                if (!isAdded || _binding == null) return@launch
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
            } catch (_: Exception) {
            }

            try {
                val metricsRes = withContext(Dispatchers.IO) { apiService.getBodyMetrics() }
                if (!isAdded || _binding == null) return@launch
                if (metricsRes.isSuccessful && metricsRes.body()?.data?.isNotEmpty() == true) {
                    val list = metricsRes.body()!!.data!!.reversed()
                    val points = list.map { Pair(it.logDate?.takeLast(5) ?: "Gần đây", it.weightKg.toFloat()) }
                    binding.chartWeightTrendHome.setData(points, unit = "kg")
                }
            } catch (_: Exception) {
            }

            _binding?.swipeRefreshDashboard?.isRefreshing = false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setup3DCharacter() {
        binding.webview3dCharacter.apply {
            setBackgroundColor(0)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                false
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    isAvatarWebViewReady = true
                    val cachedJson = session.cachedAvatarOutfitJson
                    val js = pendingAvatarJs ?: if (!cachedJson.isNullOrBlank()) {
                        "window.applyModularOutfit && window.applyModularOutfit($cachedJson);"
                    } else null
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
            (activity as? MainHubActivity)?.navigateToTab(BottomNavTab.PROFILE)
        }

        binding.btnAdminConsole.setOnClickListener {
            startActivity(Intent(requireContext(), AdminDashboardActivity::class.java))
        }

        binding.btnRotateAvatar.setOnClickListener {
            binding.webview3dCharacter.evaluateJavascript("toggleAutoRotate()", null)
        }

        binding.flCharacterFrame.setOnClickListener {
            startActivity(Intent(requireContext(), CharacterViewerActivity::class.java))
        }

        binding.btnNotification.setOnClickListener {
            val host = activity as? AppCompatActivity ?: return@setOnClickListener
            NotificationsBottomSheet.show(host) {
                updateNotificationBadge()
            }
        }

        binding.btnExpandCharacter.setOnClickListener {
            startActivity(Intent(requireContext(), CharacterViewerActivity::class.java))
        }

        binding.btnOutfitAvatar.setOnClickListener {
            wardrobeLauncher.launch(Intent(requireContext(), WardrobeModalActivity::class.java))
        }

        val openTodayRoutine = {
            if (todayRoutineId.isNotBlank()) {
                startActivity(Intent(requireContext(), RoutineDetailActivity::class.java).apply {
                    putExtra("ROUTINE_ID", todayRoutineId)
                    putExtra("ROUTINE_TITLE", todayRoutineTitle)
                })
            } else {
                startActivity(Intent(requireContext(), CreateRoutineActivity::class.java))
            }
        }

        binding.btnEnterWorkoutNow.setOnClickListener { openTodayRoutine() }
        binding.cardTodayWorkout.setOnClickListener { openTodayRoutine() }

        binding.btnOpenDailyQuests.setOnClickListener {
            startActivity(Intent(requireContext(), DailyQuestsModalActivity::class.java))
        }

        val openActiveWorkout = {
            startActivity(Intent(requireContext(), ActiveWorkoutActivity::class.java).apply {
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
            (activity as? MainHubActivity)?.navigateToTab(
                BottomNavTab.METRICS,
                subTab = "BODY_METRICS"
            )
        }

        val handleWaterAdd: (Int, View) -> Unit = { ml, btnView ->
            val prev = session.waterLoggedMl
            val total = session.addWater(ml)
            MotionHelper.pop(btnView)
            bindHydration()
            if (prev < 2500 && total >= 2500) {
                session.pushNotification(
                    title = "Đạt mục tiêu nước hôm nay",
                    message = "Bạn đã uống đủ $total ml / 2.500 ml nước.",
                    category = "water"
                )
                updateNotificationBadge()
            }
            Snackbar.make(binding.root, "+${ml} ml nước • Tổng hôm nay: $total / 2.500 ml", Snackbar.LENGTH_SHORT).show()
        }

        binding.btnAddWater250.setOnClickListener { v -> handleWaterAdd(250, v) }
        binding.btnAddWater500.setOnClickListener { v -> handleWaterAdd(500, v) }
    }

    private fun setupRefresh() {
        binding.swipeRefreshDashboard.setColorSchemeResources(R.color.primary)
        binding.swipeRefreshDashboard.setOnRefreshListener {
            if (session.isLoggedIn) {
                lastDashboardFetchAtMs = 0L
                fetchFreshDataFromBackend()
            } else {
                binding.swipeRefreshDashboard.isRefreshing = false
            }
        }
    }
}

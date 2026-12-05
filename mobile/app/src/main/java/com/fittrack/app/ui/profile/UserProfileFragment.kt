package com.fittrack.app.ui.profile

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.CommunityPostDto
import com.fittrack.app.data.models.WorkoutLogDto
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityUserProfileBinding
import com.fittrack.app.ui.BottomNavTab
import com.fittrack.app.ui.MainHubActivity
import com.fittrack.app.ui.admin.AdminDashboardActivity
import com.fittrack.app.ui.settings.SettingsActivity
import com.fittrack.app.util.GamificationProgressHelper
import com.fittrack.app.util.WindowInsetsHelper
import com.fittrack.app.util.loadAvatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class UserProfileFragment : Fragment() {

    private var _binding: ActivityUserProfileBinding? = null
    private val binding get() = _binding!!

    private lateinit var session: SessionManager

    private var durationBars: List<Pair<String, Float>> = emptyList()
    private var repsBars: List<Pair<String, Float>> = emptyList()
    private var volumeBars: List<Pair<String, Float>> = emptyList()
    private var selectedChartMode = 0

    private var userPosts: List<CommunityPostDto> = emptyList()
    private var visiblePostCount = 3
    private var lastProfileSyncAtMs = 0L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = ActivityUserProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.bottomNavigation.root.visibility = View.GONE
        WindowInsetsHelper.applyTopHeaderInsets(binding.layoutHeader)

        session = SessionManager.getInstance(requireContext())

        bindUserData()
        setupInteractions()
        setupChartTabs()
        setupLoadMorePosts()
        setupRefresh()

        refreshAllProfileData()
    }

    override fun onResume() {
        super.onResume()
        if (_binding == null || !isAdded) return
        bindUserData()
        if (System.currentTimeMillis() - lastProfileSyncAtMs > 20_000L) {
            refreshAllProfileData()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun refreshAllProfileData() {
        lastProfileSyncAtMs = System.currentTimeMillis()
        fetchFreshProfile()
        fetchWorkoutStats()
        fetchUserPosts()
    }

    private fun bindUserData() {
        val b = _binding ?: return
        val prog = GamificationProgressHelper.calculateProgress(
            totalXp = session.userXp,
            reportedLevel = session.userLevel
        )
        b.tvProfileName.text = session.userName
        b.ivAvatar.loadAvatar(session.userAvatarUrl)
        b.btnBadgesLinkLv.text = "Cấp ${prog.level}"
        b.btnBadgesLinkStreak.text = "Chuỗi ${session.userStreak} ngày"
        b.tvPostsCounter.text = "${userPosts.size} bài viết"
        b.tvWorkoutsCount.text = session.userTotalWorkouts.toString()
        b.tvFollowersCount.text = session.userFollowersCount.toString()
        b.tvFollowingCount.text = session.userFollowingCount.toString()
        b.cardAdminConsole.visibility = if (session.isAdmin) View.VISIBLE else View.GONE

        b.tvProfileGoalBadge.text = when (session.userGoal.lowercase(Locale.US)) {
            "lose_weight", "fat_loss", "lose_fat" -> "Giảm mỡ"
            "gain_muscle", "muscle_gain", "build_muscle" -> "Tăng cơ"
            "endurance" -> "Sức bền"
            else -> "Duy trì"
        }

        val hCm = session.userHeightCm
        val wKg = session.userWeightKg
        b.tvStatHeight.text = if (hCm > 0.0) {
            if (hCm % 1.0 == 0.0) String.format(Locale.US, "%.0f cm", hCm)
            else String.format(Locale.US, "%.1f cm", hCm)
        } else {
            "-- cm"
        }
        b.tvStatWeight.text = if (wKg > 0.0) String.format(Locale.US, "%.1f kg", wKg) else "-- kg"
        if (hCm > 50.0 && wKg > 10.0) {
            val hM = hCm / 100.0
            val bmi = wKg / (hM * hM)
            val label = when {
                bmi < 18.5 -> "Thiếu cân"
                bmi < 25.0 -> "Chuẩn"
                bmi < 30.0 -> "Thừa cân"
                else -> "Béo phì"
            }
            b.tvStatBmi.text = String.format(Locale.US, "%.1f (%s)", bmi, label)
        } else {
            b.tvStatBmi.text = "--"
        }
    }

    private fun fetchFreshProfile() {
        val ctx = context ?: return
        if (!session.isLoggedIn) {
            _binding?.swipeRefreshProfile?.isRefreshing = false
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    ApiClient.getService(ctx).getMe()
                }
                if (!isAdded || _binding == null) return@launch
                if (response.isSuccessful && response.body()?.data != null) {
                    session.hydrateFromUserProfile(response.body()!!.data!!)
                    bindUserData()
                } else {
                    Toast.makeText(ctx, "Không thể tải hồ sơ (${response.code()})", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                if (isAdded) Toast.makeText(ctx, "Lỗi kết nối máy chủ. Vui lòng thử lại.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun fetchWorkoutStats() {
        val ctx = context ?: return
        if (!session.isLoggedIn) {
            _binding?.swipeRefreshProfile?.isRefreshing = false
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val api = ApiClient.getService(ctx)
                val (statsRes, logsRes) = withContext(Dispatchers.IO) {
                    val s = runCatching { api.getAuthStats() }.getOrNull()
                    val l = api.getWorkoutLogs(100)
                    Pair(s, l)
                }
                if (!isAdded || _binding == null) return@launch

                val authStats = if (statsRes?.isSuccessful == true) statsRes.body()?.data else null
                val logs = if (logsRes.isSuccessful && logsRes.body()?.data != null) logsRes.body()!!.data!! else emptyList()

                if (authStats != null) {
                    session.userFollowersCount = authStats.socialStats.followersCount
                    session.userFollowingCount = authStats.socialStats.followingCount
                    session.userTotalWorkouts = authStats.workoutStats.totalWorkouts
                    binding.tvFollowersCount.text = authStats.socialStats.followersCount.toString()
                    binding.tvFollowingCount.text = authStats.socialStats.followingCount.toString()
                    binding.tvWorkoutsCount.text = authStats.workoutStats.totalWorkouts.toString()
                    binding.tvPostsCounter.text = "${authStats.socialStats.postsCount} bài viết"

                    val weekly = authStats.weeklyBreakdown
                    durationBars = weekly.map { Pair(it.weekStart.takeLast(5), it.totalDurationMin.toFloat()) }
                    repsBars = weekly.map { Pair(it.weekStart.takeLast(5), it.totalReps.toFloat()) }
                    volumeBars = weekly.map { Pair(it.weekStart.takeLast(5), it.totalVolumeKg.toFloat()) }

                    val avgPerWeek = if (weekly.isNotEmpty()) {
                        String.format(Locale.US, "%.1f", authStats.workoutStats.totalWorkouts.toDouble() / weekly.size)
                    } else {
                        "0"
                    }
                    binding.badgeChartWeeks.text = if (weekly.isNotEmpty()) "${weekly.size} tuần" else "Theo tuần"
                    binding.tvStatFrequency.text = "$avgPerWeek buổi/tuần"
                    binding.tvStatVolume.text = String.format(Locale.US, "%,.0f kg", authStats.workoutStats.totalVolumeKg)
                    binding.tvStatReps.text = String.format(Locale.US, "%,d reps", authStats.workoutStats.totalReps)
                    binding.tvChartSubtitle.text = if (authStats.workoutStats.totalWorkouts > 0) {
                        "Tổng hợp từ ${authStats.workoutStats.totalWorkouts} buổi tập thực tế"
                    } else {
                        "Chưa có lịch sử tập luyện"
                    }
                    binding.tvRecentLogsBadge.text = "${authStats.workoutStats.totalWorkouts} buổi"

                    renderRecentLogs(logs)
                    refreshChartDisplay()
                    return@launch
                }

                if (logsRes.isSuccessful && logsRes.body()?.data != null) {
                    session.userTotalWorkouts = logs.size
                    binding.tvWorkoutsCount.text = logs.size.toString()

                    if (logs.isEmpty()) {
                        durationBars = emptyList()
                        repsBars = emptyList()
                        volumeBars = emptyList()
                        binding.badgeChartWeeks.text = "Theo tuần"
                        binding.tvStatFrequency.text = "0 buổi/tuần"
                        binding.tvStatVolume.text = "0 kg"
                        binding.tvStatReps.text = "0 reps"
                        binding.tvChartSubtitle.text = "Chưa có lịch sử tập luyện"
                        binding.tvRecentLogsBadge.text = "0 buổi"
                        renderRecentLogs(emptyList())
                        refreshChartDisplay()
                        return@launch
                    }

                    val now = System.currentTimeMillis()
                    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                    val shortSdf = SimpleDateFormat("dd/MM", Locale.US)

                    val weekCal = Calendar.getInstance()
                    data class WeekAgg(var durMin: Float = 0f, var reps: Float = 0f, var vol: Float = 0f)
                    val weekMap = LinkedHashMap<String, WeekAgg>()

                    logs.sortedBy { it.logDate }.forEach { log ->
                        val logDate: Date = try {
                            sdf.parse(log.logDate.take(10)) ?: Date(now)
                        } catch (_: Exception) {
                            Date(now)
                        }
                        weekCal.time = logDate
                        weekCal.set(Calendar.DAY_OF_WEEK, weekCal.firstDayOfWeek)
                        val label = shortSdf.format(weekCal.time)
                        val agg = weekMap.getOrPut(label) { WeekAgg() }
                        val totalReps = log.sets?.sumOf { it.reps } ?: 0
                        val totalVol = log.sets?.sumOf { (it.weightKg ?: 0.0) * it.reps } ?: 0.0
                        val logDurSec = log.durationSec?.takeIf { it > 0 }
                            ?: (log.sets?.sumOf { it.durationSec ?: 0 } ?: 0)
                        val totalDurMin = logDurSec / 60f

                        agg.durMin += totalDurMin
                        agg.reps += totalReps.toFloat()
                        agg.vol += totalVol.toFloat()
                    }

                    val recentWeeks = weekMap.entries.toList().takeLast(12)
                    durationBars = recentWeeks.map { Pair(it.key, it.value.durMin) }
                    repsBars = recentWeeks.map { Pair(it.key, it.value.reps) }
                    volumeBars = recentWeeks.map { Pair(it.key, it.value.vol) }

                    val totalRepsAll = logs.sumOf { log -> log.sets?.sumOf { it.reps } ?: 0 }
                    val totalVolAll = logs.sumOf { log -> log.sets?.sumOf { (it.weightKg ?: 0.0) * it.reps } ?: 0.0 }
                    val thisWeekCount = logs.count { log ->
                        val d = try { sdf.parse(log.logDate.take(10)) } catch (_: Exception) { null }
                        d != null && ((now - d.time) / (1000 * 60 * 60 * 24)) <= 7
                    }

                    binding.badgeChartWeeks.text = if (recentWeeks.isNotEmpty()) "${recentWeeks.size} tuần" else "Theo tuần"
                    binding.tvStatFrequency.text = "$thisWeekCount buổi/tuần"
                    binding.tvStatVolume.text = String.format(Locale.US, "%,.0f kg", totalVolAll)
                    binding.tvStatReps.text = String.format(Locale.US, "%,d reps", totalRepsAll)
                    binding.tvChartSubtitle.text = "Tổng hợp từ ${logs.size} buổi tập thực tế"
                    binding.tvRecentLogsBadge.text = "${logs.size} buổi"

                    renderRecentLogs(logs)
                    refreshChartDisplay()
                }
            } catch (_: Exception) {
                if (isAdded && _binding != null) {
                    renderRecentLogs(emptyList())
                    refreshChartDisplay()
                }
            } finally {
                _binding?.swipeRefreshProfile?.isRefreshing = false
            }
        }
    }

    private fun renderRecentLogs(logs: List<WorkoutLogDto>) {
        val b = _binding ?: return
        val ctx = context ?: return
        val container = b.llRecentLogsContainer
        container.removeAllViews()

        if (logs.isEmpty()) {
            val tvEmpty = TextView(ctx).apply {
                text = "Chưa có buổi tập nào được ghi nhận."
                setTextColor(ContextCompat.getColor(ctx, R.color.text_slate))
                textSize = 12f
                setPadding(8, 20, 8, 8)
            }
            container.addView(tvEmpty)
            return
        }

        logs.take(5).forEach { log ->
            val setsCount = log.sets?.size ?: 0
            val totalVol = log.sets?.sumOf { (it.weightKg ?: 0.0) * it.reps } ?: 0.0
            val logDurSec = log.durationSec?.takeIf { it > 0 }
                ?: (log.sets?.sumOf { it.durationSec ?: 0 } ?: 0)
            val totalDurMin = logDurSec / 60

            val card = LinearLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 20 }
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_tag_chip)
                orientation = LinearLayout.VERTICAL
                setPadding(24, 20, 24, 20)
            }

            val tvDate = TextView(ctx).apply {
                text = "${log.logDate.take(10)} • Hoàn thành"
                setTextColor(ContextCompat.getColor(ctx, R.color.text_slate))
                textSize = 11f
            }
            val durLabel = if (totalDurMin > 0) "$totalDurMin phút" else "-- phút"
            val tvMetrics = TextView(ctx).apply {
                text = String.format(Locale.US, "%s • %,.0f kg • %d hiệp", durLabel, totalVol, setsCount)
                setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 8, 0, 0)
            }
            card.addView(tvDate)
            card.addView(tvMetrics)
            container.addView(card)
        }
    }

    private fun refreshChartDisplay() {
        val b = _binding ?: return
        when (selectedChartMode) {
            0 -> b.chartWorkoutStats.setData(durationBars, "phút")
            1 -> b.chartWorkoutStats.setData(repsBars, "reps")
            2 -> b.chartWorkoutStats.setData(volumeBars, "kg")
        }
    }

    private fun setupInteractions() {
        binding.btnSettings.setOnClickListener {
            startActivity(Intent(requireContext(), SettingsActivity::class.java))
        }

        binding.cardAdminConsole.setOnClickListener {
            startActivity(Intent(requireContext(), AdminDashboardActivity::class.java))
        }

        binding.btnEditProfile.setOnClickListener {
            startActivity(Intent(requireContext(), EditProfileActivity::class.java))
        }

        val openBadges = {
            startActivity(Intent(requireContext(), BadgesAchievementsActivity::class.java))
        }
        binding.btnBadgesLinkLv.setOnClickListener { openBadges() }
        binding.btnBadgesLinkStreak.setOnClickListener { openBadges() }
    }

    private fun setupLoadMorePosts() {
        binding.btnLoadMorePosts.setOnClickListener {
            visiblePostCount += 4
            renderUserPosts()
        }
    }

    private fun fetchUserPosts() {
        val ctx = context ?: return
        if (!session.isLoggedIn) return

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(ctx).getCommunityPosts()
                }
                if (!isAdded || _binding == null) return@launch
                if (res.isSuccessful && res.body()?.data != null) {
                    val allPosts = res.body()!!.data!!
                    val myId = session.userId
                    userPosts = if (!myId.isNullOrBlank()) {
                        allPosts.filter { it.userId == myId }
                    } else {
                        allPosts
                    }
                    renderUserPosts()
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun renderUserPosts() {
        val b = _binding ?: return
        val ctx = context ?: return
        val container = b.llUserPostsContainer
        container.removeAllViews()

        b.tvPostsCounter.text = "${userPosts.size} bài viết"

        if (userPosts.isEmpty()) {
            b.btnLoadMorePosts.visibility = View.GONE
            val tvEmpty = TextView(ctx).apply {
                text = "Bạn chưa đăng bài viết nào. Nhấn để sang Cộng đồng!"
                setTextColor(ContextCompat.getColor(ctx, R.color.text_slate))
                textSize = 12f
                setPadding(16, 24, 16, 24)
                setOnClickListener {
                    (activity as? MainHubActivity)?.navigateToTab(BottomNavTab.COMMUNITY)
                }
            }
            container.addView(tvEmpty)
            return
        }

        val itemsToShow = userPosts.take(visiblePostCount)
        itemsToShow.forEachIndexed { idx, post ->
            val card = LinearLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = if (idx == 0) 0 else 16 }
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_tag_chip)
                orientation = LinearLayout.VERTICAL
                setPadding(24, 20, 24, 20)
                isClickable = true
                isFocusable = true
            }

            val dateText = post.createdAt?.take(10) ?: "Gần đây"
            val tvDate = TextView(ctx).apply {
                text = dateText
                setTextColor(ContextCompat.getColor(ctx, R.color.text_slate))
                textSize = 11f
            }

            val displayBody = post.content.ifBlank {
                when {
                    post.isVideoMedia -> "[Video]"
                    !post.mediaUrl.isNullOrBlank() -> "[Ảnh]"
                    else -> ""
                }
            }
            val tvContent = TextView(ctx).apply {
                text = displayBody
                setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                textSize = 13f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 8 }
            }

            val footerRow = LinearLayout(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 10 }
                gravity = android.view.Gravity.CENTER_VERTICAL
                orientation = LinearLayout.HORIZONTAL
            }

            val tvStats = TextView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = "${post.likesCount} lượt thích • ${post.commentsCount} bình luận"
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                textSize = 11.5f
            }

            val btnViewPost = TextView(ctx).apply {
                text = "Xem bài viết"
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_primary_button)
                setTextColor(ContextCompat.getColor(ctx, R.color.white))
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                val pH = WindowInsetsHelper.dpToPx(ctx, 10f)
                val pV = WindowInsetsHelper.dpToPx(ctx, 4f)
                setPadding(pH, pV, pH, pV)
            }

            footerRow.addView(tvStats)
            footerRow.addView(btnViewPost)

            card.addView(tvDate)
            card.addView(tvContent)
            card.addView(footerRow)

            card.setOnClickListener {
                if (post.id.isNotBlank()) {
                    val gson = com.google.gson.Gson()
                    startActivity(Intent(ctx, com.fittrack.app.ui.community.CommunityCommentsActivity::class.java).apply {
                        putExtra(com.fittrack.app.ui.community.CommunityCommentsActivity.EXTRA_POST_ID, post.id)
                        putExtra(com.fittrack.app.ui.community.CommunityCommentsActivity.EXTRA_AUTHOR_NAME, post.displayAuthor)
                        putExtra(com.fittrack.app.ui.community.CommunityCommentsActivity.EXTRA_AUTHOR_AVATAR, post.user?.avatarUrl ?: session.userAvatarUrl)
                        putExtra(com.fittrack.app.ui.community.CommunityCommentsActivity.EXTRA_POST_TIME, dateText)
                        putExtra(com.fittrack.app.ui.community.CommunityCommentsActivity.EXTRA_POST_CONTENT, post.content)
                        putExtra(com.fittrack.app.ui.community.CommunityCommentsActivity.EXTRA_MEDIA_URL, post.mediaUrl)
                        putExtra(com.fittrack.app.ui.community.CommunityCommentsActivity.EXTRA_IS_VIDEO, post.isVideoMedia)
                        putExtra(com.fittrack.app.ui.community.CommunityCommentsActivity.EXTRA_MEDIA_ITEMS_JSON, gson.toJson(post.resolvedMediaItems))
                        post.workoutSnapshot?.let { putExtra(com.fittrack.app.ui.community.CommunityCommentsActivity.EXTRA_WORKOUT_SNAPSHOT_JSON, gson.toJson(it)) }
                        post.mealSnapshot?.let { putExtra(com.fittrack.app.ui.community.CommunityCommentsActivity.EXTRA_MEAL_SNAPSHOT_JSON, gson.toJson(it)) }
                        putExtra(com.fittrack.app.ui.community.CommunityCommentsActivity.EXTRA_LIKES_COUNT, post.likesCount)
                        putExtra(com.fittrack.app.ui.community.CommunityCommentsActivity.EXTRA_COMMENTS_COUNT, post.commentsCount)
                    })
                } else {
                    (activity as? MainHubActivity)?.navigateToTab(
                        BottomNavTab.COMMUNITY,
                        highlightPost = post.content
                    )
                }
            }

            container.addView(card)
        }

        if (userPosts.size > visiblePostCount) {
            val remaining = userPosts.size - visiblePostCount
            b.btnLoadMorePosts.visibility = View.VISIBLE
            b.btnLoadMorePosts.text = "Xem thêm bài viết ($remaining bài nữa)"
        } else {
            b.btnLoadMorePosts.visibility = View.GONE
        }
    }

    private fun setupChartTabs() {
        val ctx = requireContext()
        val tabs = listOf(
            Triple(binding.tabChartDuration, "Thời lượng (phút)", "Thống kê thời lượng tập"),
            Triple(binding.tabChartReps, "Số Reps", "Thống kê tổng số Reps"),
            Triple(binding.tabChartVolume, "Tải trọng (kg)", "Thống kê tải trọng Volume")
        )

        tabs.forEachIndexed { index, (tab, _, title) ->
            tab.setOnClickListener {
                selectedChartMode = index
                binding.tvChartTitle.text = title
                tabs.forEach { (t, _, _) ->
                    if (t == tab) {
                        t.background = ContextCompat.getDrawable(ctx, R.drawable.bg_subtab_pill_active)
                        t.setTextColor(ContextCompat.getColor(ctx, R.color.white))
                    } else {
                        t.background = ContextCompat.getDrawable(ctx, R.drawable.bg_subtab_pill_inactive)
                        t.setTextColor(ContextCompat.getColor(ctx, R.color.text_dark))
                    }
                }
                refreshChartDisplay()
            }
        }

        refreshChartDisplay()
    }

    private fun setupRefresh() {
        binding.swipeRefreshProfile.setColorSchemeResources(R.color.primary)
        binding.swipeRefreshProfile.setOnRefreshListener {
            refreshAllProfileData()
        }
    }
}

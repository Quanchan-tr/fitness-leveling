package com.fittrack.app.ui.admin

import com.fittrack.app.ui.BaseActivity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.AdminRecentErrorDto
import com.fittrack.app.data.models.AdminSeriesPointDto
import com.fittrack.app.data.models.AdminStatsDto
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityAdminDashboardBinding
import com.fittrack.app.ui.dashboard.DashboardActivity
import com.fittrack.app.util.WindowInsetsHelper
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class AdminDashboardActivity : BaseActivity() {

    private lateinit var binding: ActivityAdminDashboardBinding
    private lateinit var session: SessionManager

    private var currentRange = "30d"
    private var chartMode = 0 // 0: workouts, 1: new_users, 2: ai_plan, 3: ai_pose
    private var latestStats: AdminStatsDto? = null
    private val vnFormat = NumberFormat.getIntegerInstance(Locale("vi", "VN"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        session = SessionManager.getInstance(this)
        if (!session.isAdmin) {
            Toast.makeText(this, "Bạn không có quyền truy cập Admin Console.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding = ActivityAdminDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.applySystemInsets(
            this,
            binding.root,
            binding.layoutHeader,
            binding.adminBottomNav.root
        )

        binding.adminBottomNav.setupAdminBottomNav(this, AdminNavTab.STATS)
        setupListeners()
        loadStats()
    }

    private fun setupListeners() {
        binding.btnBackToUser.setOnClickListener {
            val intent = Intent(this, DashboardActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            }
            startActivity(intent)
            finish()
        }

        binding.btnQuickAddExercise.setOnClickListener {
            startActivity(
                Intent(this, AdminExercisesActivity::class.java).apply {
                    putExtra("OPEN_ADD_MODAL", true)
                }
            )
        }

        binding.btnQuickAddFood.setOnClickListener {
            startActivity(
                Intent(this, AdminFoodsActivity::class.java).apply {
                    putExtra("OPEN_ADD_MODAL", true)
                }
            )
        }

        val openExercisesTab = {
            startActivity(Intent(this, AdminExercisesActivity::class.java))
        }
        binding.btnQuickPending.setOnClickListener { openExercisesTab() }
        binding.cardKpiPending.setOnClickListener { openExercisesTab() }

        val rangeViews = listOf(
            binding.tabRange7d to "7d",
            binding.tabRange30d to "30d",
            binding.tabRange90d to "90d"
        )
        rangeViews.forEach { (view, rangeVal) ->
            view.setOnClickListener {
                currentRange = rangeVal
                updatePillSelection(rangeViews.map { it.first }, view)
                loadStats()
            }
        }

        val chartPills = listOf(
            binding.pillChartWorkouts,
            binding.pillChartUsers,
            binding.pillChartAi,
            binding.pillChartPose
        )
        chartPills.forEachIndexed { idx, pill ->
            pill.setOnClickListener {
                chartMode = idx
                updatePillSelection(chartPills, pill)
                renderChart()
            }
        }
    }

    private fun updatePillSelection(pills: List<TextView>, selected: TextView) {
        val white = ContextCompat.getColor(this, R.color.white)
        val secondary = ContextCompat.getColor(this, R.color.admin_text_secondary)
        pills.forEach { pill ->
            val isSelected = pill == selected
            pill.background = ContextCompat.getDrawable(
                this,
                if (isSelected) R.drawable.bg_admin_pill_active else R.drawable.bg_admin_pill_inactive
            )
            pill.setTextColor(if (isSelected) white else secondary)
        }
    }

    private fun loadStats() {
        binding.pbLoading.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@AdminDashboardActivity).getAdminStats(currentRange)
                }
                if (res.isSuccessful && res.body()?.data != null) {
                    latestStats = res.body()!!.data
                    bindStats(latestStats!!)
                } else {
                    Toast.makeText(
                        this@AdminDashboardActivity,
                        "Không thể tải thống kê (${res.code()})",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                Toast.makeText(
                    this@AdminDashboardActivity,
                    "Lỗi kết nối máy chủ: ${e.localizedMessage}",
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                binding.pbLoading.visibility = View.GONE
            }
        }
    }

    private fun bindStats(stats: AdminStatsDto) {
        val kpis = stats.kpis
        val recentErrors = stats.recentErrors.take(6)
        val pendingTotal = kpis.pendingExercisesCount + kpis.pendingReportsCount

        // System Health & Quick Pending
        val emerald = ContextCompat.getColor(this, R.color.admin_emerald)
        val warnColor = ContextCompat.getColor(this, R.color.warning)
        val errorColor = ContextCompat.getColor(this, R.color.error)
        if (recentErrors.isEmpty()) {
            binding.tvSystemHealth.text = "Hệ thống ổn định"
            binding.tvSystemHealth.setTextColor(emerald)
            setDotColor(binding.dotSystemHealth, emerald)
        } else {
            binding.tvSystemHealth.text = "${recentErrors.size} sự cố AI trong kỳ"
            binding.tvSystemHealth.setTextColor(warnColor)
            setDotColor(binding.dotSystemHealth, warnColor)
        }

        if (pendingTotal > 0) {
            binding.btnQuickPending.visibility = View.VISIBLE
            binding.btnQuickPending.text = "$pendingTotal chờ duyệt →"
        } else {
            binding.btnQuickPending.visibility = View.GONE
        }

        // KPI Cards + Deltas + Mini Sparklines
        binding.tvKpiUsers.text = vnFormat.format(kpis.totalUsers)
        binding.tvKpiUsersSub.text = "+${kpis.newUsers} mới • ${kpis.activeUsers} active"
        bindDeltaBadge(binding.tvKpiUsersDelta, kpis.newUsers, kpis.prevNewUsers)

        binding.tvKpiWorkouts.text = vnFormat.format(kpis.workoutsInRange)
        binding.tvKpiWorkoutsSub.text = "Tổng ${vnFormat.format(kpis.totalWorkouts)} • ${kpis.nutritionLogsInRange} bữa"
        bindDeltaBadge(binding.tvKpiWorkoutsDelta, kpis.workoutsInRange, kpis.prevWorkoutsInRange)

        binding.tvKpiCatalog.text = vnFormat.format(kpis.totalExercises)
        binding.tvKpiCatalogSub.text = "Bài tập • ${vnFormat.format(kpis.totalFoods)} món ăn"
        bindDeltaBadge(binding.tvKpiCatalogDelta, kpis.communityPostsInRange, kpis.prevCommunityPostsInRange)

        binding.tvKpiPending.text = vnFormat.format(pendingTotal)
        binding.tvKpiPendingSub.text = "${kpis.pendingExercisesCount} bài • ${kpis.pendingReportsCount} báo cáo"
        styleBadge(
            binding.tvKpiPendingBadge,
            if (pendingTotal > 0) "Cần xử lý" else "Sạch",
            if (pendingTotal > 0) warnColor else emerald,
            if (pendingTotal > 0) ContextCompat.getColor(this, R.color.warning_bg)
            else ContextCompat.getColor(this, R.color.admin_emerald_bg)
        )

        val sparkTail = stats.series.takeLast(10)
        binding.sparkUsers.setData(sparkTail.map { it.newUsers.toFloat() }, Color.parseColor("#2563EB"))
        binding.sparkWorkouts.setData(sparkTail.map { it.workouts.toFloat() }, Color.parseColor("#4F46E5"))
        binding.sparkAi.setData(sparkTail.map { (it.aiPlanUses + it.aiPoseUses).toFloat() }, Color.parseColor("#10B981"))

        // AI Đề xuất bài tập (LLM) — clean numbers + LLM vs Fallback bar (no cost / no latency bar)
        val aiPlan = stats.aiExercisePlan
        binding.tvAiPlanUses.text = vnFormat.format(aiPlan.totalUses)
        binding.tvAiPlanUsesSub.text = "Tổng: ${vnFormat.format(aiPlan.allTimeUses)}"
        binding.tvAiPlanTokens.text = vnFormat.format(aiPlan.totalTokens)
        binding.tvAiPlanTokensSub.text = "In ${vnFormat.format(aiPlan.promptTokens)} • Out ${vnFormat.format(aiPlan.completionTokens)}"
        val latencyMs = if (aiPlan.avgLlmLatencyMs > 0) aiPlan.avgLlmLatencyMs else aiPlan.avgLatencyMs
        binding.tvAiPlanLatency.text = "${vnFormat.format(latencyMs)} ms"
        binding.tvAiPlanLatencySub.text = "TB chung: ${vnFormat.format(aiPlan.avgLatencyMs)} ms"

        val totalDecisions = max(1, aiPlan.llmCalls + aiPlan.fallbackCalls)
        val llmPct = ((aiPlan.llmCalls.toFloat() / totalDecisions.toFloat()) * 100f).roundToInt()
        val fbPct = max(0, 100 - llmPct)
        binding.tvLlmRatioPct.text = "$llmPct% LLM • $fbPct% FB"
        setBarWeight(binding.barLlmSuccess, llmPct.toFloat())
        setBarWeight(binding.barLlmFallback, fbPct.toFloat())
        binding.tvLlmCallsCount.text = "LLM: ${aiPlan.llmCalls}"
        binding.tvLlmFallbackCount.text = "Fallback: ${aiPlan.fallbackCalls}"

        // AI Pose Check (MediaPipe) — 2 top boxes + 2 ratio bars
        val aiPose = stats.aiPose
        binding.tvAiPoseUses.text = vnFormat.format(aiPose.totalUses)
        binding.tvAiPoseAllTime.text = "Tổng tích lũy: ${vnFormat.format(aiPose.allTimeUses)}"
        binding.tvAiPoseScore.text = "${aiPose.avgScore}/100"
        binding.tvAiPoseOutcomeSub.text = "Xong: ${aiPose.completedUses} • Lỗi: ${aiPose.failedUses}"

        val totalPoseModes = max(1, aiPose.videoUploadUses + aiPose.realtimeUses)
        val uploadPct = ((aiPose.videoUploadUses.toFloat() / totalPoseModes.toFloat()) * 100f).roundToInt()
        val realtimePct = max(0, 100 - uploadPct)
        binding.tvPoseModePct.text = "$uploadPct% Upload • $realtimePct% Live"
        setBarWeight(binding.barPoseUpload, uploadPct.toFloat())
        setBarWeight(binding.barPoseRealtime, realtimePct.toFloat())
        binding.tvPoseUploadCount.text = "Upload: ${aiPose.videoUploadUses}"
        binding.tvPoseRealtimeCount.text = "Realtime: ${aiPose.realtimeUses}"

        val totalPoseResults = max(1, aiPose.completedUses + aiPose.failedUses)
        val completedPct = ((aiPose.completedUses.toFloat() / totalPoseResults.toFloat()) * 100f).roundToInt()
        binding.tvPoseSuccessPct.text = "$completedPct% hoàn tất"
        setBarWeight(binding.barPoseCompleted, completedPct.toFloat())
        binding.tvPoseDoneCount.text = "Xong: ${aiPose.completedUses}"
        binding.tvPoseFailCount.text = "Thất bại: ${aiPose.failedUses}"

        setDotColor(binding.dotErrorStatus, if (recentErrors.isEmpty()) emerald else errorColor)

        renderRecentErrors(stats)
        renderChart()
        renderTopExercises(stats)
    }

    private fun setDotColor(view: View, color: Int) {
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    private fun setBarWeight(view: View, weight: Float) {
        val lp = view.layoutParams as? LinearLayout.LayoutParams ?: return
        lp.weight = weight.coerceIn(0f, 100f)
        view.layoutParams = lp
    }

    private fun bindDeltaBadge(tv: TextView, current: Int, prev: Int?) {
        if (prev == null) {
            tv.visibility = View.GONE
            return
        }
        tv.visibility = View.VISIBLE
        val emerald = ContextCompat.getColor(this, R.color.admin_emerald)
        val emeraldBg = ContextCompat.getColor(this, R.color.admin_emerald_bg)
        val errorFg = ContextCompat.getColor(this, R.color.error)
        val errorBg = ContextCompat.getColor(this, R.color.error_bg)
        val secondary = ContextCompat.getColor(this, R.color.admin_text_secondary)
        val surface = ContextCompat.getColor(this, R.color.admin_surface)

        when {
            prev == 0 && current == 0 -> styleBadge(tv, "0%", secondary, surface)
            prev == 0 && current > 0 -> styleBadge(tv, "↑ +100%", emerald, emeraldBg)
            else -> {
                val pct = ((current - prev).toFloat() / prev.toFloat()) * 100f
                val rounded = (abs(pct) * 10f).roundToInt() / 10f
                val formatted = if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString()
                when {
                    pct > 0.05f -> styleBadge(tv, "↑ +$formatted%", emerald, emeraldBg)
                    pct < -0.05f -> styleBadge(tv, "↓ -$formatted%", errorFg, errorBg)
                    else -> styleBadge(tv, "0%", secondary, surface)
                }
            }
        }
    }

    private fun styleBadge(tv: TextView, text: String, fgColor: Int, bgColor: Int) {
        val density = resources.displayMetrics.density
        tv.text = text
        tv.setTextColor(fgColor)
        tv.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 6f * density
            setColor(bgColor)
        }
    }

    private fun renderRecentErrors(stats: AdminStatsDto) {
        val list = stats.recentErrors.take(6)
        binding.containerRecentErrors.removeAllViews()

        if (list.isEmpty()) {
            binding.tvRecentErrorsCount.visibility = View.GONE
            binding.tvRecentErrorsEmpty.visibility = View.VISIBLE
            binding.containerRecentErrors.visibility = View.GONE
            return
        }

        binding.tvRecentErrorsCount.visibility = View.VISIBLE
        binding.tvRecentErrorsCount.text = "${list.size} sự cố"
        binding.tvRecentErrorsEmpty.visibility = View.GONE
        binding.containerRecentErrors.visibility = View.VISIBLE

        val density = resources.displayMetrics.density
        val primaryText = ContextCompat.getColor(this, R.color.admin_text_primary)
        val secondaryText = ContextCompat.getColor(this, R.color.admin_text_secondary)
        val border = ContextCompat.getColor(this, R.color.admin_border)
        val surface = ContextCompat.getColor(this, R.color.admin_surface)
        val errorFg = ContextCompat.getColor(this, R.color.error)
        val errorBg = ContextCompat.getColor(this, R.color.error_bg)
        val warnFg = ContextCompat.getColor(this, R.color.warning)
        val warnBg = ContextCompat.getColor(this, R.color.warning_bg)

        list.forEachIndexed { idx, err ->
            if (idx > 0) {
                val divider = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        max(1, (1 * density).toInt())
                    ).apply {
                        topMargin = (8 * density).toInt()
                        bottomMargin = (8 * density).toInt()
                    }
                    setBackgroundColor(border)
                }
                binding.containerRecentErrors.addView(divider)
            }

            val itemWrap = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                isClickable = true
                isFocusable = true
                setOnClickListener { showErrorDetailDialog(err) }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val isPose = err.source == "pose_worker"
            val sourcePill = TextView(this).apply {
                text = if (isPose) "pose-worker" else "LLM API"
                textSize = 10.5f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (isPose) errorFg else warnFg)
                setPadding((7 * density).toInt(), (2 * density).toInt(), (7 * density).toInt(), (2 * density).toInt())
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 6 * density
                    setColor(if (isPose) errorBg else warnBg)
                }
            }
            topRow.addView(sourcePill)

            if (!err.code.isNullOrBlank()) {
                val codePill = TextView(this).apply {
                    text = err.code
                    textSize = 10.5f
                    typeface = Typeface.MONOSPACE
                    setTextColor(primaryText)
                    setPadding((6 * density).toInt(), (2 * density).toInt(), (6 * density).toInt(), (2 * density).toInt())
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 6 * density
                        setColor(surface)
                        setStroke((1 * density).toInt(), border)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = (6 * density).toInt() }
                }
                topRow.addView(codePill)
            }

            val spacer = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            }
            topRow.addView(spacer)

            val timeTv = TextView(this).apply {
                text = formatErrorTimestamp(err.occurredAt)
                textSize = 10.5f
                setTextColor(secondaryText)
            }
            topRow.addView(timeTv)

            val reasonTv = TextView(this).apply {
                text = err.reason
                textSize = 12f
                setTextColor(primaryText)
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * density).toInt() }
            }

            itemWrap.addView(topRow)
            itemWrap.addView(reasonTv)
            binding.containerRecentErrors.addView(itemWrap)
        }
    }

    private fun showErrorDetailDialog(err: AdminRecentErrorDto) {
        val message = buildString {
            appendLine("Dịch vụ: ${err.service}")
            appendLine("Mã lỗi: ${err.code ?: err.status}")
            appendLine("Thời gian: ${formatErrorTimestamp(err.occurredAt)}")
            appendLine()
            append("Chi tiết:\n${err.reason}")
        }
        AlertDialog.Builder(this, R.style.ThemeOverlay_FitTrack_Dialog_Alert)
            .setTitle("Chi tiết sự cố hệ thống")
            .setMessage(message)
            .setPositiveButton("Sao chép") { _, _ ->
                val json = GsonBuilder().setPrettyPrinting().create().toJson(err)
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("fittrack_error_log", json))
                Toast.makeText(this, "Đã sao chép log sự cố", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun formatErrorTimestamp(iso: String?): String {
        if (iso.isNullOrBlank()) return "—"
        return try {
            val instant = try {
                OffsetDateTime.parse(iso).toInstant()
            } catch (_: Exception) {
                Instant.parse(iso)
            }
            val zdt = instant.atZone(ZoneId.systemDefault())
            DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.getDefault()).format(zdt)
        } catch (_: Exception) {
            iso.take(16).replace("T", " ")
        }
    }

    private fun renderChart() {
        val raw = latestStats?.series.orEmpty()
        if (raw.isEmpty()) {
            binding.chartAdminTrends.setData(emptyList(), "")
            binding.tvChartAvg.text = "Chưa có dữ liệu chuỗi thời gian"
            return
        }

        val bucketed: List<Pair<String, Float>> = if (raw.size > 16) {
            val step = (raw.size + 11) / 12
            raw.chunked(step).map { chunk ->
                val valueSum = chunk.sumOf { extractMetric(it) }.toFloat()
                Pair(chunk.first().label, valueSum)
            }
        } else {
            raw.map { Pair(it.label, extractMetric(it).toFloat()) }
        }

        val unit = when (chartMode) {
            1 -> "users"
            2, 3 -> "lượt"
            else -> "buổi"
        }
        val avg = raw.map { extractMetric(it) }.average()
        val avgStr = if (avg % 1.0 == 0.0) avg.toInt().toString() else String.format(Locale.US, "%.1f", avg)
        binding.tvChartAvg.text = "Trung bình: $avgStr $unit/ngày • Chạm giữ biểu đồ để soi chi tiết"
        binding.chartAdminTrends.setData(bucketed, unit)
    }

    private fun extractMetric(p: AdminSeriesPointDto): Int = when (chartMode) {
        1 -> p.newUsers
        2 -> p.aiPlanUses
        3 -> p.aiPoseUses
        else -> p.workouts
    }

    private fun renderTopExercises(stats: AdminStatsDto) {
        binding.containerTopExercises.removeAllViews()
        val list = stats.topExercises
        if (list.isEmpty()) {
            val emptyTv = TextView(this).apply {
                text = "Chưa có dữ liệu hiệp tập trong kỳ này."
                setTextColor(ContextCompat.getColor(context, R.color.admin_text_secondary))
                textSize = 12f
            }
            binding.containerTopExercises.addView(emptyTv)
            return
        }

        val density = resources.displayMetrics.density
        val primaryText = ContextCompat.getColor(this, R.color.admin_text_primary)
        val secondaryText = ContextCompat.getColor(this, R.color.admin_text_secondary)
        val blue = ContextCompat.getColor(this, R.color.primary_blue)
        val blueSoft = ContextCompat.getColor(this, R.color.primary_blue_soft)
        val surface = ContextCompat.getColor(this, R.color.admin_surface)
        val border = ContextCompat.getColor(this, R.color.admin_border)

        val maxSets = max(1, list.maxOf { it.setsCount })
        val totalSets = max(1, list.sumOf { it.setsCount })

        list.forEachIndexed { index, item ->
            val pct = max(6f, (item.setsCount.toFloat() / maxSets.toFloat()) * 100f)
            val sharePct = ((item.setsCount.toFloat() / totalSets.toFloat()) * 100f).roundToInt()

            val itemCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (index > 0) topMargin = (12 * density).toInt()
                }
            }

            val labelRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val rankTv = TextView(this).apply {
                text = "${index + 1}."
                setTextColor(secondaryText)
                textSize = 11.5f
                typeface = Typeface.MONOSPACE
                setPadding(0, 0, (6 * density).toInt(), 0)
            }

            val nameTv = TextView(this).apply {
                text = item.name.toExerciseTitleCase()
                setTextColor(primaryText)
                textSize = 12.5f
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            labelRow.addView(rankTv)
            labelRow.addView(nameTv)

            if (!item.muscleGroup.isNullOrBlank()) {
                val musclePill = TextView(this).apply {
                    text = item.muscleGroup
                    setTextColor(blue)
                    textSize = 9.5f
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding((6 * density).toInt(), (2 * density).toInt(), (6 * density).toInt(), (2 * density).toInt())
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 5 * density
                        setColor(blueSoft)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = (6 * density).toInt() }
                }
                labelRow.addView(musclePill)
            }

            val countTv = TextView(this).apply {
                text = "${vnFormat.format(item.setsCount)} ($sharePct%)"
                setTextColor(blue)
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = (8 * density).toInt() }
            }
            labelRow.addView(countTv)

            val barTrack = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                weightSum = 100f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (16 * density).toInt()
                ).apply { topMargin = (5 * density).toInt() }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 6 * density
                    setColor(surface)
                    setStroke((1 * density).toInt(), border)
                }
            }

            val barFill = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, pct)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadii = floatArrayOf(
                        6 * density, 6 * density,
                        5 * density, 5 * density,
                        5 * density, 5 * density,
                        6 * density, 6 * density
                    )
                    setColor(blue)
                }
            }
            barTrack.addView(barFill)

            itemCol.addView(labelRow)
            itemCol.addView(barTrack)
            binding.containerTopExercises.addView(itemCol)
        }

        // Axis footer matching Web Admin
        val divider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                max(1, (1 * density).toInt())
            ).apply {
                topMargin = (12 * density).toInt()
                bottomMargin = (6 * density).toInt()
            }
            setBackgroundColor(border)
        }
        binding.containerTopExercises.addView(divider)

        val scaleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val zeroTv = TextView(this).apply {
            text = "0"
            textSize = 10.5f
            setTextColor(secondaryText)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val midTv = TextView(this).apply {
            text = vnFormat.format((maxSets / 2f).roundToInt())
            textSize = 10.5f
            setTextColor(secondaryText)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val maxTv = TextView(this).apply {
            text = "${vnFormat.format(maxSets)} sets"
            textSize = 10.5f
            setTextColor(secondaryText)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        scaleRow.addView(zeroTv)
        scaleRow.addView(midTv)
        scaleRow.addView(maxTv)
        binding.containerTopExercises.addView(scaleRow)
    }
}

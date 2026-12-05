package com.fittrack.app.ui.modal

import com.fittrack.app.ui.BaseActivity
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.DailyQuestDto
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityModalDailyQuestsBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DailyQuestsModalActivity : BaseActivity() {

    private lateinit var binding: ActivityModalDailyQuestsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityModalDailyQuestsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applyBottomSheetInsets(
            this,
            binding.rootContainer,
            binding.cardModal
        )

        setupListeners()
        bindEmptyOrLoadingState()
        loadQuestsFromBackend()
    }

    private fun setupListeners() {
        binding.btnClose.setOnClickListener { finish() }
        binding.rootContainer.setOnClickListener { finish() }
        binding.cardModal.setOnClickListener { /* Keep modal open */ }
        binding.btnClaimAll.text = "Đóng"
        binding.btnClaimAll.setOnClickListener { finish() }
    }

    private var statusView: TextView? = null

    private fun showStatusMessage(message: String, isError: Boolean = false) {
        bindEmptyOrLoadingState()
        val tv = statusView ?: TextView(this).apply {
            textSize = 13f
            setPadding(12, 24, 12, 24)
            textAlignment = View.TEXT_ALIGNMENT_CENTER
        }.also {
            statusView = it
            binding.layoutQuestsList.addView(it, 0)
        }
        tv.text = message
        tv.setTextColor(
            ContextCompat.getColor(this, if (isError) R.color.error else R.color.text_slate)
        )
        tv.visibility = View.VISIBLE
        if (isError) {
            tv.setOnClickListener {
                showStatusMessage("Đang tải nhiệm vụ hôm nay...")
                loadQuestsFromBackend()
            }
        } else {
            tv.setOnClickListener(null)
        }
    }

    private fun bindEmptyOrLoadingState() {
        val slots = listOf(binding.itemQuest1, binding.itemQuest2, binding.itemQuest3, binding.itemQuest4)
        slots.forEach { it.visibility = View.GONE }
    }

    private fun bindQuestsFromBackend(quests: List<DailyQuestDto>) {
        if (quests.isEmpty()) {
            showStatusMessage("Chưa có nhiệm vụ hằng ngày nào hôm nay.")
            return
        }
        statusView?.visibility = View.GONE
        val rows: List<Quadruple<View, TextView, TextView, TextView>> = listOf(
            Quadruple(binding.itemQuest1, binding.tvQ1Title, binding.tvQ1Progress, binding.badgeQ1Xp),
            Quadruple(binding.itemQuest2, binding.tvQ2Title, binding.tvQ2Progress, binding.badgeQ2Xp),
            Quadruple(binding.itemQuest3, binding.tvQ3Title, binding.tvQ3Progress, binding.badgeQ3Xp),
            Quadruple(binding.itemQuest4, binding.tvQ4Title, binding.tvQ4Progress, binding.badgeQ4Xp)
        )

        rows.forEachIndexed { idx, (container, tvTitle, tvProgress, tvBadge) ->
            val q = quests.getOrNull(idx)
            if (q == null) {
                container.visibility = View.GONE
            } else {
                container.visibility = View.VISIBLE
                tvTitle.text = q.title
                val statusLabel = if (q.completed) "Đã hoàn thành" else "Đang thực hiện"
                tvProgress.text = "${q.current}/${q.target} • $statusLabel"
                tvBadge.text = if (q.completed) "✓ +${q.xpReward} XP" else "+${q.xpReward} XP"
                tvBadge.alpha = 1.0f
                if (q.completed) {
                    container.background = ContextCompat.getDrawable(this, R.drawable.bg_modal_quest_green)
                    tvProgress.setTextColor(ContextCompat.getColor(this, R.color.success))
                    tvBadge.background = ContextCompat.getDrawable(this, R.drawable.bg_modal_quest_badge_green)
                    tvBadge.setTextColor(ContextCompat.getColor(this, R.color.modal_quest_badge_text))
                } else {
                    container.background = ContextCompat.getDrawable(this, R.drawable.bg_modal_food_item)
                    tvProgress.setTextColor(ContextCompat.getColor(this, R.color.text_slate))
                    tvBadge.background = ContextCompat.getDrawable(this, R.drawable.bg_border_gray)
                    tvBadge.setTextColor(ContextCompat.getColor(this, R.color.text_slate))
                }
            }
        }
    }

    private fun loadQuestsFromBackend() {
        val session = SessionManager.getInstance(this)
        if (!session.isLoggedIn) {
            showStatusMessage("Vui lòng đăng nhập để xem nhiệm vụ hằng ngày.")
            return
        }
        showStatusMessage("Đang tải nhiệm vụ hôm nay...")

        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@DailyQuestsModalActivity).getMe()
                }
                val gamification = res.body()?.data?.gamification
                if (res.isSuccessful && gamification != null) {
                    session.userLevel = gamification.level
                    session.userXp = gamification.xp
                    session.userStreak = gamification.currentStreak
                    bindQuestsFromBackend(gamification.dailyQuests)
                } else {
                    showStatusMessage("Không thể tải nhiệm vụ (${res.code()}). Chạm để thử lại.", isError = true)
                }
            } catch (_: Exception) {
                showStatusMessage("Lỗi kết nối máy chủ. Chạm để thử lại.", isError = true)
            }
        }
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}

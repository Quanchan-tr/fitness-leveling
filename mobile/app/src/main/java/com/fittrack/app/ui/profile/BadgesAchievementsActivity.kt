package com.fittrack.app.ui.profile

import com.fittrack.app.ui.BaseActivity
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityBadgesAchievementsBinding
import com.fittrack.app.ui.BottomNavTab
import com.fittrack.app.ui.setupBottomNav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BadgesAchievementsActivity : BaseActivity() {

    private lateinit var binding: ActivityBadgesAchievementsBinding
    private lateinit var session: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBadgesAchievementsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(
            this,
            binding.root,
            binding.layoutHeader,
            binding.bottomNavigation.root
        )

        session = SessionManager.getInstance(this)

        binding.btnBack.setOnClickListener {
            finish()
        }

        bindGamificationData()
        fetchGamificationFromBackend()
        binding.bottomNavigation.setupBottomNav(this, BottomNavTab.PROFILE)
    }

    private fun fetchGamificationFromBackend() {
        if (!session.isLoggedIn) return
        lifecycleScope.launch {
            try {
                val api = ApiClient.getService(this@BadgesAchievementsActivity)
                val res = withContext(Dispatchers.IO) { api.getMe() }
                if (res.isSuccessful && res.body()?.data?.gamification != null) {
                    val g = res.body()!!.data!!.gamification!!
                    session.userLevel = g.level
                    session.userXp = g.xp
                    session.userStreak = g.currentStreak
                }
                val statsRes = runCatching { withContext(Dispatchers.IO) { api.getAuthStats() } }.getOrNull()
                if (statsRes?.isSuccessful == true && statsRes.body()?.data != null) {
                    session.userTotalWorkouts = statsRes.body()!!.data!!.workoutStats.totalWorkouts
                } else {
                    val logsRes = withContext(Dispatchers.IO) { api.getWorkoutLogs(100) }
                    if (logsRes.isSuccessful && logsRes.body()?.data != null) {
                        session.userTotalWorkouts = logsRes.body()!!.data!!.size
                    }
                }
                bindGamificationData()
            } catch (_: Exception) {
                Toast.makeText(
                    this@BadgesAchievementsActivity,
                    "Không thể đồng bộ huy hiệu lúc này. Vui lòng thử lại.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun bindGamificationData() {
        val prog = com.fittrack.app.util.GamificationProgressHelper.calculateProgress(
            totalXp = session.userXp,
            reportedLevel = session.userLevel
        )
        binding.tvRankTitle.text = "Thợ Săn Cấp ${prog.level}"
        binding.pbXp.max = prog.xpRequiredForLevel
        binding.pbXp.progress = prog.xpIntoLevel
        binding.tvXpStatus.text = "${prog.totalXp} / ${prog.nextLevelXp} XP"

        val unlockedStates = listOf(
            session.userTotalWorkouts >= 1,
            session.userStreak >= 3,
            session.userTotalWorkouts >= 5,
            session.userLevel >= 5,
            session.userStreak >= 7,
            session.userLevel >= 10
        )
        val badgeCards = listOf(
            binding.cardBadge0,
            binding.cardBadge1,
            binding.cardBadge2,
            binding.cardBadge3,
            binding.cardBadge4,
            binding.cardBadge5
        )
        var unlockedCount = 0
        badgeCards.forEachIndexed { idx, card ->
            val unlocked = unlockedStates[idx]
            if (unlocked) unlockedCount++
            card.alpha = if (unlocked) 1.0f else 0.42f
        }
        binding.tvBadgesSectionHeader.text = "HUY HIỆU DANH DỰ ($unlockedCount/${badgeCards.size} ĐÃ MỞ)"
    }
}

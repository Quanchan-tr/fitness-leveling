package com.fittrack.app.ui.aipose

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.PoseSessionDto
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityAiPoseCoachBinding
import com.fittrack.app.ui.BottomNavTab
import com.fittrack.app.ui.setupBottomNav
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AiPoseCoachActivity : BaseActivity() {

    private lateinit var binding: ActivityAiPoseCoachBinding
    private var selectedExerciseType = "squat"
    private val poseExerciseIds = mutableMapOf<String, String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAiPoseCoachBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(
            this,
            binding.root,
            binding.layoutHeader,
            binding.bottomNavigation.root
        )

        setupInteractions()
        setupBottomNav()
        fetchSupportedPoseExercises()
        fetchPoseSessions()
    }

    override fun onResume() {
        super.onResume()
        fetchPoseSessions()
    }

    private fun fetchSupportedPoseExercises() {
        val session = SessionManager.getInstance(this)
        if (!session.isLoggedIn) return

        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@AiPoseCoachActivity).getExercises(
                        perPage = 100,
                        hasPoseCheck = true
                    )
                }
                if (res.isSuccessful) {
                    val items = res.body()?.data.orEmpty()
                    items.forEach { ex ->
                        val key = ex.poseRulesKey?.lowercase()?.removeSuffix("_v1")
                        if (key in listOf("squat", "pushup", "plank") && !poseExerciseIds.containsKey(key)) {
                            poseExerciseIds[key!!] = ex.id
                        }
                    }
                    items.forEach { ex ->
                        val n = ex.name.lowercase()
                        if (!poseExerciseIds.containsKey("squat") && n.contains("squat")) {
                            poseExerciseIds["squat"] = ex.id
                        } else if (!poseExerciseIds.containsKey("pushup") && (n.contains("push-up") || n.contains("push up") || n.contains("pushup"))) {
                            poseExerciseIds["pushup"] = ex.id
                        } else if (!poseExerciseIds.containsKey("plank") && n.contains("plank")) {
                            poseExerciseIds["plank"] = ex.id
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun fetchPoseSessions() {
        val session = SessionManager.getInstance(this)
        if (!session.isLoggedIn) {
            renderPoseHistory(emptyList())
            return
        }

        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@AiPoseCoachActivity).getPoseSessions()
                }
                if (res.isSuccessful) {
                    renderPoseHistory(res.body()?.data.orEmpty())
                }
            } catch (_: Exception) {
                Toast.makeText(
                    this@AiPoseCoachActivity,
                    "Không thể tải lịch sử AI Pose. Vui lòng thử lại.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun renderPoseHistory(sessions: List<PoseSessionDto>) {
        binding.llPoseHistory.removeAllViews()
        if (sessions.isEmpty()) {
            val emptyTv = TextView(this).apply {
                text = "Chưa có phiên AI Pose nào được ghi nhận."
                setTextColor(ContextCompat.getColor(this@AiPoseCoachActivity, R.color.text_slate))
                textSize = 12.5f
            }
            binding.llPoseHistory.addView(emptyTv)
            return
        }

        sessions.take(5).forEach { s ->
            val reps = s.repCount ?: 0
            val score = s.score ?: 0
            val modeLabel = if (s.mode == "upload") "Video" else "Camera"
            val dateLabel = s.createdAt?.take(10) ?: "Gần đây"
            val row = TextView(this).apply {
                text = "• [$modeLabel] $reps reps • Điểm: $score/100 • ${s.status ?: "completed"} ($dateLabel)"
                setTextColor(ContextCompat.getColor(this@AiPoseCoachActivity, R.color.text_dark))
                textSize = 12.5f
                setPadding(0, 8, 0, 8)
            }
            binding.llPoseHistory.addView(row)
        }
    }

    private fun setupInteractions() {
        binding.btnBack.setOnClickListener {
            finish()
        }

        val chips = listOf(
            binding.chipPoseSquat to "squat",
            binding.chipPosePushup to "pushup",
            binding.chipPosePlank to "plank"
        )

        fun updateChipSelection(selectedKey: String) {
            selectedExerciseType = selectedKey
            chips.forEach { (view, key) ->
                if (key == selectedKey) {
                    view.background = ContextCompat.getDrawable(this, R.drawable.bg_subtab_pill_active)
                    view.setTextColor(ContextCompat.getColor(this, R.color.white))
                } else {
                    view.background = ContextCompat.getDrawable(this, R.drawable.bg_tag_chip)
                    view.setTextColor(ContextCompat.getColor(this, R.color.text_dark))
                }
            }
        }

        chips.forEach { (view, key) ->
            view.setOnClickListener { updateChipSelection(key) }
        }
        updateChipSelection("squat")

        binding.btnStartAiPoseSession.setOnClickListener {
            val intent = Intent(this, AiPoseActiveSessionActivity::class.java).apply {
                putExtra("EXERCISE_TYPE", selectedExerciseType)
                poseExerciseIds[selectedExerciseType]?.let { putExtra("EXERCISE_ID", it) }
            }
            startActivity(intent)
        }
    }

    private fun setupBottomNav() {
        binding.bottomNavigation.setupBottomNav(this, BottomNavTab.WORKOUTS)
    }
}

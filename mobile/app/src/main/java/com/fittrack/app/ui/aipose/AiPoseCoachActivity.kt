package com.fittrack.app.ui.aipose

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.widget.LinearLayout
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
                    poseExerciseIds.putAll(PoseExerciseCatalog.mapExerciseIds(items))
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

        val dp = resources.displayMetrics.density
        val padPx = (12 * dp).toInt()
        val topMarginPx = (8 * dp).toInt()

        val chips = PoseExerciseCatalog.ALL.mapIndexed { idx, option ->
            val tv = TextView(this).apply {
                text = option.label
                textSize = 13f
                setPadding(padPx, padPx, padPx, padPx)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx > 0) topMargin = topMarginPx
                }
            }
            binding.llPoseExerciseChips.addView(tv)
            tv to option.key
        }

        fun updateChipSelection(selectedKey: String) {
            selectedExerciseType = selectedKey
            chips.forEach { (view, key) ->
                if (key == selectedKey) {
                    view.background = ContextCompat.getDrawable(this, R.drawable.bg_subtab_pill_active)
                    view.setTextColor(ContextCompat.getColor(this, R.color.on_primary))
                    view.setTypeface(null, Typeface.BOLD)
                } else {
                    view.background = ContextCompat.getDrawable(this, R.drawable.bg_tag_chip)
                    view.setTextColor(ContextCompat.getColor(this, R.color.text_dark))
                    view.setTypeface(null, Typeface.NORMAL)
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

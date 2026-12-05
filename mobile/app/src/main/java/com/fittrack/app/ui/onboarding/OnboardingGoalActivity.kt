package com.fittrack.app.ui.onboarding

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityOnboardingGoalBinding

class OnboardingGoalActivity : BaseActivity() {

    private lateinit var binding: ActivityOnboardingGoalBinding
    private lateinit var session: SessionManager
    private var selectedGoal = "gain_muscle"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingGoalBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(this, binding.root)
        com.fittrack.app.util.MotionHelper.attachPressScale(
            binding.cardBuildMuscle, binding.cardGainStrength, binding.cardFatLoss, binding.btnContinue
        )

        session = SessionManager.getInstance(this)
        selectedGoal = session.obGoal

        updateSelectionUI()

        binding.btnBack.setOnClickListener {
            finish()
        }

        binding.cardBuildMuscle.setOnClickListener {
            selectedGoal = "gain_muscle"
            session.obGoal = "gain_muscle"
            updateSelectionUI()
        }

        binding.cardGainStrength.setOnClickListener {
            selectedGoal = "gain_strength"
            session.obGoal = "gain_strength"
            updateSelectionUI()
        }

        binding.cardFatLoss.setOnClickListener {
            selectedGoal = "lose_weight"
            session.obGoal = "lose_weight"
            updateSelectionUI()
        }

        binding.btnContinue.setOnClickListener {
            session.obGoal = selectedGoal
            startActivity(Intent(this, OnboardingExperienceActivity::class.java))
        }
    }

    private fun updateSelectionUI() {
        OnboardingStyleHelper.applySelectableCardStyle(binding.cardBuildMuscle, selectedGoal == "gain_muscle")
        OnboardingStyleHelper.applySelectableCardStyle(binding.cardGainStrength, selectedGoal == "gain_strength")
        OnboardingStyleHelper.applySelectableCardStyle(binding.cardFatLoss, selectedGoal == "lose_weight")
    }
}

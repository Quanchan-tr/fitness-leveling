package com.fittrack.app.ui.onboarding

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityOnboardingExperienceBinding

class OnboardingExperienceActivity : BaseActivity() {

    private lateinit var binding: ActivityOnboardingExperienceBinding
    private lateinit var session: SessionManager
    private var selectedExperience = "intermediate"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingExperienceBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(this, binding.root)
        com.fittrack.app.util.MotionHelper.attachPressScale(
            binding.cardBeginner, binding.cardIntermediate, binding.cardAdvanced, binding.btnContinue
        )

        session = SessionManager.getInstance(this)
        selectedExperience = session.obExperience

        updateSelectionUI()

        binding.btnBack.setOnClickListener {
            finish()
        }

        binding.cardBeginner.setOnClickListener {
            selectedExperience = "beginner"
            session.obExperience = "beginner"
            updateSelectionUI()
        }

        binding.cardIntermediate.setOnClickListener {
            selectedExperience = "intermediate"
            session.obExperience = "intermediate"
            updateSelectionUI()
        }

        binding.cardAdvanced.setOnClickListener {
            selectedExperience = "advanced"
            session.obExperience = "advanced"
            updateSelectionUI()
        }

        binding.btnContinue.setOnClickListener {
            session.obExperience = selectedExperience
            startActivity(Intent(this, OnboardingGuideActivity::class.java))
        }
    }

    private fun updateSelectionUI() {
        OnboardingStyleHelper.applySelectableCardStyle(binding.cardBeginner, selectedExperience == "beginner")
        OnboardingStyleHelper.applySelectableCardStyle(binding.cardIntermediate, selectedExperience == "intermediate")
        OnboardingStyleHelper.applySelectableCardStyle(binding.cardAdvanced, selectedExperience == "advanced")
    }
}

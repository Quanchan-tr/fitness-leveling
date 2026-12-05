package com.fittrack.app.ui.onboarding

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.databinding.ActivityOnboardingGuideBinding

class OnboardingGuideActivity : BaseActivity() {

    private lateinit var binding: ActivityOnboardingGuideBinding
    private var isGuided = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingGuideBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(this, binding.root)
        com.fittrack.app.util.MotionHelper.attachPressScale(
            binding.cardGuided, binding.cardBuildOwn, binding.btnContinue
        )

        updateSelectionUI()

        binding.btnBack.setOnClickListener {
            finish()
        }

        binding.btnSkip.setOnClickListener {
            startActivity(Intent(this, OnboardingFrequencyActivity::class.java))
        }

        binding.cardBuildOwn.setOnClickListener {
            isGuided = false
            updateSelectionUI()
        }

        binding.cardGuided.setOnClickListener {
            isGuided = true
            updateSelectionUI()
        }

        binding.btnContinue.setOnClickListener {
            startActivity(Intent(this, OnboardingFrequencyActivity::class.java))
        }
    }

    private fun updateSelectionUI() {
        OnboardingStyleHelper.applySelectableCardStyle(binding.cardGuided, isGuided)
        OnboardingStyleHelper.applySelectableCardStyle(binding.cardBuildOwn, !isGuided)
    }
}

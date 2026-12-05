package com.fittrack.app.ui.onboarding

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityOnboardingGenderBinding

class OnboardingGenderActivity : BaseActivity() {

    private lateinit var binding: ActivityOnboardingGenderBinding
    private lateinit var session: SessionManager
    private var selectedGender = "male"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingGenderBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(this, binding.root)
        com.fittrack.app.util.MotionHelper.attachPressScale(
            binding.cardMale, binding.cardFemale, binding.cardOther, binding.btnContinue
        )

        session = SessionManager.getInstance(this)
        selectedGender = session.obGender

        updateSelectionUI()

        binding.btnBack.setOnClickListener {
            finish()
        }

        binding.cardMale.setOnClickListener {
            selectedGender = "male"
            session.obGender = "male"
            updateSelectionUI()
        }

        binding.cardFemale.setOnClickListener {
            selectedGender = "female"
            session.obGender = "female"
            updateSelectionUI()
        }

        binding.cardOther.setOnClickListener {
            selectedGender = "other"
            session.obGender = "other"
            updateSelectionUI()
        }

        binding.btnContinue.setOnClickListener {
            session.obGender = selectedGender
            startActivity(Intent(this, OnboardingBirthdayActivity::class.java))
        }
    }

    private fun updateSelectionUI() {
        OnboardingStyleHelper.applySelectableCardStyle(binding.cardMale, selectedGender == "male")
        OnboardingStyleHelper.applySelectableCardStyle(binding.cardFemale, selectedGender == "female")
        OnboardingStyleHelper.applySelectableCardStyle(binding.cardOther, selectedGender == "other")
    }
}

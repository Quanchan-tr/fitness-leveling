package com.fittrack.app.ui.onboarding

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.databinding.ActivityOnboardingDestinationBinding

class OnboardingDestinationActivity : BaseActivity() {

    private lateinit var binding: ActivityOnboardingDestinationBinding
    private var selectedDest = "large_gym"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingDestinationBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(this, binding.root)
        com.fittrack.app.util.MotionHelper.attachPressScale(
            binding.cardLargeGym, binding.cardCommercialGym, binding.cardGarageGym, binding.cardAtHome, binding.btnContinue
        )

        val destinationCards = listOf(
            binding.cardLargeGym to "large_gym",
            binding.cardCommercialGym to "commercial_gym",
            binding.cardGarageGym to "garage_gym",
            binding.cardAtHome to "at_home"
        )

        fun updateUI() {
            destinationCards.forEach { (view, key) ->
                OnboardingStyleHelper.applySelectableCardStyle(view, key == selectedDest)
            }
        }

        updateUI()

        binding.btnBack.setOnClickListener {
            finish()
        }

        destinationCards.forEach { (view, key) ->
            view.setOnClickListener {
                selectedDest = key
                updateUI()
            }
        }

        binding.btnContinue.setOnClickListener {
            startActivity(Intent(this, OnboardingEquipmentActivity::class.java))
        }
    }
}

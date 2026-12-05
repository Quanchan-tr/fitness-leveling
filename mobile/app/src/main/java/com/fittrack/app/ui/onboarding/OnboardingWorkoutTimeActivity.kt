package com.fittrack.app.ui.onboarding

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.databinding.ActivityOnboardingWorkoutTimeBinding

class OnboardingWorkoutTimeActivity : BaseActivity() {

    private lateinit var binding: ActivityOnboardingWorkoutTimeBinding
    private var selectedMinutes = 60

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingWorkoutTimeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(this, binding.root)
        com.fittrack.app.util.MotionHelper.attachPressScale(
            binding.cardTime40m, binding.cardTime60m, binding.cardTime80m, binding.btnContinue
        )

        val session = com.fittrack.app.data.session.SessionManager.getInstance(this)
        selectedMinutes = session.obWorkoutTime

        val timeOptions = listOf(
            binding.cardTime40m to 40,
            binding.cardTime60m to 60,
            binding.cardTime80m to 80
        )

        fun updateUI() {
            timeOptions.forEach { (view, mins) ->
                OnboardingStyleHelper.applySelectableCardStyle(view, mins == selectedMinutes)
            }
        }

        updateUI()

        binding.btnBack.setOnClickListener {
            finish()
        }

        timeOptions.forEach { (view, mins) ->
            view.setOnClickListener {
                selectedMinutes = mins
                updateUI()
            }
        }

        binding.btnContinue.setOnClickListener {
            com.fittrack.app.data.session.SessionManager.getInstance(this).obWorkoutTime = selectedMinutes
            startActivity(Intent(this, OnboardingFocusMuscleActivity::class.java))
        }
    }
}

package com.fittrack.app.ui.onboarding

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityOnboardingFrequencyBinding

class OnboardingFrequencyActivity : BaseActivity() {

    private lateinit var binding: ActivityOnboardingFrequencyBinding
    private lateinit var session: SessionManager
    private var selectedFreq = 4

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingFrequencyBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(this, binding.root)
        com.fittrack.app.util.MotionHelper.attachPressScale(
            binding.cardFreq1, binding.cardFreq2, binding.cardFreq3,
            binding.cardFreq4, binding.cardFreq5, binding.cardFreq6, binding.btnContinue
        )

        session = SessionManager.getInstance(this)
        selectedFreq = session.obFrequency

        val freqCards = listOf(
            binding.cardFreq1 to 1,
            binding.cardFreq2 to 2,
            binding.cardFreq3 to 3,
            binding.cardFreq4 to 4,
            binding.cardFreq5 to 5,
            binding.cardFreq6 to 6
        )

        fun updateUI() {
            freqCards.forEach { (view, freq) ->
                OnboardingStyleHelper.applySelectableCardStyle(view, freq == selectedFreq)
            }
        }

        updateUI()

        binding.btnBack.setOnClickListener {
            finish()
        }

        freqCards.forEach { (view, freq) ->
            view.setOnClickListener {
                selectedFreq = freq
                session.obFrequency = freq
                updateUI()
            }
        }

        binding.btnContinue.setOnClickListener {
            session.obFrequency = selectedFreq
            startActivity(Intent(this, OnboardingWorkoutTimeActivity::class.java))
        }
    }
}

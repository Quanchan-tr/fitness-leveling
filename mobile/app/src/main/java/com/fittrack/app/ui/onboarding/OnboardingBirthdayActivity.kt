package com.fittrack.app.ui.onboarding

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.NumberPicker
import androidx.appcompat.app.AppCompatActivity
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityOnboardingBirthdayBinding
import java.time.LocalDate

class OnboardingBirthdayActivity : BaseActivity() {

    private lateinit var binding: ActivityOnboardingBirthdayBinding
    private lateinit var session: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingBirthdayBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(this, binding.root)
        com.fittrack.app.util.MotionHelper.attachPressScale(binding.btnContinue)

        session = SessionManager.getInstance(this)
        val (initYear, initMonth, initDay) = OnboardingInputValidator.parseBirthDateIso(session.obBirthDate)

        val currentYear = LocalDate.now().year
        val minYear = currentYear - 100
        val maxYear = currentYear - 10

        binding.pickerYear.apply {
            descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
            minValue = minYear
            maxValue = maxYear
            wrapSelectorWheel = false
            value = initYear.coerceIn(minYear, maxYear)
        }

        val fullMonths = OnboardingInputValidator.FULL_VIETNAMESE_MONTHS.toTypedArray()
        binding.pickerMonth.apply {
            descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
            minValue = 1
            maxValue = 12
            displayedValues = fullMonths
            wrapSelectorWheel = true
            value = initMonth.coerceIn(1, 12)
        }

        binding.pickerDay.apply {
            descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
            minValue = 1
            maxValue = OnboardingInputValidator.daysInMonth(binding.pickerYear.value, binding.pickerMonth.value)
            wrapSelectorWheel = true
            value = initDay.coerceIn(1, maxValue)
        }

        fun syncDayMaxAndPreview() {
            val year = binding.pickerYear.value
            val month = binding.pickerMonth.value
            val maxDay = OnboardingInputValidator.daysInMonth(year, month)
            if (binding.pickerDay.value > maxDay) {
                binding.pickerDay.value = maxDay
            }
            binding.pickerDay.maxValue = maxDay
            binding.tvSelectedDatePreview.text =
                OnboardingInputValidator.formatBirthDateVi(year, month, binding.pickerDay.value)
            binding.tvBirthdayError.visibility = View.GONE
        }

        syncDayMaxAndPreview()

        binding.pickerYear.setOnValueChangedListener { _, _, _ -> syncDayMaxAndPreview() }
        binding.pickerMonth.setOnValueChangedListener { _, _, _ -> syncDayMaxAndPreview() }
        binding.pickerDay.setOnValueChangedListener { _, _, _ -> syncDayMaxAndPreview() }

        binding.btnBack.setOnClickListener {
            finish()
        }

        binding.btnContinue.setOnClickListener {
            val year = binding.pickerYear.value
            val month = binding.pickerMonth.value
            val day = binding.pickerDay.value
            val error = OnboardingInputValidator.validateBirthDate(year, month, day)
            if (error != null) {
                binding.tvBirthdayError.text = error
                binding.tvBirthdayError.visibility = View.VISIBLE
                return@setOnClickListener
            }

            session.obBirthDate = OnboardingInputValidator.formatBirthDateIso(year, month, day)
            startActivity(Intent(this, OnboardingWeightActivity::class.java))
        }
    }
}

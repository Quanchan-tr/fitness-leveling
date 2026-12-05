package com.fittrack.app.ui.onboarding

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AppCompatActivity
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityOnboardingHeightBinding

class OnboardingHeightActivity : BaseActivity() {

    private lateinit var binding: ActivityOnboardingHeightBinding
    private lateinit var session: SessionManager

    private var currentHeightCm: Double = 175.0
    private var useFt: Boolean = false
    private var isSyncingFromSlider = false
    private var isSyncingFromInput = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingHeightBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(this, binding.root, includeIme = true)
        com.fittrack.app.util.MotionHelper.attachPressScale(binding.btnContinue)

        session = SessionManager.getInstance(this)
        currentHeightCm = OnboardingInputValidator.roundOneDecimal(
            session.obHeightCm.coerceIn(
                OnboardingInputValidator.MIN_HEIGHT_CM,
                OnboardingInputValidator.MAX_HEIGHT_CM
            )
        )

        syncUiFromHeight(updateInputText = true, updateSlider = true)
        updateUnitStyles()
        setupListeners()
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finish() }

        binding.btnUnitCm.setOnClickListener {
            if (!useFt) return@setOnClickListener
            useFt = false
            updateUnitStyles()
            syncUiFromHeight(updateInputText = true, updateSlider = false)
        }

        binding.btnUnitFt.setOnClickListener {
            if (useFt) return@setOnClickListener
            useFt = true
            updateUnitStyles()
            syncUiFromHeight(updateInputText = true, updateSlider = false)
        }

        binding.sliderHeight.addOnChangeListener { _, value, fromUser ->
            if (!fromUser || isSyncingFromInput) return@addOnChangeListener
            isSyncingFromSlider = true
            currentHeightCm = OnboardingInputValidator.sliderTenthsToCm(value.toInt())
            session.obHeightCm = currentHeightCm
            syncUiFromHeight(updateInputText = true, updateSlider = false)
            clearError()
            isSyncingFromSlider = false
        }

        binding.edtHeightValue.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isSyncingFromSlider) return
                val raw = s?.toString().orEmpty()
                if (raw.endsWith(".") || raw.endsWith(",")) return
                val res = OnboardingInputValidator.validateHeightCm(raw, useFt)
                if (res.isValid && res.value != null) {
                    isSyncingFromInput = true
                    currentHeightCm = res.value
                    session.obHeightCm = currentHeightCm
                    syncUiFromHeight(updateInputText = false, updateSlider = true)
                    clearError()
                    isSyncingFromInput = false
                }
            }
        })

        binding.edtHeightValue.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                val res = OnboardingInputValidator.validateHeightCm(
                    binding.edtHeightValue.text?.toString().orEmpty(),
                    useFt
                )
                if (res.isValid && res.value != null) {
                    currentHeightCm = res.value
                    syncUiFromHeight(updateInputText = true, updateSlider = true)
                    clearError()
                } else {
                    showError(res.errorMessage ?: "Giá trị không hợp lệ")
                }
            }
            false
        }

        binding.btnContinue.setOnClickListener {
            val raw = binding.edtHeightValue.text?.toString().orEmpty()
            val result = OnboardingInputValidator.validateHeightCm(raw, useFt)
            if (!result.isValid || result.value == null) {
                showError(result.errorMessage ?: "Vui lòng nhập chiều cao hợp lệ")
                return@setOnClickListener
            }

            currentHeightCm = result.value
            session.obHeightCm = currentHeightCm
            startActivity(Intent(this, OnboardingGoalActivity::class.java))
        }
    }

    private fun updateUnitStyles() {
        if (useFt) {
            OnboardingStyleHelper.applySegmentToggleStyle(binding.btnUnitFt, binding.btnUnitCm)
            binding.tvHeightUnit.text = "ft"
            binding.tvHeightMin.text = "${OnboardingInputValidator.formatOneDecimal(OnboardingInputValidator.cmToFeet(80.0))} ft"
            binding.tvHeightMid.text = "${OnboardingInputValidator.formatOneDecimal(OnboardingInputValidator.cmToFeet(165.0))} ft"
            binding.tvHeightMax.text = "${OnboardingInputValidator.formatOneDecimal(OnboardingInputValidator.cmToFeet(250.0))} ft"
        } else {
            OnboardingStyleHelper.applySegmentToggleStyle(binding.btnUnitCm, binding.btnUnitFt)
            binding.tvHeightUnit.text = "cm"
            binding.tvHeightMin.text = "80 cm"
            binding.tvHeightMid.text = "165 cm"
            binding.tvHeightMax.text = "250 cm"
        }
    }

    private fun syncUiFromHeight(updateInputText: Boolean, updateSlider: Boolean) {
        if (updateInputText) {
            val displayVal = if (useFt) {
                OnboardingInputValidator.cmToFeet(currentHeightCm)
            } else {
                currentHeightCm
            }
            val formatted = OnboardingInputValidator.formatOneDecimal(displayVal)
            if (binding.edtHeightValue.text?.toString() != formatted) {
                binding.edtHeightValue.setText(formatted)
                binding.edtHeightValue.setSelection(formatted.length)
            }
        }
        if (updateSlider) {
            val sliderVal = OnboardingInputValidator.cmToSliderTenths(currentHeightCm).toFloat()
            if (binding.sliderHeight.value != sliderVal) {
                binding.sliderHeight.value = sliderVal
            }
        }
    }

    private fun showError(msg: String) {
        binding.tvHeightError.text = msg
        binding.tvHeightError.visibility = View.VISIBLE
    }

    private fun clearError() {
        binding.tvHeightError.visibility = View.GONE
    }
}

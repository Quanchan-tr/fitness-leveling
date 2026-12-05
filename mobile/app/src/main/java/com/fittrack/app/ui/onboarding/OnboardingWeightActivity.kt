package com.fittrack.app.ui.onboarding

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AppCompatActivity
import com.fittrack.app.R
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityOnboardingWeightBinding

class OnboardingWeightActivity : BaseActivity() {

    private lateinit var binding: ActivityOnboardingWeightBinding
    private lateinit var session: SessionManager

    private var currentWeightKg: Double = 70.0
    private var useLbs: Boolean = false
    private var isSyncingFromSlider = false
    private var isSyncingFromInput = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingWeightBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(this, binding.root, includeIme = true)
        com.fittrack.app.util.MotionHelper.attachPressScale(binding.btnContinue)

        session = SessionManager.getInstance(this)
        currentWeightKg = OnboardingInputValidator.roundOneDecimal(
            session.obWeightKg.coerceIn(
                OnboardingInputValidator.MIN_WEIGHT_KG,
                OnboardingInputValidator.MAX_WEIGHT_KG
            )
        )

        syncUiFromWeight(updateInputText = true, updateSlider = true)
        updateUnitStyles()
        setupListeners()
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finish() }

        binding.btnUnitKg.setOnClickListener {
            if (!useLbs) return@setOnClickListener
            useLbs = false
            updateUnitStyles()
            syncUiFromWeight(updateInputText = true, updateSlider = false)
        }

        binding.btnUnitLbs.setOnClickListener {
            if (useLbs) return@setOnClickListener
            useLbs = true
            updateUnitStyles()
            syncUiFromWeight(updateInputText = true, updateSlider = false)
        }

        binding.sliderWeight.addOnChangeListener { _, value, fromUser ->
            if (!fromUser || isSyncingFromInput) return@addOnChangeListener
            isSyncingFromSlider = true
            currentWeightKg = OnboardingInputValidator.sliderTenthsToKg(value.toInt())
            session.obWeightKg = currentWeightKg
            syncUiFromWeight(updateInputText = true, updateSlider = false)
            clearError()
            isSyncingFromSlider = false
        }

        binding.edtWeightValue.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (isSyncingFromSlider) return
                val raw = s?.toString().orEmpty()
                if (raw.endsWith(".") || raw.endsWith(",")) return
                val res = OnboardingInputValidator.validateWeightKg(raw, useLbs)
                if (res.isValid && res.value != null) {
                    isSyncingFromInput = true
                    currentWeightKg = res.value
                    session.obWeightKg = currentWeightKg
                    syncUiFromWeight(updateInputText = false, updateSlider = true)
                    clearError()
                    isSyncingFromInput = false
                }
            }
        })

        binding.edtWeightValue.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                val res = OnboardingInputValidator.validateWeightKg(
                    binding.edtWeightValue.text?.toString().orEmpty(),
                    useLbs
                )
                if (res.isValid && res.value != null) {
                    currentWeightKg = res.value
                    syncUiFromWeight(updateInputText = true, updateSlider = true)
                    clearError()
                } else {
                    showError(res.errorMessage ?: "Giá trị không hợp lệ")
                }
            }
            false
        }

        binding.btnContinue.setOnClickListener {
            val raw = binding.edtWeightValue.text?.toString().orEmpty()
            val result = OnboardingInputValidator.validateWeightKg(raw, useLbs)
            if (!result.isValid || result.value == null) {
                showError(result.errorMessage ?: "Vui lòng nhập cân nặng hợp lệ")
                return@setOnClickListener
            }

            currentWeightKg = result.value
            session.obWeightKg = currentWeightKg
            startActivity(Intent(this, OnboardingHeightActivity::class.java))
        }
    }

    private fun updateUnitStyles() {
        if (useLbs) {
            OnboardingStyleHelper.applySegmentToggleStyle(binding.btnUnitLbs, binding.btnUnitKg)
            binding.tvWeightUnit.text = getString(R.string.unit_lbs)
            binding.tvWeightMin.text = "${OnboardingInputValidator.formatOneDecimal(OnboardingInputValidator.kgToLbs(20.0))} lbs"
            binding.tvWeightMid.text = "${OnboardingInputValidator.formatOneDecimal(OnboardingInputValidator.kgToLbs(110.0))} lbs"
            binding.tvWeightMax.text = "${OnboardingInputValidator.formatOneDecimal(OnboardingInputValidator.kgToLbs(200.0))} lbs"
        } else {
            OnboardingStyleHelper.applySegmentToggleStyle(binding.btnUnitKg, binding.btnUnitLbs)
            binding.tvWeightUnit.text = getString(R.string.unit_kg)
            binding.tvWeightMin.text = "20.0 kg"
            binding.tvWeightMid.text = "110.0 kg"
            binding.tvWeightMax.text = "200.0 kg"
        }
    }

    private fun syncUiFromWeight(updateInputText: Boolean, updateSlider: Boolean) {
        if (updateInputText) {
            val displayVal = if (useLbs) {
                OnboardingInputValidator.kgToLbs(currentWeightKg)
            } else {
                currentWeightKg
            }
            val formatted = OnboardingInputValidator.formatOneDecimal(displayVal)
            if (binding.edtWeightValue.text?.toString() != formatted) {
                binding.edtWeightValue.setText(formatted)
                binding.edtWeightValue.setSelection(formatted.length)
            }
        }
        if (updateSlider) {
            val tenths = OnboardingInputValidator.kgToSliderTenths(currentWeightKg).toFloat()
            if (binding.sliderWeight.value != tenths) {
                binding.sliderWeight.value = tenths
            }
        }
    }

    private fun showError(msg: String) {
        binding.tvWeightError.text = msg
        binding.tvWeightError.visibility = View.VISIBLE
    }

    private fun clearError() {
        binding.tvWeightError.visibility = View.GONE
    }
}

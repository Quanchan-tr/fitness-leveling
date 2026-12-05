package com.fittrack.app.ui.modal

import com.fittrack.app.ui.BaseActivity
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.CreateBodyMetricRequest
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityModalLogMetricsBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LogMetricsModalActivity : BaseActivity() {

    private lateinit var binding: ActivityModalLogMetricsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityModalLogMetricsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applyBottomSheetInsets(
            this,
            binding.rootContainer,
            binding.cardModal
        )
        com.fittrack.app.util.MotionHelper.attachPressScale(binding.btnSaveMetrics)

        binding.btnCloseMetrics.setOnClickListener { finish() }
        binding.rootContainer.setOnClickListener { finish() }
        binding.cardModal.setOnClickListener { /* prevent dismiss */ }

        val bmiWatcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                calculateBmi()
            }
            override fun afterTextChanged(s: Editable?) {}
        }

        binding.etWeight.addTextChangedListener(bmiWatcher)
        binding.etHeight.addTextChangedListener(bmiWatcher)

        val session = SessionManager.getInstance(this)
        binding.etWeight.setText(com.fittrack.app.ui.onboarding.OnboardingInputValidator.formatOneDecimal(session.userWeightKg))
        binding.etHeight.setText(com.fittrack.app.ui.onboarding.OnboardingInputValidator.formatOneDecimal(session.userHeightCm))
        calculateBmi()

        binding.btnSaveMetrics.setOnClickListener {
            handleSaveMetrics()
        }
    }

    private fun handleSaveMetrics() {
        val weightStr = binding.etWeight.text.toString().trim().replace(',', '.')
        val heightStr = binding.etHeight.text.toString().trim().replace(',', '.')
        val fatStr = binding.etBodyFat.text.toString().trim().replace(',', '.')

        val weightKg = weightStr.toDoubleOrNull()
        if (weightKg == null || weightKg < 20.0 || weightKg > 300.0) {
            Toast.makeText(this, "Vui lòng nhập cân nặng hợp lệ (20.0 – 300.0 kg)", Toast.LENGTH_SHORT).show()
            return
        }

        val fatPct = if (fatStr.isEmpty()) null else fatStr.toDoubleOrNull()
        if (fatStr.isNotEmpty() && (fatPct == null || fatPct < 0.0 || fatPct > 100.0)) {
            Toast.makeText(this, "Tỷ lệ mỡ cơ thể hợp lệ từ 0% đến 100%", Toast.LENGTH_SHORT).show()
            return
        }

        val heightCm = if (heightStr.isEmpty()) null else heightStr.toDoubleOrNull()
        if (heightStr.isNotEmpty() && (heightCm == null || heightCm < 80.0 || heightCm > 250.0)) {
            Toast.makeText(this, "Chiều cao hợp lệ từ 80.0 đến 250.0 cm", Toast.LENGTH_SHORT).show()
            return
        }

        val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val session = SessionManager.getInstance(this)

        if (!session.isLoggedIn) {
            Toast.makeText(this, "Vui lòng đăng nhập để lưu chỉ số", Toast.LENGTH_SHORT).show()
            return
        }

        binding.btnSaveMetrics.isEnabled = false
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@LogMetricsModalActivity).createBodyMetric(
                        CreateBodyMetricRequest(
                            logDate = todayStr,
                            weightKg = weightKg,
                            bodyFatPct = fatPct,
                            heightCm = heightCm
                        )
                    )
                }
                if (res.isSuccessful) {
                    session.userWeightKg = weightKg
                    heightCm?.let { session.userHeightCm = it }
                    session.pushNotification(
                        title = "Đã cập nhật chỉ số cơ thể",
                        message = "Cân nặng hiện tại: $weightStr kg",
                        category = "metrics"
                    )
                    val resultIntent = Intent().apply {
                        putExtra("SAVED_WEIGHT", weightStr)
                        if (heightStr.isNotEmpty()) putExtra("SAVED_HEIGHT", heightStr)
                        if (fatStr.isNotEmpty()) putExtra("SAVED_FAT", fatStr)
                    }
                    setResult(Activity.RESULT_OK, resultIntent)
                    Toast.makeText(this@LogMetricsModalActivity, "✓ Đã lưu số đo thể chất!", Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    binding.btnSaveMetrics.isEnabled = true
                    val errMsg = com.fittrack.app.util.ApiErrorParser.extractMessage(
                        res,
                        "Không thể lưu chỉ số (${res.code()})"
                    )
                    Toast.makeText(this@LogMetricsModalActivity, errMsg, Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                binding.btnSaveMetrics.isEnabled = true
                Toast.makeText(this@LogMetricsModalActivity, "Lỗi kết nối máy chủ. Vui lòng thử lại.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun calculateBmi() {
        val w = binding.etWeight.text.toString().toFloatOrNull()
        val h = binding.etHeight.text.toString().toFloatOrNull()
        if (w != null && h != null && h > 0) {
            val heightM = h / 100f
            val bmi = w / (heightM * heightM)
            val rounded = String.format(java.util.Locale.US, "%.1f", bmi)
            val desc = when {
                bmi < 18.5 -> "Gầy"
                bmi in 18.5..24.9 -> "Bình thường"
                bmi in 25.0..29.9 -> "Thừa cân"
                else -> "Béo phì"
            }
            binding.tvBmiResult.text = "$rounded ($desc)"
        }
    }
}

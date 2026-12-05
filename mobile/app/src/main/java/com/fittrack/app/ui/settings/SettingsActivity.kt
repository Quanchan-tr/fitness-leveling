package com.fittrack.app.ui.settings

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.MainActivity
import com.fittrack.app.R
import com.fittrack.app.ui.BaseActivity
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.ChangePasswordRequest
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivitySettingsBinding
import com.fittrack.app.databinding.SheetRingtonePickerBinding
import com.fittrack.app.util.FitTrackDialogHelper
import com.fittrack.app.util.MotionHelper
import com.fittrack.app.util.RestAlarmPlayer
import com.fittrack.app.util.WindowInsetsHelper
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : BaseActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var session: SessionManager
    private var activeRingtoneSheet: BottomSheetDialog? = null

    private val systemRingtoneLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (pickedUri != null) {
                val title = try {
                    RingtoneManager.getRingtone(this, pickedUri)?.getTitle(this) ?: "Nhạc chuông điện thoại"
                } catch (_: Exception) {
                    "Nhạc chuông điện thoại"
                }
                session.restRingtoneMode = RestAlarmPlayer.MODE_SYSTEM_URI
                session.restRingtoneUri = pickedUri.toString()
                session.restRingtoneTitle = title
                bindRestAlarmPreferences()
                activeRingtoneSheet?.dismiss()
                RestAlarmPlayer.previewSound(this, RestAlarmPlayer.MODE_SYSTEM_URI, pickedUri.toString())
                Snackbar.make(binding.root, "Đã chọn chuông: $title", Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.applySystemInsets(
            this, binding.root, binding.layoutHeader
        )

        session = SessionManager.getInstance(this)

        bindRealUserData()
        bindRestAlarmPreferences()
        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        bindRealUserData()
        bindRestAlarmPreferences()
    }

    override fun onPause() {
        super.onPause()
        RestAlarmPlayer.stopAlarm()
    }

    private fun bindRealUserData() {
        val name = session.userName
        val email = session.userEmail
        val level = session.userLevel

        binding.tvUserName.text = name.ifBlank { "Hội viên FitTrack" }
        binding.tvUserEmail.text = email
        binding.tvUserLevel.text = "Cấp $level • Hội viên FitTrack"
    }

    private fun bindRestAlarmPreferences() {
        binding.switchRestAlarm.isChecked = session.restAlarmEnabled
        binding.switchRestVibrate.isChecked = session.restVibrationEnabled
        binding.tvRestRingtoneVal.text = session.restRingtoneTitle
        binding.tvDefaultRestTimeVal.text = "${session.defaultRestSeconds} giây"
        binding.tvFontScaleVal.text = session.getFontScaleLabel()
    }

    private fun setupListeners() {
        MotionHelper.attachPressScale(
            binding.btnBack,
            binding.rowChangePassword,
            binding.rowRestRingtone,
            binding.rowDefaultRestTime,
            binding.rowFontScale,
            binding.btnLogout
        )

        binding.btnBack.setOnClickListener {
            finish()
        }

        binding.rowChangePassword.setOnClickListener {
            showChangePasswordDialog()
        }

        binding.switchRestAlarm.setOnCheckedChangeListener { _, isChecked ->
            session.restAlarmEnabled = isChecked
        }

        binding.switchRestVibrate.setOnCheckedChangeListener { _, isChecked ->
            session.restVibrationEnabled = isChecked
        }

        binding.rowRestRingtone.setOnClickListener {
            showRingtonePickerSheet()
        }

        binding.rowDefaultRestTime.setOnClickListener {
            showDefaultRestDurationPicker()
        }

        binding.switchNotifications.isChecked = session.notificationsEnabled
        binding.switchNotifications.setOnCheckedChangeListener { _, isChecked ->
            session.notificationsEnabled = isChecked
            Snackbar.make(
                binding.root,
                if (isChecked) "Đã bật thông báo nhắc nhở tập luyện" else "Đã tắt thông báo",
                Snackbar.LENGTH_SHORT
            ).show()
        }

        binding.switchDarkMode.isChecked = session.isDarkMode
        binding.switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
            session.isDarkMode = isChecked
            AppCompatDelegate.setDefaultNightMode(
                if (isChecked) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
        }

        binding.rowFontScale.setOnClickListener {
            showFontScalePicker()
        }

        binding.rowLanguage.setOnClickListener {
            Snackbar.make(binding.root, "Ứng dụng hiện đang sử dụng Tiếng Việt", Snackbar.LENGTH_SHORT).show()
        }

        binding.btnLogout.setOnClickListener {
            handleLogout()
        }
    }

    private fun showRingtonePickerSheet() {
        val dialog = BottomSheetDialog(this, com.fittrack.app.R.style.ThemeOverlay_FitTrack_BottomSheet)
        val sheetBinding = SheetRingtonePickerBinding.inflate(layoutInflater)
        dialog.setContentView(sheetBinding.root)
        activeRingtoneSheet = dialog

        val hasSystemUri = session.restRingtoneUri.isNotBlank()
        sheetBinding.rbSystemUri.text = if (hasSystemUri) {
            "Từ điện thoại: ${session.restRingtoneTitle}"
        } else {
            "Nhạc chuông điện thoại (Chưa chọn)"
        }
        sheetBinding.rbSystemUri.isEnabled = hasSystemUri

        when (session.restRingtoneMode) {
            RestAlarmPlayer.MODE_PRESET_BEEP -> sheetBinding.rbPresetBeep.isChecked = true
            RestAlarmPlayer.MODE_PRESET_CHIME -> sheetBinding.rbPresetChime.isChecked = true
            RestAlarmPlayer.MODE_SYSTEM_URI -> if (hasSystemUri) sheetBinding.rbSystemUri.isChecked = true else sheetBinding.rbPresetBell.isChecked = true
            else -> sheetBinding.rbPresetBell.isChecked = true
        }

        sheetBinding.rgRingtoneOptions.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                sheetBinding.rbPresetBell.id -> {
                    session.restRingtoneMode = RestAlarmPlayer.MODE_PRESET_BELL
                    session.restRingtoneTitle = "Chuông phòng tập (Mặc định)"
                    RestAlarmPlayer.previewSound(this, RestAlarmPlayer.MODE_PRESET_BELL)
                }
                sheetBinding.rbPresetBeep.id -> {
                    session.restRingtoneMode = RestAlarmPlayer.MODE_PRESET_BEEP
                    session.restRingtoneTitle = "Bíp thể thao dứt khoát"
                    RestAlarmPlayer.previewSound(this, RestAlarmPlayer.MODE_PRESET_BEEP)
                }
                sheetBinding.rbPresetChime.id -> {
                    session.restRingtoneMode = RestAlarmPlayer.MODE_PRESET_CHIME
                    session.restRingtoneTitle = "Chuông thanh nhẹ"
                    RestAlarmPlayer.previewSound(this, RestAlarmPlayer.MODE_PRESET_CHIME)
                }
                sheetBinding.rbSystemUri.id -> {
                    if (hasSystemUri) {
                        session.restRingtoneMode = RestAlarmPlayer.MODE_SYSTEM_URI
                        RestAlarmPlayer.previewSound(this, RestAlarmPlayer.MODE_SYSTEM_URI, session.restRingtoneUri)
                    }
                }
            }
            bindRestAlarmPreferences()
        }

        sheetBinding.btnPickSystemRingtone.setOnClickListener {
            RestAlarmPlayer.stopAlarm()
            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                putExtra(
                    RingtoneManager.EXTRA_RINGTONE_TYPE,
                    RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_RINGTONE
                )
                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Chọn nhạc chuông báo nghỉ")
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                if (session.restRingtoneUri.isNotBlank()) {
                    putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(session.restRingtoneUri))
                }
            }
            try {
                systemRingtoneLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(this, "Thiết bị không hỗ trợ trình chọn nhạc chuông", Toast.LENGTH_SHORT).show()
            }
        }

        sheetBinding.btnCloseRingtoneSheet.setOnClickListener {
            dialog.dismiss()
        }

        dialog.setOnDismissListener {
            RestAlarmPlayer.stopAlarm()
            activeRingtoneSheet = null
        }

        dialog.show()
    }

    private fun showFontScalePicker() {
        val options = listOf("Nhỏ (0.9x)", "Chuẩn (1.0x)", "Lớn (1.12x)")
        val values = listOf(
            SessionManager.FONT_SCALE_SMALL,
            SessionManager.FONT_SCALE_NORMAL,
            SessionManager.FONT_SCALE_LARGE
        )
        val checkedIdx = values.indexOfFirst { kotlin.math.abs(it - session.appFontScale) < 0.01f }.coerceAtLeast(1)

        FitTrackDialogHelper.showSingleChoiceDialog(
            context = this,
            title = "Cỡ chữ hiển thị",
            items = options,
            selectedIndex = checkedIdx,
            closeText = "Đóng"
        ) { which ->
            val selected = values[which]
            if (kotlin.math.abs(selected - session.appFontScale) > 0.001f) {
                session.appFontScale = selected
                recreate()
            }
        }
    }

    private fun showDefaultRestDurationPicker() {
        val options = listOf("30 giây", "60 giây (Mặc định)", "90 giây", "120 giây (2 phút)", "180 giây (3 phút)")
        val values = listOf(30, 60, 90, 120, 180)
        val checkedIdx = values.indexOf(session.defaultRestSeconds).coerceAtLeast(1)

        FitTrackDialogHelper.showSingleChoiceDialog(
            context = this,
            title = "Thời gian nghỉ mặc định",
            items = options,
            selectedIndex = checkedIdx,
            closeText = "Đóng"
        ) { which ->
            session.defaultRestSeconds = values[which]
            bindRestAlarmPreferences()
            Snackbar.make(binding.root, "Đã đặt thời gian nghỉ: ${options[which]}", Snackbar.LENGTH_SHORT).show()
        }
    }

    private fun showChangePasswordDialog() {
        val padH = WindowInsetsHelper.dpToPx(this, 20f)
        val padTop = WindowInsetsHelper.dpToPx(this, 10f)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padTop, padH, 0)
        }
        val inputCurrent = EditText(this).apply {
            hint = "Mật khẩu hiện tại"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val inputNew = EditText(this).apply {
            hint = "Mật khẩu mới (tối thiểu 8 ký tự)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val inputConfirm = EditText(this).apply {
            hint = "Xác nhận mật khẩu mới"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        container.addView(inputCurrent)
        container.addView(inputNew)
        container.addView(inputConfirm)

        AlertDialog.Builder(this)
            .setTitle("Đổi mật khẩu tài khoản")
            .setView(container)
            .setPositiveButton("Cập nhật") { _, _ ->
                val currentPass = inputCurrent.text.toString()
                val newPass = inputNew.text.toString()
                val confirmPass = inputConfirm.text.toString()

                if (currentPass.isBlank()) {
                    Toast.makeText(this, "Vui lòng nhập mật khẩu hiện tại", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (newPass.length < 8) {
                    Toast.makeText(this, "Mật khẩu mới phải có ít nhất 8 ký tự!", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (newPass != confirmPass) {
                    Toast.makeText(this, "Mật khẩu xác nhận không khớp!", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                lifecycleScope.launch {
                    try {
                        val res = withContext(Dispatchers.IO) {
                            ApiClient.getService(this@SettingsActivity).changePassword(
                                ChangePasswordRequest(
                                    currentPassword = currentPass,
                                    newPassword = newPass,
                                    newPasswordConfirmation = confirmPass
                                )
                            )
                        }
                        if (res.isSuccessful) {
                            Snackbar.make(binding.root, "Đã cập nhật mật khẩu mới thành công", Snackbar.LENGTH_LONG).show()
                        } else {
                            val errMsg = res.body()?.error?.message ?: "Không thể đổi mật khẩu. Vui lòng kiểm tra mật khẩu hiện tại."
                            Toast.makeText(this@SettingsActivity, errMsg, Toast.LENGTH_LONG).show()
                        }
                    } catch (_: Exception) {
                        Toast.makeText(this@SettingsActivity, "Không thể kết nối máy chủ. Vui lòng thử lại.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun handleLogout() {
        FitTrackDialogHelper.showConfirmDialog(
            context = this,
            title = "Đăng xuất tài khoản",
            message = "Bạn có chắc chắn muốn đăng xuất khỏi ứng dụng?",
            positiveText = "Đăng xuất",
            negativeText = "Hủy",
            isDestructive = true
        ) {
            lifecycleScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        ApiClient.getService(this@SettingsActivity).logout()
                    }
                } catch (_: Exception) {
                } finally {
                    session.clearSession()
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
                    val intent = Intent(this@SettingsActivity, MainActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                    finish()
                }
            }
        }
    }
}

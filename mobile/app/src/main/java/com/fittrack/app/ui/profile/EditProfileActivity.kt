package com.fittrack.app.ui.profile

import com.fittrack.app.ui.BaseActivity
import android.app.DatePickerDialog
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.UpdateProfileRequest
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityEditProfileBinding
import com.fittrack.app.ui.BottomNavTab
import com.fittrack.app.ui.setupBottomNav
import com.fittrack.app.util.loadAvatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class EditProfileActivity : BaseActivity() {

    private lateinit var binding: ActivityEditProfileBinding
    private lateinit var session: SessionManager

    private val goalOptions = listOf(
        Pair("gain_muscle", "Tăng cơ & Sức mạnh (Gain Muscle)"),
        Pair("lose_weight", "Giảm mỡ / Giảm cân (Cut)"),
        Pair("maintain", "Duy trì vóc dáng (Maintain)")
    )

    private val genderOptions = listOf(
        Pair("male", "Nam"),
        Pair("female", "Nữ"),
        Pair("other", "Khác")
    )

    private var selectedGoalKey: String = "gain_muscle"
    private var selectedGenderKey: String = "male"
    private var selectedBirthDateBackend: String? = null

    private val displayDateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    private val backendDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private val pickAvatarLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) uploadSelectedAvatar(uri)
    }

    private val fallbackAvatarLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) uploadSelectedAvatar(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEditProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)
        com.fittrack.app.util.WindowInsetsHelper.applySystemInsets(
            this,
            binding.root,
            binding.layoutHeader,
            binding.bottomNavigation.root,
            includeIme = true
        )

        session = SessionManager.getInstance(this)

        binding.ivAvatar.loadAvatar(session.userAvatarUrl)
        binding.flEditAvatar.setOnClickListener {
            try {
                pickAvatarLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            } catch (_: Exception) {
                fallbackAvatarLauncher.launch("image/*")
            }
        }

        setupPickers()

        binding.btnBack.setOnClickListener {
            finish()
        }

        binding.btnSaveTop.setOnClickListener {
            handleSaveProfile()
        }

        binding.btnSaveProfileChanges.setOnClickListener {
            handleSaveProfile()
        }

        binding.bottomNavigation.setupBottomNav(this, BottomNavTab.PROFILE)

        loadProfileData()
    }

    private fun setupPickers() {
        // Goal picker dropdown
        binding.etGoal.setOnClickListener {
            val labels = goalOptions.map { it.second }
            val currentIndex = goalOptions.indexOfFirst { it.first == selectedGoalKey }.coerceAtLeast(0)

            com.fittrack.app.util.FitTrackDialogHelper.showSingleChoiceDialog(
                context = this,
                title = "Chọn mục tiêu luyện tập",
                items = labels,
                selectedIndex = currentIndex,
                closeText = "Hủy"
            ) { which ->
                val chosen = goalOptions[which]
                selectedGoalKey = chosen.first
                binding.etGoal.setText(chosen.second)
            }
        }

        // Gender picker dropdown
        binding.etGender.setOnClickListener {
            val labels = genderOptions.map { it.second }
            val currentIndex = genderOptions.indexOfFirst { it.first == selectedGenderKey }.coerceAtLeast(0)

            com.fittrack.app.util.FitTrackDialogHelper.showSingleChoiceDialog(
                context = this,
                title = "Chọn giới tính",
                items = labels,
                selectedIndex = currentIndex,
                closeText = "Hủy"
            ) { which ->
                val chosen = genderOptions[which]
                selectedGenderKey = chosen.first
                binding.etGender.setText(chosen.second)
            }
        }

        // Birthday DatePickerDialog
        binding.etBirthday.setOnClickListener {
            val currentStr = binding.etBirthday.text.toString().trim()
            val cal = Calendar.getInstance()
            var year = 2000
            var month = 7 // August (0-indexed)
            var day = 15

            try {
                val parsed: Date? = displayDateFormat.parse(currentStr) ?: backendDateFormat.parse(currentStr)
                if (parsed != null) {
                    cal.time = parsed
                    year = cal.get(Calendar.YEAR)
                    month = cal.get(Calendar.MONTH)
                    day = cal.get(Calendar.DAY_OF_MONTH)
                }
            } catch (_: Exception) {}

            val datePicker = DatePickerDialog(
                this,
                { _, y, m, d ->
                    val displayStr = String.format(Locale.US, "%02d/%02d/%04d", d, m + 1, y)
                    val backendStr = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                    binding.etBirthday.setText(displayStr)
                    selectedBirthDateBackend = backendStr
                },
                year,
                month,
                day
            )
            // Birthday must be before today
            datePicker.datePicker.maxDate = System.currentTimeMillis() - (1000L * 60 * 60 * 24)
            datePicker.show()
        }
    }

    private fun loadProfileData() {
        if (!session.isLoggedIn) return

        binding.etFullName.setText(session.userName)

        lifecycleScope.launch {
            try {
                val response = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@EditProfileActivity).getMe()
                }
                if (response.isSuccessful && response.body()?.data != null) {
                    val user = response.body()!!.data!!
                    session.hydrateFromUserProfile(user)
                    binding.ivAvatar.loadAvatar(user.avatarUrl ?: session.userAvatarUrl)
                    binding.etFullName.setText(user.name)
                    user.heightCm?.let { binding.etHeight.setText(it.toString()) }
                    user.weightKg?.let { binding.etWeight.setText(it.toString()) }

                    // Format birthday to dd/MM/yyyy
                    user.birthDate?.let { rawDate ->
                        val formattedDate = try {
                            val parsed = backendDateFormat.parse(rawDate) ?: displayDateFormat.parse(rawDate)
                            if (parsed != null) displayDateFormat.format(parsed) else rawDate
                        } catch (_: Exception) {
                            rawDate
                        }
                        binding.etBirthday.setText(formattedDate)
                        selectedBirthDateBackend = try {
                            val parsed = displayDateFormat.parse(formattedDate)
                            if (parsed != null) backendDateFormat.format(parsed) else rawDate
                        } catch (_: Exception) {
                            rawDate
                        }
                    }

                    // Sync Gender dropdown
                    user.gender?.let { g ->
                        val found = genderOptions.find { it.first.equals(g, ignoreCase = true) }
                        if (found != null) {
                            selectedGenderKey = found.first
                            binding.etGender.setText(found.second)
                        }
                    }

                    // Sync Goal dropdown (normalize backend aliases)
                    user.goal?.let { g ->
                        val norm = com.fittrack.app.ui.onboarding.OnboardingInputValidator.normalizeGoalForApi(g)
                        val found = goalOptions.find { it.first.equals(g, ignoreCase = true) }
                            ?: goalOptions.find { it.first.equals(norm, ignoreCase = true) }
                        if (found != null) {
                            selectedGoalKey = found.first
                            binding.etGoal.setText(found.second)
                        }
                    }
                }
            } catch (_: Exception) {
                Toast.makeText(this@EditProfileActivity, "Không thể tải hồ sơ từ máy chủ.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun handleSaveProfile() {
        val name = binding.etFullName.text.toString().trim()
        val heightRaw = binding.etHeight.text.toString().trim().replace(",", ".")
        val weightRaw = binding.etWeight.text.toString().trim().replace(",", ".")
        val height = if (heightRaw.isEmpty()) null else heightRaw.toDoubleOrNull()
        val weight = if (weightRaw.isEmpty()) null else weightRaw.toDoubleOrNull()

        if (name.isEmpty()) {
            Toast.makeText(this, "Họ và tên không được để trống", Toast.LENGTH_SHORT).show()
            return
        }
        if (heightRaw.isNotEmpty() && (height == null || height < 80.0 || height > 250.0)) {
            Toast.makeText(this, "Chiều cao phải nằm trong khoảng 80 - 250 cm", Toast.LENGTH_SHORT).show()
            return
        }
        if (weightRaw.isNotEmpty() && (weight == null || weight < 20.0 || weight > 300.0)) {
            Toast.makeText(this, "Cân nặng phải nằm trong khoảng 20 - 300 kg", Toast.LENGTH_SHORT).show()
            return
        }

        // Normalize birthday to yyyy-MM-dd for backend
        val birthdayInput = binding.etBirthday.text.toString().trim()
        val birthdayBackend = selectedBirthDateBackend ?: run {
            if (birthdayInput.isNotEmpty()) {
                try {
                    val parsed = displayDateFormat.parse(birthdayInput)
                    if (parsed != null) backendDateFormat.format(parsed) else birthdayInput
                } catch (_: Exception) {
                    birthdayInput
                }
            } else null
        }

        val gender = selectedGenderKey
        val normalizedGoal = com.fittrack.app.ui.onboarding.OnboardingInputValidator.normalizeGoalForApi(selectedGoalKey)

        if (!session.isLoggedIn) {
            Toast.makeText(this, "Vui lòng đăng nhập để lưu hồ sơ lên máy chủ.", Toast.LENGTH_SHORT).show()
            return
        }

        binding.btnSaveTop.isEnabled = false
        binding.btnSaveProfileChanges.isEnabled = false
        lifecycleScope.launch {
            try {
                val req = UpdateProfileRequest(
                    name = name,
                    heightCm = height,
                    weightKg = weight,
                    birthDate = birthdayBackend,
                    gender = gender,
                    goal = normalizedGoal
                )
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@EditProfileActivity).updateProfile(req)
                }
                binding.btnSaveTop.isEnabled = true
                binding.btnSaveProfileChanges.isEnabled = true
                if (res.isSuccessful && res.body()?.data != null) {
                    session.userName = name
                    session.userGender = gender
                    height?.let { session.userHeightCm = it }
                    weight?.let { session.userWeightKg = it }
                    birthdayBackend?.let { session.userBirthDate = it }
                    session.userGoal = normalizedGoal
                    Toast.makeText(this@EditProfileActivity, "Cập nhật hồ sơ thành công!", Toast.LENGTH_SHORT).show()
                    setResult(RESULT_OK)
                    finish()
                } else {
                    val errMsg = com.fittrack.app.util.ApiErrorParser.extractMessage(
                        res,
                        "Lỗi máy chủ (${res.code()}): không thể lưu hồ sơ."
                    )
                    Toast.makeText(
                        this@EditProfileActivity,
                        errMsg,
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                binding.btnSaveTop.isEnabled = true
                binding.btnSaveProfileChanges.isEnabled = true
                Toast.makeText(
                    this@EditProfileActivity,
                    "Lỗi kết nối mạng: không thể cập nhật hồ sơ.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun uploadSelectedAvatar(uri: Uri) {
        if (!session.isLoggedIn) {
            Toast.makeText(this, "Vui lòng đăng nhập để đổi ảnh đại diện.", Toast.LENGTH_SHORT).show()
            return
        }

        binding.flEditAvatar.isEnabled = false
        lifecycleScope.launch {
            var tempFile: File? = null
            try {
                val prepared = withContext(Dispatchers.IO) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, bounds)
                    }
                    val maxOrig = maxOf(bounds.outWidth, bounds.outHeight)
                    if (maxOrig <= 0) return@withContext null

                    var sampleSize = 1
                    while (maxOrig / sampleSize > 1024) {
                        sampleSize *= 2
                    }
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    val bmp = contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOpts)
                    } ?: return@withContext null

                    val out = File.createTempFile("avatar_upload_", ".jpg", cacheDir)
                    out.outputStream().use { fos ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                    }
                    bmp to out
                }

                if (prepared == null) {
                    Toast.makeText(this@EditProfileActivity, "Không thể đọc ảnh đã chọn.", Toast.LENGTH_SHORT).show()
                    return@launch
                }

                val (previewBitmap, file) = prepared
                tempFile = file
                binding.ivAvatar.setPadding(0, 0, 0, 0)
                binding.ivAvatar.clearColorFilter()
                binding.ivAvatar.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                binding.ivAvatar.setImageBitmap(previewBitmap)

                val part = MultipartBody.Part.createFormData(
                    "file",
                    "avatar_${System.currentTimeMillis()}.jpg",
                    file.asRequestBody("image/jpeg".toMediaTypeOrNull())
                )
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@EditProfileActivity).uploadAvatar(part)
                }
                val dto = res.body()?.data
                if (res.isSuccessful && dto != null && dto.avatarUrl.isNotBlank()) {
                    session.userAvatarUrl = dto.avatarUrl
                    binding.ivAvatar.loadAvatar(dto.avatarUrl)
                    setResult(RESULT_OK)
                    Toast.makeText(this@EditProfileActivity, "Đã cập nhật ảnh đại diện!", Toast.LENGTH_SHORT).show()
                } else {
                    binding.ivAvatar.loadAvatar(session.userAvatarUrl)
                    Toast.makeText(
                        this@EditProfileActivity,
                        "Không thể tải ảnh đại diện (${res.code()}).",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (_: Exception) {
                binding.ivAvatar.loadAvatar(session.userAvatarUrl)
                Toast.makeText(this@EditProfileActivity, "Lỗi kết nối khi tải ảnh đại diện.", Toast.LENGTH_SHORT).show()
            } finally {
                tempFile?.delete()
                binding.flEditAvatar.isEnabled = true
            }
        }
    }
}

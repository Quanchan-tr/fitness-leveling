package com.fittrack.app.ui.community

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.CreatePostRequest
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityCommunityCreatePostBinding
import com.fittrack.app.ui.BaseActivity
import com.fittrack.app.util.FitTrackDialogHelper
import com.fittrack.app.util.WindowInsetsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.util.UUID

class CreateCommunityPostActivity : BaseActivity() {

    companion object {
        const val EXTRA_PREFILL_CONTENT = "EXTRA_PREFILL_CONTENT"
        private const val MAX_MEDIA_BYTES = 25L * 1024L * 1024L
    }

    private lateinit var binding: ActivityCommunityCreatePostBinding
    private lateinit var session: SessionManager

    private var selectedMediaUri: Uri? = null
    private var isSelectedVideo: Boolean = false
    private var attachedType: String? = null
    private var attachedSummary: String? = null
    private var attachedWorkoutLogId: String? = null

    private val pickMediaLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            handlePickedMedia(uri)
        }
    }

    private val fallbackMediaLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            handlePickedMedia(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCommunityCreatePostBinding.inflate(layoutInflater)
        setContentView(binding.root)

        WindowInsetsHelper.applySystemInsets(
            this,
            binding.root,
            binding.layoutHeader,
            binding.layoutBottomToolbar,
            includeIme = true
        )

        session = SessionManager.getInstance(this)
        bindUserHeader()

        val prefill = intent.getStringExtra(EXTRA_PREFILL_CONTENT)
        if (!prefill.isNullOrBlank()) {
            binding.etPostContent.setText(prefill)
            binding.etPostContent.setSelection(prefill.length)
        }

        setupListeners()
    }

    private fun bindUserHeader() {
        binding.tvComposerAuthor.text = session.userName.ifBlank { "Người dùng FitTrack" }
        binding.tvComposerLevel.text = "Cấp ${session.userLevel}"
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finish() }

        binding.btnPickMedia.setOnClickListener {
            try {
                pickMediaLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            } catch (_: Exception) {
                fallbackMediaLauncher.launch("image/*")
            }
        }

        binding.btnRemoveMedia.setOnClickListener {
            selectedMediaUri = null
            isSelectedVideo = false
            binding.flMediaPreview.visibility = View.GONE
            binding.ivMediaPreview.setImageDrawable(null)
            binding.llVideoBadge.visibility = View.GONE
        }

        binding.btnRemoveAttachment.setOnClickListener {
            attachedType = null
            attachedSummary = null
            attachedWorkoutLogId = null
            refreshAttachmentUi()
        }

        binding.btnAttachWorkout.setOnClickListener {
            val routines = session.getUserRoutinesList()
            if (routines.isEmpty()) {
                Toast.makeText(this, "Bạn chưa có buổi tập nào được lưu.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val options = routines.map { it.title }
            FitTrackDialogHelper.showSingleChoiceDialog(
                context = this,
                title = "Chọn buổi tập để đính kèm",
                items = options,
                closeText = "Hủy"
            ) { which ->
                attachedType = "WORKOUT"
                attachedSummary = "Buổi tập: ${options[which]}"
                attachedWorkoutLogId = null
                refreshAttachmentUi()
            }
        }

        binding.btnAttachMeal.setOnClickListener {
            if (!session.isLoggedIn) {
                Toast.makeText(this, "Vui lòng đăng nhập để đính kèm bữa ăn đã ghi nhận.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            lifecycleScope.launch {
                try {
                    val res = withContext(Dispatchers.IO) {
                        ApiClient.getService(this@CreateCommunityPostActivity).getNutritionLogs()
                    }
                    val logs = res.body()?.data.orEmpty()
                    if (logs.isEmpty()) {
                        Toast.makeText(this@CreateCommunityPostActivity, "Bạn chưa ghi nhận bữa ăn nào.", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    val mealOptions = logs.take(10).map { log ->
                        "${log.foodName} (${log.calories} kcal • ${log.proteinGrams.toInt()}g P)"
                    }
                    FitTrackDialogHelper.showSingleChoiceDialog(
                        context = this@CreateCommunityPostActivity,
                        title = "Chọn bữa ăn đã ghi nhận",
                        items = mealOptions,
                        closeText = "Hủy"
                    ) { which ->
                        attachedType = "MEAL"
                        attachedSummary = "Bữa ăn: ${mealOptions[which]}"
                        attachedWorkoutLogId = null
                        refreshAttachmentUi()
                    }
                } catch (_: Exception) {
                    Toast.makeText(this@CreateCommunityPostActivity, "Không thể tải nhật ký dinh dưỡng.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        binding.btnSubmitPost.setOnClickListener { submitPost() }
    }

    private fun refreshAttachmentUi() {
        if (attachedType == null || attachedSummary.isNullOrBlank()) {
            binding.layoutAttachment.visibility = View.GONE
        } else {
            binding.layoutAttachment.visibility = View.VISIBLE
            binding.tvAttachmentLabel.text = attachedSummary
        }
    }

    private fun handlePickedMedia(uri: Uri) {
        val fileSize = queryFileSize(uri)
        if (fileSize > MAX_MEDIA_BYTES) {
            Toast.makeText(this, "Tệp vượt quá giới hạn 25 MB.", Toast.LENGTH_SHORT).show()
            return
        }

        val mime = contentResolver.getType(uri).orEmpty()
        isSelectedVideo = mime.startsWith("video/", ignoreCase = true)
        selectedMediaUri = uri

        binding.flMediaPreview.visibility = View.VISIBLE
        binding.llVideoBadge.visibility = if (isSelectedVideo) View.VISIBLE else View.GONE

        lifecycleScope.launch {
            val previewBitmap: Bitmap? = withContext(Dispatchers.IO) {
                try {
                    if (isSelectedVideo) {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(this@CreateCommunityPostActivity, uri)
                            retriever.getFrameAtTime(0)
                        } finally {
                            retriever.release()
                        }
                    } else {
                        decodeSampledBitmap(uri, maxDim = 1080)
                    }
                } catch (_: Exception) {
                    null
                }
            }
            if (previewBitmap != null) {
                binding.ivMediaPreview.setImageBitmap(previewBitmap)
            } else {
                binding.ivMediaPreview.setImageDrawable(null)
            }
        }
    }

    private fun decodeSampledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val origMax = maxOf(bounds.outWidth, bounds.outHeight)
        if (origMax <= 0) return null

        var sampleSize = 1
        while (origMax / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }

    private fun queryFileSize(uri: Uri): Long {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0) cursor.getLong(idx) else -1L
                } else -1L
            } ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }

    private fun submitPost() {
        val rawText = binding.etPostContent.text.toString().trim()
        val mediaUri = selectedMediaUri
        if (rawText.isEmpty() && attachedSummary.isNullOrBlank() && mediaUri == null) {
            Toast.makeText(this, "Vui lòng nhập nội dung, chọn ảnh/video hoặc đính kèm buổi tập.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!session.isLoggedIn) {
            Toast.makeText(this, "Vui lòng đăng nhập để đăng bài lên Cộng đồng.", Toast.LENGTH_SHORT).show()
            return
        }

        val finalContent = when {
            rawText.isNotEmpty() && !attachedSummary.isNullOrBlank() -> "$rawText\n[$attachedSummary]"
            rawText.isNotEmpty() -> rawText
            !attachedSummary.isNullOrBlank() -> "Chia sẻ từ FitTrack AI: $attachedSummary"
            else -> ""
        }

        setSubmittingState(true, uploadingMedia = mediaUri != null)
        lifecycleScope.launch {
            try {
                var uploadedUrl: String? = null
                var uploadedType: String? = null

                if (mediaUri != null) {
                    val uploadResult = uploadSelectedMedia(mediaUri)
                    if (uploadResult.isFailure) {
                        val msg = uploadResult.exceptionOrNull()?.message ?: "Không thể tải ảnh/video lên máy chủ."
                        Toast.makeText(this@CreateCommunityPostActivity, msg, Toast.LENGTH_SHORT).show()
                        setSubmittingState(false, uploadingMedia = false)
                        return@launch
                    }
                    val dto = uploadResult.getOrNull()!!
                    uploadedUrl = dto.url
                    uploadedType = dto.mediaType
                }

                binding.tvUploadProgress.text = "Đang đăng bài viết..."
                val postRes = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CreateCommunityPostActivity).createCommunityPost(
                        idempotencyKey = UUID.randomUUID().toString(),
                        request = CreatePostRequest(
                            content = finalContent,
                            mediaUrl = uploadedUrl,
                            mediaType = uploadedType,
                            workoutLogId = attachedWorkoutLogId
                        )
                    )
                }

                if (postRes.isSuccessful) {
                    Toast.makeText(this@CreateCommunityPostActivity, "Đã đăng bài viết thành công!", Toast.LENGTH_SHORT).show()
                    setResult(Activity.RESULT_OK)
                    finish()
                } else {
                    Toast.makeText(
                        this@CreateCommunityPostActivity,
                        "Không thể đăng bài viết (${postRes.code()}).",
                        Toast.LENGTH_SHORT
                    ).show()
                    setSubmittingState(false, uploadingMedia = false)
                }
            } catch (e: Exception) {
                Toast.makeText(
                    this@CreateCommunityPostActivity,
                    "Lỗi kết nối máy chủ: ${e.message ?: "không xác định"}",
                    Toast.LENGTH_SHORT
                ).show()
                setSubmittingState(false, uploadingMedia = false)
            }
        }
    }

    private suspend fun uploadSelectedMedia(uri: Uri): Result<com.fittrack.app.data.models.CommunityMediaUploadDto> =
        withContext(Dispatchers.IO) {
            var tempFile: File? = null
            try {
                val mimeType = contentResolver.getType(uri)
                    ?: if (isSelectedVideo) "video/mp4" else "image/jpeg"
                val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.lowercase()
                val allowedExts = listOf("jpg", "jpeg", "png", "webp", "gif", "mp4", "mov", "webm")
                val ext = when {
                    extFromMime in allowedExts -> extFromMime!!
                    mimeType.contains("mp4") -> "mp4"
                    mimeType.contains("quicktime") -> "mov"
                    mimeType.contains("webm") -> "webm"
                    mimeType.contains("png") -> "png"
                    mimeType.contains("webp") -> "webp"
                    mimeType.contains("gif") -> "gif"
                    isSelectedVideo -> "mp4"
                    else -> "jpg"
                }

                tempFile = File.createTempFile("community_upload_", ".$ext", cacheDir)
                var totalBytes = 0L
                val input = contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(IllegalStateException("Không thể đọc tệp đã chọn."))
                input.use { src ->
                    tempFile.outputStream().use { dst ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = src.read(buffer)
                            if (read < 0) break
                            totalBytes += read
                            if (totalBytes > MAX_MEDIA_BYTES) {
                                return@withContext Result.failure(IllegalStateException("Tệp vượt quá giới hạn 25 MB."))
                            }
                            dst.write(buffer, 0, read)
                        }
                    }
                }

                val part = MultipartBody.Part.createFormData(
                    "file",
                    "community_${System.currentTimeMillis()}.$ext",
                    tempFile.asRequestBody(mimeType.toMediaTypeOrNull())
                )
                val res = ApiClient.getService(this@CreateCommunityPostActivity).uploadCommunityMedia(part)
                val body = res.body()?.data
                if (res.isSuccessful && body != null && body.url.isNotBlank()) {
                    Result.success(body)
                } else {
                    Result.failure(IllegalStateException("Tải tệp lên thất bại (${res.code()})"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                tempFile?.delete()
            }
        }

    private fun setSubmittingState(submitting: Boolean, uploadingMedia: Boolean) {
        binding.btnSubmitPost.isEnabled = !submitting
        binding.btnPickMedia.isEnabled = !submitting
        binding.btnAttachWorkout.isEnabled = !submitting
        binding.btnAttachMeal.isEnabled = !submitting
        binding.llUploadProgress.visibility = if (submitting) View.VISIBLE else View.GONE
        binding.tvUploadProgress.text = if (uploadingMedia) {
            "Đang tải ảnh/video lên máy chủ..."
        } else {
            "Đang đăng bài viết..."
        }
    }
}

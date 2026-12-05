package com.fittrack.app.ui.aipose

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.BuildConfig
import com.fittrack.app.R
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.models.PoseRealtimeResultRequest
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityAiPoseActiveSessionBinding
import com.fittrack.app.ui.BaseActivity
import com.fittrack.app.util.WindowInsetsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class AiPoseActiveSessionActivity : BaseActivity() {

    private lateinit var binding: ActivityAiPoseActiveSessionBinding
    private var isVoiceEnabled = true
    private var lensFacing = CameraSelector.LENS_FACING_FRONT
    private lateinit var cameraExecutor: ExecutorService

    private var repCount = 0
    private var goodRepCount = 0
    private var validRepCount = 0
    private var currentScore = 0
    private var exerciseId: String? = null
    private var exerciseType: String = "squat"

    private var webSocket: WebSocket? = null
    @Volatile
    private var wsConnected = false
    private var lastFrameSentMs = 0L
    private val repFeedbackList = mutableListOf<Map<String, Any>>()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var lastSpokenFeedback = ""
    private var lastSpokenMs = 0L

    private val wsClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
    }

    private val requestCameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            startCamera()
        } else {
            Toast.makeText(
                this,
                "Cần quyền Camera để xem trước tư thế và kiểm tra form trực tiếp",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAiPoseActiveSessionBinding.inflate(layoutInflater)
        setContentView(binding.root)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        WindowInsetsHelper.applySystemInsets(
            this,
            binding.root,
            binding.layoutTopOverlay,
            binding.layoutBottomControls
        )

        cameraExecutor = Executors.newSingleThreadExecutor()
        exerciseId = intent.getStringExtra("EXERCISE_ID")
        exerciseType = intent.getStringExtra("EXERCISE_TYPE")?.lowercase()?.ifBlank { "squat" } ?: "squat"

        setupListeners()
        initTextToSpeech()
        initLivePoseSessionUi()
        connectPoseWebSocket()
        checkAndStartCamera()
    }

    private fun initTextToSpeech() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = tts?.setLanguage(Locale("vi", "VN"))
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                if (!ttsReady) {
                    tts?.setLanguage(Locale.US)
                    ttsReady = true
                }
            }
        }
    }

    private fun connectPoseWebSocket() {
        wsConnected = false
        webSocket?.cancel()
        webSocket = null

        val wsBase = BuildConfig.POSE_WS_URL.trimEnd('/')
        val request = Request.Builder()
            .url("$wsBase/ws/pose-stream/$exerciseType")
            .build()

        runOnUiThread {
            if (!isFinishing && !isDestroyed) {
                updateFormStatusBadge(
                    "ĐANG KẾT NỐI",
                    R.color.pose_badge_neutral_bg,
                    R.color.pose_badge_neutral_text
                )
                binding.btnRetryWs.visibility = View.GONE
            }
        }

        webSocket = wsClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                wsConnected = true
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        updateFormStatusBadge(
                            "ĐANG THEO DÕI",
                            R.color.pose_badge_good_bg,
                            R.color.pose_badge_good_text
                        )
                        binding.btnRetryWs.visibility = View.GONE
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    val detected = json.optBoolean("pose_detected", false)
                    val reps = json.optInt("rep_count", repCount)
                    val goodReps = json.optInt("good_rep_count", goodRepCount)
                    val angle = json.optDouble("angle", 0.0)
                    val state = json.optString("state", "READY")
                    val status = json.optString("status", "")
                    val feedback = json.optString("feedback", "")
                    val serverScore = if (json.has("score")) json.optDouble("score", 0.0).toInt() else -1

                    repCount = reps
                    goodRepCount = goodReps
                    currentScore = when {
                        serverScore >= 0 -> serverScore.coerceIn(0, 100)
                        repCount > 0 -> ((goodRepCount * 100.0) / repCount).toInt().coerceIn(0, 100)
                        else -> 0
                    }

                    val points = parseKeypoints(json.optJSONObject("keypoints"))
                    val repEvent = json.optJSONObject("rep_event")
                    if (repEvent != null) {
                        val mappedEvent = parseRepEvent(repEvent)
                        if (mappedEvent != null) {
                            repFeedbackList.add(mappedEvent)
                            if (repEvent.optBoolean("is_rep_valid", true)) {
                                validRepCount += 1
                            }
                        }
                    }

                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (detected && points.isNotEmpty()) {
                            binding.poseOverlayView.updateKeypoints(points, status != "BAD_FORM")
                        } else {
                            binding.poseOverlayView.clear()
                        }
                        binding.tvRepCount.text = repCount.toString()
                        binding.tvAngleIndicator.text = "Góc: ${angle.toInt()}°"
                        binding.tvHipIndicator.text = "Trạng thái: $state"
                        when {
                            !detected -> updateFormStatusBadge(
                                "KHÔNG THẤY NGƯỜI",
                                R.color.pose_badge_neutral_bg,
                                R.color.pose_badge_neutral_text
                            )
                            status == "BAD_FORM" -> updateFormStatusBadge(
                                "CHỈNH FORM",
                                R.color.pose_badge_warn_bg,
                                R.color.pose_badge_warn_text
                            )
                            else -> updateFormStatusBadge(
                                "ĐANG THEO DÕI",
                                R.color.pose_badge_good_bg,
                                R.color.pose_badge_good_text
                            )
                        }
                        if (feedback.isNotBlank()) {
                            binding.tvAngleGuidance.text = feedback
                            val nowMs = System.currentTimeMillis()
                            if (isVoiceEnabled && ttsReady && feedback != lastSpokenFeedback && nowMs - lastSpokenMs >= 3000L) {
                                lastSpokenFeedback = feedback
                                lastSpokenMs = nowMs
                                tts?.speak(feedback, TextToSpeech.QUEUE_FLUSH, null, "pose_cue_$nowMs")
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w("AiPoseActive", "Malformed WS payload", e)
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                wsConnected = false
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        binding.poseOverlayView.clear()
                        updateFormStatusBadge(
                            "ĐÃ NGẮT KẾT NỐI",
                            R.color.pose_badge_neutral_bg,
                            R.color.pose_badge_neutral_text
                        )
                        binding.btnRetryWs.visibility = View.VISIBLE
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                wsConnected = false
                Log.w("AiPoseActive", "WS failure: ${t.message}", t)
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        binding.poseOverlayView.clear()
                        updateFormStatusBadge(
                            "MẤT KẾT NỐI",
                            R.color.pose_badge_warn_bg,
                            R.color.pose_badge_warn_text
                        )
                        binding.tvAngleGuidance.text = "Không kết nối được Pose Server. Kiểm tra mạng và thử lại."
                        binding.btnRetryWs.visibility = View.VISIBLE
                    }
                }
            }
        })
    }

    private fun parseKeypoints(kpObj: JSONObject?): Map<String, Pair<Float, Float>> {
        if (kpObj == null) return emptyMap()
        val result = mutableMapOf<String, Pair<Float, Float>>()
        val keys = kpObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val pt = kpObj.optJSONObject(key) ?: continue
            val x = pt.optDouble("x", Double.NaN).toFloat()
            val y = pt.optDouble("y", Double.NaN).toFloat()
            if (!x.isNaN() && !y.isNaN()) {
                result[key] = x to y
            }
        }
        return result
    }

    private fun parseRepEvent(ev: JSONObject): Map<String, Any>? {
        val repNum = ev.optInt("rep_number", -1)
        if (repNum <= 0) return null

        val issuesList = mutableListOf<Map<String, Any?>>()
        val issuesArr: JSONArray? = ev.optJSONArray("issues")
        if (issuesArr != null) {
            for (i in 0 until issuesArr.length()) {
                val item = issuesArr.optJSONObject(i) ?: continue
                val evObj = item.optJSONObject("evidence")
                val evMap = if (evObj != null) {
                    mapOf<String, Any?>(
                        "measured" to evObj.optDouble("measured", 0.0),
                        "threshold" to evObj.optDouble("threshold", 0.0),
                        "unit" to evObj.optString("unit", ""),
                        "comparator" to evObj.optString("comparator", ">")
                    )
                } else {
                    null
                }
                issuesList.add(
                    mapOf(
                        "issue_code" to item.optString("issue_code", "FORM_ISSUE"),
                        "severity" to item.optString("severity", "medium"),
                        "message" to item.optString("message", ""),
                        "detail" to item.optString("detail", item.optString("message", "")),
                        "evidence" to evMap
                    )
                )
            }
        }

        return mapOf(
            "rep_number" to repNum,
            "score" to ev.optDouble("score", 0.0),
            "status" to ev.optString("status", "GOOD_REP"),
            "is_rep_valid" to ev.optBoolean("is_rep_valid", true),
            "timestamp_sec" to ev.optDouble("timestamp_sec", 0.0),
            "issues" to issuesList
        )
    }

    private fun checkAndStartCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = binding.previewViewCamera.surfaceProvider
                }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                            streamFrameToPoseWorker(imageProxy)
                        }
                    }

                val cameraSelector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis)
            } catch (_: Exception) {
                Toast.makeText(this, "Không thể khởi động Camera.", Toast.LENGTH_SHORT).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun streamFrameToPoseWorker(imageProxy: ImageProxy) {
        try {
            val now = System.currentTimeMillis()
            val ws = webSocket
            if (!wsConnected || ws == null || now - lastFrameSentMs < 120L) {
                return
            }
            val jpegBytes = imageToJpeg(imageProxy) ?: return
            lastFrameSentMs = now
            ws.send(jpegBytes.toByteString())
        } finally {
            imageProxy.close()
        }
    }

    private fun imageToJpeg(image: ImageProxy): ByteArray? {
        var rawBitmap: Bitmap? = null
        var transformedBitmap: Bitmap? = null
        var scaledBitmap: Bitmap? = null
        return try {
            rawBitmap = image.toBitmap()
            val rotation = image.imageInfo.rotationDegrees
            val isFront = lensFacing == CameraSelector.LENS_FACING_FRONT
            transformedBitmap = if (rotation != 0 || isFront) {
                val matrix = Matrix().apply {
                    if (rotation != 0) postRotate(rotation.toFloat())
                    // Match PreviewView front-camera horizontal mirror so overlay keypoints align 1:1.
                    if (isFront) postScale(-1f, 1f)
                }
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
            } else {
                rawBitmap
            }
            val maxDim = maxOf(transformedBitmap.width, transformedBitmap.height)
            val targetBitmap = if (maxDim > 640) {
                val scale = 640f / maxDim
                val w = (transformedBitmap.width * scale).toInt().coerceAtLeast(1)
                val h = (transformedBitmap.height * scale).toInt().coerceAtLeast(1)
                scaledBitmap = Bitmap.createScaledBitmap(transformedBitmap, w, h, true)
                scaledBitmap
            } else {
                transformedBitmap
            }
            val out = ByteArrayOutputStream()
            targetBitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
            out.toByteArray()
        } catch (e: Exception) {
            Log.w("AiPoseActive", "Frame to JPEG conversion failed", e)
            null
        } finally {
            if (scaledBitmap != null && scaledBitmap !== transformedBitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
            if (transformedBitmap != null && transformedBitmap !== rawBitmap && !transformedBitmap.isRecycled) {
                transformedBitmap.recycle()
            }
            if (rawBitmap != null && !rawBitmap.isRecycled) {
                rawBitmap.recycle()
            }
        }
    }

    private fun setupListeners() {
        binding.btnClose.setOnClickListener {
            finish()
        }

        binding.btnRetryWs.setOnClickListener {
            connectPoseWebSocket()
        }

        binding.btnFinishAiPose.setOnClickListener {
            submitPoseSessionResult()
        }

        binding.btnFlipCamera.setOnClickListener {
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                CameraSelector.LENS_FACING_BACK
            } else {
                CameraSelector.LENS_FACING_FRONT
            }
            startCamera()
        }

        binding.btnVoiceFeedback.setOnClickListener {
            isVoiceEnabled = !isVoiceEnabled
            binding.btnVoiceFeedback.text = getString(
                if (isVoiceEnabled) R.string.voice_feedback_on else R.string.voice_feedback_off
            )
            binding.btnVoiceFeedback.setIconResource(
                if (isVoiceEnabled) R.drawable.ic_volume_up_solid else R.drawable.ic_volume_off_solid
            )
            val tintColorRes = if (isVoiceEnabled) R.color.on_dark_primary else R.color.on_dark_secondary
            binding.btnVoiceFeedback.setTextColor(ContextCompat.getColor(this, tintColorRes))
            binding.btnVoiceFeedback.iconTint = ContextCompat.getColorStateList(this, tintColorRes)
        }
    }

    private fun updateFormStatusBadge(label: String, bgColorRes: Int, textColorRes: Int) {
        binding.tvFormStatus.text = label
        binding.tvFormStatus.backgroundTintList = ContextCompat.getColorStateList(this, bgColorRes)
        binding.tvFormStatus.setTextColor(ContextCompat.getColor(this, textColorRes))
    }

    private fun initLivePoseSessionUi() {
        val option = PoseExerciseCatalog.findOption(exerciseType)
        binding.tvLiveTag.text = "LIVE • ${option.label.uppercase(Locale.US)}"
        binding.tvRepCount.text = "0"
        binding.tvAngleIndicator.text = "Góc: --°"
        binding.tvHipIndicator.text = "Trạng thái: Sẵn sàng"
        updateFormStatusBadge(
            "ĐANG KẾT NỐI",
            R.color.pose_badge_neutral_bg,
            R.color.pose_badge_neutral_text
        )
        binding.tvAngleGuidance.text = option.hint

        val session = SessionManager.getInstance(this)
        if (exerciseId.isNullOrBlank() && session.isLoggedIn) {
            lifecycleScope.launch {
                try {
                    val res = withContext(Dispatchers.IO) {
                        ApiClient.getService(this@AiPoseActiveSessionActivity).getExercises(
                            perPage = 100,
                            hasPoseCheck = true
                        )
                    }
                    if (res.isSuccessful) {
                        val list = res.body()?.data.orEmpty()
                        val mapped = PoseExerciseCatalog.mapExerciseIds(list)
                        exerciseId = mapped[exerciseType]
                    }
                } catch (_: Exception) { }
            }
        }
    }

    private fun submitPoseSessionResult() {
        val session = SessionManager.getInstance(this)
        val exId = exerciseId
        if (!session.isLoggedIn || exId.isNullOrBlank()) {
            Toast.makeText(this, "Cần đăng nhập và chọn bài tập để lưu kết quả", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding.btnFinishAiPose.isEnabled = false
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@AiPoseActiveSessionActivity).submitPoseRealtimeResult(
                        PoseRealtimeResultRequest(
                            exerciseId = exId,
                            repCount = repCount,
                            score = currentScore,
                            feedbackJson = mapOf(
                                "source" to "android_camera_ws",
                                "exercise_type" to exerciseType,
                                "rep_count" to repCount,
                                "valid_rep_count" to validRepCount,
                                "good_rep_count" to goodRepCount,
                                "score" to currentScore,
                                "rep_feedback" to repFeedbackList.toList()
                            )
                        )
                    )
                }
                if (res.isSuccessful) {
                    Toast.makeText(this@AiPoseActiveSessionActivity, "✓ Đã lưu phiên Pose Check!", Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    binding.btnFinishAiPose.isEnabled = true
                    Toast.makeText(this@AiPoseActiveSessionActivity, "Lỗi lưu kết quả (${res.code()})", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                binding.btnFinishAiPose.isEnabled = true
                Toast.makeText(this@AiPoseActiveSessionActivity, "Lỗi kết nối máy chủ. Vui lòng thử lại.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        tts?.stop()
        tts?.shutdown()
        tts = null
        webSocket?.close(1000, "Session finished")
        webSocket = null
        cameraExecutor.shutdown()
    }
}

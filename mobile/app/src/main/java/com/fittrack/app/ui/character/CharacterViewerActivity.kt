package com.fittrack.app.ui.character

import com.fittrack.app.ui.BaseActivity
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fittrack.app.data.api.ApiClient
import com.fittrack.app.data.session.SessionManager
import com.fittrack.app.databinding.ActivityCharacterViewerBinding
import com.fittrack.app.util.AvatarOutfitBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CharacterViewerActivity : BaseActivity() {

    private lateinit var binding: ActivityCharacterViewerBinding
    private var zoomIndex = 0
    private val zoomSlots = listOf("full", "top", "bottom", "head")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCharacterViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        val topBase = com.fittrack.app.util.WindowInsetsHelper.dpToPx(this, 16f)
        val bottomBase = com.fittrack.app.util.WindowInsetsHelper.dpToPx(this, 20f)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val topInset = insets.getInsets(
                androidx.core.view.WindowInsetsCompat.Type.statusBars() or
                    androidx.core.view.WindowInsetsCompat.Type.displayCutout()
            ).top
            val navBottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom
            (binding.btnBack.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let {
                it.topMargin = topBase + topInset
                binding.btnBack.layoutParams = it
            }
            (binding.layoutViewerControls.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let {
                it.bottomMargin = bottomBase + navBottom
                binding.layoutViewerControls.layoutParams = it
            }
            insets
        }
        com.fittrack.app.util.MotionHelper.attachPressScale(
            binding.btnBack,
            binding.btnToggleRotate,
            binding.btnZoomToggle
        )

        setupWebView()
        setupListeners()
    }

    private fun setupWebView() {
        binding.webviewFullscreenCharacter.apply {
            setBackgroundColor(0)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    val cachedJson = SessionManager.getInstance(this@CharacterViewerActivity).cachedAvatarOutfitJson
                    if (!cachedJson.isNullOrBlank()) {
                        evaluateJavascript(
                            "window.applyModularOutfit && window.applyModularOutfit($cachedJson);",
                            null
                        )
                    }
                    syncAvatarFromBackend()
                }
            }
            loadUrl("file:///android_asset/character3d.html")
        }
    }

    private fun syncAvatarFromBackend() {
        if (!SessionManager.getInstance(this).isLoggedIn) return
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.getService(this@CharacterViewerActivity).getAvatarConfig()
                }
                val data = res.body()?.data
                if (res.isSuccessful && data != null) {
                    val payload = AvatarOutfitBridge.buildModularOutfitPayload(data)
                    SessionManager.getInstance(this@CharacterViewerActivity).cachedAvatarOutfitJson =
                        com.google.gson.Gson().toJson(payload)
                    binding.webviewFullscreenCharacter.evaluateJavascript(
                        AvatarOutfitBridge.toJsCall(data),
                        null
                    )
                }
            } catch (_: Exception) { }
        }
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finish() }

        binding.btnToggleRotate.setOnClickListener {
            binding.webviewFullscreenCharacter.evaluateJavascript("toggleAutoRotate()", null)
        }

        binding.btnZoomToggle.setOnClickListener {
            zoomIndex = (zoomIndex + 1) % zoomSlots.size
            val slot = zoomSlots[zoomIndex]
            binding.webviewFullscreenCharacter.evaluateJavascript("zoomSlot('$slot')", null)

            val label = when (slot) {
                "top" -> "🔍 Xem Thân Trên"
                "bottom" -> "🔍 Xem Thân Dưới"
                "head" -> "🔍 Xem Nón/Tóc"
                else -> "🔍 Toàn Thân"
            }
            binding.btnZoomToggle.text = label
        }
    }
}


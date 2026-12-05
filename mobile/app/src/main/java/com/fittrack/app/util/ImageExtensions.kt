package com.fittrack.app.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Outline
import android.graphics.drawable.Animatable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import androidx.core.content.ContextCompat
import com.fittrack.app.BuildConfig
import com.fittrack.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit

private val maxMemory = (Runtime.getRuntime().maxMemory() / 1024).toInt()
private val cacheSize = maxMemory / 8 // KB

// Cache raw byte arrays to preserve all animation frames of WebP and GIF
private val byteMemoryCache = object : LruCache<String, ByteArray>(cacheSize) {
    override fun sizeOf(key: String, value: ByteArray): Int {
        return value.size / 1024
    }
}

private val mediaHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
}

fun normalizeMediaUrl(rawUrl: String?): String? {
    val trimmed = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (trimmed.startsWith("/") || trimmed.startsWith("file://") || trimmed.startsWith("content://")) {
        if (trimmed.startsWith("/api/") || trimmed.startsWith("/uploads/")) {
            val baseUri = runCatching { URI(BuildConfig.API_BASE_URL) }.getOrNull()
            if (baseUri != null && !baseUri.scheme.isNullOrBlank() && !baseUri.authority.isNullOrBlank()) {
                return "${baseUri.scheme}://${baseUri.authority}$trimmed"
            }
        }
        return trimmed
    }

    val baseUri = runCatching { URI(BuildConfig.API_BASE_URL) }.getOrNull()
    val mediaUri = runCatching { URI(trimmed) }.getOrNull()
    if (baseUri != null &&
        mediaUri != null &&
        baseUri.scheme.equals("https", ignoreCase = true) &&
        mediaUri.scheme.equals("http", ignoreCase = true) &&
        !mediaUri.host.isNullOrBlank() &&
        mediaUri.host.equals(baseUri.host, ignoreCase = true)
    ) {
        return "https://" + trimmed.removePrefix("http://")
    }
    return trimmed
}

/**
 * Asynchronously loads an image (Animated WebP, Animated GIF, PNG, JPG) into an ImageView.
 * Decodes multi-frame WebP/GIF animations natively on Android 9+ (API 28+) and loops infinitely.
 */
fun ImageView.loadAvatar(url: String?, defaultTintRes: Int = R.color.primary) {
    val normalizedUrl = normalizeMediaUrl(url)
    val savedPadding = getTag(R.id.tag_avatar_orig_padding) as? IntArray
    val origPadding = if (savedPadding != null) {
        savedPadding
    } else {
        intArrayOf(paddingLeft, paddingTop, paddingRight, paddingBottom).also {
            setTag(R.id.tag_avatar_orig_padding, it)
        }
    }

    if (normalizedUrl.isNullOrBlank()) {
        (drawable as? Animatable)?.stop()
        tag = null
        clipToOutline = false
        outlineProvider = ViewOutlineProvider.BACKGROUND
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(origPadding[0], origPadding[1], origPadding[2], origPadding[3])
        setImageResource(R.drawable.ic_user_solid)
        setColorFilter(ContextCompat.getColor(context, defaultTintRes))
        return
    }

    setPadding(0, 0, 0, 0)
    clearColorFilter()
    scaleType = ImageView.ScaleType.CENTER_CROP
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setOval(0, 0, view.width, view.height)
        }
    }
    clipToOutline = true
    loadUrl(normalizedUrl, placeholderRes = R.drawable.ic_user_solid)
}

fun ImageView.loadUrl(url: String?, placeholderRes: Int? = null) {
    (drawable as? Animatable)?.stop()

    val normalizedUrl = normalizeMediaUrl(url)
    if (normalizedUrl.isNullOrBlank()) {
        placeholderRes?.let { setImageResource(it) }
        tag = null
        return
    }

    tag = normalizedUrl

    val cachedBytes = byteMemoryCache.get(normalizedUrl)
    if (cachedBytes != null) {
        applyDecodedBytes(cachedBytes, normalizedUrl)
        return
    }

    placeholderRes?.let { setImageResource(it) }

    CoroutineScope(Dispatchers.IO).launch {
        try {
            val localFile = when {
                normalizedUrl.startsWith("/") -> File(normalizedUrl)
                normalizedUrl.startsWith("file://") -> File(normalizedUrl.removePrefix("file://"))
                else -> null
            }
            val bytes = if (localFile != null && localFile.exists()) {
                val lower = localFile.name.lowercase()
                if (lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".webm") || lower.endsWith(".mkv")) {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(localFile.absolutePath)
                        val frame = retriever.getFrameAtTime(0)
                        if (frame != null) {
                            ByteArrayOutputStream().use { baos ->
                                frame.compress(Bitmap.CompressFormat.JPEG, 88, baos)
                                baos.toByteArray()
                            }
                        } else ByteArray(0)
                    } finally {
                        retriever.release()
                    }
                } else {
                    localFile.readBytes()
                }
            } else {
                val pathWithoutQuery = normalizedUrl.substringBefore('?').lowercase()
                if (pathWithoutQuery.endsWith(".mp4") || pathWithoutQuery.endsWith(".mov") ||
                    pathWithoutQuery.endsWith(".webm") || pathWithoutQuery.endsWith(".mkv")
                ) {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(normalizedUrl, HashMap())
                        val frame = retriever.getFrameAtTime(0)
                        if (frame != null) {
                            ByteArrayOutputStream().use { baos ->
                                frame.compress(Bitmap.CompressFormat.JPEG, 85, baos)
                                baos.toByteArray()
                            }
                        } else ByteArray(0)
                    } finally {
                        retriever.release()
                    }
                } else {
                    val request = Request.Builder().url(normalizedUrl).build()
                    mediaHttpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            response.body?.bytes() ?: ByteArray(0)
                        } else {
                            ByteArray(0)
                        }
                    }
                }
            }

            if (bytes.isNotEmpty()) {
                byteMemoryCache.put(normalizedUrl, bytes)
                withContext(Dispatchers.Main) {
                    if (tag == normalizedUrl) {
                        applyDecodedBytes(bytes, normalizedUrl)
                    }
                }
            }
        } catch (_: Exception) {
            // Placeholder remains visible on failure
        }
    }
}

private fun ImageView.applyDecodedBytes(bytes: ByteArray, url: String) {
    CoroutineScope(Dispatchers.IO).launch {
        try {
            val decodedDrawable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val byteBuffer = ByteBuffer.wrap(bytes)
                val source = ImageDecoder.createSource(byteBuffer)
                ImageDecoder.decodeDrawable(source)
            } else {
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                bitmap?.let { BitmapDrawable(resources, it) }
            }

            if (decodedDrawable != null) {
                withContext(Dispatchers.Main) {
                    if (tag == url) {
                        (drawable as? Animatable)?.stop()
                        setImageDrawable(decodedDrawable)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && decodedDrawable is AnimatedImageDrawable) {
                            decodedDrawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                            decodedDrawable.start()
                        } else if (decodedDrawable is Animatable) {
                            decodedDrawable.start()
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Fallback: try static bitmap decode if ImageDecoder fails
            try {
                val fallbackBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (fallbackBitmap != null) {
                    withContext(Dispatchers.Main) {
                        if (tag == url) {
                            setImageBitmap(fallbackBitmap)
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }
}

package com.fittrack.app.ui.community

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.MediaController
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.fittrack.app.R
import com.fittrack.app.data.models.CommunityMediaItemDto
import com.fittrack.app.util.WindowInsetsHelper
import com.fittrack.app.util.loadUrl
import com.fittrack.app.util.normalizeMediaUrl

/**
 * Shared full-screen swipeable media viewer for Community Feed & Comments summary.
 */
object CommunityMediaViewer {

    fun open(context: Context, mediaUrl: String, isVideo: Boolean) {
        if (mediaUrl.isBlank()) return
        openGallery(
            context = context,
            items = listOf(CommunityMediaItemDto(url = mediaUrl, type = if (isVideo) "video" else "image")),
            startIndex = 0
        )
    }

    fun openGallery(context: Context, items: List<CommunityMediaItemDto>, startIndex: Int = 0) {
        val validItems = items.filter { it.url.isNotBlank() }
        if (validItems.isEmpty()) return

        val dialog = Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))

        val root = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(ContextCompat.getColor(context, R.color.pose_overlay_bg))
        }

        val layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
        val snapHelper = PagerSnapHelper()
        val activeVideoViews = mutableListOf<VideoView>()

        val tvIndicator = TextView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = WindowInsetsHelper.dpToPx(context, 42f)
            }
            background = ContextCompat.getDrawable(context, R.drawable.bg_media_overlay_circle)
            val padH = WindowInsetsHelper.dpToPx(context, 14f)
            val padV = WindowInsetsHelper.dpToPx(context, 6f)
            setPadding(padH, padV, padH, padV)
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            visibility = if (validItems.size > 1) View.VISIBLE else View.GONE
        }

        val recyclerView = RecyclerView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            this.layoutManager = layoutManager
            adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                    val page = FrameLayout(context).apply {
                        layoutParams = RecyclerView.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                    return object : RecyclerView.ViewHolder(page) {}
                }

                override fun getItemCount(): Int = validItems.size

                override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                    val page = holder.itemView as FrameLayout
                    page.removeAllViews()
                    val item = validItems[position]
                    val normalizedItemUrl = normalizeMediaUrl(item.url) ?: item.url
                    val isVideo = item.type.equals("video", ignoreCase = true) ||
                        normalizedItemUrl.substringBefore('?').lowercase().let {
                            it.endsWith(".mp4") || it.endsWith(".mov") || it.endsWith(".webm") || it.endsWith(".mkv")
                        }

                    if (isVideo) {
                        val spinner = ProgressBar(context).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                Gravity.CENTER
                            )
                        }
                        val videoView = VideoView(context).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                Gravity.CENTER
                            )
                        }
                        activeVideoViews.add(videoView)
                        val controller = MediaController(context)
                        controller.setAnchorView(videoView)
                        videoView.setMediaController(controller)
                        videoView.setVideoURI(Uri.parse(normalizedItemUrl))
                        videoView.setOnPreparedListener { mp ->
                            spinner.visibility = View.GONE
                            mp.isLooping = true
                            videoView.start()
                        }
                        videoView.setOnErrorListener { _, _, _ ->
                            spinner.visibility = View.GONE
                            Toast.makeText(context, "Không thể phát video này.", Toast.LENGTH_SHORT).show()
                            true
                        }
                        page.addView(videoView)
                        page.addView(spinner)
                    } else {
                        val imageView = ImageView(context).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            setOnClickListener { dialog.dismiss() }
                        }
                        imageView.loadUrl(normalizedItemUrl)
                        page.addView(imageView)
                    }
                }
            }
        }
        snapHelper.attachToRecyclerView(recyclerView)

        val safeStart = startIndex.coerceIn(0, validItems.lastIndex)
        tvIndicator.text = "${safeStart + 1} / ${validItems.size}"
        recyclerView.scrollToPosition(safeStart)
        recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    val snapped = snapHelper.findSnapView(layoutManager) ?: return
                    val pos = layoutManager.getPosition(snapped)
                    if (pos in validItems.indices) {
                        tvIndicator.text = "${pos + 1} / ${validItems.size}"
                    }
                }
            }
        })

        dialog.setOnDismissListener {
            activeVideoViews.forEach { runCatching { it.stopPlayback() } }
        }

        root.addView(recyclerView)
        root.addView(tvIndicator)

        val closeSize = WindowInsetsHelper.dpToPx(context, 40f)
        val closeMargin = WindowInsetsHelper.dpToPx(context, 16f)
        val closePad = WindowInsetsHelper.dpToPx(context, 10f)
        val btnClose = ImageView(context).apply {
            layoutParams = FrameLayout.LayoutParams(closeSize, closeSize, Gravity.TOP or Gravity.END).apply {
                topMargin = WindowInsetsHelper.dpToPx(context, 36f)
                marginEnd = closeMargin
            }
            background = ContextCompat.getDrawable(context, R.drawable.bg_media_overlay_circle)
            setPadding(closePad, closePad, closePad, closePad)
            setImageResource(R.drawable.ic_close)
            setColorFilter(ContextCompat.getColor(context, R.color.on_dark_primary))
            contentDescription = context.getString(R.string.cd_close)
            setOnClickListener { dialog.dismiss() }
        }
        root.addView(btnClose)

        dialog.setContentView(root)
        dialog.show()
    }
}

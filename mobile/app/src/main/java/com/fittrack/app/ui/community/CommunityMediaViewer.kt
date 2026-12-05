package com.fittrack.app.ui.community

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.MediaController
import android.widget.ProgressBar
import android.widget.Toast
import android.widget.VideoView
import androidx.core.content.ContextCompat
import com.fittrack.app.R
import com.fittrack.app.util.WindowInsetsHelper
import com.fittrack.app.util.loadUrl

/**
 * Shared full-screen media viewer for Community Feed & Comments summary.
 */
object CommunityMediaViewer {

    fun open(context: Context, mediaUrl: String, isVideo: Boolean) {
        if (mediaUrl.isBlank()) return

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
            val controller = MediaController(context)
            controller.setAnchorView(videoView)
            videoView.setMediaController(controller)
            videoView.setVideoURI(Uri.parse(mediaUrl))
            videoView.setOnPreparedListener { mp ->
                spinner.visibility = android.view.View.GONE
                mp.isLooping = true
                videoView.start()
            }
            videoView.setOnErrorListener { _, _, _ ->
                spinner.visibility = android.view.View.GONE
                Toast.makeText(context, "Không thể phát video này.", Toast.LENGTH_SHORT).show()
                true
            }
            dialog.setOnDismissListener { videoView.stopPlayback() }
            root.addView(videoView)
            root.addView(spinner)
        } else {
            val imageView = ImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.FIT_CENTER
                setOnClickListener { dialog.dismiss() }
            }
            imageView.loadUrl(mediaUrl)
            root.addView(imageView)
        }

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

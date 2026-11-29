package com.fittrack.app.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.fittrack.app.data.session.SessionManager

/**
 * Manages sustained rest-timer alarm playback, haptic vibration, and live preview
 * for built-in gym presets or a user-chosen Android system ringtone URI.
 */
object RestAlarmPlayer {

    const val MODE_PRESET_BELL = "PRESET_BELL"
    const val MODE_PRESET_BEEP = "PRESET_BEEP"
    const val MODE_PRESET_CHIME = "PRESET_CHIME"
    const val MODE_SYSTEM_URI = "SYSTEM_URI"

    private const val AUTO_STOP_DELAY_MS = 30_000L
    private const val PREVIEW_DURATION_MS = 1_500L

    private val handler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var toneGenerator: ToneGenerator? = null
    private var vibrator: Vibrator? = null

    private var pulseRunnable: Runnable? = null
    private var autoStopRunnable: Runnable? = null

    @Volatile
    var isRinging: Boolean = false
        private set

    fun startAlarm(context: Context, onAutoStopped: (() -> Unit)? = null) {
        stopAlarm()
        val appCtx = context.applicationContext
        val session = SessionManager.getInstance(appCtx)

        val playSound = session.restAlarmEnabled
        val playVibrate = session.restVibrationEnabled
        if (!playSound && !playVibrate) return

        isRinging = true

        if (playVibrate) {
            startVibration(appCtx)
        }

        if (playSound) {
            val mode = session.restRingtoneMode
            if (mode == MODE_SYSTEM_URI && session.restRingtoneUri.isNotBlank()) {
                val started = startLoopingUri(appCtx, session.restRingtoneUri)
                if (!started) {
                    startRepeatingPresetTone(MODE_PRESET_BELL)
                }
            } else {
                startRepeatingPresetTone(mode)
            }
        }

        val timeoutTask = Runnable {
            stopAlarm()
            onAutoStopped?.invoke()
        }
        autoStopRunnable = timeoutTask
        handler.postDelayed(timeoutTask, AUTO_STOP_DELAY_MS)
    }

    fun previewSound(context: Context, mode: String, customUri: String? = null) {
        stopAlarm()
        val appCtx = context.applicationContext
        isRinging = true

        if (mode == MODE_SYSTEM_URI && !customUri.isNullOrBlank()) {
            val started = startLoopingUri(appCtx, customUri)
            if (!started) {
                playSinglePresetPulse(MODE_PRESET_BELL)
            }
        } else {
            playSinglePresetPulse(mode)
        }

        val stopTask = Runnable { stopAlarm() }
        autoStopRunnable = stopTask
        handler.postDelayed(stopTask, PREVIEW_DURATION_MS)
    }

    fun stopAlarm() {
        isRinging = false
        pulseRunnable?.let { handler.removeCallbacks(it) }
        pulseRunnable = null
        autoStopRunnable?.let { handler.removeCallbacks(it) }
        autoStopRunnable = null

        try {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        } catch (_: Exception) {
        }
        mediaPlayer = null

        try {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null
    }

    private fun startLoopingUri(context: Context, uriString: String): Boolean {
        return try {
            val uri = Uri.parse(uriString)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(context, uri)
                isLooping = true
                prepare()
                start()
            }
            mediaPlayer = mp
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun startRepeatingPresetTone(mode: String) {
        val intervalMs = when (mode) {
            MODE_PRESET_BEEP -> 900L
            MODE_PRESET_CHIME -> 1_400L
            else -> 1_150L
        }
        val runnable = object : Runnable {
            override fun run() {
                if (!isRinging) return
                playSinglePresetPulse(mode)
                handler.postDelayed(this, intervalMs)
            }
        }
        pulseRunnable = runnable
        handler.post(runnable)
    }

    private fun playSinglePresetPulse(mode: String) {
        try {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 95)
            }
            when (mode) {
                MODE_PRESET_BEEP -> toneGenerator?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 420)
                MODE_PRESET_CHIME -> toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 520)
                else -> toneGenerator?.startTone(ToneGenerator.TONE_CDMA_ABBR_ALERT, 650)
            }
        } catch (_: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun startVibration(context: Context) {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                mgr?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator = vib
            val pattern = longArrayOf(0, 380, 260, 380, 600)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                vib?.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
        }
    }
}

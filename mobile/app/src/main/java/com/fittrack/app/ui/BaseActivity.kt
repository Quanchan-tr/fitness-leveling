package com.fittrack.app.ui

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatActivity
import com.fittrack.app.data.session.SessionManager
import kotlin.math.abs

/**
 * Base Activity applying user-configured fontScale from SharedPreferences across all screens.
 */
open class BaseActivity : AppCompatActivity() {

    private var appliedFontScale: Float = SessionManager.FONT_SCALE_NORMAL

    override fun attachBaseContext(newBase: Context) {
        val scale = SessionManager.getSavedFontScale(newBase)
        appliedFontScale = scale
        val config = Configuration(newBase.resources.configuration).apply {
            fontScale = scale
        }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onResume() {
        super.onResume()
        val current = SessionManager.getSavedFontScale(this)
        if (abs(current - appliedFontScale) > 0.001f) {
            recreate()
        }
    }
}

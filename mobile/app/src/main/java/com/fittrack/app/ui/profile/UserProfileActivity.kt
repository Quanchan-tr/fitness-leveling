package com.fittrack.app.ui.profile

import com.fittrack.app.ui.BaseActivity
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.fittrack.app.ui.BottomNavTab
import com.fittrack.app.ui.MainHubActivity

class UserProfileActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val forward = Intent(this, MainHubActivity::class.java).apply {
            intent?.extras?.let { putExtras(it) }
            putExtra(MainHubActivity.EXTRA_TAB, BottomNavTab.PROFILE.name)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(forward)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}

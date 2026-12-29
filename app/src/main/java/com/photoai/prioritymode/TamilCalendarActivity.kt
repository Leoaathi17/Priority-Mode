package com.photoai.prioritymode

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * Legacy entry point preserved for external shortcuts/intents.
 * Redirects directly to the unified Calendar & Day Timeline inside MainActivity.
 */
class TamilCalendarActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("pm_action", "calendar")
        )
        finish()
    }
}

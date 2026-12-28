package com.photoai.prioritymode

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/** Android Quick Settings Tile: tap in the notification shade to start/stop a 25-minute Focus session. */
@RequiresApi(Build.VERSION_CODES.N)
class FocusTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        if (FocusSupport.isActive(this)) {
            FocusSupport.stopSession(this)
        } else {
            val seconds = 25 * 60
            FocusSupport.prefs(this).edit()
                .putLong("end_at", System.currentTimeMillis() + seconds * 1000L)
                .putLong("duration_seconds", seconds.toLong())
                .putBoolean("active", true)
                .putInt("interruptions", 0)
                .putString("task_title", "Quick Focus")
                .putLong("task_id", 0L)
                .apply()
            try {
                ContextCompat.startForegroundService(this, Intent(this, FocusMonitorService::class.java))
            } catch (_: Exception) { }
        }
        PriorityWidgetProvider.refresh(this)
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val active = FocusSupport.isActive(this)
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (active) {
            val r = FocusSupport.remainingSeconds(this)
            "Focus ${r / 60}m"
        } else "Focus 25m"
        tile.updateTile()
    }
}

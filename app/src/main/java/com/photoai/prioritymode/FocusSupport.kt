package com.photoai.prioritymode

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast

/**
 * Shared helpers for Focus session lifecycle, task-to-focus linking,
 * and OEM (Xiaomi/POCO/HyperOS/MIUI) background reliability guidance.
 */
object FocusSupport {
    private const val PREF = "pm_focus_session"

    fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun isActive(c: Context): Boolean {
        val p = prefs(c)
        return p.getBoolean("active", false) && p.getLong("end_at", 0L) > System.currentTimeMillis()
    }

    fun remainingSeconds(c: Context): Int {
        val endAt = prefs(c).getLong("end_at", 0L)
        return ((endAt - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
    }

    fun activeTaskTitle(c: Context): String = prefs(c).getString("task_title", "").orEmpty()

    /** Atomically settle an expired session once; prevents double-counting between UI and service. */
    @Synchronized
    fun settleIfExpired(c: Context): Boolean {
        val p = prefs(c)
        val endAt = p.getLong("end_at", 0L)
        if (!p.getBoolean("active", false) || endAt <= 0L || endAt > System.currentTimeMillis()) return false
        val interruptions = p.getInt("interruptions", 0)
        val success = interruptions == 0
        val seconds = p.getLong("duration_seconds", 0L).toInt().coerceAtLeast(0)
        val old = p.getString("history", "").orEmpty()
        val entry = "${System.currentTimeMillis()},$seconds,${if (success) 1 else 0}"
        val history = (old.split('|').filter { it.isNotBlank() } + entry).takeLast(500).joinToString("|")
        p.edit()
            .putString("history", history)
            .putBoolean("active", false)
            .putLong("end_at", 0L)
            .putString("task_title", "")
            .putLong("task_id", 0L)
            .putInt("successful_sessions", p.getInt("successful_sessions", 0) + if (success) 1 else 0)
            .commit()
        return true
    }

    fun stopSession(c: Context) {
        prefs(c).edit()
            .putBoolean("active", false)
            .putLong("end_at", 0L)
            .putString("task_title", "")
            .putLong("task_id", 0L)
            .commit()
        c.stopService(Intent(c, FocusMonitorService::class.java))
    }

    fun extendSession(c: Context, extraMinutes: Int = 5) {
        val p = prefs(c)
        if (!p.getBoolean("active", false)) return
        val extraMs = extraMinutes * 60_000L
        val currentEnd = p.getLong("end_at", System.currentTimeMillis()).coerceAtLeast(System.currentTimeMillis())
        p.edit()
            .putLong("end_at", currentEnd + extraMs)
            .putLong("duration_seconds", p.getLong("duration_seconds", 0L) + extraMinutes * 60L)
            .apply()
    }

    /** Shows device-specific background reliability checklist tailored for POCO / Xiaomi / HyperOS & stock Android. */
    fun showOemReliabilityDialog(a: Activity) {
        val pm = a.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBattery = Build.VERSION.SDK_INT < 23 || pm?.isIgnoringBatteryOptimizations(a.packageName) == true
        val exactOk = Build.VERSION.SDK_INT < 31 || (a.getSystemService(android.app.AlarmManager::class.java)?.canScheduleExactAlarms() == true)
        val notifOk = Build.VERSION.SDK_INT < 33 || a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val isXiaomi = manufacturer.equals("Xiaomi", true) || manufacturer.equals("POCO", true) || manufacturer.equals("Redmi", true)

        val checklist = buildString {
            append("1. Notifications: ${if (notifOk) "✓ Allowed" else "⚠ Needs permission"}\n")
            append("2. Exact alarms: ${if (exactOk) "✓ Allowed" else "⚠ Needs permission"}\n")
            append("3. Battery optimization: ${if (ignoringBattery) "✓ Unrestricted" else "⚠ Restricted"}\n")
            if (isXiaomi) {
                append("\nDetected $manufacturer / HyperOS / MIUI:\n")
                append("• Enable Autostart: Settings → Apps → Manage apps → Priority Mode → Autostart\n")
                append("• Set Battery saver to \"No restrictions\"\n")
                append("• Open Recents, long-press Priority Mode, tap the Lock icon so the system won't kill Focus/Bedtime timers.\n")
            } else {
                append("\nTip: Keep Priority Mode excluded from battery restrictions so reminders, Bedtime Planner, and Focus timers stay dependable.\n")
            }
        }
        AlertDialog.Builder(a)
            .setTitle("Background reliability checklist")
            .setMessage(checklist)
            .setPositiveButton("Open App info") { _, _ ->
                try {
                    a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.packageName}")))
                } catch (_: Exception) {
                    Toast.makeText(a, "Open Android Settings → Apps → Priority Mode", Toast.LENGTH_LONG).show()
                }
            }
            .setNeutralButton("Battery settings") { _, _ ->
                try { a.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                catch (_: Exception) { }
            }
            .setNegativeButton("Close", null)
            .show()
    }
}

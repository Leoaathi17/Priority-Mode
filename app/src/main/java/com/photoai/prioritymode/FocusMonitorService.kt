package com.photoai.prioritymode

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat

/** User-started, visible focus monitor with live countdown, Stop/+5m actions, and optional Usage Access detection. */
class FocusMonitorService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastQuery = 0L
    private var lastRestrictedPkg = ""
    private var lastRestrictedAt = 0L
    private var lastNotifUpdateAt = 0L
    private val prefs by lazy { FocusSupport.prefs(this) }

    private val poll = object : Runnable {
        override fun run() {
            val endAt = prefs.getLong("end_at", 0L)
            if (!prefs.getBoolean("active", false)) {
                stopSelf()
                return
            }
            val now = System.currentTimeMillis()
            if (endAt <= now) {
                finishSession()
                return
            }
            if (now - lastNotifUpdateAt >= 1000L) {
                lastNotifUpdateAt = now
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIFICATION_ID, notification(buildCountdownText()))
            }
            if (hasUsageAccess()) scanUsageEvents()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Focus session", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val initial = notification(buildCountdownText())
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, initial)
        }
        lastQuery = System.currentTimeMillis() - 10_000L
        handler.post(poll)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                FocusSupport.stopSession(this)
                return START_NOT_STICKY
            }
            ACTION_EXTEND -> {
                FocusSupport.extendSession(this, 5)
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIFICATION_ID, notification(buildCountdownText()))
            }
        }
        return START_STICKY
    }

    private fun buildCountdownText(): String {
        val remain = FocusSupport.remainingSeconds(this)
        val mm = remain / 60
        val ss = (remain % 60).toString().padStart(2, '0')
        val task = FocusSupport.activeTaskTitle(this)
        return if (task.isNotBlank()) "$mm:$ss left · $task" else "$mm:$ss remaining · Stay on priority"
    }

    private fun notification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 42071,
            Intent(this, MainActivity::class.java).putExtra("pm_action", "focus"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 42072,
            Intent(this, FocusMonitorService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val extendIntent = PendingIntent.getService(
            this, 42073,
            Intent(this, FocusMonitorService::class.java).setAction(ACTION_EXTEND),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("Priority Mode · Focus")
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "+5 min", extendIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun hasUsageAccess(): Boolean = try {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        @Suppress("DEPRECATION")
        appOps.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName) == android.app.AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) { false }

    private fun finishSession() {
        val settled = FocusSupport.settleIfExpired(this)
        if (settled) {
            val interruptions = prefs.getInt("interruptions", 0)
            val task = prefs.getString("last_finished_task", "").orEmpty()
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(
                4209,
                NotificationCompat.Builder(this, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("Focus session complete")
                    .setContentText(
                        when {
                            interruptions == 0 && task.isNotBlank() -> "Completed focus on $task."
                            interruptions == 0 -> "Session completed without detected interruptions."
                            else -> "Session ended with $interruptions interruption(s)."
                        }
                    )
                    .setAutoCancel(true)
                    .build()
            )
        }
        stopSelf()
    }

    private fun systemPackagesToIgnore(): Set<String> {
        val ignored = mutableSetOf(packageName, "com.android.systemui", "android")
        try {
            val ime = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            if (!ime.isNullOrBlank()) ignored.add(ime.substringBefore('/'))
        } catch (_: Exception) { }
        try {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            packageManager.resolveActivity(home, 0)?.activityInfo?.packageName?.let { ignored.add(it) }
        } catch (_: Exception) { }
        return ignored
    }

    private fun scanUsageEvents() {
        val now = System.currentTimeMillis()
        val manager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = manager.queryEvents(lastQuery, now)
        val event = UsageEvents.Event()
        val ignored = systemPackagesToIgnore()
        val allowed = prefs.getStringSet("allowed_apps", emptySet()) ?: emptySet()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (!isForegroundEvent(event)) continue
            val pkg = event.packageName ?: continue
            if (pkg in ignored) continue
            if (pkg !in allowed) recordInterruption(pkg, event.timeStamp.takeIf { it > 0L } ?: now)
        }
        lastQuery = now
    }

    @Suppress("DEPRECATION")
    private fun isForegroundEvent(event: UsageEvents.Event): Boolean =
        if (Build.VERSION.SDK_INT >= 29) event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
        else event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND

    private fun recordInterruption(pkg: String, eventTime: Long) {
        if (pkg == lastRestrictedPkg && eventTime - lastRestrictedAt < 8_000L) return
        lastRestrictedPkg = pkg
        lastRestrictedAt = eventTime
        val count = prefs.getInt("interruptions", 0) + 1
        prefs.edit().putInt("interruptions", count).putString("last_detected_pkg", pkg).putLong("last_interruption_at", eventTime).apply()
        val appName = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { pkg }
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(
            4208,
            NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Focus interruption detected")
                .setContentText("$appName opened · interruption $count")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
        )
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.photoai.prioritymode.FOCUS_STOP"
        const val ACTION_EXTEND = "com.photoai.prioritymode.FOCUS_EXTEND"
        private const val CHANNEL = "focus_monitor"
        private const val NOTIFICATION_ID = 4207
    }
}

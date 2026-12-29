package com.photoai.prioritymode

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar

data class WaterState(
    val enabled: Boolean = false,
    val glassesToday: Int = 0,
    val dailyGoal: Int = 8,
    val intervalMinutes: Int = 60,
    val startHour: Int = 8,
    val endHour: Int = 22,
    val nextReminderMillis: Long = 0L,
    val toneTitle: String = "System Default",
    val toneUri: String = ""
)

/**
 * High-importance heads-up Drink Water popup reminder with:
 * - Active hours window (auto-skips overnight)
 * - Customizable interval (30/45/60/90/120 min) & daily glass goal
 * - Custom notification tone support via Android RingtoneManager
 * - Direct "+1 Glass" & "Snooze 20m" actions on the popup notification
 */
object WaterReminder {
    private const val PREFS = "pm_water"
    private const val REQ_ALARM = 910_001
    private const val NOTIF_ID = 910_002

    const val ACTION_WATER_ALARM = "com.photoai.prioritymode.WATER_ALARM"
    const val ACTION_WATER_LOG = "com.photoai.prioritymode.WATER_LOG"
    const val ACTION_WATER_SNOOZE = "com.photoai.prioritymode.WATER_SNOOZE"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun state(c: Context): WaterState {
        val p = prefs(c)
        val today = Store.today()
        val storedDay = p.getString("count_day", "").orEmpty()
        val glasses = if (storedDay == today) p.getInt("count_today", 0) else 0
        return WaterState(
            enabled = p.getBoolean("enabled", false),
            glassesToday = glasses,
            dailyGoal = p.getInt("daily_goal", 8).coerceIn(1, 24),
            intervalMinutes = p.getInt("interval_min", 60).coerceIn(15, 240),
            startHour = p.getInt("start_hour", 8).coerceIn(0, 23),
            endHour = p.getInt("end_hour", 22).coerceIn(1, 23),
            nextReminderMillis = p.getLong("next_at", 0L),
            toneTitle = p.getString("tone_title", "System Default").orEmpty().ifBlank { "System Default" },
            toneUri = p.getString("tone_uri", "").orEmpty()
        )
    }

    fun setEnabled(c: Context, enabled: Boolean) {
        prefs(c).edit().putBoolean("enabled", enabled).apply()
        if (enabled) scheduleNext(c) else cancel(c)
    }

    fun configure(c: Context, intervalMinutes: Int, dailyGoal: Int, startHour: Int, endHour: Int) {
        val safeStart = startHour.coerceIn(0, 22)
        val safeEnd = endHour.coerceIn(safeStart + 1, 23)
        prefs(c).edit()
            .putInt("interval_min", intervalMinutes.coerceIn(15, 240))
            .putInt("daily_goal", dailyGoal.coerceIn(1, 24))
            .putInt("start_hour", safeStart)
            .putInt("end_hour", safeEnd)
            .apply()
        if (state(c).enabled) scheduleNext(c)
    }

    fun setTone(c: Context, uriString: String, title: String) {
        val p = prefs(c)
        val oldSeq = p.getInt("channel_seq", 1)
        val nextSeq = oldSeq + 1
        p.edit()
            .putString("tone_uri", uriString)
            .putString("tone_title", title.ifBlank { "System Default" })
            .putInt("channel_seq", nextSeq)
            .apply()
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = c.getSystemService(NotificationManager::class.java)
            try { nm.deleteNotificationChannel("water_v$oldSeq") } catch (_: Exception) {}
        }
        ensureChannel(c)
    }

    fun logGlass(c: Context, delta: Int = 1): Int {
        val p = prefs(c)
        val today = Store.today()
        val cur = if (p.getString("count_day", "") == today) p.getInt("count_today", 0) else 0
        val next = (cur + delta).coerceAtLeast(0)
        p.edit().putString("count_day", today).putInt("count_today", next).apply()
        return next
    }

    fun resetToday(c: Context) {
        prefs(c).edit().putString("count_day", Store.today()).putInt("count_today", 0).apply()
    }

    private fun channelId(c: Context): String = "water_v${prefs(c).getInt("channel_seq", 1)}"

    private fun resolveToneUri(c: Context): Uri? {
        val raw = prefs(c).getString("tone_uri", "").orEmpty()
        return when {
            raw == "silent" -> null
            raw.isNotBlank() -> try { Uri.parse(raw) } catch (_: Exception) {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }
            else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }
    }

    fun ensureChannel(c: Context): String {
        val id = channelId(c)
        if (Build.VERSION.SDK_INT < 26) return id
        val nm = c.getSystemService(NotificationManager::class.java)
        val existing = nm.getNotificationChannel(id)
        if (existing != null) return id
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val ch = NotificationChannel(id, "Drink water reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Heads-up hydration reminders during your active hours"
            setSound(resolveToneUri(c), attrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 100, 180)
            enableLights(true)
        }
        nm.createNotificationChannel(ch)
        return id
    }

    fun nextValidTriggerMillis(nowMillis: Long, intervalMinutes: Int, startHour: Int, endHour: Int): Long {
        val k = Calendar.getInstance().apply {
            timeInMillis = nowMillis + intervalMinutes * 60_000L
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val hour = k.get(Calendar.HOUR_OF_DAY)
        if (hour < startHour) {
            k.set(Calendar.HOUR_OF_DAY, startHour)
            k.set(Calendar.MINUTE, 0)
        } else if (hour >= endHour) {
            k.add(Calendar.DAY_OF_YEAR, 1)
            k.set(Calendar.HOUR_OF_DAY, startHour)
            k.set(Calendar.MINUTE, 0)
        }
        return k.timeInMillis
    }

    private fun alarmPi(c: Context, action: String, reqCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            c, reqCode,
            Intent(c, WaterReminderReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun scheduleAt(c: Context, atMillis: Long) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmPi(c, ACTION_WATER_ALARM, REQ_ALARM)
        try {
            if (Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            } else if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }
        } catch (_: Exception) {
            try { am.set(AlarmManager.RTC_WAKEUP, atMillis, pi) } catch (_: Exception) {}
        }
        prefs(c).edit().putLong("next_at", atMillis).apply()
    }

    fun scheduleNext(c: Context) {
        val s = state(c)
        if (!s.enabled) return
        val next = nextValidTriggerMillis(System.currentTimeMillis(), s.intervalMinutes, s.startHour, s.endHour)
        scheduleAt(c, next)
    }

    fun snooze(c: Context, minutes: Int = 20) {
        scheduleAt(c, System.currentTimeMillis() + minutes * 60_000L)
    }

    fun cancel(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(alarmPi(c, ACTION_WATER_ALARM, REQ_ALARM))
        prefs(c).edit().putLong("next_at", 0L).apply()
        NotificationManagerCompat.from(c).cancel(NOTIF_ID)
    }

    fun cancelNotification(c: Context) {
        NotificationManagerCompat.from(c).cancel(NOTIF_ID)
    }

    @SuppressLint("MissingPermission")
    fun showPopup(c: Context, isTest: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val chId = ensureChannel(c)
        val s = state(c)
        val reached = s.glassesToday >= s.dailyGoal
        val title = when {
            isTest -> "💧 Drink water reminder (Test)"
            reached -> "🎉 Water goal reached (${s.glassesToday}/${s.dailyGoal})"
            else -> "💧 Time to drink water"
        }
        val body = when {
            isTest -> "Heads-up popup works! ${s.glassesToday}/${s.dailyGoal} glasses logged today."
            reached -> "Awesome job staying hydrated today! Have a sip if you'd like."
            else -> "${s.glassesToday} / ${s.dailyGoal} glasses today · Stay sharp & hydrated!"
        }
        val openPi = PendingIntent.getActivity(
            c, 910_010,
            Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = NotificationCompat.Builder(c, chId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .setVibrate(longArrayOf(0, 180, 100, 180))
            .addAction(0, "+1 Glass", alarmPi(c, ACTION_WATER_LOG, 910_003))
            .addAction(0, "Snooze 20m", alarmPi(c, ACTION_WATER_SNOOZE, 910_004))

        if (Build.VERSION.SDK_INT < 26) {
            resolveToneUri(c)?.let { builder.setSound(it) }
        }
        NotificationManagerCompat.from(c).notify(NOTIF_ID, builder.build())
    }
}

class WaterReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        when (intent.action) {
            WaterReminder.ACTION_WATER_ALARM -> {
                val s = WaterReminder.state(c)
                if (!s.enabled) return
                val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                if (hr in s.startHour until s.endHour && !Store.quietNow(c)) {
                    WaterReminder.showPopup(c, isTest = false)
                }
                WaterReminder.scheduleNext(c)
            }
            WaterReminder.ACTION_WATER_LOG -> {
                WaterReminder.logGlass(c, 1)
                WaterReminder.cancelNotification(c)
                if (WaterReminder.state(c).enabled) WaterReminder.scheduleNext(c)
            }
            WaterReminder.ACTION_WATER_SNOOZE -> {
                WaterReminder.cancelNotification(c)
                WaterReminder.snooze(c, 20)
            }
        }
    }
}

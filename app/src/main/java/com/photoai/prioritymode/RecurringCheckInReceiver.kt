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
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.photoai.prioritymode.v9.RecurringCheckInLogic
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Proactive monthly Expense AI check-in notification reminding the user to confirm
 * recurring EMIs, rent, utilities, and subscriptions so AI budgets & forecasts stay accurate.
 */
object RecurringCheckInScheduler {
    private const val PREFS = "pm_expenses"
    private const val CHANNEL_ID = "expense_ai_checkin_v1"
    private const val NOTIF_ID = 920_002
    private const val REQ_ALARM = 920_001

    const val ACTION_CHECKIN_ALARM = "com.photoai.prioritymode.RECURRING_CHECKIN_ALARM"
    const val ACTION_CHECKIN_SNOOZE = "com.photoai.prioritymode.RECURRING_CHECKIN_SNOOZE"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun currentMonthKey(): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Calendar.getInstance().time)

    fun isNotifEnabled(c: Context): Boolean =
        prefs(c).getBoolean("recurring_checkin_notif", true)

    fun setNotifEnabled(c: Context, enabled: Boolean) {
        prefs(c).edit().putBoolean("recurring_checkin_notif", enabled).apply()
        if (enabled) scheduleNextMonthly(c) else cancel(c)
    }

    fun lastCompletedMonth(c: Context): String =
        prefs(c).getString("last_recurring_checkin_month", "").orEmpty()

    fun snoozeUntil(c: Context): Long =
        prefs(c).getLong("recurring_checkin_snooze_until", 0L)

    fun markCompletedThisMonth(c: Context) {
        prefs(c).edit()
            .putString("last_recurring_checkin_month", currentMonthKey())
            .putLong("recurring_checkin_snooze_until", 0L)
            .apply()
        NotificationManagerCompat.from(c).cancel(NOTIF_ID)
    }

    fun snoozeDays(c: Context, days: Int = 3) {
        val until = System.currentTimeMillis() + days * 86_400_000L
        prefs(c).edit().putLong("recurring_checkin_snooze_until", until).apply()
        NotificationManagerCompat.from(c).cancel(NOTIF_ID)
        scheduleAt(c, until)
    }

    private fun alarmPi(c: Context, action: String, reqCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            c, reqCode,
            Intent(c, RecurringCheckInReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun scheduleAt(c: Context, atMillis: Long) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarmPi(c, ACTION_CHECKIN_ALARM, REQ_ALARM)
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
    }

    /** Schedules next monthly check-in on the 1st at 10:00 AM. */
    fun scheduleNextMonthly(c: Context) {
        if (!isNotifEnabled(c)) return
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.MONTH, 1)
        }
        scheduleAt(c, cal.timeInMillis)
    }

    fun cancel(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(alarmPi(c, ACTION_CHECKIN_ALARM, REQ_ALARM))
        NotificationManagerCompat.from(c).cancel(NOTIF_ID)
    }

    private fun ensureChannel(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val ch = NotificationChannel(CHANNEL_ID, "Expense AI check-ins", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Monthly prompt to confirm recurring EMIs, rent, and subscriptions"
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), attrs)
            enableVibration(true)
        }
        nm.createNotificationChannel(ch)
    }

    @SuppressLint("MissingPermission")
    fun showCheckInPopup(c: Context) {
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(c)
        val openPi = PendingIntent.getActivity(
            c, 920_010,
            Intent(c, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("pm_action", "recurring_checkin"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(c, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Expense AI: Confirm your EMIs & bills")
            .setContentText("Any new EMIs, rent, or subscriptions this month? Tap to update in 20s.")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .addAction(0, "Review Now", openPi)
            .addAction(0, "Ask in 3 Days", alarmPi(c, ACTION_CHECKIN_SNOOZE, 920_003))
            .build()
        NotificationManagerCompat.from(c).notify(NOTIF_ID, n)
    }
}

class RecurringCheckInReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        when (intent.action) {
            RecurringCheckInScheduler.ACTION_CHECKIN_ALARM -> {
                if (!RecurringCheckInScheduler.isNotifEnabled(c)) return
                val need = RecurringCheckInLogic.shouldAutoPrompt(
                    lastCompletedMonth = RecurringCheckInScheduler.lastCompletedMonth(c),
                    snoozeUntilMillis = 0L,
                    currentMonth = RecurringCheckInScheduler.currentMonthKey(),
                    nowMillis = System.currentTimeMillis(),
                    hasUntrackedDetected = false
                )
                if (need && !Store.quietNow(c)) {
                    RecurringCheckInScheduler.showCheckInPopup(c)
                }
                RecurringCheckInScheduler.scheduleNextMonthly(c)
            }
            RecurringCheckInScheduler.ACTION_CHECKIN_SNOOZE -> {
                RecurringCheckInScheduler.snoozeDays(c, 3)
            }
        }
    }
}

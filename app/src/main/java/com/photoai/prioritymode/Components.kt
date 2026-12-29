package com.photoai.prioritymode

import android.app.AlarmManager
import android.app.PendingIntent
import android.os.Build

import android.app.Service
import java.util.Calendar
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters

/** Handles alarms and the Done / Snooze / Tomorrow buttons on notifications. */
class AppReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getLongExtra("id", 0L)
        when (i.action) {
            Scheduler.ACTION_DUE ->
                Store.tasks(c).find { it.id == id && !it.done }?.let { task ->
                    Store.setNagCount(c, id, 0)
                    if (Store.quietAllows(c, task)) {
                        val shouldSound = Notifier.dueCombined(c, task)
                        if (shouldSound) Beep.play(c, goAsync(), task.priority)
                        Scheduler.scheduleNag(c, id, 0)
                    } else Scheduler.scheduleAfterQuiet(c, task)
                }

            Scheduler.ACTION_ADVANCE ->
                Store.tasks(c).find { it.id == id && !it.done }?.let { task ->
                    if (Store.quietAllows(c, task)) {
                        val shouldSound = Notifier.advanceCombined(c, task)
                        if (shouldSound) Beep.play(c, goAsync(), task.priority)
                    }
                }

            Scheduler.ACTION_NAG -> {
                val task = Store.tasks(c).find { it.id == id && !it.done }
                if (task != null) {
                    val count = Store.nagCount(c, id)
                    if (count < 8) {
                        if (Store.quietAllows(c, task)) {
                            Notifier.nag(c, task, count)
                            if (Notifier.claimSoundSlot(c, "nag")) Beep.play(c, goAsync(), task.priority)
                            Store.setNagCount(c, id, count + 1)
                            Scheduler.scheduleNag(c, id, count + 1)
                        } else Scheduler.scheduleAfterQuiet(c, task)
                    }
                }
            }

            Scheduler.ACTION_DONE -> {
                TaskOps.complete(c, id)
                Store.setNagCount(c, id, 0)
                Store.resetPostpone(c, id)
                Notifier.cancel(c, Notifier.nid(id))
                Notifier.cancel(c, Notifier.COMBINED_DUE_ID)
                Notifier.clearDueBatch(c)
            }

            Scheduler.ACTION_DONE_ALL -> {
                val ids = i.getLongArrayExtra("ids") ?: Notifier.activeDueBatchIds(c)
                ids.forEach { tid ->
                    TaskOps.complete(c, tid)
                    Store.setNagCount(c, tid, 0)
                    Store.resetPostpone(c, tid)
                    Notifier.cancel(c, Notifier.nid(tid))
                }
                Notifier.cancel(c, Notifier.COMBINED_DUE_ID)
                Notifier.clearDueBatch(c)
            }

            Scheduler.ACTION_SNOOZE -> {
                Scheduler.snooze(c, id)
                Store.setNagCount(c, id, 0)
                Notifier.cancel(c, Notifier.nid(id))
                Notifier.cancel(c, Notifier.COMBINED_DUE_ID)
                Notifier.clearDueBatch(c)
            }

            Scheduler.ACTION_SNOOZE_ALL -> {
                val ids = i.getLongArrayExtra("ids") ?: Notifier.activeDueBatchIds(c)
                ids.forEach { tid ->
                    Scheduler.snooze(c, tid)
                    Store.setNagCount(c, tid, 0)
                    Notifier.cancel(c, Notifier.nid(tid))
                }
                Notifier.cancel(c, Notifier.COMBINED_DUE_ID)
                Notifier.clearDueBatch(c)
            }

            Scheduler.ACTION_POSTPONE -> {
                Store.tasks(c).find { it.id == id }?.let { task ->
                    val count = Store.incrementPostpone(c, id)
                    TaskOps.setDue(c, id, TaskOps.shift(task, 1))
                    if (count >= 3) Notifier.postponeSuggestion(c, task, count)
                }
                Store.setNagCount(c, id, 0)
                Notifier.cancel(c, Notifier.nid(id))
            }

            Scheduler.ACTION_DATE -> {
                val off = i.getIntExtra("off", 0)
                val list = Store.dates(c)
                list.find { it.id == id }?.let { d ->
                    Notifier.dateAlert(c, d, off)
                    Beep.play(c, goAsync())
                    if (off == 0 && d.yearly) {      // roll yearly dates forward and re-arm
                        val k = Calendar.getInstance().apply { timeInMillis = d.date; add(Calendar.YEAR, 1) }
                        d.date = k.timeInMillis
                        Store.saveDates(c, list)
                        Scheduler.scheduleDate(c, d)
                    }
                }
            }

            Scheduler.ACTION_BRIEFING -> {
                Notifier.briefing(c)
                if (Store.tasks(c).any { !it.done }) Beep.play(c, goAsync())
                Scheduler.scheduleBriefing(c)   // schedule the next morning
            }
        }
    }
}

/** Restores alarms and the bedtime watcher after reboot or app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.tasks(c).filter { !it.done && it.due > 0L && it.due < System.currentTimeMillis() }
            .forEach { Store.addMissed(c, it.id) }
        Scheduler.rescheduleAll(c)
        try { if (WaterReminder.state(c).enabled) WaterReminder.scheduleNext(c) } catch (_: Exception) {}
        try { if (RecurringCheckInScheduler.isNotifEnabled(c)) RecurringCheckInScheduler.scheduleNextMonthly(c) } catch (_: Exception) {}
        // Restore locally scheduled expense/payment reminders after reboot or app update.
        try {
            val rows = org.json.JSONArray(c.getSharedPreferences("pm_expenses", Context.MODE_PRIVATE).getString("entries", "[]") ?: "[]")
            val am = c.getSystemService(AlarmManager::class.java)
            for (index in 0 until rows.length()) {
                val item = rows.optJSONObject(index) ?: continue
                val at = item.optLong("reminderAt", 0L)
                val id = item.optLong("id", 0L)
                if (at <= System.currentTimeMillis() || id == 0L) continue
                val intent = Intent(c, ExpenseReminderReceiver::class.java).putExtra("id", id).putExtra("title", item.optString("title", "Payment reminder"))
                val pi = PendingIntent.getBroadcast(c, id.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else am.set(AlarmManager.RTC_WAKEUP, at, pi)
            }
            val bills = MoneySupport.recurringBills(c)
            for (index in 0 until bills.length()) {
                val b = bills.optJSONObject(index) ?: continue
                val id = b.optLong("id", 0L)
                val day = b.optInt("day", 1)
                if (id == 0L) continue
                MoneySupport.scheduleNextBillReminder(c, id, "${b.optString("title")} (₹${String.format(java.util.Locale.getDefault(), "%.0f", b.optDouble("amount", 0.0))})", day)
            }
        } catch (e: Exception) { android.util.Log.w("PriorityMode", "Expense reminder restore failed", e) }
        try { PriorityWidgetProvider.refresh(c) } catch (_: Exception) {}
        BedtimeService.start(c)
        if (Store.bool(c, "floating", false) && android.provider.Settings.canDrawOverlays(c)) FloatingService.start(c)
    }
}

/**
 * Watches the default network. When the connection is lost and stays lost for 2 seconds
 * inside the sleep window, it shows the bedtime prompt. Every qualifying switch-off asks again.
 */
class BedtimeService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var cm: ConnectivityManager

    private val check = Runnable {
        if (!online() && Store.inWindow(this)) Notifier.bedtime(this)
    }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
            handler.removeCallbacks(check)
            handler.postDelayed(check, 2_000L)        // prompt after 2 seconds without connectivity
        }
        override fun onAvailable(network: Network) {
            handler.removeCallbacks(check)
        }
    }

    private fun online(): Boolean {
        val n = cm.activeNetwork ?: return false
        return cm.getNetworkCapabilities(n)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    private var registered = false

    override fun onCreate() {
        super.onCreate()
        try {
            val n = Notifier.service(this)
            if (Build.VERSION.SDK_INT >= 34)
                startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else
                startForeground(2, n)
            cm = getSystemService(ConnectivityManager::class.java)
            cm.registerDefaultNetworkCallback(callback)
            registered = true
        } catch (e: Exception) {
            android.util.Log.e("PriorityMode", "Bedtime watcher failed to start", e)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacks(check)
        if (registered) try { cm.unregisterNetworkCallback(callback) } catch (e: Exception) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(c: Context) {
            try { ContextCompat.startForegroundService(c, Intent(c, BedtimeService::class.java)) }
            catch (e: Exception) { /* system may refuse a background start; it retries when the app opens */ }
        }
    }
}

/** Hourly nudge about pending work. Stays quiet from bedtime-window start until your wake-up time. */
class ReminderWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val c = applicationContext
        if (!Store.quietNow(c)) Notifier.pending(c)
        return Result.success()
    }
}

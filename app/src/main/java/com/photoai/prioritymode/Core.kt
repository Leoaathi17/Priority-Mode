package com.photoai.prioritymode

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.photoai.prioritymode.v9.BatchAlertTask
import com.photoai.prioritymode.v9.ReminderBatchLogic
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** One checklist item inside a task. */
data class Sub(var title: String, var done: Boolean = false)

/** A task. Completed tasks stay with done = true; deleted tasks stay in the bin (deletedAt > 0) for 7 days. */
data class Task(
    val id: Long,
    var title: String,
    var priority: Int = 1,        // 2 = high, 1 = medium, 0 = low
    var due: Long = 0L,           // epoch millis, 0 = no due time
    var planDay: String = "",
    var done: Boolean = false,
    var doneAt: Long = 0L,
    var repeat: Int = 0,          // 0 none, 1 daily, 2 weekly, 3 monthly
    var notes: String = "",
    var category: String = "",
    var estimate: Int = 0,        // minutes
    var deletedAt: Long = 0L,
    var subs: MutableList<Sub> = mutableListOf(),
    var project: String = "",
    var dependsOn: Long = 0L,
    var followUpAt: Long = 0L
)

/** Birthday, renewal or document expiry. [date] is the event day at 9:00 AM. */
data class ImportantDate(val id: Long, var title: String, var type: Int, var date: Long, var yearly: Boolean)

data class Template(var name: String, var items: List<String>)

object Store {
    private fun p(c: Context) = c.getSharedPreferences("priority", Context.MODE_PRIVATE)

    val TYPES = arrayOf("Birthday", "Renewal", "Document expiry")
    fun typeLabel(i: Int): String = TYPES.getOrElse(i) { TYPES.last() }

    private fun toJson(t: Task): JSONObject {
        val subs = JSONArray()
        t.subs.forEach { subs.put(JSONObject().put("t", it.title).put("d", it.done)) }
        return JSONObject().put("id", t.id).put("title", t.title).put("priority", t.priority)
            .put("due", t.due).put("planDay", t.planDay).put("done", t.done).put("doneAt", t.doneAt)
            .put("repeat", t.repeat).put("notes", t.notes).put("category", t.category)
            .put("estimate", t.estimate).put("deletedAt", t.deletedAt).put("subs", subs)
            .put("project", t.project).put("dependsOn", t.dependsOn).put("followUpAt", t.followUpAt)
    }

    private fun fromJson(o: JSONObject): Task {
        val subs = mutableListOf<Sub>()
        val sa = o.optJSONArray("subs")
        if (sa != null) for (i in 0 until sa.length()) {
            val s = sa.getJSONObject(i)
            subs.add(Sub(s.getString("t"), s.optBoolean("d", false)))
        }
        return Task(
            o.getLong("id"), o.getString("title"), o.optInt("priority", 1), o.optLong("due", 0L),
            o.optString("planDay", ""), o.optBoolean("done", false), o.optLong("doneAt", 0L),
            o.optInt("repeat", 0), o.optString("notes", ""), o.optString("category", ""),
            o.optInt("estimate", 0), o.optLong("deletedAt", 0L), subs,
            o.optString("project", ""), o.optLong("dependsOn", 0L), o.optLong("followUpAt", 0L)
        )
    }

    /** Every task, including ones in the bin. */
    fun all(c: Context): MutableList<Task> {
        val arr = PriorityLogic.safeJsonArray(p(c).getString("tasks_json", "[]"))
        val out = mutableListOf<Task>()
        for (i in 0 until arr.length()) {
            try { out.add(fromJson(arr.getJSONObject(i))) } catch (_: Exception) { }
        }
        return out
    }

    fun saveAll(c: Context, list: List<Task>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        p(c).edit().putString("tasks_json", arr.toString()).apply()
        try { PriorityWidgetProvider.refresh(c) } catch (_: Exception) {}
    }

    /** Tasks that are not in the bin. */
    fun tasks(c: Context): MutableList<Task> = all(c).filter { it.deletedAt == 0L }.toMutableList()

    /** Saves a list from [tasks]; tasks in the bin are kept untouched. */
    fun save(c: Context, list: List<Task>) {
        val binned = all(c).filter { it.deletedAt > 0L && list.none { x -> x.id == it.id } }
        saveAll(c, list + binned)
    }

    /** Removes tasks that have been in the bin for more than 7 days. */
    fun purge(c: Context) {
        val cutoff = System.currentTimeMillis() - 7 * 86_400_000L
        val a = all(c)
        val kept = a.filter { !(it.deletedAt > 0L && it.deletedAt < cutoff) }
        if (kept.size != a.size) saveAll(c, kept)
    }

    fun categories(c: Context): List<String> =
        (p(c).getString("cats", null) ?: "Work\nHome\nBills").split("\n").filter { it.isNotBlank() }

    fun addCategory(c: Context, name: String) {
        val l = categories(c).toMutableList()
        if (l.none { it.equals(name, true) }) {
            l.add(name)
            p(c).edit().putString("cats", l.joinToString("\n")).apply()
        }
    }

    fun templates(c: Context): MutableList<Template> {
        val raw = p(c).getString("templates_json", null)
            ?: return mutableListOf(
                Template("Travel packing", listOf("Clothes", "Charger & power bank", "Medicines", "ID & tickets", "Toiletries")),
                Template("Weekly groceries", listOf("Vegetables", "Fruits", "Milk", "Rice / atta", "Cooking oil")),
                Template("Office documents", listOf("ID proof", "Certificates", "Photos", "Photocopies"))
            )
        val arr = PriorityLogic.safeJsonArray(raw)
        val out = mutableListOf<Template>()
        for (i in 0 until arr.length()) {
            try {
                val o = arr.getJSONObject(i)
                val its = o.optJSONArray("items") ?: JSONArray()
                out.add(Template(o.getString("name"), List(its.length()) { j -> its.getString(j) }))
            } catch (_: Exception) { }
        }
        return out
    }

    fun saveTemplates(c: Context, list: List<Template>) {
        val arr = JSONArray()
        list.forEach { t ->
            val items = JSONArray()
            t.items.forEach { items.put(it) }
            arr.put(JSONObject().put("name", t.name).put("items", items))
        }
        p(c).edit().putString("templates_json", arr.toString()).apply()
    }

    fun dates(c: Context): MutableList<ImportantDate> {
        val arr = PriorityLogic.safeJsonArray(p(c).getString("dates_json", "[]"))
        val out = mutableListOf<ImportantDate>()
        for (i in 0 until arr.length()) {
            try {
                val o = arr.getJSONObject(i)
                out.add(ImportantDate(o.getLong("id"), o.getString("title"), o.optInt("type", 2), o.getLong("date"), o.optBoolean("yearly", false)))
            } catch (_: Exception) { }
        }
        return out
    }

    fun saveDates(c: Context, list: List<ImportantDate>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("title", it.title).put("type", it.type)
                .put("date", it.date).put("yearly", it.yearly))
        }
        p(c).edit().putString("dates_json", arr.toString()).apply()
    }

    /** Whole days from today to [date] (negative if in the past). */
    fun daysUntil(date: Long): Int {
        fun start(ms: Long) = Calendar.getInstance().apply {
            timeInMillis = ms
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return Math.round((start(date) - start(System.currentTimeMillis())) / 86_400_000.0).toInt()
    }

    fun fmtDur(m: Int): String =
        if (m >= 60) (if (m % 60 == 0) "${m / 60}h" else "${m / 60}h ${m % 60}m") else "${m}m"

    fun apps(c: Context): Set<String> = p(c).getStringSet("apps", emptySet()) ?: emptySet()
    fun setApps(c: Context, s: Set<String>) = p(c).edit().putStringSet("apps", s).apply()

    // Times are stored as minutes after midnight
    fun winStart(c: Context) = p(c).getInt("winStart", 21 * 60)   // 9:00 PM
    fun winEnd(c: Context) = p(c).getInt("winEnd", 60)            // 1:00 AM
    fun wake(c: Context) = p(c).getInt("wake", 7 * 60)            // 7:00 AM
    fun setInt(c: Context, key: String, v: Int) = p(c).edit().putInt(key, v).apply()
    fun flag(c: Context, key: String) = p(c).getBoolean(key, false)
    fun setFlag(c: Context, key: String) = p(c).edit().putBoolean(key, true).apply()
    fun bool(c: Context, key: String, def: Boolean) = p(c).getBoolean(key, def)
    fun setBool(c: Context, key: String, v: Boolean) = p(c).edit().putBoolean(key, v).apply()

    fun quietStart(c: Context) = p(c).getInt("quietStart", 21 * 60)
    fun quietEnd(c: Context) = p(c).getInt("quietEnd", 7 * 60)
    fun quietNow(c: Context) = between(nowMin(), quietStart(c), quietEnd(c))
    fun quietAllows(c: Context, t: Task): Boolean {
        val highOverride = t.priority == 2 && bool(c, "quietHigh", true)
        val focusMuted = bool(c, "focus_mute_nonurgent", false)
        return (!quietNow(c) || highOverride) && (!focusMuted || highOverride)
    }

    fun postponeCount(c: Context, id: Long) = p(c).getInt("postpone_$id", 0)
    fun incrementPostpone(c: Context, id: Long): Int {
        val n = postponeCount(c, id) + 1
        p(c).edit().putInt("postpone_$id", n).apply()
        return n
    }
    fun resetPostpone(c: Context, id: Long) = p(c).edit().remove("postpone_$id").apply()
    fun nagCount(c: Context, id: Long) = p(c).getInt("nag_$id", 0)
    fun setNagCount(c: Context, id: Long, n: Int) = p(c).edit().putInt("nag_$id", n).apply()

    fun addMissed(c: Context, id: Long) {
        val ids = (p(c).getString("missed_ids", "") ?: "").split(",").filter { it.isNotBlank() }.toMutableSet()
        ids.add(id.toString())
        p(c).edit().putString("missed_ids", ids.joinToString(",")).apply()
    }
    fun missed(c: Context): Set<Long> = (p(c).getString("missed_ids", "") ?: "").split(",")
        .mapNotNull { it.toLongOrNull() }.toSet()
    fun clearMissed(c: Context) = p(c).edit().remove("missed_ids").apply()

    fun nowMin(): Int {
        val k = Calendar.getInstance()
        return k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE)
    }

    /** True if minute-of-day m is inside [s, e]; handles windows that cross midnight. */
    fun between(m: Int, s: Int, e: Int) = if (s <= e) m in s..e else (m >= s || m <= e)

    fun inWindow(c: Context) = between(nowMin(), winStart(c), winEnd(c))

    fun dayStr(k: Calendar = Calendar.getInstance()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(k.time)

    fun today() = dayStr()

    /** Day being planned: after noon -> tomorrow; before noon (e.g. 12:30 AM) -> today. */
    fun planDay(): String {
        val k = Calendar.getInstance()
        if (k.get(Calendar.HOUR_OF_DAY) >= 12) k.add(Calendar.DAY_OF_YEAR, 1)
        return dayStr(k)
    }

    fun fmt(min: Int): String =
        String.format(Locale.US, "%d:%02d %s", ((min / 60 + 11) % 12) + 1, min % 60, if (min / 60 < 12) "AM" else "PM")
}

object Scheduler {
    const val ACTION_DUE = "com.photoai.prioritymode.DUE"
    const val ACTION_DONE = "com.photoai.prioritymode.DONE"
    const val ACTION_SNOOZE = "com.photoai.prioritymode.SNOOZE"
    const val ACTION_BRIEFING = "com.photoai.prioritymode.BRIEFING"
    const val ACTION_POSTPONE = "com.photoai.prioritymode.POSTPONE"
    const val ACTION_DATE = "com.photoai.prioritymode.DATE"
    const val ACTION_ADVANCE = "com.photoai.prioritymode.ADVANCE"
    const val ACTION_NAG = "com.photoai.prioritymode.NAG"
    const val ACTION_DONE_ALL = "com.photoai.prioritymode.DONE_ALL"
    const val ACTION_SNOOZE_ALL = "com.photoai.prioritymode.SNOOZE_ALL"
    private val DATE_OFFSETS = intArrayOf(30, 7, 1, 0)   // days before the event

    private fun piDate(c: Context, id: Long, idx: Int): PendingIntent =
        PendingIntent.getBroadcast(
            c, (id % 100_000_000L).toInt() * 4 + idx,
            Intent(c, AppReceiver::class.java).setAction(ACTION_DATE).putExtra("id", id).putExtra("off", DATE_OFFSETS[idx]),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** Reminders 30 days, 7 days, 1 day before and on the day, at the event's time (9:00 AM). */
    fun scheduleDate(c: Context, d: ImportantDate) {
        val now = System.currentTimeMillis()
        DATE_OFFSETS.forEachIndexed { i, off ->
            val at = d.date - off * 86_400_000L
            if (at > now) setAlarm(c, at, piDate(c, d.id, i))
        }
    }

    fun cancelDate(c: Context, d: ImportantDate) {
        val am = c.getSystemService(AlarmManager::class.java)
        DATE_OFFSETS.indices.forEach { am.cancel(piDate(c, d.id, it)) }
    }

    private fun pi(c: Context, action: String, id: Long): PendingIntent =
        PendingIntent.getBroadcast(
            c, (id % 1_000_000_000L).toInt(),
            Intent(c, AppReceiver::class.java).setAction(action).putExtra("id", id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun setAlarm(c: Context, at: Long, pi: PendingIntent) {
        val am = c.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)   // fallback if permission not granted
    }

    private fun piExtra(c: Context, action: String, id: Long, codeOffset: Int = 0): PendingIntent =
        PendingIntent.getBroadcast(c, (id % 100_000_000L).toInt() + codeOffset,
            Intent(c, AppReceiver::class.java).setAction(action).putExtra("id", id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun schedule(c: Context, t: Task) {
        if (t.due > System.currentTimeMillis()) {
            setAlarm(c, t.due, pi(c, ACTION_DUE, t.id))
            val advance = t.due - 30 * 60_000L
            if (advance > System.currentTimeMillis())
                setAlarm(c, advance, piExtra(c, ACTION_ADVANCE, t.id, 1_000_000_000))
        }
    }

    fun cancel(c: Context, t: Task) {
        val am = c.getSystemService(AlarmManager::class.java)
        am.cancel(pi(c, ACTION_DUE, t.id))
        am.cancel(piExtra(c, ACTION_ADVANCE, t.id, 1_000_000_000))
        am.cancel(piExtra(c, ACTION_NAG, t.id, 2_000_000_000))
    }

    fun scheduleNag(c: Context, id: Long, count: Int) {
        if (count < 8) setAlarm(c, System.currentTimeMillis() + 15 * 60_000L,
            piExtra(c, ACTION_NAG, id, 2_000_000_000))
    }

    /** Defers a non-urgent task alert until the configured quiet-hours end. */
    fun scheduleAfterQuiet(c: Context, t: Task) {
        val end = Store.quietEnd(c)
        val k = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, end / 60); set(Calendar.MINUTE, end % 60)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (k.timeInMillis <= System.currentTimeMillis()) k.add(Calendar.DAY_OF_YEAR, 1)
        setAlarm(c, k.timeInMillis, pi(c, ACTION_DUE, t.id))
    }

    fun snooze(c: Context, id: Long) {
        setAlarm(c, System.currentTimeMillis() + 10 * 60_000L, pi(c, ACTION_DUE, id))
    }

    fun scheduleBriefing(c: Context) {
        val w = Store.wake(c)
        val k = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, w / 60); set(Calendar.MINUTE, w % 60)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (k.timeInMillis <= System.currentTimeMillis()) k.add(Calendar.DAY_OF_YEAR, 1)
        setAlarm(c, k.timeInMillis, pi(c, ACTION_BRIEFING, 1L))
    }

    fun rescheduleAll(c: Context) {
        Store.tasks(c).filter { !it.done }.forEach { schedule(c, it) }
        Store.dates(c).forEach { scheduleDate(c, it) }
        scheduleBriefing(c)
        try { MoneySupport.scheduleAllBillReminders(c) } catch (_: Exception) {}
    }
}

@SuppressLint("MissingPermission")
object Notifier {
    fun nid(taskId: Long) = (taskId % 1_000_000_000L).toInt() + 100

    private fun channels(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java)
        listOf("due", "due_v2", "briefing", "bedtime", "pending").forEach { nm.deleteNotificationChannel(it) } // old silent channels
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        fun ch(id: String, name: String, imp: Int) = NotificationChannel(id, name, imp).apply {
            setSound(null, attrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 300, 150, 300)
        }
        nm.createNotificationChannel(ch("due_v3", "Task alerts", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(ch("briefing_v2", "Morning briefing", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(ch("bedtime_v2", "Bedtime planner", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(ch("pending_v2", "Pending work", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel("service", "Background watcher", NotificationManager.IMPORTANCE_MIN))
    }

    private fun post(c: Context, id: Int, n: Notification) {
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        channels(c)
        NotificationManagerCompat.from(c).notify(id, n)
    }

    fun cancel(c: Context, id: Int) = NotificationManagerCompat.from(c).cancel(id)

    private fun openMain(c: Context) = PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private const val BATCH_PREFS = "pm_reminders_batch"
    const val COMBINED_DUE_ID = 900_001
    const val COMBINED_ADVANCE_ID = 900_002

    private fun batchPrefs(c: Context) = c.getSharedPreferences(BATCH_PREFS, Context.MODE_PRIVATE)

    private fun loadBatch(c: Context, key: String): List<BatchAlertTask> {
        val arr = try { JSONArray(batchPrefs(c).getString(key, "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        val out = mutableListOf<BatchAlertTask>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                BatchAlertTask(
                    id = o.optLong("id", 0L),
                    title = o.optString("title", "Task"),
                    priority = o.optInt("priority", 1),
                    minuteBucket = o.optString("bucket", "")
                )
            )
        }
        return out
    }

    private fun saveBatch(c: Context, key: String, items: List<BatchAlertTask>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(JSONObject().put("id", it.id).put("title", it.title).put("priority", it.priority).put("bucket", it.minuteBucket))
        }
        batchPrefs(c).edit().putString(key, arr.toString()).apply()
    }

    fun activeDueBatchIds(c: Context): LongArray =
        loadBatch(c, "due_batch").map { it.id }.filter { it > 0L }.distinct().toLongArray()

    fun clearDueBatch(c: Context) {
        batchPrefs(c).edit().remove("due_batch").apply()
    }

    /** Returns true ONLY for the first task alert in a minute/90s burst so multiple tasks sound once! */
    fun claimSoundSlot(c: Context, kind: String = "due"): Boolean {
        val p = batchPrefs(c)
        val now = System.currentTimeMillis()
        val bucket = ReminderBatchLogic.minuteBucket(now)
        val lastBucket = p.getString("last_sound_bucket_$kind", "").orEmpty()
        val lastAt = p.getLong("last_sound_at_$kind", 0L)
        val shouldPlay = ReminderBatchLogic.shouldPlaySound(lastBucket, lastAt, now, bucket)
        if (shouldPlay) {
            p.edit()
                .putString("last_sound_bucket_$kind", bucket)
                .putLong("last_sound_at_$kind", now)
                .apply()
        }
        return shouldPlay
    }

    /**
     * Posts either a single task alert (1 task) or ONE combined InboxStyle alert (2+ tasks due together),
     * returning true iff the caller should play the single combined notification sound.
     */
    fun dueCombined(c: Context, t: Task): Boolean {
        val now = System.currentTimeMillis()
        val bucket = ReminderBatchLogic.minuteBucket(now)
        val incoming = BatchAlertTask(t.id, t.title, t.priority, bucket)
        val merged = ReminderBatchLogic.mergeBatch(loadBatch(c, "due_batch"), incoming)
        saveBatch(c, "due_batch", merged)
        val playSound = claimSoundSlot(c, "due")

        if (merged.size <= 1) {
            due(c, t, notifId = COMBINED_DUE_ID, silentUpdate = !playSound)
        } else {
            val ids = merged.map { it.id }.toLongArray()
            val doneAllPi = PendingIntent.getBroadcast(
                c, 900_011,
                Intent(c, AppReceiver::class.java).setAction(Scheduler.ACTION_DONE_ALL).putExtra("ids", ids),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val snoozeAllPi = PendingIntent.getBroadcast(
                c, 900_012,
                Intent(c, AppReceiver::class.java).setAction(Scheduler.ACTION_SNOOZE_ALL).putExtra("ids", ids),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val openPlanPi = PendingIntent.getActivity(
                c, 900_013,
                Intent(c, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra("pm_action", "calendar"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val style = NotificationCompat.InboxStyle()
                .setBigContentTitle(ReminderBatchLogic.formatCombinedTitle(merged))
            merged.forEach { style.addLine("• ${it.title}") }
            val n = NotificationCompat.Builder(c, "due_v3")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(ReminderBatchLogic.formatCombinedTitle(merged))
                .setContentText(ReminderBatchLogic.formatCombinedSummary(merged))
                .setStyle(style)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOnlyAlertOnce(!playSound)
                .setContentIntent(openPlanPi)
                .setAutoCancel(true)
                .addAction(0, "Mark All Done", doneAllPi)
                .addAction(0, "Snooze All 10m", snoozeAllPi)
                .build()
            post(c, COMBINED_DUE_ID, n)
        }
        return playSound
    }

    fun advanceCombined(c: Context, t: Task): Boolean {
        val now = System.currentTimeMillis()
        val bucket = ReminderBatchLogic.minuteBucket(now)
        val merged = ReminderBatchLogic.mergeBatch(loadBatch(c, "adv_batch"), BatchAlertTask(t.id, t.title, t.priority, bucket))
        saveBatch(c, "adv_batch", merged)
        val playSound = claimSoundSlot(c, "adv")
        val title = if (merged.size <= 1) "Coming up in 30 minutes" else "${merged.size} tasks in 30 minutes"
        val body = if (merged.size <= 1) t.title else merged.take(3).joinToString(" • ") { it.title }
        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        merged.forEach { style.addLine("• ${it.title}") }
        val n = NotificationCompat.Builder(c, "due_v3")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(if (merged.size > 1) style else null)
            .setOnlyAlertOnce(!playSound)
            .setContentIntent(openMain(c))
            .setAutoCancel(true)
            .build()
        post(c, COMBINED_ADVANCE_ID, n)
        return playSound
    }

    fun due(c: Context, t: Task, notifId: Int = nid(t.id), silentUpdate: Boolean = false) {
        fun act(a: String, idx: Int) = PendingIntent.getBroadcast(
            c, nid(t.id) + idx * 10,
            Intent(c, AppReceiver::class.java).setAction(a).putExtra("id", t.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val focusPi = PendingIntent.getActivity(
            c, nid(t.id) + 40,
            Intent(c, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("pm_action", "focus")
                .putExtra("pm_task_id", t.id)
                .putExtra("pm_task_title", t.title),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(c, "due_v3")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(t.title)
            .setContentText("This task is due now")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(silentUpdate)
            .setContentIntent(openMain(c))
            .setAutoCancel(true)
            .addAction(0, "Done", act(Scheduler.ACTION_DONE, 1))
            .addAction(0, "Focus 25m", focusPi)
            .addAction(0, "Snooze", act(Scheduler.ACTION_SNOOZE, 2))
            .build()
        post(c, notifId, n)
    }

    fun postponeSuggestion(c: Context, t: Task, count: Int) {
        val n = NotificationCompat.Builder(c, "due_v3")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("This task has been postponed $count times")
            .setContentText("Consider completing it today or removing it from your plan.")
            .setContentIntent(openMain(c)).setAutoCancel(true).build()
        post(c, nid(t.id) + 2, n)
    }

    fun advance(c: Context, t: Task) {
        advanceCombined(c, t)
    }

    fun nag(c: Context, t: Task, count: Int) {
        val n = NotificationCompat.Builder(c, "due_v3")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Still pending · reminder ${count + 1}")
            .setContentText(t.title)
            .setContentIntent(openMain(c)).setAutoCancel(true)
            .build()
        post(c, nid(t.id), n)
    }

    fun briefing(c: Context) {
        val all = Store.tasks(c).filter { !it.done }
        val plan = all.filter { it.planDay == Store.today() }
            .sortedByDescending { it.priority }

        val todayDay = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)
        val upcomingBills = mutableListOf<String>()
        try {
            val bills = MoneySupport.recurringBills(c)
            for (i in 0 until bills.length()) {
                val b = bills.optJSONObject(i) ?: continue
                val dueDay = b.optInt("day", -1)
                val diff = dueDay - todayDay
                if (diff in 0..3) {
                    val whenLabel = if (diff == 0) "today" else "in ${diff}d"
                    val amt = String.format(Locale.US, "%.0f", b.optDouble("amount", 0.0))
                    upcomingBills.add("₹$amt ${b.optString("title", "Bill")} ($whenLabel)")
                }
            }
        } catch (_: Exception) {}

        val water = try { WaterReminder.state(c) } catch (_: Exception) { null }
        if (all.isEmpty() && upcomingBills.isEmpty() && (water == null || !water.enabled)) return

        val lines = mutableListOf<String>()
        if (plan.isNotEmpty()) {
            plan.take(4).forEachIndexed { i, t -> lines.add("${if (i < 3) "★" else "•"} ${t.title}") }
            if (plan.size > 4) lines.add("+${plan.size - 4} more task(s) today")
        } else if (all.isNotEmpty()) {
            lines.add("${all.size} pending task(s) — pick today's top 3")
        }
        if (upcomingBills.isNotEmpty()) {
            lines.add("Bills due soon: ${upcomingBills.take(3).joinToString(", ")}")
        }
        if (water != null && water.enabled) {
            lines.add("Water goal: ${water.glassesToday}/${water.dailyGoal} glasses")
        }

        val summaryTitle = buildString {
            append("Good morning")
            val parts = mutableListOf<String>()
            if (plan.isNotEmpty()) parts.add("${plan.size} task${if (plan.size == 1) "" else "s"}")
            if (upcomingBills.isNotEmpty()) parts.add("${upcomingBills.size} bill${if (upcomingBills.size == 1) "" else "s"}")
            if (parts.isNotEmpty()) append(" · ${parts.joinToString(" · ")}")
        }

        val n = NotificationCompat.Builder(c, "briefing_v2")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(summaryTitle)
            .setContentText(lines.firstOrNull() ?: "Have a focused day")
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(openMain(c))
            .setAutoCancel(true)
            .build()
        post(c, 1, n)
    }

    fun bedtime(c: Context) {
        val pi = PendingIntent.getActivity(
            c, 9,
            Intent(c, BedtimeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(c, "bedtime_v2")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Going to sleep?")
            .setContentText("What's your plan for tomorrow?")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setAutoCancel(true)
            .build()
        post(c, 3, n)
    }

    fun dateAlert(c: Context, d: ImportantDate, off: Int) {
        val whenText = when (off) { 0 -> "today"; 1 -> "tomorrow"; else -> "in $off days" }
        val n = NotificationCompat.Builder(c, "due_v3")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(d.title)
            .setContentText("${Store.typeLabel(d.type)} $whenText")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openMain(c))
            .setAutoCancel(true)
            .build()
        post(c, (d.id % 1_000_000_000L).toInt() + 200 + off, n)
    }

    fun test(c: Context) {
        val n = NotificationCompat.Builder(c, "due_v3")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Test reminder")
            .setContentText("You should hear a beep and see this notification")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        post(c, 5, n)
        Beep.play(c)
    }

    fun pending(c: Context) {
        val tasks = Store.tasks(c).filter { !it.done }
        if (tasks.isEmpty()) return
        val n = NotificationCompat.Builder(c, "pending_v2")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("${tasks.size} pending task(s)")
            .setContentText(tasks.take(3).joinToString(" • ") { it.title })
            .setStyle(NotificationCompat.BigTextStyle().bigText(tasks.joinToString("\n") { it.title }))
            .setContentIntent(openMain(c))
            .setAutoCancel(true)
            .build()
        post(c, 4, n)
    }

    fun service(c: Context): Notification {
        channels(c)
        return NotificationCompat.Builder(c, "service")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Priority Mode is active")
            .setContentText("Bedtime planner ready")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .build()
    }
}

/**
 * Plays a single pleasant notification chime honoring the user's selected tone:
 * - "default": Android system notification chime (pleasant & gentle)
 * - "soft_beep": single short soft beep
 * - "custom": user-selected Ringtone URI from Android's Ringtone Picker
 * - "silent": vibrate-only (no audio)
 */
object Beep {
    private fun prefs(c: Context) = c.getSharedPreferences("pm_reminders_batch", Context.MODE_PRIVATE)

    fun toneMode(c: Context): String = prefs(c).getString("tone_mode", "default").orEmpty().ifBlank { "default" }
    fun toneUri(c: Context): String = prefs(c).getString("tone_uri", "").orEmpty()
    fun toneTitle(c: Context): String = prefs(c).getString("tone_title", "System Default").orEmpty().ifBlank { "System Default" }

    fun setToneMode(c: Context, mode: String, uri: String = "", title: String = "") {
        val label = when {
            title.isNotBlank() -> title
            mode == "soft_beep" -> "Soft Beep"
            mode == "silent" -> "Vibrate Only"
            else -> "System Default"
        }
        prefs(c).edit()
            .putString("tone_mode", mode)
            .putString("tone_uri", uri)
            .putString("tone_title", label)
            .apply()
    }

    fun play(c: Context, pending: BroadcastReceiver.PendingResult? = null, priority: Int = 1) {
        if (!Store.bool(c, "beep", true)) { pending?.finish(); return }
        val mode = toneMode(c)
        if (mode == "silent") { pending?.finish(); return }

        Thread {
            try {
                if (mode == "soft_beep") {
                    val tg = try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75) } catch (_: Exception) { null }
                    try {
                        val tone = if (priority == 2) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_BEEP
                        tg?.startTone(tone, 180)
                        Thread.sleep(240)
                    } finally {
                        tg?.release()
                    }
                } else {
                    val rawUri = toneUri(c)
                    val targetUri: Uri? = if (mode == "custom" && rawUri.isNotBlank()) {
                        try { Uri.parse(rawUri) } catch (_: Exception) { null }
                    } else {
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    }
                    val ringtone = targetUri?.let {
                        try { RingtoneManager.getRingtone(c, it) } catch (_: Exception) { null }
                    } ?: try {
                        RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
                    } catch (_: Exception) { null }

                    if (ringtone != null) {
                        if (Build.VERSION.SDK_INT >= 21) {
                            ringtone.audioAttributes = AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        }
                        ringtone.play()
                        Thread.sleep(1600)
                    } else {
                        val tg = try { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70) } catch (_: Exception) { null }
                        try { tg?.startTone(ToneGenerator.TONE_PROP_BEEP, 180); Thread.sleep(240) }
                        finally { tg?.release() }
                    }
                }
            } catch (_: Exception) {
            } finally {
                pending?.finish()
            }
        }.start()
    }
}

object TaskOps {
    /** Next due time for a repeating task: one period after the current due time (or 9:00 AM), always in the future. */
    fun nextDue(t: Task): Long = PriorityLogic.nextDueMillis(t.due, t.repeat)

    /** Completes a task. A repeating task also creates its next copy, which is returned. */
    fun complete(c: Context, id: Long): Task? {
        val list = Store.tasks(c)
        val t = list.find { it.id == id } ?: return null
        t.done = true
        t.doneAt = System.currentTimeMillis()
        Scheduler.cancel(c, t)
        var next: Task? = null
        if (t.repeat > 0) {
            val n = t.copy(
                id = System.currentTimeMillis() + 1, due = nextDue(t), done = false, doneAt = 0L, planDay = "",
                subs = t.subs.map { Sub(it.title, false) }.toMutableList()
            )
            list.add(n)
            Scheduler.schedule(c, n)
            next = n
        }
        Store.save(c, list)
        return next
    }

    fun undoComplete(c: Context, id: Long, copyId: Long?) {
        val list = Store.tasks(c)
        if (copyId != null) list.find { it.id == copyId }?.let { Scheduler.cancel(c, it); list.remove(it) }
        list.find { it.id == id }?.let { it.done = false; it.doneAt = 0L; Scheduler.schedule(c, it) }
        Store.save(c, list)
    }

    /** Same time of day, [days] days from today (9:00 AM if the task has no due time). */
    fun shift(t: Task, days: Int): Long {
        val src = Calendar.getInstance().apply { if (t.due > 0) timeInMillis = t.due }
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, if (t.due > 0) src.get(Calendar.HOUR_OF_DAY) else 9)
            set(Calendar.MINUTE, if (t.due > 0) src.get(Calendar.MINUTE) else 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, days)
        }.timeInMillis
    }

    /** Moves a task to a new due time, re-arms its alarm, and moves it to that day's plan if it was planned. */
    fun setDue(c: Context, id: Long, newDue: Long) {
        val list = Store.tasks(c)
        val t = list.find { it.id == id } ?: return
        Scheduler.cancel(c, t)
        t.due = newDue
        if (t.planDay.isNotEmpty()) {
            val k = Calendar.getInstance().apply { timeInMillis = newDue }
            t.planDay = Store.dayStr(k)
        }
        Store.save(c, list)
        Scheduler.schedule(c, t)
    }
}

package com.photoai.prioritymode

import android.app.PendingIntent
import android.app.usage.UsageStatsManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import android.util.Base64
import java.util.Calendar

/** Local-only security, usage-limit, backup and home-screen widget helpers. */
object FeatureExtras {
    private fun prefs(c: Context) = c.getSharedPreferences("priority", Context.MODE_PRIVATE)

    fun hashPin(pin: String): String = PinSecurity.hashPin(pin)
    fun hasPin(c: Context) = prefs(c).getString("pin_hash", null) != null
    fun setPin(c: Context, pin: String) { prefs(c).edit().putString("pin_hash", PinSecurity.hashPin(pin)).apply() }
    fun checkPin(c: Context, pin: String): Boolean {
        val stored = prefs(c).getString("pin_hash", null)
        val ok = PinSecurity.verifyPin(pin, stored)
        // Transparently upgrade legacy V6 unsalted SHA-256 hash on successful verification.
        if (ok && PinSecurity.isLegacyHash(stored)) setPin(c, pin)
        return ok
    }

    fun lockedApps(c: Context): Set<String> = prefs(c).getStringSet("locked_apps", emptySet())?.toSet() ?: emptySet()
    fun setLockedApps(c: Context, s: Set<String>) { prefs(c).edit().putStringSet("locked_apps", s.toSet()).apply() }

    fun limits(c: Context): MutableMap<String, Int> {
        val o = JSONObject(prefs(c).getString("app_limits", "{}") ?: "{}")
        val out = mutableMapOf<String, Int>()
        o.keys().forEach { k -> out[k] = o.optInt(k, 0) }
        return out
    }
    fun setLimit(c: Context, pkg: String, minutes: Int) {
        val m = limits(c)
        if (minutes <= 0) m.remove(pkg) else m[pkg] = minutes
        val o = JSONObject(); m.forEach { (k, v) -> o.put(k, v) }
        prefs(c).edit().putString("app_limits", o.toString()).apply()
    }
    fun usageToday(c: Context, pkg: String): Long {
        val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val mgr = c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        return mgr.queryAndAggregateUsageStats(cal.timeInMillis, System.currentTimeMillis())?.get(pkg)?.totalTimeInForeground ?: 0L
    }

    private fun encodePrefs(all: Map<String, *>): JSONObject {
        val data = JSONObject()
        all.forEach { (k, v) ->
            when (v) {
                is String -> data.put(k, JSONObject().put("type", "s").put("value", v))
                is Boolean -> data.put(k, JSONObject().put("type", "b").put("value", v))
                is Int -> data.put(k, JSONObject().put("type", "i").put("value", v))
                is Long -> data.put(k, JSONObject().put("type", "l").put("value", v))
                is Float -> data.put(k, JSONObject().put("type", "f").put("value", v.toDouble()))
                is Set<*> -> data.put(k, JSONObject().put("type", "ss").put("value", org.json.JSONArray(v.toList())))
                else -> Unit
            }
        }
        return data
    }

    // Only portable, user-facing preference stores are included. The online AI key is
    // encrypted with an Android Keystore key that cannot be exported to another install.
    private val portablePreferenceStores = listOf(
        "priority", "priority_v2", "pm_tamil_calendar", "pm_home_essentials",
        "pm_focus_session", "pm_expenses", "pm_hobbies", "pm_bedtime_questions", "pm_bedtime_answers", "pm_water"
    )

    fun backup(c: Context): String {
        val root = JSONObject()
            .put("format", "priority-mode-backup-v3")
            .put("app_id", "com.photoai.prioritymode")
            .put("created_at", System.currentTimeMillis())
            .put("source_version", try { c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: "unknown" } catch (_: Exception) { "unknown" })
        val stores = JSONObject()
        portablePreferenceStores.forEach { name ->
            stores.put(name, encodePrefs(c.getSharedPreferences(name, Context.MODE_PRIVATE).all))
        }
        root.put("stores", stores)
        return root.toString(2)
    }


    /** Password-encrypted portable backup. AES-256-GCM with PBKDF2-HMAC-SHA256. */
    fun encryptedBackup(c: Context, password: CharArray): String {
        require(password.size >= 8) { "Use a backup password with at least 8 characters." }
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val spec = PBEKeySpec(password, salt, 210_000, 256)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(backup(c).toByteArray(Charsets.UTF_8))
        keyBytes.fill(0)
        return JSONObject().put("format", "priority-mode-encrypted-v1")
            .put("kdf", "PBKDF2WithHmacSHA256").put("iterations", 210000)
            .put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            .put("ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP)).toString(2)
    }

    private fun decryptBackup(envelope: JSONObject, password: CharArray): String {
        require(envelope.optString("format") == "priority-mode-encrypted-v1") { "Unsupported encrypted backup." }
        require(envelope.optInt("iterations") == 210000) { "Unsupported backup encryption settings." }
        val salt = Base64.decode(envelope.getString("salt"), Base64.DEFAULT)
        val iv = Base64.decode(envelope.getString("iv"), Base64.DEFAULT)
        val ciphertext = Base64.decode(envelope.getString("ciphertext"), Base64.DEFAULT)
        require(salt.size == 16 && iv.size == 12 && ciphertext.size >= 16) { "Backup file is damaged." }
        val spec = PBEKeySpec(password, salt, 210000, 256)
        val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) { throw IllegalArgumentException("Incorrect password or damaged backup.") }
        finally { keyBytes.fill(0) }
    }

    fun restoreEncrypted(c: Context, encryptedJson: String, password: CharArray) {
        restore(c, decryptBackup(JSONObject(encryptedJson), password))
    }

    private fun decodePrefs(data: JSONObject, editor: android.content.SharedPreferences.Editor) {
        data.keys().forEach { k ->
            val item = data.getJSONObject(k)
            when (item.getString("type")) {
                "s" -> editor.putString(k, item.getString("value"))
                "b" -> editor.putBoolean(k, item.getBoolean("value"))
                "i" -> editor.putInt(k, item.getInt("value"))
                "l" -> editor.putLong(k, item.getLong("value"))
                "f" -> editor.putFloat(k, item.getDouble("value").toFloat())
                "ss" -> { val a = item.getJSONArray("value"); editor.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
                else -> Unit
            }
        }
    }

    fun restore(c: Context, json: String) {
        val root = JSONObject(json)
        val format = root.optString("format")
        require(format == "priority-mode-backup-v1" || format == "priority-mode-backup-v2" || format == "priority-mode-backup-v3") {
            "Unsupported file. Select a Priority Mode backup from an older or current version."
        }

        // Validate every preference entry before changing anything, so a damaged file
        // cannot leave the user's existing data half-restored.
        val updates = linkedMapOf<String, JSONObject>()
        if (format == "priority-mode-backup-v3") {
            require(root.optString("app_id") == "com.photoai.prioritymode") { "This backup belongs to a different application." }
            val stores = root.getJSONObject("stores")
            stores.keys().forEach { name ->
                require(name in portablePreferenceStores) { "Backup contains an unsupported data section." }
                val data = stores.getJSONObject(name)
                data.keys().forEach { key -> data.getJSONObject(key).getString("type") }
                updates[name] = data
            }
            require(updates.containsKey("priority")) { "Backup is missing core Priority Mode data." }
        } else {
            // V1/V2 files created by earlier Priority Mode releases.
            val primary = root.getJSONObject("preferences")
            primary.keys().forEach { key -> primary.getJSONObject(key).getString("type") }
            updates["priority"] = primary
            if (root.has("v2_preferences")) {
                val secondary = root.getJSONObject("v2_preferences")
                secondary.keys().forEach { key -> secondary.getJSONObject(key).getString("type") }
                updates["priority_v2"] = secondary
            }
        }

        updates.forEach { (name, data) ->
            val editor = c.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            decodePrefs(data, editor)
            check(editor.commit()) { "Could not restore the $name data section." }
        }
    }

}

class PriorityWidgetProvider : android.appwidget.AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { update(context, manager, it) }
    }

    companion object {
        fun refresh(c: Context) {
            val manager = AppWidgetManager.getInstance(c)
            val ids = manager.getAppWidgetIds(ComponentName(c, PriorityWidgetProvider::class.java))
            ids.forEach { update(c, manager, it) }
        }
        private fun update(c: Context, manager: AppWidgetManager, id: Int) {
            val rv = RemoteViews(c.packageName, R.layout.priority_widget)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (android.os.Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
            val openPending = PendingIntent.getActivity(c, 7101, Intent(c, MainActivity::class.java), flags)
            val addPending = PendingIntent.getActivity(c, 7102, Intent(c, MainActivity::class.java).putExtra("pm_action", "new_task"), flags)
            val focusPending = PendingIntent.getActivity(c, 7103, Intent(c, MainActivity::class.java).putExtra("pm_action", "focus"), flags)
            rv.setOnClickPendingIntent(R.id.widget_root, openPending)
            rv.setOnClickPendingIntent(R.id.widget_add_task, addPending)
            rv.setOnClickPendingIntent(R.id.widget_focus, focusPending)
            val tasks = Store.tasks(c).filter { !it.done && it.deletedAt == 0L }
                .sortedWith(compareByDescending<Task> { it.priority }.thenBy { if (it.due == 0L) Long.MAX_VALUE else it.due }).take(5)
            val body = if (tasks.isEmpty()) "Nothing pending. Tap + Task to add one." else tasks.joinToString("\n") {
                (if (it.priority == 2) "▲ " else if (it.priority == 0) "▽ " else "• ") + it.title
            }
            val header = if (FocusSupport.isActive(c)) {
                val r = FocusSupport.remainingSeconds(c)
                "PRIORITY MODE  ·  FOCUS ${r / 60}:${(r % 60).toString().padStart(2, '0')}"
            } else {
                "PRIORITY MODE  ·  ${tasks.size} shown"
            }
            rv.setTextViewText(R.id.widget_title, header)
            rv.setTextViewText(R.id.widget_tasks, body)
            manager.updateAppWidget(id, rv)
        }
    }
}

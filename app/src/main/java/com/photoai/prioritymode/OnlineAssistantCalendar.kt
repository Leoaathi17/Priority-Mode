package com.photoai.prioritymode

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.provider.CalendarContract
import android.text.InputType
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Calendar
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Online assistant using a user-configured OpenAI-compatible chat-completions endpoint. */
object OnlineAssistant {
    private const val PREF = "pm_online_ai"
    private const val KEY_ALIAS = "priority_mode_ai_key_v1"

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }
    private fun saveApiKey(c: Context, value: String) {
        if (value.isBlank()) { prefs(c).edit().remove("key_blob").remove("key_iv").apply(); return }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8))
        prefs(c).edit().putString("key_blob", android.util.Base64.encodeToString(encrypted, android.util.Base64.NO_WRAP))
            .putString("key_iv", android.util.Base64.encodeToString(cipher.iv, android.util.Base64.NO_WRAP)).apply()
    }
    private fun apiKey(c: Context): String {
        val p = prefs(c); val blob = p.getString("key_blob", null) ?: return ""
        val iv = android.util.Base64.decode(p.getString("key_iv", ""), android.util.Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(android.util.Base64.decode(blob, android.util.Base64.NO_WRAP)), StandardCharsets.UTF_8)
    }
    fun show(c: Context) {
        val question = EditText(c).apply { hint = "Ask about your tasks, priorities or daily plan"; minLines = 3; gravity = android.view.Gravity.TOP; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE }
        AlertDialog.Builder(c).setTitle("Online AI Assistant").setView(question)
            .setPositiveButton("Ask") { _, _ ->
                val q = question.text.toString().trim()
                if (q.isNotEmpty()) ask(c, q)
            }.setNeutralButton("AI settings") { _, _ -> settings(c) }.setNegativeButton("Close", null).show()
    }
    private fun settings(c: Context) {
        val p = prefs(c)
        val box = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 8, 32, 0) }
        val endpoint = EditText(c).apply { hint = "API endpoint"; setSingleLine(); setText(p.getString("endpoint", "https://api.openai.com/v1/chat/completions")) }
        val model = EditText(c).apply { hint = "Model name"; setSingleLine(); setText(p.getString("model", "gpt-4o-mini")) }
        val key = EditText(c).apply { hint = "API key"; setSingleLine(); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        box.addView(endpoint); box.addView(model); box.addView(key)
        AlertDialog.Builder(c).setTitle("Online AI connection").setMessage("Uses your own API key with an OpenAI-compatible endpoint. The key is encrypted with Android Keystore on this device.")
            .setView(box).setPositiveButton("Save") { _, _ ->
                val url = endpoint.text.toString().trim()
                if (PriorityLogic.isValidHttpsUrl(url)) {
                    p.edit().putString("endpoint", url).putString("model", model.text.toString().trim().ifBlank { "gpt-4o-mini" }).apply()
                    try { saveApiKey(c, key.text.toString().trim()) } catch (e: Exception) { android.widget.Toast.makeText(c, "Could not securely save API key: ${e.message}", android.widget.Toast.LENGTH_LONG).show() }
                } else android.widget.Toast.makeText(c, "Use a valid HTTPS endpoint", android.widget.Toast.LENGTH_LONG).show()
            }.setNegativeButton("Cancel", null).show()
    }
    private fun ask(c: Context, prompt: String) {
        val key = try { apiKey(c) } catch (_: Exception) { "" }
        if (key.isBlank()) { AlertDialog.Builder(c).setTitle("AI setup required").setMessage("Add your API endpoint, model and API key in AI settings first.").setPositiveButton("Configure") { _, _ -> settings(c) }.setNegativeButton("Cancel", null).show(); return }
        val progress = AlertDialog.Builder(c).setTitle("Priority Mode AI").setMessage("Thinking…").setCancelable(false).create(); progress.show()
        Thread {
            val result = try {
                val p = prefs(c)
                val endpoint = p.getString("endpoint", "https://api.openai.com/v1/chat/completions") ?: "https://api.openai.com/v1/chat/completions"
                val model = p.getString("model", "gpt-4o-mini") ?: "gpt-4o-mini"
                val tasks = Store.tasks(c).filter { !it.done && it.deletedAt == 0L }.take(80)
                    .joinToString("\n") { "- ${it.title}; priority=${it.priority}; due=${if (it.due > 0) java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.due)) else "not set"}; estimate=${it.estimate} min" }
                val body = JSONObject().put("model", model).put("messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", "You are Priority Mode, a concise personal productivity assistant. Use the user's task context when relevant. Do not claim to change tasks or calendar; provide suggestions only."))
                    .put(JSONObject().put("role", "user").put("content", "Current pending tasks:\n$tasks\n\nUser request: $prompt")))
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply { requestMethod = "POST"; connectTimeout = 15000; readTimeout = 30000; doOutput = true; setRequestProperty("Authorization", "Bearer $key"); setRequestProperty("Content-Type", "application/json") }
                conn.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code !in 200..299) "AI service error ($code): ${raw.take(900)}" else JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content", "No response received.")
            } catch (e: Exception) { "Could not contact the AI service. Check your internet connection, endpoint and API key.\n\n${e.message ?: e.javaClass.simpleName}" }
            val activity = c as? android.app.Activity
            activity?.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                try { progress.dismiss() } catch (_: Exception) {}
                val text = TextView(activity).apply { this.text = result; textSize = 16f; setPadding(32, 24, 32, 24) }
                val scroll = ScrollView(activity).apply { addView(text) }
                AlertDialog.Builder(activity).setTitle("AI response").setView(scroll).setPositiveButton("Done", null).show()
            }
        }.start()
    }
}

/** Calendar integration through Android's calendar intents; no calendar database permission is required. */
object CalendarIntegration {
    fun openCalendar(c: Context) {
        try { c.startActivity(Intent(Intent.ACTION_VIEW).setData(Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}"))) }
        catch (_: Exception) {
            try { c.startActivity(Intent(Intent.ACTION_VIEW).setData(Uri.parse("https://calendar.google.com/calendar/u/0/r/week"))) }
            catch (_: Exception) { android.widget.Toast.makeText(c, "No calendar app or browser found", android.widget.Toast.LENGTH_LONG).show() }
        }
    }
    fun createEvent(c: Context) {
        val input = EditText(c).apply { hint = "Event title"; setSingleLine() }
        AlertDialog.Builder(c).setTitle("Create calendar event").setMessage("Choose a title. Your calendar app will let you select the calendar and adjust the date and time.")
            .setView(input).setPositiveButton("Continue") { _, _ ->
                val title = input.text.toString().trim().ifBlank { "Priority Mode event" }
                val start = System.currentTimeMillis() + 15 * 60 * 1000L
                val end = start + 60 * 60 * 1000L
                val intent = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.Events.TITLE, title).putExtra(CalendarContract.Events.DESCRIPTION, "Created from Priority Mode")
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
                try { c.startActivity(intent) } catch (_: Exception) { android.widget.Toast.makeText(c, "No compatible calendar app found", android.widget.Toast.LENGTH_LONG).show() }
            }.setNegativeButton("Cancel", null).show()
    }
    fun addTask(c: Context, task: Task) {
        val start = if (task.due > System.currentTimeMillis()) task.due else System.currentTimeMillis() + 15 * 60 * 1000L
        val end = start + task.estimate.coerceAtLeast(15) * 60 * 1000L
        val intent = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, task.title).putExtra(CalendarContract.Events.DESCRIPTION, task.notes)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
        try { c.startActivity(intent) } catch (_: Exception) { android.widget.Toast.makeText(c, "No compatible calendar app found", android.widget.Toast.LENGTH_LONG).show() }
    }
}

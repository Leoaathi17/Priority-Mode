package com.photoai.prioritymode

import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** In-app Tamil calendar backed by location-specific Tamil panchang data. */
class TamilCalendarActivity : AppCompatActivity() {
    private lateinit var root: LinearLayout
    private lateinit var monthTitle: TextView
    private lateinit var grid: LinearLayout
    private lateinit var detail: LinearLayout
    private val month = Calendar.getInstance()
    private var monthData: JSONObject? = null
    private var selectedDate = dateKey(Calendar.getInstance())
    private val prefs by lazy { getSharedPreferences("pm_tamil_calendar", MODE_PRIVATE) }
    private val place get() = prefs.getString("place", "Cuddalore, Tamil Nadu") ?: "Cuddalore, Tamil Nadu"
    private var monthRequestSeq = 0
    private var dayRequestSeq = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = Look.p(this)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(18)); setBackgroundColor(p.bg) }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(root) }
        setContentView(scroll)
        applySaverLook(scroll)
        applyEdgeToEdgeInsets(scroll)
        root.addView(tv("Calendar", 25f, true))
        root.addView(tv("Monthly task overview · Tap a date to see its tasks.", 14f, muted = true))
        root.addView(btn("⌖  Location: $place · Change", true) { editPlace() })
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        controls.addView(btn("‹", false) { month.add(Calendar.MONTH, -1); month.set(Calendar.DAY_OF_MONTH, 1); selectedDate = dateKey(month); loadMonth() })
        monthTitle = tv("", 18f, true).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f) }
        controls.addView(monthTitle)
        controls.addView(btn("›", false) { month.add(Calendar.MONTH, 1); month.set(Calendar.DAY_OF_MONTH, 1); selectedDate = dateKey(month); loadMonth() })
        root.addView(controls)
        root.addView(tv("ஞா       தி       செ       பு       வி       வெ       ச", 12f, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(8)) })
        grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(grid)
        root.addView(tv("SELECTED DAY", 11f, true, true).apply { setPadding(0, dp(18), 0, dp(5)) })
        detail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(p.card, dp(18).toFloat()); setPadding(dp(14), dp(12), dp(14), dp(12)) }
        root.addView(detail)
        root.addView(tv("TASKS FOR SELECTED DATE", 11f, true, true).apply { setPadding(0, dp(12), 0, dp(5)) })
        root.addView(tv("Data attribution: fatcalendar.com · CC BY 4.0", 10f, muted = true))
        loadMonth()
    }

    private fun editPlace() {
        val input = EditText(this).apply { setSingleLine(); setText(place); hint = "Town or city, Tamil Nadu" }
        AlertDialog.Builder(this).setTitle("Calendar location").setMessage("Panchangam times change by location. Enter your town or city.")
            .setView(input).setPositiveButton("Save") { _, _ ->
                val value = input.text.toString().trim()
                if (value.length >= 2) { prefs.edit().putString("place", value).apply(); loadMonth() }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun loadMonth() {
        monthTitle.text = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(month.time)
        val year = month.get(Calendar.YEAR)
        val m = month.get(Calendar.MONTH) + 1
        val cacheKey = PriorityLogic.panchangMonthCacheKey(place, year, m)
        val cached = prefs.getString(cacheKey, null)?.let { try { JSONObject(it) } catch (_: Exception) { null } }
        if (cached != null) {
            monthData = cached
            renderMonth(cached)
            loadDay(selectedDate)
        } else {
            grid.removeAllViews(); detail.removeAllViews()
            detail.addView(tv("Loading Tamil calendar…", 14f, muted = true))
        }
        val seq = ++monthRequestSeq
        request("/api/v1/calendar/month?tradition=tamil&variant=thirukanitha&lang=ta&digits=latin&conv=nalla:good&year=$year&month=$m&place=${enc(place)}") { result ->
            if (seq != monthRequestSeq || isFinishing || isDestroyed) return@request
            if (result == null) {
                if (cached == null) showError("Could not load the calendar. Check internet and try again.")
                return@request
            }
            prefs.edit().putString(cacheKey, result.toString()).putLong("${cacheKey}_at", System.currentTimeMillis()).apply()
            monthData = result
            renderMonth(result)
            loadDay(selectedDate)
        }
    }

    private fun renderMonth(data: JSONObject) {
        grid.removeAllViews()
        val days = data.optJSONArray("days") ?: JSONArray()
        val cells = (0 until days.length()).map { days.optJSONObject(it) ?: JSONObject() }
        val tasks = Store.tasks(this).filter { it.deletedAt == 0L }
        val p = Look.p(this@TamilCalendarActivity)
        val selectedInk = p.onAccent
        cells.chunked(7).forEach { week ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            week.forEach { cell ->
                val date = cell.optString("date")
                val dayNo = cell.optInt("gregorianDay", 0)
                val inMonth = cell.optBoolean("inMonth", true)
                val isSelected = date == selectedDate
                val dayTasks = tasks.filter { taskDate(it) == date }
                val completed = dayTasks.count { it.done }
                val pending = dayTasks.size - completed
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(1), dp(5), dp(1), dp(5))
                    minimumHeight = dp(82)
                    background = rounded(if (isSelected) p.accent else p.card, dp(12).toFloat())
                    alpha = if (inMonth) 1f else .42f
                    isClickable = true; isFocusable = true
                    setOnClickListener { selectedDate = date; renderMonth(data); loadDay(date) }
                }
                tile.addView(tv(dayNo.toString(), 22f, true).apply {
                    gravity = Gravity.CENTER
                    setTextColor(if (isSelected) selectedInk else p.text)
                })
                tile.addView(tv("$pending open", 9f, true).apply {
                    gravity = Gravity.CENTER
                    setTextColor(if (isSelected) selectedInk else p.sub)
                })
                tile.addView(tv("$completed done", 9f).apply {
                    gravity = Gravity.CENTER
                    setTextColor(if (isSelected) selectedInk else p.sub)
                })
                line.addView(tile, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(1), dp(2), dp(1), dp(2)) })
            }
            while (line.childCount < 7) line.addView(View(this), LinearLayout.LayoutParams(0, dp(82), 1f))
            grid.addView(line)
        }
    }

    /** Use the planned day first, then the due date; unplanned completed tasks use completion date. */
    private fun taskDate(task: Task): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        if (task.done && task.doneAt > 0L) return fmt.format(Date(task.doneAt))
        if (task.planDay.isNotBlank()) return task.planDay
        if (task.due > 0L) return fmt.format(Date(task.due))
        return ""
    }

    private fun loadDay(date: String) {
        val cacheKey = PriorityLogic.panchangDayCacheKey(place, date)
        val cached = prefs.getString(cacheKey, null)?.let { try { JSONObject(it) } catch (_: Exception) { null } }
        if (cached != null) {
            renderDay(cached, date)
        } else {
            detail.removeAllViews(); detail.addView(tv("Loading date details…", 14f, muted = true))
        }
        val seq = ++dayRequestSeq
        request("/api/v1/calendar/day?tradition=tamil&variant=thirukanitha&lang=ta&digits=latin&conv=nalla:good&place=${enc(place)}&date=$date") { day ->
            if (seq != dayRequestSeq || isFinishing || isDestroyed) return@request
            if (day == null) {
                if (cached == null) showError("Daily panchangam is temporarily unavailable.")
                return@request
            }
            prefs.edit().putString(cacheKey, day.toString()).putLong("${cacheKey}_at", System.currentTimeMillis()).apply()
            renderDay(day, date)
        }
    }

    private fun renderDay(day: JSONObject, date: String) {
        detail.removeAllViews()
        detail.addView(tv(SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date) ?: Date()), 18f, true))
        val tasksForDate = Store.tasks(this).filter { taskDate(it) == date }
        val doneCount = tasksForDate.count { it.done }
        detail.addView(tv("${tasksForDate.size - doneCount} open  ·  $doneCount completed  ·  ${tasksForDate.size} total", 14f, true).apply { setPadding(0, dp(4), 0, dp(10)) })
        if (tasksForDate.isEmpty()) detail.addView(tv("No tasks assigned to this date.", 13f, muted = true))
        tasksForDate.filter { !it.done }.forEach { task -> detail.addView(tv("○  ${task.title}", 14f).apply { setPadding(0, dp(4), 0, dp(4)) }) }
        tasksForDate.filter { it.done }.forEach { task -> detail.addView(tv("✓  ${task.title}", 14f, muted = true).apply { setPadding(0, dp(4), 0, dp(4)) }) }
        detail.addView(tv("DAY DETAILS", 10f, true, true).apply { setPadding(0, dp(14), 0, dp(5)) })
        val detailsStartCount = detail.childCount
        val cell = day.optJSONObject("cell") ?: JSONObject()
        val traditional = cell.optJSONObject("traditionalDate")
        traditional?.optString("primary")?.takeIf { it.isNotBlank() }?.let {
            detail.addView(info("தமிழ் தேதி", it))
        }

        val holiday = cell.optString("holiday")
        if (holiday.isNotBlank() && holiday != "null") detail.addView(info("விடுமுறை", holiday))

        val festivals = day.optJSONArray("festivals") ?: cell.optJSONArray("festivals") ?: JSONArray()
        for (i in 0 until festivals.length()) {
            val f = festivals.optJSONObject(i) ?: continue
            val name = f.optString("name").ifBlank { f.optString("nameEn") }
            if (name.isNotBlank()) detail.addView(info("இன்றைய விசேஷம்", name))
        }

        val panchang = day.optJSONObject("panchang") ?: JSONObject()
        val vara = panchang.opt("vara")
        val weekday = if (vara is JSONObject) vara.optString("value") else vara?.toString().orEmpty()
        if (weekday.isNotBlank()) detail.addView(info("கிழமை", weekday))

        val windows = day.optJSONArray("windows") ?: JSONArray()
        val wanted = listOf("rahu", "yama", "gulikai", "nalla")
        val shown = mutableSetOf<String>()
        for (i in 0 until windows.length()) {
            val w = windows.optJSONObject(i) ?: continue
            val id = w.optString("id").lowercase(Locale.ROOT)
            val label = w.optString("label").ifBlank { id }
            val match = wanted.firstOrNull { id.contains(it) || label.lowercase(Locale.ROOT).contains(it) } ?: continue
            if (!shown.add(match)) continue
            val start = localTime(w.opt("start")); val end = localTime(w.opt("end"))
            detail.addView(info(label, "$start – $end"))
        }

        val markers = cell.optJSONArray("markers") ?: JSONArray()
        for (i in 0 until markers.length()) {
            val marker = markers.optJSONObject(i) ?: continue
            val label = marker.optString("label")
            if (label.contains("purnima", true) || label.contains("amavasya", true) ||
                label.contains("full moon", true) || label.contains("new moon", true) ||
                label.contains("பௌர்ணமி") || label.contains("அமாவாசை")) {
                detail.addView(info("நிலா நாள்", label))
            }
        }
        if (detail.childCount == detailsStartCount) detail.addView(tv("No special observance or timing available for this date.", 13f, muted = true))
    }

    private fun info(label: String, value: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(0, dp(7), 0, dp(7))
        addView(tv(label, 12f, true)); addView(tv(value, 14f))
    }

    private fun localTime(value: Any?): String = when (value) {
        is JSONObject -> value.optString("local").ifBlank { value.optString("iso") }
        is String -> value
        else -> "—"
    }

    private fun showError(message: String) {
        detail.removeAllViews(); detail.addView(tv(message, 13f, muted = true))
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun request(path: String, done: (JSONObject?) -> Unit) {
        Thread {
            val result = try {
                val url = URL("https://fatcalendar.com$path")
                val conn = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 12000; readTimeout = 18000; requestMethod = "GET"; setRequestProperty("Accept", "application/json") }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code in 200..299) JSONObject(raw) else null
            } catch (_: Exception) { null }
            runOnUiThread { done(result) }
        }.start()
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dateKey(c: Calendar) = String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
}

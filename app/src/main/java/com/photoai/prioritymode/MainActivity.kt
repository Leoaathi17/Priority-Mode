package com.photoai.prioritymode

import android.Manifest
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.speech.RecognizerIntent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Canvas
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.app.role.RoleManager
import android.provider.Settings
import android.text.InputType
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import android.widget.Spinner
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import androidx.core.widget.doAfterTextChanged
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.photoai.prioritymode.v9.AppearanceConfig
import com.photoai.prioritymode.v9.ExpenseItem
import com.photoai.prioritymode.v9.PriorityV9App
import com.photoai.prioritymode.v9.ThemeStore
import com.photoai.prioritymode.v9.V9Actions
import com.photoai.prioritymode.v9.V9Snapshot
import java.util.Calendar
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var content: LinearLayout
    private lateinit var results: LinearLayout
    private lateinit var searchField: EditText
    private lateinit var bottomNav: LinearLayout
    private lateinit var topBarTitle: android.widget.TextView
    private var selectedTab: String = "home"
    private var planSubTab = 0
    private var focusSubTab = 0
    private var expenseCatFilter = ""
    @Volatile private var appsLoaded = false
    @Volatile private var allAppsCache: List<AppEntry> = emptyList()
    private val allApps: List<AppEntry>
        get() {
            if (!appsLoaded) {
                allAppsCache = launchableApps()
                appsLoaded = true
            }
            return allAppsCache
        }
    private val appIconCache = android.util.LruCache<String, android.graphics.drawable.Drawable>(80)
    private var liveHomeTimerView: android.widget.TextView? = null
    private var liveFocusRing: FocusRingView? = null
    private var inlineFocusTick: Runnable? = null
    private var showDone = false
    private var showBin = false
    private var showDates = false
    private var filterCat = ""
    private var undoText = ""
    private var undoAction: (() -> Unit)? = null
    private val handler = Handler(Looper.getMainLooper())
    private var voiceTarget: EditText? = null
    private var focusTimerRunning = false
    private val calendarMonth = Calendar.getInstance()
    private var calendarSelectedDate = Store.today()
    private var calendarPanchangExpanded = false
    private var calendarPanchangLoading = false
    private var calendarPanchangData: org.json.JSONObject? = null
    private var panchangRequestSeq = 0
    private val calendarPrefs by lazy { getSharedPreferences("pm_tamil_calendar", MODE_PRIVATE) }
    private var focusTimerSeconds = 0
    private var focusDialog: AlertDialog? = null
    private var securityPromptShown = false
    private var securityUnlockedThisForeground = false
    private val focusHandler = Handler(Looper.getMainLooper())
    private var focusRunnable: Runnable? = null

    private fun cachedAppIcon(pkg: String): android.graphics.drawable.Drawable? {
        synchronized(appIconCache) {
            appIconCache.get(pkg)?.let { return it }
        }
        return try {
            val d = packageManager.getApplicationIcon(pkg)
            synchronized(appIconCache) { appIconCache.put(pkg, d) }
            d
        } catch (_: Exception) {
            null
        }
    }

    private fun updateTopBarTitle() {
        if (!::topBarTitle.isInitialized) return
        topBarTitle.text = when (selectedTab) {
            "home" -> "Priority Mode"
            "planner", "calendar", "dates" -> "Plan"
            "apps" -> "Apps"
            "focus", "automation", "insights" -> "Focus"
            "expenses" -> "Money"
            "discover" -> "Explore"
            "settings" -> "Settings"
            "more" -> "More"
            else -> "Priority Mode"
        }
    }

    private fun scheduleInlineFocusTicker() {
        inlineFocusTick?.let { focusHandler.removeCallbacks(it) }
        val tick = object : Runnable {
            override fun run() {
                if (isFinishing || isDestroyed) return
                val homeTv = liveHomeTimerView
                val ring = liveFocusRing
                if (homeTv == null && ring == null) return
                if (!FocusSupport.isActive(this@MainActivity)) {
                    FocusSupport.settleIfExpired(this@MainActivity)
                    PriorityWidgetProvider.refresh(this@MainActivity)
                    render()
                    return
                }
                val remain = FocusSupport.remainingSeconds(this@MainActivity)
                val formatted = String.format(Locale.US, "%02d:%02d", remain / 60, remain % 60)
                homeTv?.text = formatted
                if (ring != null) {
                    val dur = FocusSupport.prefs(this@MainActivity).getLong("duration_seconds", 1L).coerceAtLeast(1L)
                    ring.progressFraction = (remain.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    ring.centerText = formatted
                }
                focusHandler.postDelayed(this, 1000L)
            }
        }
        inlineFocusTick = tick
        focusHandler.postDelayed(tick, 1000L)
    }

    private fun globalSearchDialog() {
        val pal = Look.p(this)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val input = EditText(this).apply {
            hint = "Search tasks, expenses, apps, notes, settings…"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine()
        }.also { soft(it) }
        val listBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        body.addView(input)
        body.addView(listBox)

        val entries = mutableListOf<PriorityLogic.SearchEntry>()
        val taskMap = mutableMapOf<String, Task>()
        Store.tasks(this).filter { it.deletedAt == 0L }.forEach { t ->
            val id = "task:${t.id}"
            taskMap[id] = t
            entries.add(PriorityLogic.SearchEntry(id, "Task", t.title, listOf(t.category, if (t.done) "completed" else "pending").filter { it.isNotBlank() }.joinToString(" · ")))
        }
        val expRows = expenseRows()
        val expIndexMap = mutableMapOf<String, Int>()
        for (i in 0 until expRows.length()) {
            val o = expRows.optJSONObject(i) ?: continue
            val id = "exp:$i"
            expIndexMap[id] = i
            entries.add(PriorityLogic.SearchEntry(id, "Expense", o.optString("title", "Expense"), "₹${money(o.optDouble("amount", 0.0))} · ${o.optString("category", "Other")}"))
        }
        val appMap = mutableMapOf<String, AppEntry>()
        if (appsLoaded) {
            val hidden = V2Store.hidden(this)
            allAppsCache.filter { it.pkg !in hidden }.forEach { a ->
                val id = "app:${a.pkg}"
                appMap[id] = a
                entries.add(PriorityLogic.SearchEntry(id, "App", a.label, a.pkg))
            }
        }
        V2Store.list(this, "notes").forEachIndexed { idx, n ->
            entries.add(PriorityLogic.SearchEntry("note:$idx", "Note", n.take(60), "Quick note"))
        }
        V2Store.list(this, "habits").forEachIndexed { idx, h ->
            entries.add(PriorityLogic.SearchEntry("habit:$idx", "Habit", h, "Daily habit"))
        }
        val settingTargets = listOf(
            "Settings" to { selectedTab = "settings"; render() },
            "Focus timer" to { selectedTab = "focus"; focusSubTab = 0; render() },
            "Focus modes" to { selectedTab = "focus"; focusSubTab = 2; render() },
            "Money & budgets" to { selectedTab = "expenses"; render() },
            "Calendar" to { selectedTab = "calendar"; planSubTab = 1; render() },
            "Important dates" to { selectedTab = "dates"; planSubTab = 2; render() },
            "Explore hobbies" to { selectedTab = "discover"; render() },
            "Export backup" to { backupExport() },
            "Assistant & AI" to { V3Hub.show(this) }
        )
        val settingActionMap = mutableMapOf<String, () -> Unit>()
        settingTargets.forEachIndexed { idx, (label, fn) ->
            val id = "set:$idx"
            settingActionMap[id] = fn
            entries.add(PriorityLogic.SearchEntry(id, "Shortcut", label, "Jump directly"))
        }

        var sheetRef: AlertDialog? = null
        fun populate(q: String) {
            listBox.removeAllViews()
            val hits = if (q.isBlank()) entries.filter { it.kind == "Shortcut" }.take(8)
            else PriorityLogic.rankSearchResults(q, entries, 20)
            if (hits.isEmpty()) {
                listBox.addView(tv("No matches for \"$q\"", 13f, muted = true).apply { setPadding(dp(4), dp(8), 0, dp(8)) })
                return
            }
            hits.forEach { hit ->
                val rowView = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = roundedBordered(pal.surface2, dp(13).toFloat(), pal.border, dp(1))
                    isClickable = true; isFocusable = true
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
                }
                val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                info.addView(tv(hit.title, 14f, true))
                if (hit.subtitle.isNotBlank()) info.addView(tv(hit.subtitle, 11f, muted = true))
                rowView.addView(info.weighted())
                rowView.addView(statusBadge(hit.kind.uppercase(Locale.US), hit.kind == "Task" || hit.kind == "Shortcut"))
                rowView.setOnClickListener {
                    sheetRef?.dismiss()
                    when {
                        hit.id.startsWith("task:") -> taskMap[hit.id]?.let { taskDialog(it) }
                        hit.id.startsWith("exp:") -> expIndexMap[hit.id]?.let { MoneySupport.editExpenseDialog(this, it) { render() } }
                        hit.id.startsWith("app:") -> appMap[hit.id]?.let { launchApp(it) }
                        hit.id.startsWith("note:") -> manageList("notes", "Quick notes")
                        hit.id.startsWith("habit:") -> manageHabits()
                        hit.id.startsWith("set:") -> settingActionMap[hit.id]?.invoke()
                    }
                }
                listBox.addView(rowView)
            }
        }
        populate("")
        input.doAfterTextChanged { populate(it?.toString().orEmpty()) }
        sheetRef = AppDialogs.showBottomSheet(this, "Global Search", body)
        input.requestFocus()
    }

    private var v9UseCompose = true
    private var v9RefreshSeq = 0
    private val v9SnapshotState = mutableStateOf(V9Snapshot())
    private val v9AppearanceState = mutableStateOf(AppearanceConfig())
    private val v9LockedState = mutableStateOf(false)
    private val v9ShortcutActionState = mutableStateOf<String?>(null)
    private var lastDeletedExpenseJson: org.json.JSONObject? = null
    private val appBitmapCache = android.util.LruCache<String, android.graphics.Bitmap>(60)
    private var v9CalendarMonthSeq = 0
    private var v9CalendarDaySeq = 0
    private val v9CalendarBadgesMap = linkedMapOf<String, com.photoai.prioritymode.v9.CalendarDayBadge>()
    private var v9CalendarLoadedPlace = ""
    private var v9CalendarLoading = false
    private var v9CalendarOfflineNotice = false
    private var v9StatementBusy = false
    private var v9StatementError: String? = null
    private var v9PendingPreview: com.photoai.prioritymode.v9.StatementParseResult? = null
    private var v9PendingPdfUri: android.net.Uri? = null
    private var v9PendingPdfName: String? = null
    private var v9PendingPdfWrongPw = false

    private val statementPickerLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) processStatementUri(uri, null)
    }

    private val reminderTonePickerLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == RESULT_OK) {
            val uri: android.net.Uri? = if (Build.VERSION.SDK_INT >= 33) {
                res.data?.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI, android.net.Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                res.data?.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (uri == null) {
                Beep.setToneMode(this, "silent", "", "Vibrate Only")
            } else {
                val title = try { android.media.RingtoneManager.getRingtone(this, uri)?.getTitle(this) } catch (_: Exception) { null }
                Beep.setToneMode(this, "custom", uri.toString(), title ?: "Custom Tone")
            }
            Toast.makeText(this, "Reminder tone updated: ${Beep.toneTitle(this)}", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        }
    }

    private val waterTonePickerLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == RESULT_OK) {
            val uri: android.net.Uri? = if (Build.VERSION.SDK_INT >= 33) {
                res.data?.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI, android.net.Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                res.data?.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (uri == null) {
                WaterReminder.setTone(this, "silent", "Vibrate Only")
            } else {
                val title = try { android.media.RingtoneManager.getRingtone(this, uri)?.getTitle(this) } catch (_: Exception) { null }
                WaterReminder.setTone(this, uri.toString(), title ?: "Custom Tone")
            }
            Toast.makeText(this, "Water popup tone updated", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        }
    }

    private val homeRoleLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        Store.setBool(this, "home_role_request_open", false)
        if (isPriorityHomeRoleHeld()) {
            finishPriorityModeActivation()
        } else {
            Toast.makeText(this, "Priority Mode was not selected as Home. Tap Enter and approve it in Android's Home-app chooser.", Toast.LENGTH_LONG).show()
            render()
        }
    }

    private val voiceLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) voiceTarget?.setText(spoken)
        }
    }

    private val csvExportLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val uri = result.data?.data ?: return@registerForActivityResult
        try {
            val csv = PriorityLogic.exportExpensesCsv(expenseRows())
            contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            Toast.makeText(this, "Expenses exported to CSV", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "CSV export failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private val icsExportLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val uri = result.data?.data ?: return@registerForActivityResult
        try {
            val billsArr = MoneySupport.recurringBills(this)
            val billsList = mutableListOf<com.photoai.prioritymode.v9.RecurringBillItem>()
            for (i in 0 until billsArr.length()) {
                val b = billsArr.optJSONObject(i) ?: continue
                billsList.add(
                    com.photoai.prioritymode.v9.RecurringBillItem(
                        id = b.optLong("id", i.toLong() + 1L),
                        title = b.optString("title", "Bill"),
                        amount = b.optDouble("amount", 0.0),
                        category = b.optString("category", "Bills"),
                        dayOfMonth = b.optInt("day", 1)
                    )
                )
            }
            val ics = com.photoai.prioritymode.v9.V14MoneyEngines.buildBillsAndTasksIcs(
                bills = billsList,
                tasks = Store.tasks(this),
                leadDays = MoneySupport.billLeadDays(this)
            )
            contentResolver.openOutputStream(uri)?.use { it.write(ics.toByteArray(Charsets.UTF_8)) }
            Toast.makeText(this, "Exported ${billsList.size} bill(s) & tasks to .ics calendar", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Calendar export failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun exportIcsCalendar() {
        try {
            icsExportLauncher.launch(
                Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .setType("text/calendar")
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .putExtra(Intent.EXTRA_TITLE, "priority-mode-schedule-${Store.today()}.ics")
            )
        } catch (_: Exception) {
            Toast.makeText(this, "No file picker available to save .ics calendar", Toast.LENGTH_LONG).show()
        }
    }

    private val backupExportLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val uri = result.data?.data ?: return@registerForActivityResult
        val input = EditText(this).apply { hint = "At least 8 characters"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        AlertDialog.Builder(this).setTitle("Encrypt backup").setMessage("Choose a password. You will need it to restore this file.")
            .setView(input).setPositiveButton("Encrypt & save") { _, _ ->
                val password = input.text.toString().toCharArray()
                try {
                    val encrypted = FeatureExtras.encryptedBackup(this, password)
                    contentResolver.openOutputStream(uri)?.use { it.write(encrypted.toByteArray(Charsets.UTF_8)) }
                    com.photoai.prioritymode.v9.ThemeStore.markBackupNow(this)
                    refreshV9Snapshot()
                    Toast.makeText(this, "Encrypted backup exported", Toast.LENGTH_LONG).show()
                } catch (e: Exception) { Toast.makeText(this, "Backup failed: ${e.message}", Toast.LENGTH_LONG).show() }
                finally { password.fill('\u0000') }
            }.setNegativeButton("Cancel", null).show()
    }

    private val backupImportLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        try {
            val uri = result.data?.data ?: return@registerForActivityResult
            val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Cannot read file")
            if (org.json.JSONObject(json).optString("format") == "priority-mode-encrypted-v1") {
                val input = EditText(this).apply { hint = "Backup password"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
                AlertDialog.Builder(this).setTitle("Unlock backup").setView(input)
                    .setPositiveButton("Restore") { _, _ ->
                        val password = input.text.toString().toCharArray()
                        try {
                            FeatureExtras.restoreEncrypted(this, json, password)
                            Scheduler.rescheduleAll(this); render()
                            Toast.makeText(this, "Backup restored", Toast.LENGTH_LONG).show()
                        } catch (e: Exception) { Toast.makeText(this, "Restore failed: ${e.message}", Toast.LENGTH_LONG).show() }
                        finally { password.fill('\u0000') }
                    }.setNegativeButton("Cancel", null).show()
            } else {
                AlertDialog.Builder(this)
                    .setTitle("Restore older backup?")
                    .setMessage("This will replace the matching Priority Mode data currently on this phone. Your existing data will not be merged. Continue only if you want to restore this older-version backup.")
                    .setPositiveButton("Restore") { _, _ ->
                        try {
                            FeatureExtras.restore(this, json)
                            Scheduler.rescheduleAll(this)
                            render()
                            Toast.makeText(this, "Older-version backup restored", Toast.LENGTH_LONG).show()
                        } catch (e: Exception) {
                            Toast.makeText(this, "Restore failed: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        } catch (e: Exception) { Toast.makeText(this, "Restore failed: ${e.message}", Toast.LENGTH_LONG).show() }
    }

    private fun currentExpenseItems(): List<ExpenseItem> {
        val rows = expenseRows()
        val list = mutableListOf<ExpenseItem>()
        for (i in 0 until rows.length()) {
            val o = rows.optJSONObject(i) ?: continue
            list.add(
                ExpenseItem(
                    index = i,
                    title = o.optString("title", "Expense"),
                    category = o.optString("category", "Other"),
                    amount = o.optDouble("amount", 0.0),
                    date = o.optString("date", Store.today())
                )
            )
        }
        return list
    }

    private fun processStatementUri(uri: android.net.Uri, password: String?) {
        v9StatementBusy = true
        v9StatementError = null
        v9PendingPdfWrongPw = false
        refreshV9Snapshot()
        val learned = MoneySupport.learnedCategories(this)
        val existingItems = currentExpenseItems()
        val existingFps = com.photoai.prioritymode.v9.StatementParser.buildExistingFingerprints(existingItems)
        Thread({
            val outcome = com.photoai.prioritymode.v9.StatementReaderAndroid.readAndParse(
                context = applicationContext,
                uri = uri,
                password = password,
                learnedCategories = learned,
                existingFingerprints = existingFps
            )
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                v9StatementBusy = false
                when (outcome) {
                    is com.photoai.prioritymode.v9.StatementReadOutcome.Ready -> {
                        v9PendingPdfUri = null
                        v9PendingPdfName = null
                        v9PendingPdfWrongPw = false
                        v9PendingPreview = com.photoai.prioritymode.v9.StatementParser.applyFuzzyDeduplication(outcome.result, existingItems)
                    }
                    is com.photoai.prioritymode.v9.StatementReadOutcome.PasswordRequired -> {
                        v9PendingPdfUri = outcome.uri
                        v9PendingPdfName = outcome.fileName
                        v9PendingPdfWrongPw = outcome.wrongPassword
                    }
                    is com.photoai.prioritymode.v9.StatementReadOutcome.Failed -> {
                        v9PendingPdfUri = null
                        v9PendingPdfName = null
                        v9PendingPdfWrongPw = false
                        v9StatementError = outcome.message
                    }
                }
                refreshV9Snapshot()
            }
        }, "pm-statement-ai").start()
    }

    private fun processPastedStatement(raw: String) {
        v9StatementBusy = true
        v9StatementError = null
        refreshV9Snapshot()
        val learned = MoneySupport.learnedCategories(this)
        val existingItems = currentExpenseItems()
        val existingFps = com.photoai.prioritymode.v9.StatementParser.buildExistingFingerprints(existingItems)
        Thread({
            val parsed = try {
                val first = raw.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
                if (first.count { it == ',' } >= 2 || first.count { it == '\t' } >= 2) {
                    com.photoai.prioritymode.v9.StatementParser.parseCsvText(raw, "pasted.csv", learned, existingFps)
                } else {
                    com.photoai.prioritymode.v9.StatementParser.parseStatementText(raw, "pasted.txt", learned, existingFps)
                }
            } catch (_: Exception) {
                null
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                v9StatementBusy = false
                if (parsed == null) {
                    v9StatementError = "Could not parse the pasted text."
                } else {
                    v9PendingPreview = com.photoai.prioritymode.v9.StatementParser.applyFuzzyDeduplication(parsed, existingItems)
                }
                refreshV9Snapshot()
            }
        }, "pm-statement-paste").start()
    }

    private fun calendarPlace(): String =
        calendarPrefs.getString("place", "Cuddalore, Tamil Nadu")?.trim().orEmpty().ifBlank { "Cuddalore, Tamil Nadu" }

    private fun fetchCalendarJson(path: String): org.json.JSONObject? = try {
        val url = java.net.URL("https://fatcalendar.com$path")
        val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 15000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code in 200..299 && raw.isNotBlank()) org.json.JSONObject(raw) else null
    } catch (_: Exception) {
        null
    }

    private fun loadV9CalendarMonth(year: Int, month1Based: Int) {
        val place = calendarPlace()
        if (v9CalendarLoadedPlace != place) {
            v9CalendarBadgesMap.clear()
            v9CalendarLoadedPlace = place
        }
        val cacheKey = PriorityLogic.panchangMonthCacheKey(place, year, month1Based)
        val cached = calendarPrefs.getString(cacheKey, null)?.let {
            try { org.json.JSONObject(it) } catch (_: Exception) { null }
        }
        val savedAt = calendarPrefs.getLong("${cacheKey}_at", 0L)
        if (cached != null) {
            val parsed = com.photoai.prioritymode.v9.CalendarDayMeta.parseMonthJson(cached)
            parsed.forEach { (k, v) ->
                v9CalendarBadgesMap[k] = com.photoai.prioritymode.v9.CalendarDayMeta.mergeBadges(v9CalendarBadgesMap[k], v)
            }
            v9CalendarOfflineNotice = false
            if (PriorityLogic.isCacheFresh(savedAt, System.currentTimeMillis(), 12L * 3600_000L)) {
                v9CalendarLoading = false
                refreshV9Snapshot()
                return
            }
        }
        val seq = ++v9CalendarMonthSeq
        v9CalendarLoading = true
        refreshV9Snapshot()
        val encoded = java.net.URLEncoder.encode(place, "UTF-8")
        Thread({
            val result = fetchCalendarJson(
                "/api/v1/calendar/month?tradition=tamil&variant=thirukanitha&lang=ta&digits=latin&conv=nalla:good&year=$year&month=$month1Based&place=$encoded"
            )
            runOnUiThread {
                if (seq != v9CalendarMonthSeq || isFinishing || isDestroyed) return@runOnUiThread
                v9CalendarLoading = false
                if (result != null) {
                    calendarPrefs.edit()
                        .putString(cacheKey, result.toString())
                        .putLong("${cacheKey}_at", System.currentTimeMillis())
                        .apply()
                    val parsed = com.photoai.prioritymode.v9.CalendarDayMeta.parseMonthJson(result)
                    parsed.forEach { (k, v) ->
                        v9CalendarBadgesMap[k] = com.photoai.prioritymode.v9.CalendarDayMeta.mergeBadges(v9CalendarBadgesMap[k], v)
                    }
                    v9CalendarOfflineNotice = false
                } else if (cached == null) {
                    v9CalendarOfflineNotice = true
                }
                refreshV9Snapshot()
            }
        }, "pm-cal-month").start()
    }

    private fun loadV9CalendarDay(dateIso: String) {
        val place = calendarPlace()
        val cacheKey = PriorityLogic.panchangDayCacheKey(place, dateIso)
        val cached = calendarPrefs.getString(cacheKey, null)?.let {
            try { org.json.JSONObject(it) } catch (_: Exception) { null }
        }
        val savedAt = calendarPrefs.getLong("${cacheKey}_at", 0L)
        if (cached != null) {
            com.photoai.prioritymode.v9.CalendarDayMeta.parseDayJson(cached, dateIso)?.let { badge ->
                v9CalendarBadgesMap[dateIso] = com.photoai.prioritymode.v9.CalendarDayMeta.mergeBadges(v9CalendarBadgesMap[dateIso], badge)
                refreshV9Snapshot()
            }
            if (PriorityLogic.isCacheFresh(savedAt, System.currentTimeMillis(), 12L * 3600_000L)) return
        }
        val seq = ++v9CalendarDaySeq
        val encoded = java.net.URLEncoder.encode(place, "UTF-8")
        Thread({
            val result = fetchCalendarJson(
                "/api/v1/calendar/day?tradition=tamil&variant=thirukanitha&lang=ta&digits=latin&conv=nalla:good&place=$encoded&date=$dateIso"
            )
            runOnUiThread {
                if (seq != v9CalendarDaySeq || isFinishing || isDestroyed) return@runOnUiThread
                if (result != null) {
                    calendarPrefs.edit()
                        .putString(cacheKey, result.toString())
                        .putLong("${cacheKey}_at", System.currentTimeMillis())
                        .apply()
                    com.photoai.prioritymode.v9.CalendarDayMeta.parseDayJson(result, dateIso)?.let { badge ->
                        v9CalendarBadgesMap[dateIso] = com.photoai.prioritymode.v9.CalendarDayMeta.mergeBadges(v9CalendarBadgesMap[dateIso], badge)
                        v9CalendarOfflineNotice = false
                        refreshV9Snapshot()
                    }
                }
            }
        }, "pm-cal-day").start()
    }

    private fun cachedAppIconBitmap(pkg: String): android.graphics.Bitmap? {
        synchronized(appBitmapCache) { appBitmapCache.get(pkg)?.let { return it } }
        return try {
            val d = cachedAppIcon(pkg) ?: return null
            val bmp = d.toBitmap(96, 96)
            synchronized(appBitmapCache) { appBitmapCache.put(pkg, bmp) }
            bmp
        } catch (_: Exception) { null }
    }

    private fun refreshV9Snapshot() {
        try {
            val today = Store.today()
            val allStored = Store.all(this)
            val allTasks = allStored.filter { it.deletedAt == 0L }
            val duplicateCount = allStored.groupBy { it.id }.count { it.value.size > 1 }
            val blankCount = allTasks.count { it.title.isBlank() }
            val dates = Store.dates(this)
            val expRows = expenseRows()
            val expSummary = PriorityLogic.summarizeExpenses(expRows)
            val expenses = mutableListOf<ExpenseItem>()
            for (i in expRows.length() - 1 downTo 0) {
                val o = expRows.optJSONObject(i) ?: continue
                expenses.add(
                    ExpenseItem(
                        index = i,
                        title = o.optString("title", "Expense"),
                        category = o.optString("category", "Other"),
                        amount = o.optDouble("amount", 0.0),
                        date = o.optString("date", "")
                    )
                )
            }
            val billsJson = MoneySupport.recurringBills(this)
            val billsList = mutableListOf<com.photoai.prioritymode.v9.RecurringBillItem>()
            for (i in 0 until billsJson.length()) {
                val b = billsJson.optJSONObject(i) ?: continue
                billsList.add(
                    com.photoai.prioritymode.v9.RecurringBillItem(
                        id = b.optLong("id", i.toLong()),
                        title = b.optString("title", "Bill"),
                        amount = b.optDouble("amount", 0.0),
                        category = b.optString("category", "Bills"),
                        dayOfMonth = b.optInt("day", 1).coerceIn(1, 28)
                    )
                )
            }
            val budgets = MoneySupport.budgets(this)
            val catBudgets = budgets.filterKeys { it != "MONTHLY_TOTAL" }
            val dayFmt = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val monthFmt = java.text.SimpleDateFormat("yyyy-MM", Locale.US)
            val expLast7 = (6 downTo 0).map { ago ->
                val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -ago) }
                val k = dayFmt.format(c.time)
                DateFormat.format("EE", c).toString().take(2) to (expSummary.dailyTotals[k] ?: 0.0)
            }
            val expLast6m = (5 downTo 0).map { ago ->
                val c = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, -ago) }
                val k = monthFmt.format(c.time)
                DateFormat.format("MMM", c).toString() to (expSummary.monthlyTotals[k] ?: 0.0)
            }

            val habits = V2Store.habits(this)
            val habitDoneMap = V2Store.map(this, "habit_done")
            val doneToday = habits.filter { h -> habitDoneMap[h].orEmpty().split(',').any { it == today } }.toSet()

            val fPrefs = FocusSupport.prefs(this)
            val now = System.currentTimeMillis()
            val fActive = fPrefs.getBoolean("active", false) && fPrefs.getLong("end_at", 0L) > now
            val fRem = if (fActive) ((fPrefs.getLong("end_at", 0L) - now) / 1000L).toInt().coerceAtLeast(0) else 0
            val fTotal = fPrefs.getLong("duration_seconds", 1500L).toInt().coerceAtLeast(1)
            val fHistory = fPrefs.getString("history", "").orEmpty().split('|').filter { it.isNotBlank() }
                .mapNotNull { row ->
                    val a = row.split(',')
                    if (a.size < 3) null else Triple(a[0].toLongOrNull() ?: 0L, a[1].toIntOrNull() ?: 0, a[2] == "1")
                }
            val todaySec = fHistory.filter { it.third && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.first }) == today }.sumOf { it.second }
            val weekSec = fHistory.filter { it.third && it.first >= now - 7L * 86_400_000L }.sumOf { it.second }
            val streakDaysSet = fHistory.filter { it.third }.map { Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.first }) }.toSet()
            var streak = 0
            val cur = Calendar.getInstance()
            if (Store.dayStr(cur) !in streakDaysSet) cur.add(Calendar.DAY_OF_YEAR, -1)
            while (Store.dayStr(cur) in streakDaysSet) { streak++; cur.add(Calendar.DAY_OF_YEAR, -1) }
            val last7 = (6 downTo 0).map { ago ->
                val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -ago) }
                val k = Store.dayStr(c)
                val sec = fHistory.filter { it.third && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.first }) == k }.sumOf { it.second }
                DateFormat.format("EEE", c).toString().take(2) to sec
            }

            val usageOk = hasUsageAccess()
            val selectedPkgs = Store.apps(this)
            val usageMins = if (usageOk && appsLoaded) {
                allAppsCache.filter { it.pkg in selectedPkgs }.associate { a ->
                    a.pkg to (FeatureExtras.usageToday(this, a.pkg) / 60_000L).toInt()
                }.filterValues { it > 0 }
            } else emptyMap()

            val essentialPkgs = getSharedPreferences("pm_home_essentials", MODE_PRIVATE).getStringSet("packages", emptySet()) ?: emptySet()
            val cap = getSharedPreferences("priority", MODE_PRIVATE).getInt("v3_daily_capacity", 240).coerceIn(15, 1440)
            v9AppearanceState.value = ThemeStore.effectiveConfig(this, ThemeStore.load(this))
            v9RefreshSeq++
            v9SnapshotState.value = V9Snapshot(
                tasks = allTasks,
                dates = dates,
                expenses = expenses,
                recurringBills = billsList,
                expenseSummary = expSummary,
                monthlyBudgetLimit = budgets["MONTHLY_TOTAL"] ?: 0.0,
                categoryBudgets = catBudgets,
                expenseLast7Days = expLast7,
                expenseLast6Months = expLast6m,
                habits = habits,
                doneHabitsToday = doneToday,
                notes = V2Store.list(this, "notes"),
                shopping = V2Store.list(this, "shopping"),
                apps = if (appsLoaded) allAppsCache else emptyList(),
                selectedAppPkgs = selectedPkgs,
                hiddenAppPkgs = V2Store.hidden(this),
                essentialPkgs = essentialPkgs,
                appGroups = V2Store.appGroups(this),
                appUsageMinutes = usageMins,
                appColumns = V2Store.int(this, "app_cols", 4).coerceIn(3, 5),
                appsLoaded = appsLoaded,
                focusActive = fActive,
                focusRemainingSeconds = fRem,
                focusTotalSeconds = fTotal,
                focusTaskTitle = if (fActive) FocusSupport.activeTaskTitle(this) else "",
                focusMode = V2Store.text(this, "focus_mode", "Normal"),
                focusCompletedSessions = fPrefs.getInt("successful_sessions", 0),
                focusTodaySeconds = todaySec,
                focusWeekSeconds = weekSec,
                focusStreakDays = streak,
                focusLast7Days = last7,
                intelligence = ProductivityIntelligence.summarize(this),
                dailyCapacityMinutes = cap,
                duplicateTaskCount = duplicateCount,
                blankTaskCount = blankCount,
                lastBackupAt = ThemeStore.lastBackupAt(this),
                homeRoleHeld = isPriorityHomeRoleHeld(),
                usageAccessGranted = usageOk,
                appLockEnabled = securityEnabled(),
                mindfulPauseEnabled = V2Store.bool(this, "launch_pause_enabled", false),
                floatingEnabled = Store.bool(this, "floating", false),
                quietOverrideEnabled = Store.bool(this, "quiet_high_override", false),
                calendarPlace = calendarPlace(),
                calendarBadges = v9CalendarBadgesMap.toMap(),
                calendarLoading = v9CalendarLoading,
                calendarOfflineNotice = v9CalendarOfflineNotice,
                learnedMerchantCats = MoneySupport.learnedCategories(this),
                statementBusy = v9StatementBusy,
                statementError = v9StatementError,
                pendingStatementPreview = v9PendingPreview,
                pendingPdfPasswordName = v9PendingPdfName,
                pendingPdfWrongPassword = v9PendingPdfWrongPw,
                monthlyIncome = getSharedPreferences("pm_expenses", MODE_PRIVATE).getFloat("monthly_income", 0f).toDouble(),
                aiCheckedGoals = getSharedPreferences("pm_expenses", MODE_PRIVATE).getStringSet("ai_goal_checks", emptySet())?.toSet() ?: emptySet(),
                waterState = WaterReminder.state(this),
                reminderSoundEnabled = Store.bool(this, "beep", true),
                reminderToneMode = Beep.toneMode(this),
                reminderToneTitle = Beep.toneTitle(this),
                quietStartLabel = Store.fmt(Store.quietStart(this)),
                quietEndLabel = Store.fmt(Store.quietEnd(this)),
                recurringCheckInLastMonth = RecurringCheckInScheduler.lastCompletedMonth(this),
                recurringCheckInSnoozeUntil = RecurringCheckInScheduler.snoozeUntil(this),
                recurringCheckInNotifEnabled = RecurringCheckInScheduler.isNotifEnabled(this),
                incomeEntries = MoneySupport.incomeEntries(this),
                savingsGoals = MoneySupport.savingsGoals(this),
                importBatches = MoneySupport.importBatches(this),
                billLeadDays = MoneySupport.billLeadDays(this),
                dataVersion = v9RefreshSeq
            )
        } catch (e: Exception) {
            android.util.Log.e("PriorityMode", "V10 snapshot error", e)
        }
    }

    private fun exportTasksCsvShare() {
        val sb = StringBuilder("Type,Title,Priority,PlanDay,Category,EstimateMin,Done\n")
        Store.tasks(this).forEach { t ->
            fun esc(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
            sb.append("Task,${esc(t.title)},${t.priority},${esc(t.planDay)},${esc(t.category)},${t.estimate},${t.done}\n")
        }
        val today = Store.today()
        val doneMap = V2Store.map(this, "habit_done")
        V2Store.habits(this).forEach { h ->
            val count = doneMap[h].orEmpty().split(',').count { it.isNotBlank() }
            sb.append("Habit,\"${h.replace("\"", "\"\"")}\",0,$today,Habit,$count,${doneMap[h].orEmpty().contains(today)}\n")
        }
        val share = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_TEXT, sb.toString()).putExtra(Intent.EXTRA_SUBJECT, "priority-mode-tasks-$today.csv")
        startActivity(Intent.createChooser(share, "Export tasks & habits CSV"))
    }

    private fun buildV9Actions(): V9Actions = V9Actions(
        onRefresh = { refreshV9Snapshot() },
        onQuickAddTask = { raw -> createQuickTaskFromText(raw) },
        onOpenTaskEditor = { task -> taskDialog(task) },
        onSaveTaskDirect = { existingId, title, priority, category, estimate, planDay, dueMs, notes ->
            val list = Store.tasks(this)
            val existing = if (existingId > 0L) list.firstOrNull { it.id == existingId } else null
            if (existing != null) {
                existing.title = title; existing.priority = priority; existing.category = category
                existing.estimate = estimate; existing.planDay = planDay; existing.due = dueMs; existing.notes = notes
                Store.save(this, list); Scheduler.schedule(this, existing)
            } else {
                val created = Task(id = System.currentTimeMillis(), title = title, priority = priority, due = dueMs, planDay = planDay, category = category, estimate = estimate, notes = notes)
                list.add(created); Store.save(this, list); Scheduler.schedule(this, created)
            }
            if (category.isNotBlank()) Store.addCategory(this, category)
            refreshV9Snapshot()
        },
        onToggleTaskDone = { task ->
            val list = Store.tasks(this)
            list.firstOrNull { it.id == task.id }?.let { t ->
                t.done = !t.done; t.doneAt = if (t.done) System.currentTimeMillis() else 0L
                Store.save(this, list); refreshV9Snapshot()
            }
        },
        onDeleteTask = { task ->
            val all = Store.all(this)
            all.firstOrNull { it.id == task.id }?.deletedAt = System.currentTimeMillis()
            Store.saveAll(this, all); refreshV9Snapshot()
        },
        onRestoreTask = { task ->
            val all = Store.all(this)
            all.firstOrNull { it.id == task.id }?.deletedAt = 0L
            Store.saveAll(this, all); refreshV9Snapshot()
        },
        onPostponeTask = { task ->
            val list = Store.tasks(this)
            list.firstOrNull { it.id == task.id }?.let { t ->
                val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
                t.planDay = Store.dayStr(c); if (t.due > 0L) t.due += 86_400_000L
                Store.save(this, list); Scheduler.schedule(this, t)
                Toast.makeText(this, "Moved to tomorrow", Toast.LENGTH_SHORT).show()
                refreshV9Snapshot()
            }
        },
        onStartFocus = { sec, taskId, title -> startFocusTimerSeconds(sec, taskId, title) },
        onExtendFocus = { mins -> FocusSupport.extendSession(this, mins); refreshV9Snapshot() },
        onStopFocus = { FocusSupport.stopSession(this); focusTimerRunning = false; PriorityWidgetProvider.refresh(this); refreshV9Snapshot() },
        onSetFocusMode = { mode ->
            Automation.applyMode(this, mode)
            v9AppearanceState.value = ThemeStore.effectiveConfig(this, ThemeStore.load(this))
            applySystemBarAppearance(v9AppearanceState.value)
            Toast.makeText(this, "$mode mode active", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onToggleHabit = { habit ->
            val today = Store.today()
            val m = V2Store.map(this, "habit_done")
            val days = m[habit].orEmpty().split(',').filter { it.isNotBlank() }.toMutableSet()
            if (today in days) days.remove(today) else days.add(today)
            if (days.isEmpty()) m.remove(habit) else m[habit] = days.joinToString(",")
            V2Store.saveMap(this, "habit_done", m); refreshV9Snapshot()
        },
        onAddHabit = { h ->
            val list = V2Store.habits(this).toMutableList()
            if (h !in list) { list.add(h); V2Store.saveList(this, "habits", list) }
            refreshV9Snapshot()
        },
        onDeleteHabit = { h ->
            V2Store.saveList(this, "habits", V2Store.habits(this).filter { it != h })
            refreshV9Snapshot()
        },
        onAddNote = { n ->
            val list = V2Store.list(this, "notes").toMutableList(); list.add(0, n)
            V2Store.saveList(this, "notes", list); refreshV9Snapshot()
        },
        onDeleteNote = { idx ->
            val list = V2Store.list(this, "notes").toMutableList()
            if (idx in list.indices) { list.removeAt(idx); V2Store.saveList(this, "notes", list) }
            refreshV9Snapshot()
        },
        onAddShopping = { s ->
            val list = V2Store.list(this, "shopping").toMutableList(); list.add(s)
            V2Store.saveList(this, "shopping", list); refreshV9Snapshot()
        },
        onDeleteShopping = { idx ->
            val list = V2Store.list(this, "shopping").toMutableList()
            if (idx in list.indices) { list.removeAt(idx); V2Store.saveList(this, "shopping", list) }
            refreshV9Snapshot()
        },
        onLaunchApp = { app -> launchApp(app) },
        onAppInfo = { app -> try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))) } catch (_: Exception) {} },
        onToggleHiddenApp = { pkg ->
            val set = V2Store.hidden(this)
            if (pkg in set) set.remove(pkg) else set.add(pkg)
            V2Store.setHidden(this, set); refreshV9Snapshot()
        },
        onSetAppCategory = { pkg, cat -> V2Store.setAppGroup(this, pkg, cat); refreshV9Snapshot() },
        onSaveDrawerApps = { pkgs -> Store.setApps(this, pkgs); refreshV9Snapshot() },
        onSaveEssentials = { pkgs -> getSharedPreferences("pm_home_essentials", MODE_PRIVATE).edit().putStringSet("packages", pkgs).apply(); refreshV9Snapshot() },
        onChooseFocusApps = { chooseFocusAppsDialog { refreshV9Snapshot() } },
        onSetAppColumns = { cols -> V2Store.putInt(this, "app_cols", cols.coerceIn(3, 5)); refreshV9Snapshot() },
        onSaveExpenseDirect = { index, title, amt, cat, dateIso ->
            val rows = MoneySupport.rows(this)
            val obj = org.json.JSONObject().put("title", title).put("amount", amt).put("category", cat).put("date", dateIso).put("source", "manual")
            if (index != null && index in 0 until rows.length()) rows.put(index, obj) else rows.put(obj)
            MoneySupport.saveRows(this, rows)
            MoneySupport.learnCategory(this, title, cat)
            refreshV9Snapshot()
        },
        onDeleteExpense = { idx ->
            val rows = MoneySupport.rows(this)
            if (idx in 0 until rows.length()) {
                lastDeletedExpenseJson = rows.optJSONObject(idx)
                val out = org.json.JSONArray()
                for (i in 0 until rows.length()) if (i != idx) out.put(rows.get(i))
                MoneySupport.saveRows(this, out)
                refreshV9Snapshot()
            }
        },
        onRestoreLastDeletedExpense = {
            lastDeletedExpenseJson?.let { o ->
                val rows = MoneySupport.rows(this); rows.put(o); MoneySupport.saveRows(this, rows)
                lastDeletedExpenseJson = null; refreshV9Snapshot()
            }
        },
        onSaveBudget = { key, limit ->
            val map = MoneySupport.budgets(this)
            if (limit > 0.0) map[key] = limit else map.remove(key)
            MoneySupport.saveBudgets(this, map)
            Toast.makeText(this, "Budget updated", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onAddRecurringBill = { title, amt, cat, day ->
            val arr = MoneySupport.recurringBills(this)
            val id = System.currentTimeMillis()
            arr.put(org.json.JSONObject().put("id", id).put("title", title).put("amount", amt).put("category", cat).put("day", day))
            MoneySupport.saveRecurringBills(this, arr)
            MoneySupport.scheduleNextBillReminder(this, id, "$title (${v9AppearanceState.value.safeCurrency}${amt.toInt()})", day)
            refreshV9Snapshot()
        },
        onUpdateRecurringBill = { id, title, amt, cat, day ->
            val arr = MoneySupport.recurringBills(this)
            val out = org.json.JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optLong("id") == id) {
                    out.put(org.json.JSONObject().put("id", id).put("title", title).put("amount", amt).put("category", cat).put("day", day))
                } else {
                    out.put(o)
                }
            }
            MoneySupport.saveRecurringBills(this, out)
            MoneySupport.scheduleNextBillReminder(this, id, "$title (${v9AppearanceState.value.safeCurrency}${amt.toInt()})", day)
            Toast.makeText(this, "Updated $title", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onDeleteRecurringBill = { id ->
            val arr = MoneySupport.recurringBills(this)
            val out = org.json.JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optLong("id") != id) out.put(o)
            }
            MoneySupport.saveRecurringBills(this, out); refreshV9Snapshot()
        },
        onMarkBillPaid = { bill ->
            val rows = MoneySupport.rows(this)
            rows.put(org.json.JSONObject().put("title", bill.title).put("amount", bill.amount).put("category", bill.category).put("date", Store.today()).put("source", "recurring"))
            MoneySupport.saveRows(this, rows)
            Toast.makeText(this, "Logged ${bill.title} as paid", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onExpenseReminders = { showExpenseReminders() },
        onImportExpenseShare = { showShareImportHelp() },
        onPickStatementFile = {
            try {
                statementPickerLauncher.launch(
                    arrayOf(
                        "application/pdf",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "text/csv",
                        "text/comma-separated-values",
                        "text/tab-separated-values",
                        "text/plain",
                        "*/*"
                    )
                )
            } catch (_: Exception) {
                Toast.makeText(this, "Could not open file picker.", Toast.LENGTH_SHORT).show()
            }
        },
        onSubmitStatementPassword = { pw ->
            val uri = v9PendingPdfUri
            if (uri != null) processStatementUri(uri, pw)
        },
        onDismissStatementPassword = {
            v9PendingPdfUri = null
            v9PendingPdfName = null
            v9PendingPdfWrongPw = false
            refreshV9Snapshot()
        },
        onParsePastedStatement = { raw -> processPastedStatement(raw) },
        onCommitStatementImport = { items ->
            val rows = MoneySupport.rows(this)
            val nowMs = System.currentTimeMillis()
            val batchTag = "imp_$nowMs"
            val sourceLabel = items.firstOrNull()?.source?.label ?: "Statement"
            items.forEach { tx ->
                rows.put(
                    org.json.JSONObject()
                        .put("title", tx.merchant)
                        .put("amount", tx.amount)
                        .put("category", tx.category)
                        .put("date", tx.dateIso)
                        .put("source", tx.source.name.lowercase(Locale.US))
                        .put("importBatch", batchTag)
                )
                MoneySupport.learnCategory(this, tx.merchant, tx.category)
            }
            MoneySupport.saveRows(this, rows)
            if (items.isNotEmpty()) {
                val batches = listOf(
                    com.photoai.prioritymode.v9.ImportBatchRecord(
                        id = nowMs,
                        timestampMs = nowMs,
                        sourceLabel = sourceLabel,
                        addedCount = items.size,
                        batchTag = batchTag
                    )
                ) + MoneySupport.importBatches(this)
                MoneySupport.saveImportBatches(this, batches)
            }
            v9PendingPreview = null
            Toast.makeText(this, "Imported ${items.size} spends & updated local AI", Toast.LENGTH_LONG).show()
            val updatedItems = currentExpenseItems()
            val report = com.photoai.prioritymode.v9.LocalExpenseAI.analyze(updatedItems, MoneySupport.learnedCategories(this), MoneySupport.budgets(this))
            val existingTitles = mutableSetOf<String>().apply {
                val arr = MoneySupport.recurringBills(this@MainActivity)
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("title")?.let { add(it) }
            }
            val newDetected = com.photoai.prioritymode.v9.RecurringCheckInLogic.filterUntrackedDetected(report.recurringSpends, existingTitles)
            refreshV9Snapshot()
            if (newDetected.isNotEmpty()) {
                v9ShortcutActionState.value = "recurring_checkin"
            }
        },
        onDismissStatementPreview = {
            v9PendingPreview = null
            refreshV9Snapshot()
        },
        onClearStatementError = {
            v9StatementError = null
            refreshV9Snapshot()
        },
        onApplyAiBudgets = { totalLimit, categoryLimits ->
            val map = MoneySupport.budgets(this)
            if (totalLimit > 0.0) map["MONTHLY_TOTAL"] = totalLimit
            categoryLimits.forEach { (k, v) -> if (v > 0.0) map[k] = v }
            MoneySupport.saveBudgets(this, map)
            Toast.makeText(this, "Applied AI budget caps (${categoryLimits.size} categories)", Toast.LENGTH_LONG).show()
            refreshV9Snapshot()
        },
        onSaveMonthlyIncome = { income ->
            getSharedPreferences("pm_expenses", MODE_PRIVATE).edit()
                .putFloat("monthly_income", income.toFloat().coerceAtLeast(0f))
                .apply()
            Toast.makeText(this, if (income > 0.0) "Monthly income saved locally" else "Income cleared", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onAutoRecategorizeOther = {
            val rows = MoneySupport.rows(this)
            val learned = MoneySupport.learnedCategories(this)
            var updated = 0
            for (i in 0 until rows.length()) {
                val o = rows.optJSONObject(i) ?: continue
                val curCat = o.optString("category", "Other")
                if (curCat != "Other" && curCat.isNotBlank()) continue
                val title = o.optString("title", "")
                val norm = com.photoai.prioritymode.v9.LocalExpenseAI.normalizeMerchant(title)
                val nextCat = com.photoai.prioritymode.v9.LocalExpenseAI.classifyCategory(norm, title, learned)
                if (nextCat != "Other") {
                    o.put("title", norm)
                    o.put("category", nextCat)
                    updated++
                }
            }
            if (updated > 0) MoneySupport.saveRows(this, rows)
            Toast.makeText(
                this,
                if (updated > 0) "Auto-tagged $updated transaction(s) with local AI" else "No more 'Other' items matched known brands",
                Toast.LENGTH_LONG
            ).show()
            refreshV9Snapshot()
        },
        onToggleAiGoal = { title ->
            val p = getSharedPreferences("pm_expenses", MODE_PRIVATE)
            val cur = (p.getStringSet("ai_goal_checks", emptySet()) ?: emptySet()).toMutableSet()
            if (!cur.add(title)) cur.remove(title)
            p.edit().putStringSet("ai_goal_checks", cur).apply()
            refreshV9Snapshot()
        },
        onShareAiReport = { summary ->
            try {
                startActivity(
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, summary),
                        "Share Expense AI Report"
                    )
                )
            } catch (_: Exception) {
                Toast.makeText(this, "Could not open share menu", Toast.LENGTH_SHORT).show()
            }
        },
        onToggleWaterEnabled = { enabled ->
            WaterReminder.setEnabled(this, enabled)
            Toast.makeText(this, if (enabled) "Drink water popup reminders ON" else "Drink water reminders paused", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onLogWaterGlass = { delta ->
            val count = WaterReminder.logGlass(this, delta)
            val goal = WaterReminder.state(this).dailyGoal
            if (delta > 0 && count == goal) {
                Toast.makeText(this, "🎉 Daily water goal reached ($count/$goal glasses)!", Toast.LENGTH_LONG).show()
            }
            refreshV9Snapshot()
        },
        onResetWaterToday = {
            WaterReminder.resetToday(this)
            refreshV9Snapshot()
        },
        onConfigureWater = { intervalMin, dailyGoal, startHour, endHour ->
            WaterReminder.configure(this, intervalMin, dailyGoal, startHour, endHour)
            refreshV9Snapshot()
        },
        onPickWaterTone = {
            try {
                val intent = Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_NOTIFICATION)
                    .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TITLE, "Water popup tone")
                    .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                    .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                val existing = WaterReminder.state(this).toneUri
                if (existing.isNotBlank() && existing != "silent") {
                    intent.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, android.net.Uri.parse(existing))
                }
                waterTonePickerLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(this, "Tone picker unavailable on this device", Toast.LENGTH_SHORT).show()
            }
        },
        onResetWaterTone = {
            WaterReminder.setTone(this, "", "System Default")
            Toast.makeText(this, "Water tone reset to default", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onTestWaterPopup = {
            WaterReminder.showPopup(this, isTest = true)
            Toast.makeText(this, "Sent test Drink Water popup!", Toast.LENGTH_SHORT).show()
        },
        onToggleReminderSound = { enabled ->
            Store.setBool(this, "beep", enabled)
            refreshV9Snapshot()
        },
        onSelectReminderToneMode = { mode ->
            Beep.setToneMode(this, mode)
            if (mode != "silent") Beep.play(this)
            refreshV9Snapshot()
        },
        onPickReminderTone = {
            try {
                val intent = Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_NOTIFICATION)
                    .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TITLE, "Task reminder tone")
                    .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                    .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                val existing = Beep.toneUri(this)
                if (existing.isNotBlank()) {
                    intent.putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, android.net.Uri.parse(existing))
                }
                reminderTonePickerLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(this, "Tone picker unavailable on this device", Toast.LENGTH_SHORT).show()
            }
        },
        onToggleQuietHighOverride = { enabled ->
            Store.setBool(this, "quietHigh", enabled)
            Store.setBool(this, "quiet_high_override", enabled)
            refreshV9Snapshot()
        },
        onTestReminderAlert = {
            Notifier.test(this)
            Toast.makeText(this, "Sent test reminder alert!", Toast.LENGTH_SHORT).show()
        },
        onSaveRecurringBatch = { drafts ->
            val arr = MoneySupport.recurringBills(this)
            val baseId = System.currentTimeMillis()
            drafts.forEachIndexed { idx, d ->
                val id = baseId + idx
                arr.put(
                    org.json.JSONObject()
                        .put("id", id)
                        .put("title", d.title)
                        .put("amount", d.amount)
                        .put("category", d.category)
                        .put("day", d.dayOfMonth.coerceIn(1, 28))
                )
                if (d.amount > 0.0) {
                    MoneySupport.scheduleNextBillReminder(
                        this, id,
                        "${d.title} (${v9AppearanceState.value.safeCurrency}${d.amount.toInt()})",
                        d.dayOfMonth.coerceIn(1, 28)
                    )
                }
            }
            MoneySupport.saveRecurringBills(this, arr)
            RecurringCheckInScheduler.markCompletedThisMonth(this)
            if (RecurringCheckInScheduler.isNotifEnabled(this)) {
                RecurringCheckInScheduler.scheduleNextMonthly(this)
            }
            Toast.makeText(this, "Saved ${drafts.size} recurring EMI/bill(s) & reminders!", Toast.LENGTH_LONG).show()
            refreshV9Snapshot()
        },
        onSnoozeRecurringCheckIn = {
            RecurringCheckInScheduler.snoozeDays(this, 3)
            Toast.makeText(this, "Expense AI will ask again in 3 days", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onSkipRecurringCheckInThisMonth = {
            RecurringCheckInScheduler.markCompletedThisMonth(this)
            Toast.makeText(this, "Skipped — AI will ask again next month", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onToggleRecurringCheckInNotif = { enabled ->
            RecurringCheckInScheduler.setNotifEnabled(this, enabled)
            refreshV9Snapshot()
        },
        onExportExpensesCsv = { exportExpensesCsv() },
        onExportTasksCsv = { exportTasksCsvShare() },
        onSaveIncomeEntry = { id, title, amount, source, dateIso, note ->
            val current = MoneySupport.incomeEntries(this).toMutableList()
            val clean = com.photoai.prioritymode.v9.IncomeEntry(
                id = id ?: System.currentTimeMillis(),
                title = title.trim().ifBlank { source },
                amount = amount.coerceAtLeast(0.0),
                source = source,
                dateIso = dateIso.ifBlank { Store.today() },
                note = note.trim()
            )
            if (id != null) {
                val idx = current.indexOfFirst { it.id == id }
                if (idx >= 0) current[idx] = clean else current.add(clean)
            } else {
                current.add(clean)
            }
            MoneySupport.saveIncomeEntries(this, current)
            Toast.makeText(this, "Income entry saved", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onDeleteIncomeEntry = { id ->
            val updated = MoneySupport.incomeEntries(this).filterNot { it.id == id }
            MoneySupport.saveIncomeEntries(this, updated)
            Toast.makeText(this, "Income entry removed", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onSaveSavingsGoal = { id, title, targetAmount, savedAmount, targetMonth ->
            val current = MoneySupport.savingsGoals(this).toMutableList()
            val clean = com.photoai.prioritymode.v9.SavingsGoal(
                id = id ?: System.currentTimeMillis(),
                title = title.trim().ifBlank { "Savings Goal" },
                targetAmount = targetAmount.coerceAtLeast(1.0),
                savedAmount = savedAmount.coerceAtLeast(0.0),
                targetMonth = targetMonth.ifBlank { com.photoai.prioritymode.v9.MoneyPlanner.shiftMonth(com.photoai.prioritymode.v9.MoneyPlanner.currentMonthKey(), 6) }
            )
            if (id != null) {
                val idx = current.indexOfFirst { it.id == id }
                if (idx >= 0) current[idx] = clean else current.add(clean)
            } else {
                current.add(clean)
            }
            MoneySupport.saveSavingsGoals(this, current)
            Toast.makeText(this, "Savings goal saved", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onDeleteSavingsGoal = { id ->
            val updated = MoneySupport.savingsGoals(this).filterNot { it.id == id }
            MoneySupport.saveSavingsGoals(this, updated)
            Toast.makeText(this, "Savings goal deleted", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onAddGoalContribution = { goalId, amount ->
            val current = MoneySupport.savingsGoals(this).map { g ->
                if (g.id == goalId) g.copy(savedAmount = (g.savedAmount + amount).coerceAtLeast(0.0)) else g
            }
            MoneySupport.saveSavingsGoals(this, current)
            Toast.makeText(this, "Goal updated (+₹${amount.toInt()})", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onSaveMerchantRule = { merchantKey, category ->
            MoneySupport.learnCategory(this, merchantKey, category)
            Toast.makeText(this, "Saved AI rule: $merchantKey → $category", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onDeleteMerchantRule = { merchantKey ->
            MoneySupport.deleteMerchantRule(this, merchantKey)
            Toast.makeText(this, "Removed AI rule", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onUndoLastImport = {
            val batches = MoneySupport.importBatches(this)
            val last = batches.firstOrNull()
            if (last == null) {
                Toast.makeText(this, "No recent import to undo", Toast.LENGTH_SHORT).show()
            } else {
                val rows = MoneySupport.rows(this)
                val kept = org.json.JSONArray()
                var removed = 0
                for (i in 0 until rows.length()) {
                    val o = rows.optJSONObject(i) ?: continue
                    if (o.optString("importBatch", "") == last.batchTag) {
                        removed++
                    } else {
                        kept.put(o)
                    }
                }
                MoneySupport.saveRows(this, kept)
                MoneySupport.saveImportBatches(this, batches.drop(1))
                Toast.makeText(this, "Undid ${last.sourceLabel} import ($removed removed)", Toast.LENGTH_LONG).show()
                refreshV9Snapshot()
            }
        },
        onSetBillLeadDays = { days ->
            MoneySupport.setBillLeadDays(this, days)
            val label = if (days == 0) "due day" else "${days}d before due date"
            Toast.makeText(this, "Bill alerts set to $label", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onExportIcsCalendar = { exportIcsCalendar() },
        onAddDate = { dateDialog() },
        onOpenTamilCalendar = { v9ShortcutActionState.value = "calendar" },
        onLoadCalendarMonth = { year, month1 -> loadV9CalendarMonth(year, month1) },
        onLoadCalendarDay = { dateIso -> loadV9CalendarDay(dateIso) },
        onChangeCalendarPlace = { place ->
            calendarPrefs.edit().putString("place", place).apply()
            v9CalendarBadgesMap.clear()
            v9CalendarLoadedPlace = place
            v9CalendarOfflineNotice = false
            Toast.makeText(this, "Calendar location: $place", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onTemplates = { templatesDialog() },
        onSmartPlan = { autoArrangeToday() },
        onSetDailyCapacity = { mins ->
            getSharedPreferences("priority", MODE_PRIVATE).edit().putInt("v3_daily_capacity", mins.coerceIn(15, 1440)).putBoolean("v3_has_daily_capacity", true).apply()
            refreshV9Snapshot()
        },
        onCleanupBadTasks = {
            val all = Store.all(this).filter { it.title.isNotBlank() }.distinctBy { it.id }
            Store.saveAll(this, all)
            Toast.makeText(this, "Data health verified", Toast.LENGTH_SHORT).show()
            refreshV9Snapshot()
        },
        onOpenAssistantOnline = { OnlineAssistant.show(this) },
        onExportBackup = { ThemeStore.markBackupNow(this); backupExport() },
        onRestoreBackup = { backupImport() },
        onToggleFloating = { toggleFloating(!Store.bool(this, "floating", false)) },
        onLauncherModeDialog = { launcherModeDialog() },
        onRequestHomeRole = { requestPriorityHomeRole() },
        onBedtimeDialog = { bedtimeSettingsDialog() },
        onReminderSettingsDialog = { reminderSettingsDialog() },
        onAutomationDialog = { automationDialog() },
        onLauncherProfilesDialog = { launcherProfilesDialog() },
        onDistractionDialog = { distractionControlsDialog() },
        onAppSecurityDialog = { appSecuritySettings() },
        onProtectAppsDialog = { protectAppsDialog() },
        onUsageLimitsDialog = { usageLimitsDialog() },
        onPermissionsDialog = { permissionsDialog() },
        onAdvancedSettingsDialog = { advancedSettingsDialog() },
        onOpenUsageSettings = {
            try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            catch (_: Exception) { Toast.makeText(this, "Open Settings → Apps → Special app access → Usage access", Toast.LENGTH_LONG).show() }
        },
        onTriggerPinUnlock = { securityPromptShown = false; showAppUnlock() },
        onGetAppIconBitmap = { pkg -> cachedAppIconBitmap(pkg) }
    )

    private fun applySystemBarAppearance(cfg: AppearanceConfig) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !cfg.preset.isDark
            isAppearanceLightNavigationBars = !cfg.preset.isDark
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(androidx.appcompat.R.style.Theme_AppCompat_NoActionBar)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val initialAppearance = ThemeStore.effectiveConfig(this, ThemeStore.load(this))
        v9AppearanceState.value = initialAppearance
        val showOnboarding = !ThemeStore.isOnboardingDone(this)
        v9LockedState.value = securityEnabled()
        refreshV9Snapshot()
        val actions = buildV9Actions()

        setContent {
            PriorityV9App(
                snap = v9SnapshotState.value,
                appearance = v9AppearanceState.value,
                startInOnboarding = showOnboarding,
                isLocked = v9LockedState.value,
                pendingShortcutAction = v9ShortcutActionState.value,
                onClearShortcutAction = { v9ShortcutActionState.value = null },
                actions = actions,
                onAppearanceChange = { next ->
                    v9AppearanceState.value = next
                    ThemeStore.save(this, next)
                    applySystemBarAppearance(next)
                },
                onFinishOnboarding = {
                    ThemeStore.setOnboardingDone(this, true)
                    refreshV9Snapshot()
                },
                isHomeRoleHeld = { isPriorityHomeRoleHeld() },
                hasUsageAccess = { hasUsageAccess() }
            )
        }

        window.decorView.post {
            applySystemBarAppearance(initialAppearance)
            if (securityEnabled()) { securityUnlockedThisForeground = false; v9LockedState.value = true; showAppUnlock() }

            Thread({
                val loaded = try { launchableApps() } catch (_: Exception) { emptyList() }
                val essentialPkgs = getSharedPreferences("pm_home_essentials", MODE_PRIVATE).getStringSet("packages", emptySet()) ?: emptySet()
                loaded.filter { it.pkg in essentialPkgs }.take(10).forEach { cachedAppIconBitmap(it.pkg) }
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        allAppsCache = loaded
                        appsLoaded = true
                        refreshV9Snapshot()
                    }
                }
                try {
                    WorkManager.getInstance(applicationContext).enqueueUniquePeriodicWork(
                        "reminders", ExistingPeriodicWorkPolicy.KEEP,
                        PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.HOURS).build()
                    )
                } catch (e: Exception) { android.util.Log.e("PriorityMode", "WorkManager failed", e) }

                val metaPrefs = getSharedPreferences("pm_v8_meta", MODE_PRIVATE)
                val today = Store.today()
                if (PriorityLogic.shouldRescheduleDaily(metaPrefs.getString("last_reschedule_day", ""), today)) {
                    try { Scheduler.rescheduleAll(applicationContext); metaPrefs.edit().putString("last_reschedule_day", today).apply() }
                    catch (e: Exception) { android.util.Log.e("PriorityMode", "Alarms failed", e) }
                }
                try { BedtimeService.start(applicationContext) } catch (e: Exception) { android.util.Log.e("PriorityMode", "Service failed", e) }
                try { if (RecurringCheckInScheduler.isNotifEnabled(applicationContext)) RecurringCheckInScheduler.scheduleNextMonthly(applicationContext) } catch (_: Exception) {}
                try { if (Store.bool(applicationContext, "floating", false) && Settings.canDrawOverlays(applicationContext)) FloatingService.start(applicationContext) }
                catch (e: Exception) { android.util.Log.e("PriorityMode", "Floating failed", e) }
            }, "pm-cold-start").start()
        }

        if (Store.bool(this, "activation_in_progress", false) && isPriorityHomeRoleHeld()) {
            finishPriorityModeActivation()
        }
        handleWidgetAction(intent)
    }

    private fun handleWidgetAction(incoming: Intent?) {
        val action = incoming?.getStringExtra("pm_action") ?: return
        val taskId = incoming.getLongExtra("pm_task_id", 0L)
        val taskTitle = incoming.getStringExtra("pm_task_title").orEmpty()
        incoming.removeExtra("pm_action")
        handler.post {
            if (isFinishing || isDestroyed) return@post
            if (action == "focus" && taskTitle.isNotBlank() && !FocusSupport.isActive(this)) {
                startFocusTimerSeconds(25 * 60, taskId, taskTitle)
            }
            v9ShortcutActionState.value = action
        }
    }

    override fun onStop() {
        super.onStop()
        if (securityEnabled()) {
            securityUnlockedThisForeground = false
            securityPromptShown = false
            v9LockedState.value = true
        }
    }

    private fun securityEnabled(): Boolean = getSharedPreferences("pm_app_security", MODE_PRIVATE).getBoolean("enabled", false) && FeatureExtras.hasPin(this)

    private fun showAppUnlock() {
        if (securityPromptShown || isFinishing) return
        securityPromptShown = true
        val prefs = getSharedPreferences("pm_app_security", MODE_PRIVATE)
        val biometricAllowed = prefs.getBoolean("biometric", true)
        val manager = androidx.biometric.BiometricManager.from(this)
        val canBiometric = manager.canAuthenticate(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS
        if (biometricAllowed && canBiometric) {
            val executor = ContextCompat.getMainExecutor(this)
            val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    securityUnlockedThisForeground = true
                    securityPromptShown = false
                    v9LockedState.value = false
                    render()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON && errorCode != BiometricPrompt.ERROR_USER_CANCELED) {
                        securityPromptShown = false
                    }
                    showAppPinFallback()
                }
                override fun onAuthenticationFailed() { Toast.makeText(this@MainActivity, "Fingerprint not recognised. Try again or use PIN.", Toast.LENGTH_SHORT).show() }
            })
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Priority Mode")
                .setSubtitle("Use your phone's fingerprint or device biometric")
                .setAllowedAuthenticators(androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .setNegativeButtonText("Use PIN")
                .build()
            prompt.authenticate(info)
        } else showAppPinFallback()
    }

    private fun showAppPinFallback() {
        securityPromptShown = true
        val input = EditText(this).apply { hint = "Enter your Priority Mode PIN"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD }
        val dialog = AlertDialog.Builder(this).setTitle("Unlock Priority Mode")
            .setMessage("Fingerprint is unavailable or was cancelled. Enter your app PIN to continue.")
            .setView(input).setCancelable(false)
            .setPositiveButton("Unlock", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (FeatureExtras.checkPin(this, input.text.toString())) {
                    securityUnlockedThisForeground = true
                    securityPromptShown = false
                    v9LockedState.value = false
                    dialog.dismiss()
                    render()
                } else input.error = "Incorrect PIN"
            }
        }
        dialog.setOnCancelListener { securityPromptShown = false }
        dialog.show()
    }

    private fun appSecuritySettings() {
        if (!FeatureExtras.hasPin(this)) {
            pinDialog(true) {
                getSharedPreferences("pm_app_security", MODE_PRIVATE).edit().putBoolean("enabled", true).putBoolean("biometric", true).apply()
                Toast.makeText(this, "App lock enabled. Fingerprint and PIN are available.", Toast.LENGTH_LONG).show()
                render()
            }
            return
        }
        val prefs = getSharedPreferences("pm_app_security", MODE_PRIVATE)
        val enabled = prefs.getBoolean("enabled", false)
        val biometric = prefs.getBoolean("biometric", true)
        val choices = arrayOf("Protect app on every reopen: ${if (enabled) "ON" else "OFF"}", "Fingerprint unlock: ${if (biometric) "ON" else "OFF"}", "Change PIN")
        AlertDialog.Builder(this).setTitle("App security")
            .setItems(choices) { _, which ->
                when (which) {
                    0 -> { prefs.edit().putBoolean("enabled", !enabled).apply(); securityUnlockedThisForeground = !enabled; Toast.makeText(this, if (!enabled) "App lock enabled" else "App lock disabled", Toast.LENGTH_SHORT).show(); render() }
                    1 -> { prefs.edit().putBoolean("biometric", !biometric).apply(); Toast.makeText(this, "Fingerprint unlock ${if (!biometric) "enabled" else "disabled"}", Toast.LENGTH_SHORT).show() }
                    2 -> changePin()
                }
            }.setNegativeButton("Close", null).show()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (Store.bool(this, "activation_in_progress", false)) {
            val granted = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (code == 5101 && !granted) {
                showPermissionStep("Notifications", "Notifications are needed for task reminders, snooze actions and morning briefings.", Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            } else continuePriorityModeActivation()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra("pm_action")) {
            handleWidgetAction(intent)
            return
        }
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            selectedTab = "expenses"
            if (::content.isInitialized) render()
            handleIncomingExpenseShare()
            return
        }
        // A launcher can be brought forward again through HOME without a new instance.
        // Rebuild the visible screen instead of retaining a stale dialog/search state.
        if (::content.isInitialized) {
            // A physical/system HOME press must always return the launcher to its Home tab.
            // This also clears any stale app-search overlay from the previous destination.
            selectedTab = "home"
            if (::searchField.isInitialized) {
                searchField.text?.clear()
                searchField.visibility = View.GONE
            }
            render()
        }
    }

    override fun onResume() {
        super.onResume()
        if (securityEnabled() && !securityUnlockedThisForeground) {
            if (!securityPromptShown) showAppUnlock()
            return
        }
        val scheduledHour = V2Store.int(this, "work_schedule_hour", -1)
        if (scheduledHour >= 0 && Calendar.getInstance().get(Calendar.HOUR_OF_DAY) >= scheduledHour && V2Store.text(this, "scheduled_day", "") != Store.today()) {
            V2Store.putText(this, "focus_mode", "Work")
            V2Store.putText(this, "scheduled_day", Store.today())
        }
        settleExpiredFocusSession()
        val focusPrefs = FocusSupport.prefs(this)
        if (focusPrefs.getBoolean("active", false) && focusPrefs.getLong("end_at", 0L) > System.currentTimeMillis()) {
            // Restore the persistent countdown after app/process recreation. Usage Access only
            // controls interruption detection; it must never gate the timer itself.
            try { androidx.core.content.ContextCompat.startForegroundService(this, Intent(this, FocusMonitorService::class.java)) }
            catch (e: Exception) { android.util.Log.w("PriorityMode", "Focus session restore", e) }
        }
        try { Automation.evaluate(this) } catch (e: Exception) { android.util.Log.w("PriorityMode", "Automation evaluation", e) }
        try { IntelligentLauncher.evaluate(this) } catch (e: Exception) { android.util.Log.w("PriorityMode", "Profile evaluation", e) }
        if (Store.bool(this, "activation_in_progress", false)) {
            if (isPriorityHomeRoleHeld()) finishPriorityModeActivation()
            else if (Store.bool(this, "activation_setting_open", false)) {
                Store.setBool(this, "activation_setting_open", false)
                continuePriorityModeActivation()
            }
        }
        render()
        handleIncomingExpenseShare()
    }

    // Activity results are handled via modern ActivityResultContracts launchers registered above.

    // ---------------- search ----------------
    private fun showSearch(q: String) {
        if (q.isEmpty()) {
            results.visibility = View.GONE
            content.visibility = View.VISIBLE
            return
        }
        content.visibility = View.GONE
        results.visibility = View.VISIBLE
        results.removeAllViews()
        results.addView(tv("SELECTED APP SEARCH", 11f, true, true).apply { setPadding(0, 0, 0, dp(8)) })
        val hidden = V2Store.hidden(this)
        val chosen = Store.apps(this)
        val matches = allApps.filter { it.pkg in chosen && it.pkg !in hidden && it.label.contains(q, ignoreCase = true) }
        if (matches.isEmpty()) results.addView(tv("No matching apps", 14f, muted = true))
        else matches.forEach { results.addView(appTile(it)) }
    }

    private fun buildBottomNav(): View {
        val pal = Look.p(this)
        val tabs = listOf(
            Triple("home", "Home", R.drawable.ic_nav_home),
            Triple("plan", "Plan", R.drawable.ic_nav_plan),
            Triple("apps", "Apps", R.drawable.ic_nav_apps),
            Triple("focus", "Focus", R.drawable.ic_nav_focus),
            Triple("more", "More", R.drawable.ic_nav_more)
        )
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = roundedBordered(pal.card, dp(24).toFloat(), pal.border, dp(1))
        }
        tabs.forEach { (navKey, label, iconRes) ->
            val item = LinearLayout(this).apply {
                tag = navKey
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setPadding(dp(4), dp(7), dp(4), dp(7))
                isClickable = true
                isFocusable = true
                contentDescription = "$label tab"
                layoutParams = LinearLayout.LayoutParams(0, dp(56), 1f)
                setOnClickListener {
                    selectedTab = when (navKey) {
                        "plan" -> when (planSubTab) { 1 -> "calendar"; 2 -> "dates"; else -> "planner" }
                        else -> navKey
                    }
                    if (::searchField.isInitialized && searchField.text.isNotEmpty()) searchField.text.clear()
                    render()
                }
            }
            val icon = ImageView(this).apply {
                tag = "icon"
                setImageResource(iconRes)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = null
            }
            val txt = tv(label, 10f, true).apply {
                tag = "label"
                gravity = android.view.Gravity.CENTER
                maxLines = 1
                includeFontPadding = false
                setPadding(0, dp(3), 0, 0)
            }
            item.addView(icon, LinearLayout.LayoutParams(dp(20), dp(20)))
            item.addView(txt)
            container.addView(item)
        }
        bottomNav = container
        updateBottomNav()
        return container.apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(10), dp(4), dp(10), dp(8)) }
        }
    }

    private fun updateBottomNav() {
        if (!::bottomNav.isInitialized) return
        val pal = Look.p(this)
        val activeNav = PriorityLogic.resolveBottomTab(selectedTab)
        bottomNav.visibility = View.VISIBLE
        for (i in 0 until bottomNav.childCount) {
            val item = bottomNav.getChildAt(i) as? LinearLayout ?: continue
            val key = item.tag as? String ?: continue
            val active = key == activeNav
            item.background = if (active) rounded(pal.surface2, dp(18).toFloat()) else null
            val icon = item.findViewWithTag<ImageView>("icon")
            val lbl = item.findViewWithTag<android.widget.TextView>("label")
            val tint = if (active) pal.accent else pal.sub
            icon?.setColorFilter(tint)
            lbl?.setTextColor(tint)
        }
    }

    private fun renderMoreHub() {
        val pal = Look.p(this)
        content.addView(tv("WORKSPACE", 11f, true, true))
        content.addView(tv("More", 30f, true))
        content.addView(tv("Money, routines, tools and preferences in one place.", 14f, muted = true).apply {
            setPadding(0, 0, 0, dp(10))
        })

        val monthSpend = PriorityLogic.summarizeExpenses(expenseRows()).monthTotal
        val habitsCount = V2Store.list(this, "habits").size
        val notesCount = V2Store.list(this, "notes").size
        val shopCount = V2Store.list(this, "shopping").size
        val cards = listOf(
            Triple("Money", "₹${money(monthSpend)} this month", "expenses"),
            Triple("Explore", "Hobbies & breaks", "discover"),
            Triple("Habits", "$habitsCount tracked", "action_habits"),
            Triple("Notes", "$notesCount saved", "action_notes"),
            Triple("Shopping", "$shopCount items", "action_shopping"),
            Triple("Assistant & AI", "Smart insights", "action_v3hub"),
            Triple("Backup", "Encrypted export", "action_backup"),
            Triple("Settings", "Preferences & locks", "settings")
        )
        cards.chunked(2).forEach { pair ->
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            }
            pair.forEachIndexed { idx, (title, sub, target) ->
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = roundedBordered(pal.card, dp(18).toFloat(), pal.border, dp(1))
                    setPadding(dp(16), dp(16), dp(14), dp(16))
                    isClickable = true; isFocusable = true
                    addView(tv(title, 16f, true))
                    addView(tv(sub, 12f, muted = true).apply { setPadding(0, dp(4), 0, 0) })
                    setOnClickListener {
                        when (target) {
                            "action_habits" -> manageHabits()
                            "action_notes" -> manageList("notes", "Quick notes")
                            "action_shopping" -> manageList("shopping", "Shopping list")
                            "action_v3hub" -> V3Hub.show(this@MainActivity)
                            "action_backup" -> backupExport()
                            else -> { selectedTab = target; render() }
                        }
                    }
                }
                r.addView(tile, LinearLayout.LayoutParams(0, dp(90), 1f).apply {
                    if (idx > 0) marginStart = dp(8)
                })
            }
            content.addView(r)
        }
    }

    private fun renderDatesTab() {
        val dates = Store.dates(this).sortedBy { it.date }
        content.addView(btn("+  Add important date", true) { dateDialog() })
        content.addView(tv("UPCOMING & SAVED DATES · ${dates.size}", 11f, true, true).apply { setPadding(0, dp(14), 0, dp(6)) })
        if (dates.isEmpty()) {
            content.addView(tv("No important dates saved yet. Add birthdays, bills, renewals or deadlines.", 14f, muted = true))
        } else {
            dates.forEach { content.addView(dateRow(it)) }
        }
    }

    // ---------------- tabbed main interface ----------------
    private fun render() {
        Store.purge(this)
        V2Store.autoCarry(this)
        if (v9UseCompose) {
            refreshV9Snapshot()
            return
        }
        liveHomeTimerView = null
        liveFocusRing = null
        content.removeAllViews()
        updateBottomNav()
        updateTopBarTitle()
        results.visibility = View.GONE
        content.visibility = View.VISIBLE
        // App search belongs only to the Apps drawer, never to the other destinations.
        searchField.visibility = if (selectedTab == "apps") View.VISIBLE else View.GONE

        val pal = Look.p(this)
        val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val hello = when { hr < 12 -> "Good morning"; hr < 17 -> "Good afternoon"; hr < 21 -> "Good evening"; else -> "Good night" }
        val dateLine = DateFormat.format("EEEE, d MMMM", System.currentTimeMillis())

        when (selectedTab) {
            "calendar" -> {
                planSubTab = 1
                content.addView(segmentedBar(listOf("My Day", "Calendar", "Dates"), planSubTab) { idx ->
                    planSubTab = idx
                    selectedTab = when (idx) { 1 -> "calendar"; 2 -> "dates"; else -> "planner" }
                    render()
                })
                renderCalendar(); return
            }
            "dates" -> {
                planSubTab = 2
                content.addView(tv("YOUR DAILY PLAN", 11f, true, true))
                content.addView(tv("Important Dates", 30f, true))
                content.addView(segmentedBar(listOf("My Day", "Calendar", "Dates"), planSubTab) { idx ->
                    planSubTab = idx
                    selectedTab = when (idx) { 1 -> "calendar"; 2 -> "dates"; else -> "planner" }
                    render()
                })
                renderDatesTab(); return
            }
            "more" -> { renderMoreHub(); return }
            "expenses" -> { renderExpenses(); return }
            "insights" -> { selectedTab = "focus"; focusSubTab = 1; renderFocusDashboard(); return }
            "discover" -> { renderDiscover(); return }
            "focus", "automation" -> {
                if (selectedTab == "automation") focusSubTab = 2
                renderFocusDashboard(); return
            }
            "automation_legacy" -> {
                content.addView(tv("INTENTIONAL ROUTINES", 11f, true, true))
                content.addView(tv("Focus & automation", 28f, true))
                content.addView(tv("Keep the phone quiet, protect your routines and make tomorrow easier to start.", 14f, muted = true))
                content.addView(btn("◷  Bedtime window & wake-up briefing", true) { bedtimeSettingsDialog() })
                content.addView(btn("⚡  Start a timed Focus Session", true) { focusDurationDialog() })
                content.addView(btn("⌁  Focus modes & schedules", false) { focusModesDialog() })
                content.addView(btn("⚡  Automation rules & quick actions", false) { automationDialog() })
                content.addView(btn("◉  Reminder quiet hours & sound", false) { reminderSettingsDialog() })
                content.addView(btn("✓  Permissions & background reliability", false) { permissionsDialog() })
                content.addView(btn("⌂  Priority Mode enter / exit", false) { launcherModeDialog() })
                return
            }
            "apps" -> {
                content.addView(tv("YOUR SPACE", 11f, true, true))
                content.addView(tv("Apps", 30f, true))
                content.addView(tv("Your selected apps, favourites and useful categories in one place.", 14f, muted = true))
                content.addView(btn("+  Choose apps for your Apps drawer", true) { chooseAppsDialog() })
                content.addView(btn("Arrange selected apps · categories · layout", false) { appLayoutDialog() })
                if (!appsLoaded) {
                    content.addView(tv("Loading your apps…", 14f, muted = true).apply { setPadding(0, dp(18), 0, 0) })
                    return
                }
                val selected = Store.apps(this)
                val hidden = V2Store.hidden(this)
                val selectedOnly = sortApps(allAppsCache.filter { it.pkg in selected && it.pkg !in hidden })
                content.addView(tv("YOUR SELECTED APPS · ${selectedOnly.size}", 11f, true, true).apply { setPadding(0, dp(18), 0, dp(6)) })
                if (selectedOnly.isEmpty()) {
                    content.addView(tv("Your space is intentionally empty. Choose only the apps you need for work, communication, navigation and everyday essentials.", 14f, muted = true))
                    content.addView(btn("Select my apps", true) { chooseAppsDialog() })
                } else {
                    val groupMap = V2Store.appGroups(this)
                    val grouped = selectedOnly.groupBy { groupMap[it.pkg].orEmpty().ifBlank { guessLauncherCategory(it) } }
                    val order = listOf("Essentials", "Productivity", "Work", "Finance", "Messaging", "Navigation", "Other")
                    grouped.toList().sortedWith(compareBy<Pair<String, List<AppEntry>>> { order.indexOf(it.first).let { i -> if (i < 0) 99 else i } }.thenBy { it.first }).forEach { (group, entries) ->
                        content.addView(tv(group.uppercase(Locale.getDefault()), 12f, true, true).apply { setPadding(0, dp(16), 0, dp(5)) })
                        addAppGrid(entries)
                    }
                }
                return
            }
            "settings" -> {
                content.addView(tv("PREFERENCES", 11f, true, true))
                content.addView(tv("Settings", 30f, true))
                content.addView(tv("Make Priority Mode work the way you do.", 14f, muted = true))
                val saverOn = Store.bool(this, "saver", false)
                val lockOn = securityEnabled()
                val pauseOn = V2Store.bool(this, "launch_pause_enabled", false)
                val floatOn = Store.bool(this, "floating", false)
                val quietOverride = Store.bool(this, "quiet_high_override", false)
                val usageOk = hasUsageAccess()
                val homeHeld = isPriorityHomeRoleHeld()
                settingsGroup(
                    "Launcher mode & power",
                    listOf(
                        (if (homeHeld) "Priority Mode is your Home launcher" else "Enter Priority Mode · Home launcher") to { launcherModeDialog() },
                        "Phone Battery Saver settings" to { openBatterySaverSettings() },
                        "Power-saving appearance" to { Store.setBool(this, "saver", !saverOn); recreate() },
                        "Do Not Disturb settings" to { openDndSettings() }
                    ),
                    badges = mapOf(
                        (if (homeHeld) "Priority Mode is your Home launcher" else "Enter Priority Mode · Home launcher") to (if (homeHeld) "ON" to true else "OFF" to false),
                        "Power-saving appearance" to (if (saverOn) "ON" to true else "OFF" to false)
                    )
                )
                settingsGroup("Personalise", listOf(
                    "Appearance & power saving" to { appearanceSettingsDialog() },
                    "Bedtime window & wake-up" to { bedtimeSettingsDialog() },
                    "Quiet hours & reminder sound" to { reminderSettingsDialog() }
                ), badges = mapOf(
                    "Quiet hours & reminder sound" to (if (quietOverride) "HI OVERRIDE" to true else "STD" to false)
                ))
                settingsGroup(
                    "Focus & privacy",
                    listOf(
                        "Focus modes & schedules" to { focusModesDialog() },
                        "Intelligent launcher profiles" to { launcherProfilesDialog() },
                        "Automation rules & quick actions" to { automationDialog() },
                        "Distraction controls & mindful pause" to { distractionControlsDialog() },
                        "App security · Fingerprint & PIN" to { appSecuritySettings() },
                        "Security PIN" to { changePin() },
                        "Protect apps with PIN" to { protectAppsDialog() },
                        "Daily app usage limits" to { usageLimitsDialog() },
                        "App layout & accessibility" to { appLayoutDialog() },
                        "Permissions & POCO/HyperOS reliability" to { permissionsDialog() }
                    ),
                    badges = mapOf(
                        "Distraction controls & mindful pause" to (if (pauseOn) "5s ON" to true else "OFF" to false),
                        "App security · Fingerprint & PIN" to (if (lockOn) "ON" to true else "OFF" to false),
                        "Permissions & POCO/HyperOS reliability" to (if (usageOk) "OK" to true else "CHECK" to false)
                    )
                )
                settingsGroup("Assistant & tools", listOf(
                    "Planning assistant, AI & data health" to { V3Hub.show(this) }
                ))
                settingsGroup(
                    "Data & tools",
                    listOf(
                        "Money budgets & recurring bills" to { MoneySupport.manageBudgetsDialog(this) { render() } },
                        "Export encrypted backup" to { backupExport() },
                        "Restore backup" to { backupImport() },
                        "Export expenses as CSV" to { exportExpensesCsv() },
                        "Missed reminders" to { showMissedReminders() },
                        "Floating task window" to { toggleFloating(!floatOn) },
                        "Refresh home-screen widget" to { PriorityWidgetProvider.refresh(this); Toast.makeText(this, "Widget refreshed", Toast.LENGTH_SHORT).show() },
                        "Export plain-text daily plan" to { sharePlan() },
                        "Manage notes, habits & shopping list" to { personalToolsDialog() }
                    ),
                    badges = mapOf(
                        "Floating task window" to (if (floatOn) "ON" to true else "OFF" to false)
                    )
                )
                content.addView(btn("Advanced settings", true) { advancedSettingsDialog() })
                return
            }
            "planner" -> {
                planSubTab = 0
                content.addView(tv("YOUR DAILY PLAN", 11f, true, true))
                content.addView(tv("My Day", 30f, true))
                content.addView(segmentedBar(listOf("My Day", "Calendar", "Dates"), planSubTab) { idx ->
                    planSubTab = idx
                    selectedTab = when (idx) { 1 -> "calendar"; 2 -> "dates"; else -> "planner" }
                    render()
                })
            }
            else -> {
                renderReferenceLauncherHome(dateLine.toString(), hello)
            }
        }

        if (selectedTab == "home") return

        val allTasks = Store.tasks(this)
        val today = Store.today()
        val cats = allTasks.map { it.category }.filter { it.isNotEmpty() }.distinct()
        if (filterCat.isNotEmpty() && !filterCat.startsWith("__") && filterCat !in cats) filterCat = ""
        if (selectedTab == "planner" && cats.isNotEmpty() && filterCat.isNotBlank() && !filterCat.startsWith("__")) content.addView(chipRow(cats))
        val visible = allTasks.filter {
            when (filterCat) {
                "", "__All__" -> true
                "__High__" -> it.priority >= 2 && !it.done
                "__Medium__" -> it.priority == 1 && !it.done
                "__Low__" -> it.priority <= 0 && !it.done
                "__Today__" -> it.planDay == today || (it.due > 0L && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.due }) == today)
                "__Upcoming__" -> !it.done && it.planDay != today
                else -> it.category == filterCat
            }
        }
        val sorted = visible.filter { !it.done }.sortedWith(
            compareByDescending<Task> { it.priority }.thenBy { if (it.due == 0L) Long.MAX_VALUE else it.due }
        )
        val plan = sorted.filter { it.planDay == today }
        val others = sorted.filter { it.planDay != today }

        if (selectedTab == "planner") {
            val completedToday = allTasks.count { it.done && (it.doneAt > 0L && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.doneAt }) == today) }
            val totalToday = allTasks.count { it.planDay == today || (it.due > 0L && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.due }) == today) }
            val donePct = if (totalToday == 0) 0 else (completedToday * 100 / totalToday).coerceIn(0, 100)
            content.addView(sectionCard("TODAY'S PROGRESS", "$completedToday of $totalToday completed", "$donePct%", donePct))
            val filters = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
            val filterOptions = listOf("All", "High", "Today", "Upcoming")
            filterOptions.forEachIndexed { index, label ->
                val active = (index == 0 && filterCat.isBlank()) || filterCat == "__${label}__"
                val chip = tv(label, 11f, true).apply {
                    gravity = android.view.Gravity.CENTER
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    background = rounded(if (active) pal.accent else pal.card, dp(18).toFloat())
                    setTextColor(if (active) pal.onAccent else pal.sub)
                    isClickable = true
                    setOnClickListener { filterCat = if (index == 0) "" else "__${label}__"; render() }
                }
                filters.addView(chip, LinearLayout.LayoutParams(0, dp(36), 1f).apply { setMargins(dp(3), dp(6), dp(3), dp(6)) })
            }
            content.addView(filters)
            if (filterCat == "__Medium__" || filterCat == "__Low__") {
                content.addView(btn("Clear priority filter (${filterCat.trim('_')}) ✕", false) { filterCat = ""; render() })
            }
        }

        if (selectedTab == "home") {
            if (plan.isNotEmpty()) {
                val mins = plan.sumOf { it.estimate }
                content.addView(tv("\n★ TODAY'S PLAN" + (if (mins > 0) " · ${Store.fmtDur(mins)}" else ""), 18f, true))
                addDailyTimeline(plan)
            }
            val nextAction = sorted.firstOrNull()
            if (nextAction != null) content.addView(cardRow(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(tv("NEXT ACTION", 10f, true, true)); addView(tv(nextAction.title, 16f, true)); addView(tv(if (nextAction.estimate > 0) "Start with ${Store.fmtDur(nextAction.estimate)}" else "Your highest-priority pending task", 12f, muted = true)) }.weighted(), btn("Open") { taskDialog(nextAction) }))
            content.addView(tv("\nUP NEXT", 11f, true, true))
            if (others.isEmpty()) content.addView(tv("Nothing else pending 🎉", 14f, muted = true))
            others.take(5).forEach { content.addView(taskRow(it)) }
            content.addView(btn("＋  Add a task", true) { taskDialog(null) })
            content.addView(btn("✦  Quick add from a sentence", false) { quickAddTask() })
            if (others.size > 5) content.addView(btn("See all ${others.size} tasks →", true) { selectedTab = "planner"; render() })
        } else if (selectedTab == "planner") {
            content.addView(btn("＋  New task", true) { taskDialog(null) })
            content.addView(btn("✦  Quick add (e.g. Call Raj 5pm #work !high 15m)", false) { quickAddTask() })
            content.addView(btn("▤  Start from template", true) { templatesDialog() })
            content.addView(btn("✦  Smart-plan today's tasks", false) { autoArrangeToday() })
            content.addView(btn("↻  Reschedule unfinished tasks", false) { rescheduleUnfinished() })
            content.addView(tv("\nTODAY'S PLAN", 11f, true, true))
            if (plan.isEmpty()) content.addView(tv("Nothing planned for today yet.", 14f, muted = true))
            addDailyTimeline(plan)
            content.addView(tv("\nPENDING TASKS", 11f, true, true))
            if (others.isEmpty()) content.addView(tv("Nothing pending 🎉", 14f, muted = true))
            others.forEach { content.addView(taskRow(it)) }

            val projectTasks = sorted.filter { it.project.isNotBlank() }
            content.addView(header("▤ Projects (${V2Store.projects(this).size}) · linked tasks ${projectTasks.size}") { projectsDialog() })
            V2Store.projects(this).forEach { project ->
                val count = sorted.count { it.project == project }
                content.addView(btn("▤  $project · $count task(s)", false) { filterProject(project) })
            }
            content.addView(btn("＋  Add or manage projects", false) { projectsDialog() })
            content.addView(header("↗ Waiting for (${V2Store.waiting(this).size})") { waitingDialog() })
            content.addView(btn("＋  Add follow-up", false) { waitingDialog() })
            val dates = Store.dates(this).sortedBy { it.date }
            val next = dates.firstOrNull { Store.daysUntil(it.date) >= 0 }
            val dateTitle = "${if (showDates) "▾" else "▸"} Important dates (${dates.size})" +
                (if (next != null) " · next: ${next.title} ${dueWords(Store.daysUntil(next.date))}" else "")
            content.addView(header(dateTitle) { showDates = !showDates; render() })
            if (showDates) { dates.forEach { content.addView(dateRow(it)) }; content.addView(btn("＋  Add important date", true) { dateDialog() }) }
            else content.addView(btn("＋  Add important date", true) { dateDialog() })

            val finished = allTasks.filter { it.done }.sortedByDescending { it.doneAt }
            if (finished.isNotEmpty()) {
                content.addView(header("${if (showDone) "▾" else "▸"} Completed (${finished.size})") { showDone = !showDone; render() })
                if (showDone) {
                    finished.forEach { content.addView(doneRow(it)) }
                    content.addView(btn("Clear completed", true) {
                        AlertDialog.Builder(this).setMessage("Delete all ${finished.size} completed task(s)?")
                            .setPositiveButton("Delete") { _, _ -> Store.save(this, Store.tasks(this).filter { !it.done }); render() }
                            .setNegativeButton("Cancel", null).show()
                    })
                }
            }
            val bin = Store.all(this).filter { it.deletedAt > 0L }.sortedByDescending { it.deletedAt }
            if (bin.isNotEmpty()) {
                content.addView(header("${if (showBin) "▾" else "▸"} Recently deleted (${bin.size})") { showBin = !showBin; render() })
                if (showBin) {
                    content.addView(tv("Kept for 7 days, then removed for good", 13f, muted = true))
                    bin.forEach { content.addView(binRow(it)) }
                    content.addView(btn("Empty bin", true) {
                        AlertDialog.Builder(this).setMessage("Remove ${bin.size} deleted task(s) for good?")
                            .setPositiveButton("Empty") { _, _ -> Store.saveAll(this, Store.all(this).filter { it.deletedAt == 0L }); render() }
                            .setNegativeButton("Cancel", null).show()
                    })
                }
            }
        }
    }

    private fun filterProject(project: String) {
        val tasks = Store.tasks(this).filter { it.project == project && !it.done }
        val msg = if (tasks.isEmpty()) "No pending tasks in this project." else tasks.joinToString("\n") { "• ${it.title}" }
        AlertDialog.Builder(this).setTitle(project).setMessage(msg).setPositiveButton("OK", null).show()
    }

    private fun rescheduleUnfinished() {
        val today = Store.today()
        val tasks = Store.tasks(this).filter { !it.done && it.planDay.isNotBlank() && it.planDay < today }
        if (tasks.isEmpty()) { Toast.makeText(this, "No overdue planned tasks", Toast.LENGTH_SHORT).show(); return }
        AlertDialog.Builder(this).setTitle("Reschedule ${tasks.size} unfinished task(s)?")
            .setMessage("Move overdue planned tasks to today. Existing due dates and reminders will be preserved.")
            .setPositiveButton("Reschedule") { _, _ ->
                tasks.forEach { it.planDay = today }
                Store.save(this, Store.tasks(this))
                render()
                Toast.makeText(this, "${tasks.size} task(s) moved to today", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun quickAddTask() {
        askText("Quick add task", "e.g. Call Raj tomorrow 5pm #work !high 15m") { raw ->
            createQuickTaskFromText(raw)
        }
    }

    private fun createQuickTaskFromText(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val p = PriorityLogic.parseQuickAdd(trimmed)
        if (p.category.isNotBlank()) Store.addCategory(this, p.category)
        val task = Task(
            id = System.currentTimeMillis(),
            title = p.title,
            priority = p.priority,
            due = p.dueMillis,
            planDay = p.planDay,
            category = p.category,
            estimate = p.estimateMinutes
        )
        val list = Store.tasks(this)
        list.add(task)
        Store.save(this, list)
        Scheduler.schedule(this, task)
        val meta = listOfNotNull(
            if (p.hasDate) "scheduled" else null,
            if (p.category.isNotBlank()) "#${p.category}" else null,
            if (p.estimateMinutes > 0) "${p.estimateMinutes}m" else null,
            if (p.priority == 2) "High" else null
        ).joinToString(" · ")
        Toast.makeText(this, if (meta.isNotBlank()) "Added ($meta)" else "Task added", Toast.LENGTH_SHORT).show()
        render()
    }

    private fun autoArrangeToday() {
        val tasks=Store.tasks(this).filter{!it.done && it.deletedAt==0L}.sortedWith(compareByDescending<Task>{it.priority}.thenBy{if(it.due==0L)Long.MAX_VALUE else it.due})
        if(tasks.isEmpty()){Toast.makeText(this,"No pending tasks to arrange",Toast.LENGTH_SHORT).show();return}
        val start=Calendar.getInstance().apply{if(get(Calendar.HOUR_OF_DAY)<7)set(Calendar.HOUR_OF_DAY,9);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}
        tasks.forEach{t->t.planDay=Store.today();if(t.due==0L){t.due=start.timeInMillis;start.add(Calendar.MINUTE,t.estimate.coerceAtLeast(30))}}
        Store.save(this,tasks);tasks.forEach{Scheduler.schedule(this,it)}
        Toast.makeText(this,"Arranged ${tasks.size} tasks by priority and estimated duration",Toast.LENGTH_LONG).show();render()
    }

    private fun sortApps(apps: List<AppEntry>): List<AppEntry> = when (V2Store.text(this, "app_sort", "az")) {
        "usage" -> apps.sortedByDescending { if (hasUsageAccess()) FeatureExtras.usageToday(this, it.pkg) else 0L }
        "recent" -> apps.sortedByDescending { app -> try { packageManager.getPackageInfo(app.pkg, 0).lastUpdateTime } catch (_: Exception) { 0L } }
        else -> apps.sortedBy { it.label.lowercase() }
    }

    private fun appLayoutDialog() {
        val choices = arrayOf("2 columns", "3 columns", "4 columns", "5 columns · reference launcher grid", "Sort A–Z", "Sort by usage (requires Usage access)", "Sort recently updated", "Hide / unhide apps", "Assign app categories", "Toggle larger text")
        AlertDialog.Builder(this).setTitle("App layout & accessibility").setItems(choices) { _, i ->
            when (i) {
                0 -> { V2Store.putInt(this, "app_cols", 2); render() }
                1 -> { V2Store.putInt(this, "app_cols", 3); render() }
                2 -> { V2Store.putInt(this, "app_cols", 4); render() }
                3 -> { V2Store.putInt(this, "app_cols", 5); render() }
                4 -> { V2Store.putText(this, "app_sort", "az"); render() }
                5 -> { V2Store.putText(this, "app_sort", "usage"); if (!hasUsageAccess()) startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); render() }
                6 -> { V2Store.putText(this, "app_sort", "recent"); render() }
                7 -> {
                    val hidden = V2Store.hidden(this)
                    val checks = BooleanArray(allApps.size) { allApps[it].pkg in hidden }
                    AlertDialog.Builder(this).setTitle("Hidden apps").setMultiChoiceItems(allApps.map{it.label}.toTypedArray(), checks) { _, n, on -> if(on) hidden.add(allApps[n].pkg) else hidden.remove(allApps[n].pkg) }
                        .setPositiveButton("Save") { _, _ -> V2Store.setHidden(this, hidden); render() }.setNegativeButton("Cancel", null).show()
                }
                8 -> {
                    val groups = V2Store.appGroups(this)
                    AlertDialog.Builder(this).setTitle("Choose app").setItems(allApps.map{it.label}.toTypedArray()) { _, n ->
                        val app=allApps[n]; val input=EditText(this).apply{hint="Category (e.g. Work, Social, Finance)";setText(groups[app.pkg] ?: "")}
                        AlertDialog.Builder(this).setTitle("${app.label} category").setView(input).setPositiveButton("Save"){_,_->V2Store.setAppGroup(this,app.pkg,input.text.toString().trim());render()}.setNegativeButton("Cancel",null).show()
                    }.show()
                }
                9 -> { V2Store.putBool(this, "large_text", !V2Store.bool(this, "large_text", false)); render() }
            }
        }.setNegativeButton("Close", null).show()
    }

    private fun addFocusModeCard() {
        val mode = V2Store.text(this, "focus_mode", "Normal")
        content.addView(cardRow(tv("◉  Focus mode: $mode", 15f, true).weighted(), btn("Change") { focusModesDialog() }))
    }

    private fun focusModesDialog() {
        val modes = arrayOf("Normal", "Work", "Study", "Personal", "Sleep", "Driving", "Emergency")
        AlertDialog.Builder(this).setTitle("Choose focus mode").setItems(modes) { _, i ->
            val mode = modes[i]
            Automation.applyMode(this, mode)
            Toast.makeText(this, "$mode mode enabled", Toast.LENGTH_SHORT).show()
            render()
        }.setNeutralButton("Schedule") { _, _ ->
            val input = EditText(this).apply { hint = "Start hour 0–23"; inputType = InputType.TYPE_CLASS_NUMBER; setText("9") }
            AlertDialog.Builder(this).setTitle("Daily focus schedule").setMessage("Choose the hour to activate Work mode each day.").setView(input).setPositiveButton("Save") { _, _ -> V2Store.putInt(this, "work_schedule_hour", (input.text.toString().toIntOrNull() ?: 9).coerceIn(0, 23)); Toast.makeText(this, "Schedule saved (checked when Priority Mode opens)", Toast.LENGTH_LONG).show() }.setNegativeButton("Cancel", null).show()
        }.setNegativeButton("Cancel", null).show()
    }

    private fun launcherProfilesDialog() {
        val profiles = IntelligentLauncher.profiles(this).toMutableList()
        val names = profiles.map { "${it.name} · ${it.mode} · ${it.startHour}:00–${it.endHour}:00" }.toMutableList()
        names.add("＋ Add scheduled profile")
        names.add("Automatic profile switching: ${if (V2Store.text(this, "launcher_auto_mode", "on") == "on") "ON" else "OFF"}")
        AlertDialog.Builder(this).setTitle("Intelligent launcher profiles").setItems(names.toTypedArray()) { _, index ->
            if (index == names.size - 1) {
                val enabled = V2Store.text(this, "launcher_auto_mode", "on") != "on"
                V2Store.putText(this, "launcher_auto_mode", if (enabled) "on" else "off")
                Toast.makeText(this, "Automatic switching ${if (enabled) "enabled" else "disabled"}", Toast.LENGTH_SHORT).show()
                render()
            } else if (index == names.size - 2) {
                val name = EditText(this).apply { hint = "Profile name (e.g. Office)" }
                val mode = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Work", "Study", "Personal", "Driving", "Sleep")) }
                val start = EditText(this).apply { hint = "Start hour (0–23)"; inputType = InputType.TYPE_CLASS_NUMBER; setText("9") }
                val end = EditText(this).apply { hint = "End hour (0–23)"; inputType = InputType.TYPE_CLASS_NUMBER; setText("17") }
                val days = EditText(this).apply { hint = "Days: 1,2,3,4,5 (Sun=1, Sat=7)"; setText("2,3,4,5,6") }
                val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0); addView(name); addView(mode); addView(start); addView(end); addView(days) }
                AlertDialog.Builder(this).setTitle("Create profile").setView(box).setPositiveButton("Save") { _, _ ->
                    val n = name.text.toString().trim()
                    if (n.isNotBlank()) {
                        profiles.add(IntelligentLauncher.Profile(n, mode.selectedItem.toString(), (start.text.toString().toIntOrNull() ?: 9).coerceIn(0,23), (end.text.toString().toIntOrNull() ?: 17).coerceIn(0,23), days.text.toString().split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet()))
                        IntelligentLauncher.saveProfiles(this, profiles)
                        Toast.makeText(this, "Profile saved", Toast.LENGTH_SHORT).show(); render()
                    }
                }.setNegativeButton("Cancel", null).show()
            } else {
                AlertDialog.Builder(this).setTitle(profiles[index].name).setMessage("Remove this scheduled profile?").setPositiveButton("Remove") { _, _ -> profiles.removeAt(index); IntelligentLauncher.saveProfiles(this, profiles); render() }.setNegativeButton("Keep", null).show()
            }
        }.setNegativeButton("Close", null).show()
    }

    private fun automationDialog() {
        val rules = Automation.rules(this).toMutableList()
        val enabled = V2Store.bool(this, "automation_enabled", true)
        val entries = mutableListOf<String>()
        entries += "Automation: ${if (enabled) "ON" else "OFF"} (tap to toggle)"
        entries += rules.map { "${it.name} · ${it.mode} · ${it.start}:00–${it.end}:00 · ${it.days.sorted().joinToString(",")}" }
        entries += "Bedtime automation: ${if (V2Store.bool(this, "automation_bedtime", false)) "ON" else "OFF"}"
        entries += "＋ Add time rule"
        entries += "Quick action: Normal / Work / Study / Personal / Sleep / Driving / Emergency"
        AlertDialog.Builder(this).setTitle("Automation & quick actions").setItems(entries.toTypedArray()) { _, index ->
            when {
                index == 0 -> { V2Store.putBool(this, "automation_enabled", !enabled); render() }
                index in 1..rules.size -> AlertDialog.Builder(this).setTitle(rules[index - 1].name).setItems(arrayOf("Remove rule")) { _, _ -> rules.removeAt(index - 1); Automation.save(this, rules); render() }.show()
                index == rules.size + 1 -> {
                    val on = !V2Store.bool(this, "automation_bedtime", false)
                    V2Store.putBool(this, "automation_bedtime", on)
                    if (on) {
                        val start = EditText(this).apply { hint = "Bedtime start hour (0–23)"; inputType = InputType.TYPE_CLASS_NUMBER; setText("22") }
                        val end = EditText(this).apply { hint = "Wake hour (0–23)"; inputType = InputType.TYPE_CLASS_NUMBER; setText("7") }
                        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0); addView(start); addView(end) }
                        AlertDialog.Builder(this).setTitle("Bedtime window").setView(box).setPositiveButton("Save") { _, _ -> V2Store.putInt(this, "automation_bed_start", (start.text.toString().toIntOrNull() ?: 22).coerceIn(0,23)); V2Store.putInt(this, "automation_bed_end", (end.text.toString().toIntOrNull() ?: 7).coerceIn(0,23)); Automation.evaluate(this); render() }.setNegativeButton("Cancel", null).show()
                    } else render()
                }
                index == rules.size + 3 -> {
                    val modes = arrayOf("Normal", "Work", "Study", "Personal", "Sleep", "Driving", "Emergency")
                    AlertDialog.Builder(this).setTitle("Activate focus mode").setItems(modes) { _, i -> Automation.applyMode(this, modes[i]); Toast.makeText(this, "${modes[i]} mode enabled", Toast.LENGTH_SHORT).show(); render() }.show()
                }
                index == rules.size + 2 -> {
                    val name = EditText(this).apply { hint = "Rule name (e.g. Office hours)" }
                    val mode = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Work", "Study", "Personal", "Driving", "Sleep")) }
                    val start = EditText(this).apply { hint = "Start hour (0–23)"; inputType = InputType.TYPE_CLASS_NUMBER; setText("9") }
                    val end = EditText(this).apply { hint = "End hour (0–23)"; inputType = InputType.TYPE_CLASS_NUMBER; setText("17") }
                    val days = EditText(this).apply { hint = "Days (Sun=1, Sat=7)"; setText("2,3,4,5,6") }
                    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0); addView(name); addView(mode); addView(start); addView(end); addView(days) }
                    AlertDialog.Builder(this).setTitle("Add automation rule").setView(box).setPositiveButton("Save") { _, _ ->
                        val n = name.text.toString().trim()
                        if (n.isNotBlank()) { rules.add(Automation.Rule(n, (start.text.toString().toIntOrNull() ?: 9).coerceIn(0,23), (end.text.toString().toIntOrNull() ?: 17).coerceIn(0,23), mode.selectedItem.toString(), days.text.toString().split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet())); Automation.save(this, rules); Toast.makeText(this, "Rule saved; evaluated when app resumes", Toast.LENGTH_LONG).show(); render() }
                    }.setNegativeButton("Cancel", null).show()
                }
            }
        }.setNegativeButton("Close", null).show()
    }

    private fun distractionControlsDialog() {
        val categories = listOf("Social", "Games", "Video", "Shopping", "Other")
        val blocked = V2Store.list(this, "blocked_app_categories").toMutableSet()
        val checked = BooleanArray(categories.size) { categories[it].lowercase() in blocked }
        val pauseOn = V2Store.bool(this, "launch_pause_enabled", false)
        AlertDialog.Builder(this).setTitle("Distraction controls")
            .setMultiChoiceItems(categories.toTypedArray(), checked) { _, which, on -> if (on) blocked.add(categories[which].lowercase()) else blocked.remove(categories[which].lowercase()) }
            .setPositiveButton("Save") { _, _ -> V2Store.saveList(this, "blocked_app_categories", blocked.toList()); V2Store.putBool(this, "distraction_filter", blocked.isNotEmpty()); render(); Toast.makeText(this, "Distraction filter updated", Toast.LENGTH_SHORT).show() }
            .setNeutralButton("5s pause: ${if (pauseOn) "ON" else "OFF"}") { _, _ ->
                V2Store.putBool(this, "launch_pause_enabled", !pauseOn)
                Toast.makeText(this, "Mindful launch pause ${if (!pauseOn) "enabled" else "disabled"}", Toast.LENGTH_SHORT).show()
                render()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun renderCalendar() {
        val p = Look.p(this)
        content.addView(tv("PLAN YOUR TIME",11f,true,true))
        content.addView(tv("Calendar",30f,true))
        content.addView(tv("Your month, appointments and daily task timeline.",14f,muted=true))
        val tasks = Store.tasks(this).filter { it.deletedAt == 0L }
        val controls = LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=android.view.Gravity.CENTER_VERTICAL }
        controls.addView(btn("‹",false) { calendarMonth.add(Calendar.MONTH,-1); calendarMonth.set(Calendar.DAY_OF_MONTH,1); render() })
        controls.addView(tv(java.text.SimpleDateFormat("MMMM yyyy",Locale.getDefault()).format(calendarMonth.time),19f,true).apply { gravity=android.view.Gravity.CENTER; layoutParams=LinearLayout.LayoutParams(0,dp(48),1f) })
        controls.addView(btn("›",false) { calendarMonth.add(Calendar.MONTH,1); calendarMonth.set(Calendar.DAY_OF_MONTH,1); render() })
        content.addView(controls)
        val weekdays = LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        listOf("S","M","T","W","T","F","S").forEach { d -> weekdays.addView(tv(d,12f,true, true).apply { gravity=android.view.Gravity.CENTER },LinearLayout.LayoutParams(0,dp(28),1f)) }
        content.addView(weekdays)
        val first = calendarMonth.clone() as Calendar
        first.set(Calendar.DAY_OF_MONTH,1)
        val offset = first.get(Calendar.DAY_OF_WEEK)-1
        val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val cells = (0 until offset).map { 0 } + (1..days).toList()
        val selectedInk = p.onAccent
        cells.chunked(7).forEach { week ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            week.forEach { day ->
                if (day == 0) line.addView(View(this), LinearLayout.LayoutParams(0, dp(60), 1f))
                else {
                    val c = (calendarMonth.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, day) }
                    val key = String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, day)
                    val onDay = tasks.filter { calendarTaskDate(it) == key }
                    val billCount = MoneySupport.itemsForDate(this, key).size
                    val completed = onDay.count { it.done }; val open = onDay.size - completed
                    val selected = key == calendarSelectedDate
                    val tile = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER; setPadding(dp(1), dp(3), dp(1), dp(3)); background = rounded(if (selected) p.accent else p.card, dp(11).toFloat()); isClickable = true; isFocusable = true; setOnClickListener { calendarSelectedDate = key; calendarPanchangExpanded = false; calendarPanchangData = null; render() } }
                    tile.addView(tv(day.toString(), 19f, true).apply { gravity = android.view.Gravity.CENTER; setTextColor(if (selected) selectedInk else p.text) })
                    tile.addView(tv(if (open > 0) "$open open" else if (billCount > 0) "₹ bill" else "—", 8f, true).apply { gravity = android.view.Gravity.CENTER; setTextColor(if (selected) selectedInk else p.sub) })
                    tile.addView(tv(if (completed > 0) "$completed done" else "", 8f).apply { gravity = android.view.Gravity.CENTER; setTextColor(if (selected) selectedInk else p.sub) })
                    line.addView(tile, LinearLayout.LayoutParams(0, dp(60), 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
                }
            }
            while (line.childCount < 7) line.addView(View(this), LinearLayout.LayoutParams(0, dp(60), 1f))
            content.addView(line)
        }
        val selectedTasks = tasks.filter { calendarTaskDate(it) == calendarSelectedDate }
        val selectedBills = MoneySupport.itemsForDate(this, calendarSelectedDate)
        val selectedDone = selectedTasks.count { it.done }
        content.addView(tv("DAILY AGENDA · SELECTED DAY", 11f, true, true).apply { setPadding(0, dp(16), 0, dp(7)) })
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(p.card, dp(20).toFloat()); setPadding(dp(16), dp(14), dp(16), dp(14)) }
        val parsed = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(calendarSelectedDate)
        card.addView(tv(parsed?.let { java.text.SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(it) } ?: calendarSelectedDate, 19f, true))
        card.addView(tv("${selectedTasks.size - selectedDone} open · $selectedDone completed · ${selectedBills.size} payment(s)", 14f, true).apply { setPadding(0, dp(5), 0, dp(10)) })
        if (selectedTasks.isEmpty() && selectedBills.isEmpty()) card.addView(tv("Nothing scheduled. Enjoy the breathing room.", 14f, muted = true))
        selectedTasks.sortedWith(compareBy<Task> { if (it.due > 0L) it.due else Long.MAX_VALUE }).forEach { task ->
            val time = if (task.due > 0L) DateFormat.format("h:mm a", task.due).toString() else "Any time"
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
            val priorityColor = Color.parseColor(PriorityLogic.priorityColorHex(task.priority))
            val marker = View(this).apply { background = rounded(priorityColor, dp(3).toFloat()); layoutParams = LinearLayout.LayoutParams(dp(4), dp(42)).apply { marginEnd = dp(9) } }
            row.addView(marker)
            row.addView(tv(time, 11f, true).apply { setTextColor(p.accent); layoutParams = LinearLayout.LayoutParams(dp(76), -2) })
            row.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(tv((if (task.done) "✓  " else "◉  ") + task.title, 14f, !task.done, task.done)); addView(tv(if (task.due > 0L) "Scheduled · ${DateFormat.format("h:mm a", task.due)}" else "Flexible timing", 10f, muted = true)) }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            row.setOnClickListener { taskDialog(task) }; card.addView(row)
        }
        selectedBills.forEach { billText ->
            card.addView(tv("₹  $billText", 13f, true).apply { setTextColor(Color.parseColor("#E8B65C")); setPadding(0, dp(6), 0, dp(4)) })
        }
        card.addView(btn("＋ Add task to this day", false) { taskDialog(null) })
        content.addView(card)
        content.addView(tv("OPTIONAL", 11f, true, true).apply { setPadding(0, dp(20), 0, dp(5)) })
        content.addView(btn(if (calendarPanchangExpanded) "Hide Panchangam" else "☼  View Panchangam for this date", true) { if (calendarPanchangExpanded) { calendarPanchangExpanded = false; render() } else { calendarPanchangExpanded = true; render(); loadCalendarPanchang(calendarSelectedDate) } })
        if (calendarPanchangExpanded) {
            val place = calendarPrefs.getString("place", "Cuddalore, Tamil Nadu") ?: "Cuddalore, Tamil Nadu"
            content.addView(tv("Location: $place", 12f, muted = true))
            content.addView(btn("Change location", false) {
                val input = EditText(this).apply { setSingleLine(); setText(place); hint = "Town or city" }
                AlertDialog.Builder(this).setTitle("Panchangam location").setView(input).setPositiveButton("Save") { _, _ -> calendarPrefs.edit().putString("place", input.text.toString().trim()).apply(); calendarPanchangData = null; render(); loadCalendarPanchang(calendarSelectedDate) }.setNegativeButton("Cancel", null).show()
            })
            val data = calendarPanchangData
            if (calendarPanchangLoading && data == null) content.addView(tv("Loading Panchangam…", 13f, muted = true))
            else if (data != null) showCalendarPanchang(data)
            else content.addView(tv("Panchangam data loads only when you request it.", 13f, muted = true))
        }
    }

    private fun calendarTaskDate(task: Task): String {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
        if (task.done && task.doneAt > 0L) return fmt.format(java.util.Date(task.doneAt))
        if (task.planDay.isNotBlank()) return task.planDay
        return if (task.due > 0L) fmt.format(java.util.Date(task.due)) else ""
    }

    private fun loadCalendarPanchang(date: String) {
        val place = calendarPrefs.getString("place", "Cuddalore, Tamil Nadu") ?: "Cuddalore, Tamil Nadu"
        val cacheKey = PriorityLogic.panchangDayCacheKey(place, date)
        val cached = calendarPrefs.getString(cacheKey, null)?.let { try { org.json.JSONObject(it) } catch (_: Exception) { null } }
        if (cached != null) {
            calendarPanchangData = cached
            render()
        }
        calendarPanchangLoading = true
        val seq = ++panchangRequestSeq
        val encoded = java.net.URLEncoder.encode(place, "UTF-8")
        Thread {
            val result = try {
                val url = java.net.URL("https://fatcalendar.com/api/v1/calendar/day?tradition=tamil&variant=thirukanitha&lang=ta&digits=latin&conv=nalla:good&place=$encoded&date=$date")
                val conn = (url.openConnection() as java.net.HttpURLConnection).apply { connectTimeout = 10000; readTimeout = 15000; setRequestProperty("Accept", "application/json") }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                if (code in 200..299 && raw.isNotBlank()) org.json.JSONObject(raw) else null
            } catch (_: Exception) { null }
            runOnUiThread {
                if (seq != panchangRequestSeq || isFinishing || isDestroyed) return@runOnUiThread
                calendarPanchangLoading = false
                if (result != null) {
                    calendarPrefs.edit().putString(cacheKey, result.toString()).putLong("${cacheKey}_at", System.currentTimeMillis()).apply()
                    calendarPanchangData = result
                }
                render()
            }
        }.start()
    }

    private fun showCalendarPanchang(data: org.json.JSONObject) {
        val before = content.childCount
        val cell = data.optJSONObject("cell") ?: org.json.JSONObject()
        cell.optJSONObject("traditionalDate")?.optString("primary")?.takeIf { it.isNotBlank() }?.let { content.addView(cardRow(tv("தமிழ் தேதி", 12f, true), tv(it, 14f))) }
        cell.optString("holiday").takeIf { it.isNotBlank() && it != "null" }?.let { content.addView(cardRow(tv("விடுமுறை", 12f, true), tv(it, 14f))) }
        val festivals = data.optJSONArray("festivals") ?: cell.optJSONArray("festivals") ?: org.json.JSONArray()
        for (i in 0 until festivals.length()) { val f = festivals.optJSONObject(i) ?: continue; val name = f.optString("name").ifBlank { f.optString("nameEn") }; if (name.isNotBlank()) content.addView(cardRow(tv("விசேஷம்", 12f, true), tv(name, 14f))) }
        val windows = data.optJSONArray("windows") ?: org.json.JSONArray()
        for (i in 0 until windows.length()) { val w = windows.optJSONObject(i) ?: continue; val id = w.optString("id").lowercase(Locale.ROOT); val label = w.optString("label").ifBlank { id }; if (listOf("rahu", "yama", "gulikai", "nalla").any { id.contains(it) || label.lowercase(Locale.ROOT).contains(it) }) { val a = w.optJSONObject("start")?.optString("local") ?: w.optString("start"); val b = w.optJSONObject("end")?.optString("local") ?: w.optString("end"); content.addView(cardRow(tv(label, 12f, true), tv("$a – $b", 14f))) } }
        if (content.childCount == before) content.addView(tv("No Panchangam details available.", 13f, muted = true))
    }

    private fun renderFocusDashboard() {
        val prefs = FocusSupport.prefs(this)
        settleExpiredFocusSession()
        val completed = prefs.getInt("successful_sessions", 0)
        val history = (prefs.getString("history", "") ?: "").split('|').filter { it.isNotBlank() }
        val now = System.currentTimeMillis()
        val entries = history.mapNotNull { row ->
            val a = row.split(','); if (a.size < 3) null else Triple(a[0].toLongOrNull() ?: 0L, a[1].toIntOrNull() ?: 0, a[2] == "1")
        }
        val active = prefs.getBoolean("active", false) && prefs.getLong("end_at", 0L) > now
        val totalDurSec = prefs.getLong("duration_seconds", 1L).coerceAtLeast(1L)
        val remain = if (active) ((prefs.getLong("end_at", 0L) - now) / 1000).toInt().coerceAtLeast(0) else 0
        val activeTaskTitle = if (active) FocusSupport.activeTaskTitle(this) else ""
        val todayKey = Store.today()
        val todayEntries = entries.filter { Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.first }) == todayKey }
        val weekEntries = entries.filter { it.first >= now - 7L * 24 * 60 * 60 * 1000 }
        val totalSeconds = entries.filter { it.third }.sumOf { it.second }
        val todaySeconds = todayEntries.filter { it.third }.sumOf { it.second }
        val streakDays = entries.filter { it.third }.map { Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.first }) }.toSet()
        var streak = 0
        val cursor = Calendar.getInstance()
        if (Store.dayStr(cursor) !in streakDays) cursor.add(Calendar.DAY_OF_YEAR, -1)
        while (Store.dayStr(cursor) in streakDays) { streak++; cursor.add(Calendar.DAY_OF_YEAR, -1) }

        val pal = Look.p(this)
        content.addView(tv("DEEP WORK · PROTECT YOUR TIME", 11f, true, true))
        content.addView(tv("Focus", 30f, true))
        content.addView(segmentedBar(listOf("Timer", "Stats", "Modes"), focusSubTab) { idx ->
            focusSubTab = idx
            render()
        })

        when (focusSubTab) {
            1 -> {
                liveFocusRing = null
                val focusStats = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
                }
                listOf(
                    metricCard("Today", Store.fmtDur(todaySeconds / 60)),
                    metricCard("This week", Store.fmtDur(weekEntries.filter { it.third }.sumOf { it.second } / 60)),
                    metricCard("Sessions", completed.toString())
                ).forEach { focusStats.addView(it, LinearLayout.LayoutParams(0, dp(72), 1f).apply { setMargins(dp(3), 0, dp(3), 0) }) }
                content.addView(focusStats)

                content.addView(tv("YOUR FOCUS STREAK", 11f, true, true).apply { setPadding(0, dp(18), 0, dp(7)) })
                val streakCard = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    background = roundedBordered(pal.card, dp(20).toFloat(), pal.border, dp(1))
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                }
                streakCard.addView(tv("$streak\nday${if (streak == 1) "" else "s"}", 20f, true).apply {
                    gravity = android.view.Gravity.CENTER
                    background = roundedBordered(pal.surface2, dp(42).toFloat(), pal.border, dp(1))
                    setTextColor(pal.accent)
                    layoutParams = LinearLayout.LayoutParams(dp(84), dp(84))
                })
                val detail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
                detail.addView(tv("Current streak", 18f, true))
                detail.addView(tv("$completed successful sessions · ${Store.fmtDur(totalSeconds / 60)} total", 12f, muted = true).apply { setPadding(0, dp(4), 0, 0) })
                streakCard.addView(detail, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                content.addView(streakCard)

                content.addView(tv("SESSION PROGRESSION", 11f, true, true).apply { setPadding(0, dp(18), 0, dp(6)) })
                val levels = listOf(0 to "30 sec", 1 to "1 min", 3 to "3 min", 5 to "5 min", 8 to "10 min", 12 to "15 min", 16 to "30 min", 20 to "45 min", 25 to "60 min", 30 to "Custom")
                levels.forEach { (need, label) ->
                    val unlocked = completed >= need
                    val rowView = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        setPadding(dp(12), dp(9), dp(12), dp(9))
                        background = roundedBordered(pal.card, dp(14).toFloat(), pal.border, dp(1))
                    }
                    rowView.addView(tv(label, 14f, true).weighted())
                    rowView.addView(statusBadge(if (unlocked) "UNLOCKED" else "$need req", unlocked))
                    content.addView(rowView, LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(4) })
                }

                content.addView(tv("DAILY FOCUS · LAST 7 DAYS", 11f, true, true).apply { setPadding(0, dp(18), 0, dp(6)) })
                val dayRows = (6 downTo 0).map { ago -> val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -ago) }; val key = Store.dayStr(c); val sec = entries.filter { it.third && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.first }) == key }.sumOf { it.second }; DateFormat.format("EEE", c).toString() to sec }
                addFocusBars(dayRows)
                content.addView(tv("WEEKLY FOCUS · LAST 4 WEEKS", 11f, true, true).apply { setPadding(0, dp(18), 0, dp(6)) })
                val weeks = (3 downTo 0).map { w -> val start = now - (w + 1) * 7L * 24 * 60 * 60 * 1000; val end = now - w * 7L * 24 * 60 * 60 * 1000; "${4 - w}w" to entries.filter { it.third && it.first >= start && it.first < end }.sumOf { it.second } }
                addFocusBars(weeks)
                content.addView(tv("MONTHLY ACTIVITY", 11f, true, true).apply { setPadding(0, dp(18), 0, dp(6)) })
                val month = Calendar.getInstance(); month.set(Calendar.DAY_OF_MONTH, 1); val days = month.getActualMaximum(Calendar.DAY_OF_MONTH)
                val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = roundedBordered(pal.card, dp(18).toFloat(), pal.border, dp(1)); setPadding(dp(10), dp(10), dp(10), dp(10)) }
                for (base in 1..days step 7) {
                    val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    for (day in base until minOf(base + 7, days + 1)) {
                        val c = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, day) }
                        val key = Store.dayStr(c)
                        val sec = entries.filter { it.third && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.first }) == key }.sumOf { it.second }
                        val cell = tv(if (sec > 0) "●\n$day" else "·\n$day", 11f, true).apply {
                            gravity = android.view.Gravity.CENTER
                            setTextColor(if (sec > 0) pal.accent else pal.sub)
                            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
                        }
                        line.addView(cell)
                    }
                    grid.addView(line)
                }
                content.addView(grid)
                content.addView(tv("ACHIEVEMENTS", 11f, true, true).apply { setPadding(0, dp(18), 0, dp(6)) })
                val badges = listOf(1 to "First focus", 5 to "Five sessions", 7 to "Seven sessions", 10 to "Ten sessions", 25 to "Focus builder", 50 to "Focus champion")
                badges.forEach { (n, label) -> content.addView(cardRow(tv(label, 13f, true).weighted(), statusBadge(if (completed >= n) "EARNED" else "$n req", completed >= n))) }
            }
            2 -> {
                liveFocusRing = null
                val currentMode = V2Store.text(this, "focus_mode", "Normal")
                content.addView(tv("ONE-TAP FOCUS MODES", 11f, true, true).apply { setPadding(0, dp(12), 0, dp(6)) })
                val modeMeta = listOf(
                    "Normal" to "All selected apps and standard alerts",
                    "Work" to "Deep work priorities and quiet notifications",
                    "Study" to "Distraction-free learning window",
                    "Personal" to "Evening balance and family time",
                    "Sleep" to "Calm wind-down and minimal screen light",
                    "Driving" to "Essential navigation and calls only",
                    "Emergency" to "Unrestricted access when urgent"
                )
                modeMeta.forEach { (mode, desc) ->
                    val isActive = currentMode.equals(mode, ignoreCase = true)
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        setPadding(dp(16), dp(14), dp(14), dp(14))
                        background = if (isActive) roundedBordered(pal.surface2, dp(16).toFloat(), pal.accent, dp(2))
                        else roundedBordered(pal.card, dp(16).toFloat(), pal.border, dp(1))
                        isClickable = true; isFocusable = true
                        setOnClickListener {
                            Automation.applyMode(this@MainActivity, mode)
                            Toast.makeText(this@MainActivity, "$mode mode active", Toast.LENGTH_SHORT).show()
                            render()
                        }
                    }
                    val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    info.addView(tv(mode, 15f, true))
                    info.addView(tv(desc, 12f, muted = true).apply { setPadding(0, dp(2), 0, 0) })
                    card.addView(info.weighted())
                    card.addView(statusBadge(if (isActive) "ACTIVE" else "TAP", isActive))
                    content.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
                }
                content.addView(btn("Automation rules & schedules", false) { automationDialog() })
                content.addView(btn("Intelligent launcher profiles", false) { launcherProfilesDialog() })
                content.addView(btn("Bedtime window & wake-up briefing", false) { bedtimeSettingsDialog() })
            }
            else -> {
                val ringCard = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = android.view.Gravity.CENTER_HORIZONTAL
                    setPadding(dp(18), dp(20), dp(18), dp(18))
                    background = roundedBordered(pal.card, dp(24).toFloat(), pal.border, dp(1))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
                }
                val ring = FocusRingView(this).apply {
                    progressFraction = if (active) (remain.toFloat() / totalDurSec.toFloat()).coerceIn(0f, 1f) else 1f
                    centerText = if (active) String.format(Locale.US, "%02d:%02d", remain / 60, remain % 60) else "25:00"
                    subText = when {
                        active && activeTaskTitle.isNotBlank() -> activeTaskTitle
                        active -> "Stay with your priority"
                        else -> "Tap a preset below to start"
                    }
                }
                ringCard.addView(ring, LinearLayout.LayoutParams(dp(220), dp(220)))
                if (active) {
                    liveFocusRing = ring
                    val ctrl = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
                    }
                    ctrl.addView(btn("+5 min", false) {
                        FocusSupport.extendSession(this, 5)
                        Toast.makeText(this, "Extended by 5 minutes", Toast.LENGTH_SHORT).show()
                        render()
                    }.weighted())
                    ctrl.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(8), 1) })
                    ctrl.addView(btn("Stop", false) {
                        AlertDialog.Builder(this).setTitle("End Focus session early?")
                            .setMessage("This session will stop without counting toward your streak.")
                            .setPositiveButton("End") { _, _ ->
                                FocusSupport.stopSession(this)
                                focusTimerRunning = false
                                liveFocusRing = null
                                PriorityWidgetProvider.refresh(this)
                                render()
                            }.setNegativeButton("Keep going", null).show()
                    }.weighted())
                    ringCard.addView(ctrl)
                    scheduleInlineFocusTicker()
                } else {
                    liveFocusRing = null
                    val pills = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
                    }
                    listOf(5 to "5m", 15 to "15m", 25 to "25m", 45 to "45m").forEachIndexed { idx, (m, lbl) ->
                        val pill = tv(lbl, 13f, true).apply {
                            gravity = android.view.Gravity.CENTER
                            setPadding(dp(6), dp(11), dp(6), dp(11))
                            background = if (m == 25) rounded(pal.accent, dp(14).toFloat())
                            else roundedBordered(pal.surface2, dp(14).toFloat(), pal.border, dp(1))
                            setTextColor(if (m == 25) pal.onAccent else pal.text)
                            isClickable = true; isFocusable = true
                            setOnClickListener { startFocusTimerSeconds(m * 60) }
                        }
                        pills.addView(pill, LinearLayout.LayoutParams(0, dp(44), 1f).apply { if (idx > 0) marginStart = dp(6) })
                    }
                    ringCard.addView(pills)
                    ringCard.addView(btn("Custom duration", false) { focusDurationDialog() })
                }
                content.addView(ringCard)

                content.addView(btn("Allowed apps for Focus", false) { chooseFocusAppsDialog() })
                if (!hasUsageAccess()) {
                    content.addView(btn("Enable app-switch detection", false) {
                        AlertDialog.Builder(this).setTitle("Enable Focus monitoring")
                            .setMessage("Android requires Usage Access permission to detect when you open apps outside your allowed list. The countdown works without it, but interruption tracking will not.")
                            .setPositiveButton("Open Usage Access settings") { _, _ ->
                                try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                                catch (_: Exception) { Toast.makeText(this, "Open Settings → Apps → Special app access → Usage access → Priority Mode", Toast.LENGTH_LONG).show() }
                            }.setNegativeButton("Not now", null).show()
                    })
                } else {
                    content.addView(cardRow(tv("App-switch detection", 14f, true).weighted(), statusBadge("ON", true)))
                }
                content.addView(cardRow(
                    tv("Today: ${Store.fmtDur(todaySeconds / 60)} · Streak: ${streak}d", 13f, true).weighted(),
                    tv("View stats ›", 12f, true).apply {
                        setTextColor(pal.accent)
                        setOnClickListener { focusSubTab = 1; render() }
                    }
                ))
            }
        }
        content.addView(btn("Review focus app permissions & limits", false) { permissionsDialog() })
        content.addView(tv("Focus interruption detection depends on Android usage-access permissions and device restrictions.", 11f, muted = true).apply { setPadding(0, dp(10), 0, dp(8)) })
    }

    private fun addFocusBars(values: List<Pair<String,Int>>) {
        val maxValue=(values.maxOfOrNull{it.second} ?: 0).coerceAtLeast(1)
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;background=rounded(Look.p(this@MainActivity).card,dp(16).toFloat());setPadding(dp(12),dp(10),dp(12),dp(10))}
        values.forEach{(label,seconds)->val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=android.view.Gravity.CENTER_VERTICAL};row.addView(tv(label,11f,true).apply{layoutParams=LinearLayout.LayoutParams(dp(42),-2)});val bar=android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{max=100;progress=(seconds*100/maxValue).coerceIn(0,100);progressTintList=ColorStateList.valueOf(Look.p(this@MainActivity).accent);layoutParams=LinearLayout.LayoutParams(0,dp(9),1f)};row.addView(bar);row.addView(tv(" ${seconds/60}m",10f,muted=true));box.addView(row,LinearLayout.LayoutParams(-1,dp(28)))}
        content.addView(box)
    }

    private fun renderInsights() {
        content.addView(tv("YOUR WEEK, IN VIEW", 11f, true, true))
        content.addView(tv("Insights", 32f, true))
        content.addView(tv("A clear picture of your progress and workload.", 14f, muted = true))

        val tasks = Store.tasks(this).filter { it.deletedAt == 0L }
        val done = tasks.filter { it.done }
        val pending = tasks.filter { !it.done }
        val intelligence = ProductivityIntelligence.summarize(this)
        val todayDone = V2Store.completedToday(this)
        val weekDone = V2Store.completedWeek(this)
        val focusToday = V2Store.focusMinutesToday(this)

        // Spacious KPI tiles with consistent gutters; avoid the cramped edge-to-edge cards.
        content.addView(tv("AT A GLANCE", 11f, true, true).apply { setPadding(0, dp(18), 0, dp(8)) })
        val metrics = listOf(
            Triple("$todayDone", "Completed today", "✓"),
            Triple("$weekDone", "Completed this week", "↗"),
            Triple("${pending.size}", "Open tasks", "○"),
            Triple(Store.fmtDur(focusToday), "Focus today", "◷")
        )
        metrics.chunked(2).forEach { row ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.forEach { (value, label, icon) ->
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = rounded(Look.p(this@MainActivity).card, dp(20).toFloat())
                    setPadding(dp(16), dp(14), dp(12), dp(14))
                    addView(tv(icon, 16f, true).apply { setTextColor(Look.p(this@MainActivity).accent) })
                    addView(tv(value, 27f, true))
                    addView(tv(label, 12f, muted = true))
                }
                val lp = LinearLayout.LayoutParams(0, dp(112), 1f).apply {
                    setMargins(if (line.childCount == 0) 0 else dp(5), dp(4), if (line.childCount == 0) dp(5) else 0, dp(4))
                }
                line.addView(tile, lp)
            }
            content.addView(line)
        }

        content.addView(tv("WEEKLY COMPLETION", 11f, true, true).apply { setPadding(0, dp(20), 0, dp(6)) })
        val weekValues = (0..6).map { i ->
            val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, i - 6) }
            val key = Store.dayStr(c)
            val n = done.count { it.doneAt > 0L && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.doneAt }) == key }
            android.text.format.DateFormat.format("EEE", c).toString() to n
        }
        content.addView(cardRow(WeeklyBarChart(this, weekValues).apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(178)) }))

        content.addView(tv("PRODUCTIVITY SCORE", 11f, true, true).apply { setPadding(0, dp(20), 0, dp(7)) })
        val scoreCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            background = rounded(Look.p(this@MainActivity).card, dp(22).toFloat())
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        scoreCard.addView(ProductivityScoreRing(this, intelligence.productivityScore), LinearLayout.LayoutParams(dp(104), dp(104)))
        val scoreInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
        scoreInfo.addView(tv("${intelligence.productivityScore}/100", 25f, true))
        scoreInfo.addView(tv("Your 7-day productivity pulse", 13f, muted = true))
        scoreInfo.addView(tv("${intelligence.completed7Days} tasks completed", 13f, true).apply { setPadding(0, dp(7), 0, 0) })
        scoreInfo.addView(tv("${Store.fmtDur(intelligence.focus7Days)} focused", 12f, muted = true))
        scoreCard.addView(scoreInfo, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(scoreCard)

        content.addView(tv("WORKLOAD & ROUTINES", 11f, true, true).apply { setPadding(0, dp(20), 0, dp(7)) })
        val workloadRows = listOf(
            "Pending workload" to "${Store.fmtDur(intelligence.workloadMinutes)}",
            "Overdue tasks" to intelligence.overdueTasks.toString(),
            "30-day completions" to intelligence.completed30Days.toString(),
            "Daily average" to intelligence.averageDailyCompletions30Days.toString(),
            "Active habit streaks" to intelligence.activeHabitStreaks.toString(),
            "Best streak" to "${intelligence.bestHabitStreak} days"
        )
        workloadRows.chunked(2).forEach { pair ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { (label, value) ->
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = rounded(Look.p(this@MainActivity).card, dp(16).toFloat())
                    setPadding(dp(13), dp(12), dp(8), dp(12))
                    addView(tv(value, 20f, true))
                    addView(tv(label, 11f, muted = true))
                }
                line.addView(cell, LinearLayout.LayoutParams(0, dp(76), 1f).apply {
                    setMargins(if (line.childCount == 0) 0 else dp(5), dp(3), if (line.childCount == 0) dp(5) else 0, dp(3))
                })
            }
            content.addView(line)
        }
        if (intelligence.overdueTasks > 0) content.addView(tv("⚠ ${intelligence.overdueTasks} overdue task(s). Consider rescheduling or reducing today's workload.", 13f, true).apply { setPadding(0, dp(8), 0, 0) })

        content.addView(tv("GOALS & PERSONAL TOOLS", 11f, true, true).apply { setPadding(0, dp(20), 0, dp(6)) })
        content.addView(btn("Set daily productivity goals", false) { editProductivityGoals() })
        content.addView(btn("Manage habits & daily check-ins", false) { manageHabits() })
        content.addView(btn("Manage notes", false) { manageList("notes", "Quick notes") })
        content.addView(btn("Manage shopping list", false) { manageList("shopping", "Shopping list") })
        content.addView(btn("Weekly review", false) {
            AlertDialog.Builder(this).setTitle("Your weekly review")
                .setMessage("$weekDone tasks completed in the last 7 days. ${pending.size} tasks remain open. You recorded $focusToday focus minutes today.")
                .setPositiveButton("Done", null).show()
        })
        content.addView(tv("APP USAGE", 11f, true, true).apply { setPadding(0, dp(20), 0, dp(6)) })
        if (hasUsageAccess()) {
            val usage = allApps.map { it to FeatureExtras.usageToday(this, it.pkg) }.filter { it.second > 0 }.sortedByDescending { it.second }.take(6)
            if (usage.isEmpty()) content.addView(tv("No usage data available yet.", 13f, muted = true))
            usage.forEach { (app, ms) -> content.addView(cardRow(tv(app.label, 14f, true).weighted(), tv("${ms / 3_600_000}h ${(ms / 60_000) % 60}m", 13f, muted = true))) }
        } else content.addView(btn("Allow Usage access to see screen time", false) { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) })
        content.addView(btn("⚡  Start Focus Mode", true) { focusDurationDialog() })
        content.addView(btn("Focus session duration & progression", false) { focusDurationDialog() })
    }

    // ---------------- Expense monitoring ----------------
    private fun expensePrefs() = getSharedPreferences("pm_expenses", MODE_PRIVATE)
    private fun expenseRows(): org.json.JSONArray = try { org.json.JSONArray(expensePrefs().getString("entries", "[]") ?: "[]") } catch (_: Exception) { org.json.JSONArray() }
    private fun saveExpenseRows(rows: org.json.JSONArray) { expensePrefs().edit().putString("entries", rows.toString()).apply() }

    private fun renderExpenses() {
        val palette = Look.p(this)
        content.addView(tv("MONEY & COMMITMENTS", 11f, true, true))
        content.addView(tv("Money", 30f, true))
        content.addView(tv("A clearer picture of where your money goes.", 14f, muted = true))
        val rows = expenseRows()
        val todayCal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val weekStartCal = (todayCal.clone() as Calendar).apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            if (timeInMillis > todayCal.timeInMillis) add(Calendar.DAY_OF_YEAR, -7)
        }
        val dayFmt = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val summaryData = PriorityLogic.summarizeExpenses(rows)
        val daily = summaryData.dailyTotals
        val weekly = summaryData.weeklyTotals
        val monthly = summaryData.monthlyTotals
        val categoryTotals = summaryData.categoryTotals
        val todayTotal = summaryData.todayTotal
        val weekTotal = summaryData.weekTotal
        val monthTotal = summaryData.monthTotal
        val monthCount = summaryData.monthCount

        // Modern compact summary with a strong monthly total and supporting period chips.
        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(16), dp(17), dp(16))
            background = rounded(palette.card, dp(20).toFloat())
        }
        summary.addView(tv("TOTAL SPENT THIS MONTH", 10f, true, true))
        summary.addView(tv("₹${money(monthTotal)}", 29f, true).apply { setPadding(0, dp(2), 0, dp(10)) })
        val metrics = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun metric(label: String, value: Double): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(9), dp(8), dp(9))
            background = rounded(palette.bg, dp(13).toFloat())
            addView(tv(label, 9f, true, true))
            addView(tv("₹${money(value)}", 14f, true))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
        }
        metrics.addView(metric("TODAY", todayTotal))
        metrics.addView(metric("THIS WEEK", weekTotal))
        metrics.addView(metric("ENTRIES", monthCount.toDouble()).apply {
            (getChildAt(1) as android.widget.TextView).text = monthCount.toString()
        })
        summary.addView(metrics)

        // Overall monthly budget bar if configured.
        val budgets = MoneySupport.budgets(this)
        budgets["MONTHLY_TOTAL"]?.let { limit ->
            val st = PriorityLogic.evaluateBudget("Overall", monthTotal, limit)
            val tint = when (st.state) {
                PriorityLogic.BudgetState.OVER -> palette.warn
                PriorityLogic.BudgetState.WARNING -> Color.parseColor("#E8B65C")
                else -> palette.accent
            }
            summary.addView(tv("Budget: ${st.percent}% of ₹${String.format(Locale.getDefault(), "%.0f", limit)}" + if (st.state == PriorityLogic.BudgetState.OVER) " · Over budget" else if (st.state == PriorityLogic.BudgetState.WARNING) " · Near limit" else "", 11f, true).apply {
                setTextColor(tint)
                setPadding(0, dp(10), 0, dp(4))
            })
            val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100; progress = st.percent.coerceIn(0, 100)
                progressTintList = ColorStateList.valueOf(tint)
                progressBackgroundTintList = ColorStateList.valueOf(Color.argb(45, 150, 150, 170))
            }
            summary.addView(bar, LinearLayout.LayoutParams(-1, dp(7)))
        }
        content.addView(summary)

        val expenseActions = listOf(
            ("+ Expense" to true) to { addExpenseDialog() },
            ("Budgets" to false) to { MoneySupport.manageBudgetsDialog(this) { render() } },
            ("Recurring" to false) to { MoneySupport.recurringBillsDialog(this) { render() } },
            ("Reminders" to false) to { showExpenseReminders() },
            ("Import" to false) to { showShareImportHelp() },
            ("Export CSV" to false) to { exportExpensesCsv() }
        )
        expenseActions.chunked(3).forEach { chunk ->
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
            }
            chunk.forEachIndexed { idx, (labelMeta, action) ->
                val (lbl, isPrimary) = labelMeta
                val tile = tv(lbl, 12f, true).apply {
                    gravity = android.view.Gravity.CENTER
                    setPadding(dp(6), dp(12), dp(6), dp(12))
                    background = if (isPrimary) rounded(palette.accent, dp(14).toFloat())
                    else roundedBordered(palette.card, dp(14).toFloat(), palette.border, dp(1))
                    setTextColor(if (isPrimary) palette.onAccent else palette.text)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { action() }
                }
                r.addView(tile, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                    if (idx > 0) marginStart = dp(6)
                })
            }
            content.addView(r)
        }
        content.addView(btn("Search all expenses", false) { MoneySupport.searchAllExpensesDialog(this) { render() } })

        // Per-category budget statuses
        val catBudgets = budgets.filterKeys { it != "MONTHLY_TOTAL" }
        if (catBudgets.isNotEmpty()) {
            content.addView(tv("CATEGORY BUDGETS", 11f, true, true).apply { setPadding(0, dp(16), 0, dp(6)) })
            val bCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(palette.card, dp(18).toFloat()); setPadding(dp(14), dp(12), dp(14), dp(12)) }
            catBudgets.forEach { (cat, limit) ->
                val spent = categoryTotals[cat] ?: 0.0
                val st = PriorityLogic.evaluateBudget(cat, spent, limit)
                val tint = when (st.state) {
                    PriorityLogic.BudgetState.OVER -> palette.warn
                    PriorityLogic.BudgetState.WARNING -> Color.parseColor("#E8B65C")
                    else -> palette.accent
                }
                val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                head.addView(tv(cat, 13f, true).weighted())
                head.addView(tv("₹${money(spent)} / ₹${String.format(Locale.getDefault(), "%.0f", limit)} (${st.percent}%)", 11f, true).apply { setTextColor(tint) })
                bCard.addView(head)
                val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 100; progress = st.percent.coerceIn(0, 100)
                    progressTintList = ColorStateList.valueOf(tint)
                    progressBackgroundTintList = ColorStateList.valueOf(Color.argb(45, 150, 150, 170))
                }
                bCard.addView(bar, LinearLayout.LayoutParams(-1, dp(6)).apply { setMargins(0, dp(4), 0, dp(9)) })
            }
            content.addView(bCard)
        }

        content.addView(tv("WHERE YOUR MONEY GOES", 11f, true, true).apply { setPadding(0, dp(17), 0, dp(7)) })
        val categoryCard = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(14)); background = rounded(palette.card, dp(18).toFloat()) }
        categoryCard.addView(ExpenseDonutView(categoryTotals).apply { layoutParams = LinearLayout.LayoutParams(dp(124), dp(124)) })
        val categoryList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12) } }
        val nonZeroKeys = categoryTotals.entries.filter { it.value > 0 }.map { it.key }
        if (categoryTotals.isEmpty()) categoryList.addView(tv("Add or import expenses to see your category breakdown.", 12f, muted = true))
        else categoryTotals.entries.sortedByDescending { it.value }.take(5).forEach { entry ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
            line.addView(tv("•", 16f, true).apply { setTextColor(expenseCategoryColor(nonZeroKeys.indexOf(entry.key).coerceAtLeast(0))) })
            line.addView(tv(entry.key, 11f).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f); setPadding(dp(5), dp(3), 0, dp(3)) })
            line.addView(tv("₹${money(entry.value)}", 10f, true))
            categoryList.addView(line)
        }
        categoryCard.addView(categoryList)
        content.addView(categoryCard)

        content.addView(tv("SPENDING COMPARISON", 11f, true, true).apply { setPadding(0, dp(19), 0, dp(7)) })
        content.addView(tv("Compare your spending across recent days, weeks and months.", 12f, muted = true).apply { setPadding(0, 0, 0, dp(8)) })

        val dailyLabels = mutableListOf<String>(); val dailyValues = mutableListOf<Double>()
        for (offset in 6 downTo 0) {
            val c = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            val key = dayFmt.format(c.time)
            dailyLabels.add(java.text.SimpleDateFormat("EE", Locale.getDefault()).format(c.time))
            dailyValues.add(daily[key] ?: 0.0)
        }
        addExpenseChart("Last 7 days", "Daily spending · ₹", dailyLabels, dailyValues)

        val weekLabels = mutableListOf<String>(); val weekValues = mutableListOf<Double>()
        for (offset in 3 downTo 0) {
            val c = (weekStartCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -7 * offset) }
            val key = dayFmt.format(c.time)
            weekLabels.add("W${4 - offset}")
            weekValues.add(weekly[key] ?: 0.0)
        }
        addExpenseChart("Last 4 weeks", "Weekly totals · ₹", weekLabels, weekValues)

        val monthLabels = mutableListOf<String>(); val monthValues = mutableListOf<Double>()
        val monthFmt = java.text.SimpleDateFormat("yyyy-MM", Locale.US)
        for (offset in 5 downTo 0) {
            val c = (todayCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, -offset) }
            val key = monthFmt.format(c.time)
            monthLabels.add(java.text.SimpleDateFormat("MMM", Locale.getDefault()).format(c.time))
            monthValues.add(monthly[key] ?: 0.0)
        }
        addExpenseChart("Last 6 months", "Monthly totals · ₹", monthLabels, monthValues)

        content.addView(tv("SMART SPENDING INSIGHTS", 11f, true, true).apply { setPadding(0, dp(18), 0, dp(7)) })
        val insights = expenseInsights(categoryTotals, monthTotal, todayTotal, weekTotal)
        val insightCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(15), dp(13), dp(15), dp(13)); background = rounded(palette.card, dp(17).toFloat()) }
        insights.forEach { insightCard.addView(tv("•  $it", 13f).apply { setPadding(0, dp(4), 0, dp(4)) }) }
        content.addView(insightCard)
        content.addView(tv("Insights are calculated privately on this phone from expenses you record or import. Suggestions are prompts for review, not financial advice.", 11f, muted = true).apply { setPadding(0, dp(8), 0, 0) })
        content.addView(tv("RECENT EXPENSES · TAP TO EDIT", 11f, true, true).apply { setPadding(0, dp(18), 0, dp(6)) })
        val filterCats = listOf("All", "Food", "Travel", "Bills", "Shopping", "Other")
        val chipStrip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, 0, dp(6)) }
        filterCats.forEachIndexed { idx, cat ->
            val key = if (cat == "All") "" else cat
            val active = expenseCatFilter.equals(key, ignoreCase = true)
            val chip = tv(cat, 11f, true).apply {
                setPadding(dp(12), dp(7), dp(12), dp(7))
                background = if (active) rounded(palette.accent, dp(16).toFloat())
                else roundedBordered(palette.card, dp(16).toFloat(), palette.border, dp(1))
                setTextColor(if (active) palette.onAccent else palette.sub)
                isClickable = true; isFocusable = true
                setOnClickListener { expenseCatFilter = key; render() }
            }
            chipStrip.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (idx > 0) marginStart = dp(6)
            })
        }
        content.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chipStrip)
        })
        if (rows.length() == 0) content.addView(tv("No expenses recorded yet. Your charts will fill in as you add or import transactions.", 13f, muted = true))
        var shownExpenses = 0
        for (i in rows.length() - 1 downTo 0) {
            if (shownExpenses >= 30) break
            val o = rows.optJSONObject(i) ?: continue
            val catName = o.optString("category", "Other")
            if (expenseCatFilter.isNotEmpty() && !catName.equals(expenseCatFilter, ignoreCase = true)) continue
            val title = o.optString("title", "Expense")
            val meta = listOf(catName, o.optString("date", "")).filter { it.isNotBlank() }.joinToString(" · ")
            val rowView = cardRow(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(tv(title, 14f, true)); addView(tv(meta, 11f, muted = true)) }.weighted(), tv("₹${money(o.optDouble("amount", 0.0))}", 14f, true))
            rowView.isClickable = true; rowView.isFocusable = true
            rowView.setOnClickListener { MoneySupport.editExpenseDialog(this, i) { render() } }
            content.addView(rowView)
            shownExpenses++
        }
        if (rows.length() > 0 && shownExpenses == 0) {
            content.addView(tv("No expenses in $expenseCatFilter.", 13f, muted = true).apply { setPadding(0, dp(6), 0, 0) })
        }
        content.addView(tv("Expense data stays on this device and is included in Priority Mode backups. Shared transaction text is only imported after your review.", 11f, muted = true).apply { setPadding(0, dp(14), 0, 0) })
    }

    private fun exportExpensesCsv() {
        try {
            csvExportLauncher.launch(
                Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/csv")
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .putExtra(Intent.EXTRA_TITLE, "priority-mode-expenses-${Store.today()}.csv")
            )
        } catch (_: Exception) {
            Toast.makeText(this, "No file picker available to save CSV", Toast.LENGTH_LONG).show()
        }
    }

    private fun addExpenseChart(title: String, subtitle: String, labels: List<String>, values: List<Double>) {
        val palette = Look.p(this)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(10))
            background = rounded(palette.card, dp(18).toFloat())
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(9) }
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        head.addView(tv(title, 15f, true).weighted())
        val total = values.sum()
        head.addView(tv("₹${money(total)}", 13f, true, true))
        card.addView(head)
        card.addView(tv(subtitle, 10f, muted = true).apply { setPadding(0, dp(2), 0, dp(4)) })
        card.addView(ExpenseBarsView(labels, values).apply { layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(112)) })
        val max = values.maxOrNull() ?: 0.0
        val peak = if (max > 0) labels[values.indexOf(max)] else "—"
        card.addView(tv(if (max > 0) "Highest: $peak · ₹${money(max)}" else "No spending recorded in this period yet", 10f, muted = true).apply { setPadding(0, dp(3), 0, 0) })
        content.addView(card)
    }

    private fun expenseCategoryColor(index: Int): Int = when (index % 6) {
        0 -> Color.parseColor("#9B68FF"); 1 -> Color.parseColor("#50C7B0"); 2 -> Color.parseColor("#E8B65C")
        3 -> Color.parseColor("#F08B83"); 4 -> Color.parseColor("#62A9F5"); else -> Color.parseColor("#C58BCF")
    }

    private inner class ExpenseDonutView(private val categories: Map<String, Double>) : View(this@MainActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val entries = categories.entries.filter { it.value > 0 }
            val total = entries.sumOf { it.value }
            val bounds = android.graphics.RectF(dp(12).toFloat(), dp(12).toFloat(), width - dp(12).toFloat(), height - dp(12).toFloat())
            if (total <= 0.0) {
                paint.color = Color.argb(55, 180, 180, 180); paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(15).toFloat(); canvas.drawArc(bounds, 0f, 360f, false, paint); paint.style = Paint.Style.FILL
            } else {
                var start = -90f
                entries.forEachIndexed { index, entry ->
                    val sweep = (entry.value / total * 360.0).toFloat()
                    paint.color = expenseCategoryColor(index); paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(15).toFloat(); paint.strokeCap = Paint.Cap.BUTT
                    val drawSweep = if (entries.size == 1) sweep else (sweep - 2f).coerceAtLeast(0.5f)
                    canvas.drawArc(bounds, start, drawSweep, false, paint); start += sweep
                }
                paint.style = Paint.Style.FILL
            }
            paint.color = Look.p(context).text; paint.textAlign = Paint.Align.CENTER; paint.textSize = dp(13).toFloat(); paint.typeface = Typeface.DEFAULT_BOLD
            canvas.drawText(if (total > 0) "${entries.size}" else "—", width / 2f, height / 2f + dp(2).toFloat(), paint)
            if (total > 0) {
                paint.color = Look.p(context).sub; paint.textSize = dp(8).toFloat(); paint.typeface = Typeface.DEFAULT
                canvas.drawText("categories", width / 2f, height / 2f + dp(13).toFloat(), paint)
            }
        }
    }

    private inner class ExpenseBarsView(private val labels: List<String>, private val values: List<Double>) : View(this@MainActivity) {
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = dp(10).toFloat(); typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL) }
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = dp(1).toFloat() }
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(112))
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val p = Look.p(context)
            val left = dp(5).toFloat(); val right = width - dp(5).toFloat()
            val top = dp(8).toFloat(); val bottom = height - dp(25).toFloat()
            val max = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
            gridPaint.color = Color.argb(35, 180, 180, 180)
            for (line in 0..2) {
                val y = top + (bottom - top) * line / 2f
                canvas.drawLine(left, y, right, y, gridPaint)
            }
            val count = labels.size.coerceAtLeast(1)
            val slot = (right - left) / count
            val barW = (slot * 0.48f).coerceAtLeast(dp(8).toFloat())
            labels.forEachIndexed { index, label ->
                val value = values.getOrElse(index) { 0.0 }.coerceAtLeast(0.0)
                val barH = ((bottom - top - dp(2)) * (value / max)).toFloat()
                val x = left + slot * index + (slot - barW) / 2f
                barPaint.color = if (value > 0) p.accent else Color.argb(55, p.sub shr 16 and 255, p.sub shr 8 and 255, p.sub and 255)
                val y = bottom - barH
                canvas.drawRoundRect(x, y, x + barW, bottom, dp(5).toFloat(), dp(5).toFloat(), barPaint)
                textPaint.color = p.sub
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(label.take(5), x + barW / 2f, height - dp(6).toFloat(), textPaint)
            }
        }
    }

    private fun money(v: Double) = String.format(Locale.getDefault(), "%.2f", v)

    /** On-device spending analysis; no transaction data is sent to a server. */
    private fun expenseInsights(categories: Map<String, Double>, month: Double, today: Double, week: Double): List<String> {
        val out = mutableListOf<String>()
        if (today > 0) out.add("You have recorded ₹${money(today)} today. Check whether any purchase was unplanned.")
        if (week > 0) out.add("This week's recorded spend is ₹${money(week)}. Compare it with your weekly budget.")
        val flexible = listOf("Shopping", "Food", "Entertainment", "Subscriptions", "Other")
        val top = categories.filterKeys { k -> flexible.any { it.equals(k, true) } }.maxByOrNull { it.value }
        if (top != null && top.value > 0) {
            val share = if (month > 0) top.value / month * 100 else 0.0
            out.add("${top.key} is your largest potentially flexible category at ₹${money(top.value)} (${share.toInt()}% of this month's recorded spend). Review repeat or non-essential purchases.")
        }
        val food = categories.filterKeys { it.equals("Food", true) }.values.sum()
        val shopping = categories.filterKeys { it.equals("Shopping", true) }.values.sum()
        if (food > 0) out.add("To reduce food spending, consider planning meals and setting a weekly eating-out limit.")
        if (shopping > 0) out.add("Before the next shopping purchase, try a 24-hour waiting rule for non-urgent items.")
        if (out.isEmpty()) out.add("Add a few expenses to unlock daily, weekly and monthly spending insights and suggestions.")
        out.add("Avoidable does not mean unnecessary: review each suggestion and decide what matters to you.")
        return out.distinct().take(5)
    }

    private fun showShareImportHelp() {
        AlertDialog.Builder(this).setTitle("Import a transaction")
            .setMessage("Open your bank, UPI or payment app, choose a transaction or receipt, tap Share, then select Priority Mode. You can also share a transaction SMS as text. Priority Mode does not read your inbox; you review every imported entry before saving.")
            .setPositiveButton("OK", null).show()
    }

    private fun handleIncomingExpenseShare() {
        val incoming = intent ?: return
        if (incoming.action != Intent.ACTION_SEND || incoming.type != "text/plain") return
        val shared = incoming.getStringExtra(Intent.EXTRA_TEXT).orEmpty().take(8000)
        // Clear the consumed share intent so returning to the launcher cannot import it twice.
        setIntent(Intent(this, MainActivity::class.java))
        if (shared.isBlank()) { Toast.makeText(this, "No transaction text was shared", Toast.LENGTH_LONG).show(); return }
        handler.post { showSharedExpenseReview(shared) }
    }

    private fun showSharedExpenseReview(shared: String) {
        val parsed = PriorityLogic.parseSharedExpense(shared, MoneySupport.learnedCategories(this), Store.today())
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val title = EditText(this).apply { hint = "Merchant or description"; setText(parsed.title) }
        val amountField = EditText(this).apply {
            hint = "Amount in ₹"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            if (parsed.amount != null && parsed.amount > 0) setText(money(parsed.amount))
        }
        val dateField = EditText(this).apply { hint = "YYYY-MM-DD"; setText(parsed.dateIso) }
        val catIdx = MoneySupport.CATEGORIES.indexOf(parsed.category).coerceAtLeast(0)
        val category = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, MoneySupport.CATEGORIES)
            setSelection(catIdx)
        }
        box.addView(tv("Review the shared text and correct any details before saving.", 12f, muted = true))
        if (parsed.reference.isNotBlank()) box.addView(tv("Detected Ref: ${parsed.reference}", 11f, muted = true))
        box.addView(title); box.addView(amountField); box.addView(dateField); box.addView(category)
        AlertDialog.Builder(this).setTitle("Review shared transaction").setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Save expense") { _, _ ->
                val value = amountField.text.toString().replace(",", "").toDoubleOrNull()
                val titleStr = title.text.toString().trim()
                val dateStr = dateField.text.toString().trim().takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) } ?: Store.today()
                if (titleStr.isBlank() || value == null || value <= 0.0) {
                    Toast.makeText(this, "Enter a description and valid amount", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val catStr = category.selectedItem.toString()
                val rows = expenseRows(); val id = System.currentTimeMillis()
                rows.put(
                    org.json.JSONObject()
                        .put("id", id).put("title", titleStr).put("amount", value)
                        .put("category", catStr).put("note", "Imported from Android Share")
                        .put("date", dateStr).put("reminderAt", 0L).put("source", "share")
                        .put("reference", parsed.reference)
                )
                saveExpenseRows(rows)
                MoneySupport.learnCategory(this, titleStr, catStr)
                selectedTab = "expenses"; render()
                Toast.makeText(this, "Expense imported", Toast.LENGTH_SHORT).show()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun addExpenseDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val title = EditText(this).apply { hint = "Description (e.g. groceries, fuel, rent)" }
        val amount = EditText(this).apply { hint = "Amount in ₹"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL }
        val category = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, MoneySupport.CATEGORIES) }
        val dateField = EditText(this).apply { hint = "YYYY-MM-DD"; setText(Store.today()) }
        val note = EditText(this).apply { hint = "Notes (optional)" }
        val reminder = CheckBox(this).apply { text = "Remind me about a payment" }
        box.addView(title); box.addView(amount); box.addView(category); box.addView(dateField); box.addView(note); box.addView(reminder)
        AlertDialog.Builder(this).setTitle("Record expense").setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Save") { _, _ ->
                val value = amount.text.toString().replace(",", "").toDoubleOrNull()
                val titleStr = title.text.toString().trim()
                val dateStr = dateField.text.toString().trim().takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) } ?: Store.today()
                if (titleStr.isBlank() || value == null || value <= 0.0) {
                    Toast.makeText(this, "Enter a description and valid amount", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val catStr = category.selectedItem.toString()
                val rows = expenseRows(); val id = System.currentTimeMillis()
                val obj = org.json.JSONObject().put("id", id).put("title", titleStr).put("amount", value)
                    .put("category", catStr).put("note", note.text.toString().trim())
                    .put("date", dateStr).put("reminderAt", 0L).put("source", "manual")
                rows.put(obj); saveExpenseRows(rows)
                MoneySupport.learnCategory(this, titleStr, catStr)
                if (reminder.isChecked) scheduleExpenseReminder(id, obj.optString("title"), "Set a reminder time for this payment")
                render()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun scheduleExpenseReminder(id: Long, title: String, prompt: String) {
        val now = Calendar.getInstance()
        DatePickerDialog(this, { _, y, m, d ->
            val date = Calendar.getInstance().apply { set(y, m, d, 9, 0, 0); set(Calendar.MILLISECOND, 0) }
            TimePickerDialog(this, { _, h, min ->
                date.set(Calendar.HOUR_OF_DAY, h); date.set(Calendar.MINUTE, min); val at = date.timeInMillis
                if (at <= System.currentTimeMillis()) { Toast.makeText(this, "Choose a future reminder time", Toast.LENGTH_LONG).show(); return@TimePickerDialog }
                val intent = Intent(this, ExpenseReminderReceiver::class.java).putExtra("id", id).putExtra("title", title)
                val pi = android.app.PendingIntent.getBroadcast(this, (id % 1_000_000_000L).toInt(), intent, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
                val am = getSystemService(android.app.AlarmManager::class.java)
                if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pi) else am.set(android.app.AlarmManager.RTC_WAKEUP, at, pi)
                val rows = expenseRows(); for (i in 0 until rows.length()) { val o = rows.optJSONObject(i) ?: continue; if (o.optLong("id") == id) o.put("reminderAt", at) }; saveExpenseRows(rows)
                Toast.makeText(this, "Payment reminder scheduled", Toast.LENGTH_SHORT).show(); render()
            }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), false).show()
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun showExpenseReminders() {
        val rows = expenseRows(); val items = mutableListOf<String>(); val ids = mutableListOf<Long>()
        for (i in 0 until rows.length()) { val o = rows.optJSONObject(i) ?: continue; val at = o.optLong("reminderAt", 0L); if (at > 0) { items.add(o.optString("title") + " · " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(at))); ids.add(o.optLong("id")) } }
        if (items.isEmpty()) { AlertDialog.Builder(this).setTitle("Payment reminders").setMessage("No one-off payment reminders scheduled. Use Recurring bills for monthly EMIs or rent.").setPositiveButton("OK", null).show(); return }
        AlertDialog.Builder(this).setTitle("Payment reminders").setItems(items.toTypedArray()) { _, which ->
            val id = ids[which]; val o = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }.firstOrNull { it.optLong("id") == id } ?: return@setItems
            AlertDialog.Builder(this).setTitle(o.optString("title")).setItems(arrayOf("Reschedule", "Cancel reminder")) { _, choice ->
                if (choice == 0) scheduleExpenseReminder(id, o.optString("title"), "")
                else { MoneySupport.cancelExpenseReminder(this, id); o.put("reminderAt", 0L); saveExpenseRows(rows); render() }
            }.show()
        }.setPositiveButton("Done", null).show()
    }

    private fun editProductivityGoals(){
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(22),dp(8),dp(22),0)}
        val tasks=EditText(this).apply{hint="Completed tasks per day";inputType=InputType.TYPE_CLASS_NUMBER;setText(V2Store.int(this@MainActivity,"goal_daily_tasks",3).toString())}
        val focus=EditText(this).apply{hint="Focus minutes per day";inputType=InputType.TYPE_CLASS_NUMBER;setText(V2Store.int(this@MainActivity,"goal_daily_focus",25).toString())}
        box.addView(tasks);box.addView(focus)
        AlertDialog.Builder(this).setTitle("Daily goals").setMessage("Set realistic targets. Your score is a private on-device indicator, not a measure of personal worth.").setView(box)
            .setPositiveButton("Save"){_,_->V2Store.putInt(this,"goal_daily_tasks",(tasks.text.toString().toIntOrNull()?:3).coerceIn(1,100));V2Store.putInt(this,"goal_daily_focus",(focus.text.toString().toIntOrNull()?:25).coerceIn(1,1440));render()}
            .setNegativeButton("Cancel",null).show()
    }

    private fun manageHabits(){
        val habits=V2Store.habits(this);val done=V2Store.map(this,"habit_done");val today=Store.today()
        fun streak(history:String):Int { val set=history.split(',').filter{it.isNotBlank()}.toSet();val c=Calendar.getInstance();if(Store.dayStr(c) !in set)c.add(Calendar.DAY_OF_YEAR,-1);var n=0;while(Store.dayStr(c) in set){n++;c.add(Calendar.DAY_OF_YEAR,-1)};return n }
        val labels=habits.map{h->val dates=done[h].orEmpty();(if(today in dates.split(','))"✓ " else "○ ")+h+"  ·  "+streak(dates)+" day streak"}.toTypedArray()
        AlertDialog.Builder(this).setTitle("Daily habits").setItems(labels){_,i->
            val h=habits[i];val dates=done[h].orEmpty().split(',').filter{it.isNotBlank()}.toMutableSet();if(today in dates)dates.remove(today) else dates.add(today);if(dates.isEmpty())done.remove(h) else done[h]=dates.joinToString(",");V2Store.saveMap(this,"habit_done",done);manageHabits()
        }.setPositiveButton("＋ Add habit"){_,_->askText("New habit","Habit name"){habits.add(it);V2Store.saveList(this,"habits",habits);manageHabits()}}.setNeutralButton("Remove habit"){_,_->AlertDialog.Builder(this).setItems(habits.toTypedArray()){_,i->habits.removeAt(i);V2Store.saveList(this,"habits",habits);manageHabits()}.show()}.setNegativeButton("Close",null).show()
    }

    /**
     * Manages simple on-device lists (quick notes, shopping items, and habits).
     * Values are stored through V2Store so existing V1 task data remains untouched.
     */
    private fun manageList(key: String, title: String) {
        fun showList() {
            val current = V2Store.list(this, key)
            val labels = current.map { "• $it" } + "＋ Add item"
            AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(labels.toTypedArray()) { _, index ->
                    if (index == current.size) {
                        askText("Add to $title", "Enter item") { value ->
                            val updated = V2Store.list(this, key)
                            updated.add(value)
                            V2Store.saveList(this, key, updated)
                            showList()
                        }
                    } else {
                        val selected = current[index]
                        AlertDialog.Builder(this)
                            .setTitle(selected)
                            .setItems(arrayOf("Edit", "Delete")) { _, action ->
                                if (action == 0) {
                                    askText("Edit item", selected) { value ->
                                        val updated = V2Store.list(this, key)
                                        val position = updated.indexOf(selected)
                                        if (position >= 0) updated[position] = value
                                        V2Store.saveList(this, key, updated)
                                        showList()
                                    }
                                } else {
                                    AlertDialog.Builder(this)
                                        .setMessage("Delete this item?")
                                        .setPositiveButton("Delete") { _, _ ->
                                            val updated = V2Store.list(this, key)
                                            updated.remove(selected)
                                            V2Store.saveList(this, key, updated)
                                            showList()
                                        }
                                        .setNegativeButton("Cancel", null)
                                        .show()
                                }
                            }
                            .setNegativeButton("Close", null)
                            .show()
                    }
                }
                .setPositiveButton("＋ Add") { _, _ ->
                    askText("Add to $title", "Enter item") { value ->
                        val updated = V2Store.list(this, key)
                        updated.add(value)
                        V2Store.saveList(this, key, updated)
                        showList()
                    }
                }
                .setNegativeButton("Done", null)
                .show()
        }

        showList()
    }

    private fun personalToolsDialog(){AlertDialog.Builder(this).setTitle("Personal tools").setItems(arrayOf("Habits","Notes","Shopping list")){_,i->if(i==0)manageHabits() else manageList(arrayOf("habits","notes","shopping")[i],arrayOf("Habits","Notes","Shopping list")[i])}.show()}

    private fun projectsDialog(){val l=V2Store.projects(this);AlertDialog.Builder(this).setTitle("Projects").setItems((l.map{"▤ $it"}+"＋ Add project").toTypedArray()){_,i->if(i==l.size)askText("New project","Project name"){l.add(it);V2Store.saveList(this,"projects",l);render()}else AlertDialog.Builder(this).setItems(arrayOf("Rename","Delete")){_,a->if(a==0)askText("Rename project",l[i]){l[i]=it;V2Store.saveList(this,"projects",l);render()}else{l.removeAt(i);V2Store.saveList(this,"projects",l);render()}}.show()}.setNegativeButton("Close",null).show()}
    private fun waitingDialog(){val l=V2Store.waiting(this);AlertDialog.Builder(this).setTitle("Waiting for follow-up").setItems((l.map{"↗ $it"}+"＋ Add follow-up").toTypedArray()){_,i->if(i==l.size)askText("Waiting for","Person / item · follow-up date"){l.add(it);V2Store.saveList(this,"waiting",l);render()}else AlertDialog.Builder(this).setMessage(l[i]).setPositiveButton("Mark received"){_,_->l.removeAt(i);V2Store.saveList(this,"waiting",l);render()}.setNegativeButton("Keep",null).show()}.setNegativeButton("Close",null).show()}
    private fun sharePlan(){val tasks=Store.tasks(this).filter{!it.done && it.deletedAt==0L};val body="Priority Mode — ${Store.today()}\n"+tasks.joinToString("\n"){ "• ${it.title}"+(if(it.due>0)" · "+DateFormat.format("h:mm a",it.due) else "") };startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,body),"Share today's plan"))}

    private fun isPriorityHomeRoleHeld(): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            val rm = getSystemService(RoleManager::class.java) ?: return false
            return rm.isRoleAvailable(RoleManager.ROLE_HOME) && rm.isRoleHeld(RoleManager.ROLE_HOME)
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == packageName
    }

    private fun launcherModeDialog() {
        val held = isPriorityHomeRoleHeld()
        if (held) {
            AlertDialog.Builder(this)
                .setTitle("Priority Mode · Launcher control")
                .setMessage("Priority Mode is currently your phone's Home screen. Continue using Priority Mode or exit and choose your phone's normal Home app.")
                .setPositiveButton("Continue") { _, _ -> showActivationChecklist() }
                .setNeutralButton("Exit Priority Mode") { _, _ ->
                    Store.setBool(this, "activation_in_progress", false)
                    Store.setBool(this, "activation_setting_open", false)
                    openHomeAppSettings()
                }
                .setNegativeButton("Close", null)
                .show()
        } else {
            AlertDialog.Builder(this)
                .setTitle("Priority Mode · Launcher control")
                .setMessage("Set up Priority Mode as your Home screen, choose your apps, or review power settings.")
                .setPositiveButton("Continue") { _, _ -> beginPriorityModeActivation() }
                .setNeutralButton("Choose apps") { _, _ -> chooseAppsDialog() }
                .setNegativeButton("Close", null)
                .show()
        }
    }

    private fun beginPriorityModeActivation() {
        Store.setBool(this, "activation_in_progress", true)
        if (Store.apps(this).isEmpty()) {
            AlertDialog.Builder(this).setTitle("Choose your essentials first")
                .setMessage("Priority Mode will not display every installed app. Select only the communication, work, finance, navigation and productivity apps you actually need.")
                .setPositiveButton("Choose apps") { _, _ -> chooseAppsDialog { continuePriorityModeActivation() } }
                .setNegativeButton("Cancel", null).show()
        } else continuePriorityModeActivation()
    }

    private fun continuePriorityModeActivation() {
        if (!Store.bool(this, "activation_in_progress", false)) return
        if (Store.apps(this).isEmpty()) {
            Store.setBool(this, "activation_in_progress", false)
            Toast.makeText(this, "Select at least one essential app before activating Priority Mode", Toast.LENGTH_LONG).show()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !Store.bool(this, "skip_notifications", false)) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 5101)
            return
        }
        if (Build.VERSION.SDK_INT >= 31) {
            val alarmManager = getSystemService(android.app.AlarmManager::class.java)
            if (alarmManager != null && !alarmManager.canScheduleExactAlarms() && !Store.bool(this, "skip_exact_alarm", false)) {
                showPermissionStep("Exact alarms", "Allow exact alarms so task reminders and scheduled prompts can fire on time.", Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                return
            }
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val nm = getSystemService(android.app.NotificationManager::class.java)
            if (nm != null && !nm.canUseFullScreenIntent() && !Store.bool(this, "skip_full_screen", false)) {
                showPermissionStep("Bedtime full-screen prompts", "Allow full-screen notifications so the bedtime planning prompt can appear prominently when Android permits it.", Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
                return
            }
        }
        val pm = getSystemService(POWER_SERVICE) as? PowerManager
        if (Build.VERSION.SDK_INT >= 23 && pm != null && !pm.isIgnoringBatteryOptimizations(packageName) && !Store.bool(this, "battery_optimisation_skipped", false)) {
            showPermissionStep("Background reliability", "For dependable scheduled reminders and bedtime monitoring, review battery optimisation for Priority Mode. You can skip this; some phones may still restrict background work.", Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            return
        }
        if (!isPriorityHomeRoleHeld()) {
            // Do not put another in-app confirmation in front of the Android
            // Home-app chooser. The user has already explicitly tapped Enter.
            requestPriorityHomeRole()
            return
        }
        finishPriorityModeActivation()
    }

    private fun showPermissionStep(title: String, message: String, intent: Intent) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton("Open permission") { _, _ ->
                Store.setBool(this, "activation_setting_open", true)
                try { startActivity(intent) } catch (_: Exception) {
                    Store.setBool(this, "activation_setting_open", false)
                    Toast.makeText(this, "This setting is not available on this device", Toast.LENGTH_LONG).show()
                }
            }
            .setNeutralButton("Continue without it") { _, _ ->
                when (title) {
                    "Exact alarms" -> Store.setBool(this, "skip_exact_alarm", true)
                    "Bedtime full-screen prompts" -> Store.setBool(this, "skip_full_screen", true)
                    "Background reliability" -> Store.setBool(this, "battery_optimisation_skipped", true)
                    "Notifications" -> Store.setBool(this, "skip_notifications", true)
                }
                if (Store.bool(this, "activation_in_progress", false)) continuePriorityModeActivation()
                else Toast.makeText(this, "You can finish setup later from Launcher control", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Cancel") { _, _ -> Store.setBool(this, "activation_in_progress", false) }
            .show()
    }

    private fun finishPriorityModeActivation() {
        Store.setBool(this, "activation_in_progress", false)
        Store.setBool(this, "launcher_activated", true)
        Store.setBool(this, "saver", true)
        Toast.makeText(this, "Priority Mode is now your Home launcher", Toast.LENGTH_LONG).show()
        render()
    }

    private fun showActivationChecklist() {
        val alarmOk = Build.VERSION.SDK_INT < 31 || (getSystemService(android.app.AlarmManager::class.java)?.canScheduleExactAlarms() == true)
        val fullScreenOk = Build.VERSION.SDK_INT < 34 || (getSystemService(android.app.NotificationManager::class.java)?.canUseFullScreenIntent() == true)
        val notificationOk = Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val homeOk = isPriorityHomeRoleHeld()
        val message = "Home launcher: ${if (homeOk) "Ready" else "Not selected"}\nNotifications: ${if (notificationOk) "Allowed" else "Needs permission"}\nExact alarms: ${if (alarmOk) "Allowed" else "Needs permission"}\nBedtime full-screen: ${if (fullScreenOk) "Allowed" else "Needs permission"}\n\nBattery Saver itself is controlled by Android. Priority Mode can open its settings but cannot silently switch the system feature on or off."
        AlertDialog.Builder(this).setTitle("Priority Mode setup status").setMessage(message)
            .setPositiveButton("Continue / fix permissions") { _, _ -> beginPriorityModeActivation() }
            .setNeutralButton("Battery Saver settings") { _, _ -> openBatterySaverSettings() }
            .setNegativeButton("Close", null).show()
    }

    private fun requestPriorityHomeRole() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val rm = getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    // Track the round-trip so the app can verify the user's choice.
                    Store.setBool(this, "home_role_request_open", true)
                    homeRoleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                    return
                }
            } catch (e: Exception) {
                android.util.Log.w("PriorityMode", "Home role request unavailable; opening Home settings", e)
            }
        }
        // Android versions / OEM builds without the Home role picker use their
        // default-launcher settings page instead.
        Store.setBool(this, "activation_setting_open", true)
        openHomeAppSettings()
    }

    private fun openHomeAppSettings() {
        val intents = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) try { startActivity(intent); return } catch (_: Exception) { }
        Store.setBool(this, "activation_setting_open", false)
        Toast.makeText(this, "Open Android Settings → Apps → Default apps → Home app, then select Priority Mode.", Toast.LENGTH_LONG).show()
    }

    private fun openBatterySaverSettings() {
        try { startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }
        catch (_: Exception) { try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) { } }
    }

    private fun openDndSettings() {
        try { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
        catch (_: Exception) { try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) { } }
    }

    private fun toggleInternalPowerSaving() {
        val enabled = !Store.bool(this, "saver", false)
        Store.setBool(this, "saver", enabled)
        Toast.makeText(this, if (enabled) "Priority Mode power-saving appearance enabled" else "Power-saving appearance disabled", Toast.LENGTH_SHORT).show()
        recreate()
    }

    private fun sectionCard(title: String, subtitle: String, metric: String, progress: Int): View {
        val p = Look.p(this)
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(p.card, dp(20).toFloat()); setPadding(dp(16),dp(14),dp(16),dp(14)); layoutParams = LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(10) } }
        val row = LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=android.view.Gravity.CENTER_VERTICAL }
        row.addView(LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; addView(tv(title,10f,true,true)); addView(tv(subtitle,16f,true).apply { setPadding(0,dp(4),0,0) } ) }.apply { layoutParams=LinearLayout.LayoutParams(0,-2,1f) })
        row.addView(tv(metric,23f,true).apply { setTextColor(p.accent) }); card.addView(row)
        val bar = android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply { max=100; this.progress=progress; progressTintList=ColorStateList.valueOf(p.accent); progressBackgroundTintList=ColorStateList.valueOf(Color.argb(45,150,150,170)); layoutParams=LinearLayout.LayoutParams(-1,dp(7)).apply { topMargin=dp(12) } }
        card.addView(bar); return card
    }

    private fun metricCard(label: String, value: String, tint: Int = Look.p(this).accent): View {
        val p=Look.p(this)
        return LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; gravity=android.view.Gravity.CENTER_VERTICAL; background=rounded(Color.rgb(24,24,29),dp(15).toFloat()); setPadding(dp(11),dp(10),dp(8),dp(10)); addView(tv(label.uppercase(Locale.getDefault()),9f,true, true)); addView(tv(value,19f,true).apply { setTextColor(tint); setPadding(0,dp(3),0,0) }) }
    }

    private fun addSectionTitle(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
        val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=android.view.Gravity.CENTER_VERTICAL; setPadding(dp(2),dp(13),dp(2),dp(6)) }
        row.addView(tv(title,14f,true).apply { layoutParams=LinearLayout.LayoutParams(0,-2,1f) })
        if(action!=null && onAction!=null) row.addView(tv(action,11f,true).apply { setTextColor(Look.p(this@MainActivity).accent); setOnClickListener { onAction() } })
        content.addView(row)
    }

    private fun renderReferenceLauncherHome(date: String, greeting: String) {
        val pal = Look.p(this)
        val tasks = Store.tasks(this).filter { it.deletedAt == 0L }
        val pending = tasks.filter { !it.done }
        val today = Store.today()
        val todayTasks = pending.filter { it.planDay == today || (it.due > 0L && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.due }) == today) }
        val completedToday = tasks.count { it.done && it.doneAt > 0L && Store.dayStr(Calendar.getInstance().apply { timeInMillis = it.doneAt }) == today }
        val totalToday = todayTasks.size + completedToday
        val progress = if (totalToday == 0) 0 else completedToday * 100 / totalToday
        val focusActive = FocusSupport.isActive(this)
        val now = System.currentTimeMillis()
        val dueToday = todayTasks.sortedWith(compareBy<Task> { if (it.due > 0L) it.due else Long.MAX_VALUE }.thenByDescending { it.priority })
        val first = pending.count { it.priority >= 2 }
        val second = pending.count { it.priority == 1 }
        val third = pending.count { it.priority <= 0 }
        val ink = Color.rgb(12, 22, 40)
        val lime = Color.rgb(205, 242, 151)
        val cyan = Color.rgb(42, 199, 224)
        val lilac = Color.rgb(221, 199, 235)

        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(dp(2), dp(2), dp(2), dp(10)) }
        val identity = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        identity.addView(tv("$greeting · ${DateFormat.format("EEE, d MMM", now)}", 12f, muted = true))
        identity.addView(tv("Your day, in control", 23f, true))
        head.addView(identity)
        val curMode = V2Store.text(this, "focus_mode", "Normal")
        head.addView(statusBadge(curMode, curMode != "Normal").apply {
            isClickable = true
            setOnClickListener { focusModesDialog() }
        })
        content.addView(head)

        // Live inline Focus banner whenever a session is active — no popup needed!
        if (focusActive) {
            val fTask = FocusSupport.activeTaskTitle(this)
            val banner = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                background = roundedBordered(pal.surface2, dp(16).toFloat(), pal.accent, dp(1))
                setPadding(dp(14), dp(10), dp(10), dp(10))
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
                isClickable = true
                setOnClickListener { selectedTab = "focus"; focusSubTab = 0; render() }
            }
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
            val r = FocusSupport.remainingSeconds(this)
            val timerTv = tv("${r / 60}:${(r % 60).toString().padStart(2, '0')} focusing", 16f, true).apply { setTextColor(pal.accent) }
            liveHomeTimerView = timerTv
            info.addView(timerTv)
            if (fTask.isNotBlank()) info.addView(tv(fTask, 11f, muted = true).apply { maxLines = 1 })
            banner.addView(info)
            banner.addView(btn("+5m") { FocusSupport.extendSession(this, 5); render() })
            banner.addView(iconBtn(R.drawable.ic_action_stop, pal.warn, "Stop focus", 18) {
                FocusSupport.stopSession(this)
                PriorityWidgetProvider.refresh(this)
                render()
            })
            content.addView(banner)
            scheduleInlineFocusTicker()
        } else {
            liveHomeTimerView = null
        }

        // Inline 1-tap Quick-Add bar right on Home.
        val quickWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            background = roundedBordered(pal.card, dp(16).toFloat(), pal.border, dp(1))
            setPadding(dp(12), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        }
        val quickInput = EditText(this).apply {
            hint = "Quick add: Call Raj 5pm !high 15m"
            setTextColor(pal.text)
            setHintTextColor(pal.sub)
            background = null
            textSize = 14f
            setSingleLine()
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            setPadding(dp(4), dp(8), dp(6), dp(8))
        }
        val submitQuick: () -> Unit = {
            val raw = quickInput.text.toString().trim()
            if (raw.isNotEmpty()) {
                quickInput.setText("")
                createQuickTaskFromText(raw)
            }
        }
        quickInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { submitQuick(); true } else false
        }
        quickWrap.addView(quickInput, LinearLayout.LayoutParams(0, -2, 1f))
        quickWrap.addView(btn("Add", primary = true) { submitQuick() })
        content.addView(quickWrap)

        // Priority overview: three crisp, actionable tiers.
        val priorityWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBordered(pal.card, dp(20).toFloat(), pal.border, dp(1))
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        val pHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        pHead.addView(tv("YOUR PRIORITIES", 10.5f, true, true).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        pHead.addView(tv("$progress% today", 12f, true).apply { setTextColor(pal.accent) })
        priorityWrap.addView(pHead)
        val pBar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; this.progress = progress
            progressTintList = ColorStateList.valueOf(pal.accent)
            progressBackgroundTintList = ColorStateList.valueOf(pal.border)
        }
        priorityWrap.addView(pBar, LinearLayout.LayoutParams(-1, dp(5)).apply { setMargins(0, dp(6), 0, dp(12)) })

        val priorityRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(Triple("FIRST", first, lime), Triple("SECOND", second, cyan), Triple("THIRD", third, lilac)).forEachIndexed { i, item ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(item.third, dp(14).toFloat())
                setPadding(dp(11), dp(10), dp(8), dp(10))
                isClickable = true; isFocusable = true
                setOnClickListener {
                    selectedTab = "planner"; planSubTab = 0
                    filterCat = when (i) { 0 -> "__High__"; 1 -> "__Medium__"; else -> "__Low__" }
                    render()
                }
            }
            card.addView(tv(item.first, 9.5f, true).apply { setTextColor(ink) })
            card.addView(tv(item.second.toString(), 25f, true).apply { setTextColor(ink); setPadding(0, dp(1), 0, 0) })
            card.addView(tv(if (i == 0) "Critical" else if (i == 1) "Important" else "Later", 10f).apply { setTextColor(ink) })
            priorityRow.addView(card, LinearLayout.LayoutParams(0, dp(84), 1f).apply { setMargins(if (i == 0) 0 else dp(4), 0, if (i == 2) 0 else dp(4), 0) })
        }
        priorityWrap.addView(priorityRow)
        content.addView(priorityWrap)

        // Today's tasks with 1-tap complete & 1-tap Focus right on each row.
        val section = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(0, dp(16), 0, dp(7)) }
        section.addView(tv("TODAY'S TASKS · ${dueToday.size}", 11.5f, true, true).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        section.addView(tv("Plan all  ›", 12f, true).apply {
            setTextColor(pal.accent)
            setOnClickListener { selectedTab = "planner"; planSubTab = 0; filterCat = "__Today__"; render() }
        })
        content.addView(section)

        if (dueToday.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER
                background = roundedBordered(pal.card, dp(16).toFloat(), pal.border, dp(1))
                setPadding(dp(16), dp(18), dp(16), dp(18))
            }
            empty.addView(tv("You're clear for now", 16f, true))
            empty.addView(tv("Use the Quick Add bar above or tap + to plan your day.", 12f, muted = true).apply { setPadding(0, dp(4), 0, 0) })
            content.addView(empty)
        } else {
            dueToday.take(5).forEach { task ->
                val accent = Color.parseColor(PriorityLogic.priorityColorHex(task.priority))
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    background = roundedBordered(pal.card, dp(15).toFloat(), pal.border, dp(1))
                    setPadding(dp(8), dp(6), dp(4), dp(6))
                    isClickable = true; isFocusable = true
                    setOnClickListener { taskDialog(task) }
                }
                val stripe = View(this).apply { background = rounded(accent, dp(3).toFloat()) }
                row.addView(stripe, LinearLayout.LayoutParams(dp(4), dp(38)).apply { rightMargin = dp(6) })
                val cb = CheckBox(this).apply {
                    buttonTintList = ColorStateList.valueOf(pal.accent)
                    setOnCheckedChangeListener { _, checked -> if (checked) complete(task) }
                }
                row.addView(cb)
                val detail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
                detail.addView(tv(task.title, 14f, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
                detail.addView(tv(
                    (if (task.due > 0L) DateFormat.format("h:mm a", task.due).toString() else "Anytime") +
                        (if (task.estimate > 0) " · ${task.estimate}m" else "") +
                        " · " + PriorityLogic.priorityLabel(task.priority),
                    11f, muted = true
                ))
                row.addView(detail)
                row.addView(iconBtn(R.drawable.ic_action_play, pal.accent, "Focus on ${task.title}", 18) { startFocusForTask(task) })
                content.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
            }
        }

        // Daily habits check-off strip
        val habits = V2Store.habits(this)
        if (habits.isNotEmpty()) {
            val habitDone = V2Store.map(this, "habit_done")
            content.addView(tv("DAILY HABITS", 11f, true, true).apply { setPadding(0, dp(14), 0, dp(6)) })
            val strip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            habits.forEach { h ->
                val doneDates = habitDone[h].orEmpty().split(',').filter { it.isNotBlank() }.toMutableSet()
                val checked = today in doneDates
                val pill = tv("${if (checked) "✓ " else "○ "}$h", 12f, true).apply {
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    background = roundedBordered(if (checked) pal.accent else pal.card, dp(16).toFloat(), if (checked) pal.accent else pal.border, dp(1))
                    setTextColor(if (checked) pal.onAccent else pal.text)
                    isClickable = true
                    setOnClickListener {
                        if (checked) doneDates.remove(today) else doneDates.add(today)
                        if (doneDates.isEmpty()) habitDone.remove(h) else habitDone[h] = doneDates.joinToString(",")
                        V2Store.saveMap(this@MainActivity, "habit_done", habitDone)
                        render()
                    }
                }
                strip.addView(pill, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
            }
            content.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(strip) })
        }

        // Compact Essentials Dock (populated asynchronously so cold start never stalls).
        val essentialPkgs = getSharedPreferences("pm_home_essentials", MODE_PRIVATE).getStringSet("packages", emptySet()) ?: emptySet()
        val dockApps = if (appsLoaded) allAppsCache.filter { it.pkg in essentialPkgs }.take(5) else emptyList()
        if (dockApps.isNotEmpty()) {
            val dockHead = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(0, dp(14), 0, dp(6)) }
            dockHead.addView(tv("ESSENTIALS DOCK", 11f, true, true).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            dockHead.addView(tv("Edit", 12f, true).apply { setTextColor(pal.accent); setOnClickListener { chooseHomeAppsDialog() } })
            content.addView(dockHead)
            val dockRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                background = roundedBordered(pal.card, dp(16).toFloat(), pal.border, dp(1))
                setPadding(dp(6), dp(10), dp(6), dp(10))
            }
            dockApps.forEach { app ->
                val item = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER; isClickable = true; isFocusable = true; setOnClickListener { launchApp(app) } }
                val iconView = ImageView(this).apply {
                    cachedAppIcon(app.pkg)?.let { setImageDrawable(it) }
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                item.addView(iconView, LinearLayout.LayoutParams(dp(34), dp(34)))
                item.addView(tv(app.label.take(10), 10f).apply { maxLines = 1; gravity = android.view.Gravity.CENTER; setPadding(0, dp(3), 0, 0) })
                dockRow.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
            }
            content.addView(dockRow)
        } else if (appsLoaded && essentialPkgs.isEmpty()) {
            content.addView(btn("＋ Set up Essentials Dock on Home", false) { chooseHomeAppsDialog() })
        }

        val next = pending.filter { it !in dueToday }.sortedWith(compareByDescending<Task> { it.priority }.thenBy { if (it.due == 0L) Long.MAX_VALUE else it.due }).firstOrNull()
        if (next != null) {
            content.addView(tv("UP NEXT", 11f, true, true).apply { setPadding(0, dp(14), 0, dp(5)) })
            content.addView(cardRow(tv(next.title, 14f, true).weighted(), iconBtn(R.drawable.ic_action_play, pal.accent, "Focus on ${next.title}", 18) { startFocusForTask(next) }, btn("Open") { taskDialog(next) }))
        }

        if (!isPriorityHomeRoleHeld()) content.addView(btn("Make Priority Mode your Home screen", true) { beginPriorityModeActivation() })
    }

    private fun addDailyTimeline(tasks: List<Task>) {
        val pal = Look.p(this)
        val ordered = tasks.sortedWith(compareBy<Task> { if (it.due > 0L) it.due else Long.MAX_VALUE }.thenByDescending { it.priority })
        if (ordered.isEmpty()) return
        val timeline = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(pal.card, dp(18).toFloat()); setPadding(dp(12), dp(10), dp(12), dp(10)) }
        ordered.forEachIndexed { index, task ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, dp(6)); isClickable = true; setOnClickListener { taskDialog(task) } }
            val time = if (task.due > 0L) DateFormat.format("h:mm a", task.due).toString() else "Anytime"
            line.addView(tv(time, 11f, true).apply { setTextColor(pal.sub); gravity = android.view.Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(dp(66), -2) })
            val accent = Color.parseColor(PriorityLogic.priorityColorHex(task.priority))
            val marker = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER }
            marker.addView(View(this).apply { background = rounded(accent, dp(8).toFloat()) }, LinearLayout.LayoutParams(dp(9), dp(9)))
            if (index < ordered.lastIndex) marker.addView(View(this).apply { setBackgroundColor(pal.sub) }, LinearLayout.LayoutParams(dp(2), dp(42)))
            line.addView(marker, LinearLayout.LayoutParams(dp(20), dp(54)))
            val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(pal.bg, dp(13).toFloat()); setPadding(dp(11), dp(9), dp(11), dp(9)); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
            card.addView(tv(task.title, 13f, true))
            card.addView(tv(PriorityLogic.priorityLabel(task.priority) + if(task.estimate>0) " · ${task.estimate} min" else "", 10f, muted = true))
            line.addView(card, LinearLayout.LayoutParams(0, -2, 1f))
            timeline.addView(line)
        }
        content.addView(timeline)
    }

    private fun chooseHomeAppsDialog() {
        val prefs = getSharedPreferences("pm_home_essentials", MODE_PRIVATE)
        val current = (prefs.getStringSet("packages", emptySet()) ?: emptySet()).toMutableSet()
        val labels = allApps.map { it.label }.toTypedArray()
        val checked = BooleanArray(allApps.size) { allApps[it].pkg in current }
        AlertDialog.Builder(this).setTitle("Home essential apps")
            .setMessage("Choose only the shortcuts you want on Home. This list is independent of the Apps drawer.")
            .setMultiChoiceItems(labels, checked) { _, i, on -> if (on) current.add(allApps[i].pkg) else current.remove(allApps[i].pkg) }
            .setPositiveButton("Save") { _, _ -> prefs.edit().putStringSet("packages", current).apply(); render() }
            .setNegativeButton("Cancel", null).show()
    }

    private data class HobbyItem(val name: String, val category: String, val intro: String, val firstStep: String, val fact: String)
    private val hobbyCatalog by lazy { listOf(
        HobbyItem("Sketching", "Art & Creativity", "Learn to notice shapes before drawing details.", "Draw a cup using only 5 simple lines.", "Artists often begin with simple shapes because complex objects can be broken into circles, boxes and curves."),
        HobbyItem("Origami", "Art & Creativity", "Turn an ordinary sheet into something surprising.", "Make one simple paper boat.", "Origami uses a small set of folds to create surprisingly complex forms."),
        HobbyItem("Reading", "Learning", "Build a reading habit without needing a whole chapter.", "Read one page and note one interesting idea.", "A short reading session can still give you one new idea to remember."),
        HobbyItem("Guitar", "Music", "Build familiarity with one chord at a time.", "Practise changing between two easy chords for one minute.", "Slow, accurate repetition helps build reliable finger movements."),
        HobbyItem("Gardening", "Nature", "Notice how small changes affect a living plant.", "Observe one plant and check its soil before watering.", "Overwatering is a common beginner mistake; many plants need the soil to partly dry between watering."),
        HobbyItem("Photography", "Nature", "Train your eye to see ordinary things differently.", "Take three photos of one object from different angles.", "Changing the angle and light can transform the mood of the same subject."),
        HobbyItem("Chess", "Mind & Brain", "Learn one useful idea at a time.", "Play one short puzzle and explain your move.", "Reviewing why a move works is often more useful than memorising it."),
        HobbyItem("Walking", "Physical", "Start with a comfortable, repeatable walk.", "Walk for two minutes at an easy pace.", "A manageable routine is easier to repeat than an ambitious target that feels exhausting."),
        HobbyItem("Cooking", "Practical Skills", "Build confidence by mastering one small technique.", "Practise chopping one vegetable safely and evenly.", "Preparing ingredients before cooking is called mise en place; it makes cooking calmer."),
        HobbyItem("Journaling", "Writing", "Capture a thought without worrying about perfect writing.", "Write one sentence about something you noticed today.", "A journal can be a record of observations, not necessarily a long diary."),
        HobbyItem("Coding", "Digital Skills", "Make a tiny thing work before building something big.", "Write a program that displays one line of text.", "Breaking a large problem into small testable steps makes debugging easier."),
        HobbyItem("Bird Watching", "Exploration", "Notice the wildlife already around you.", "Observe one bird and note its colour and call.", "Birdwatchers often identify birds by combining shape, movement, sound and habitat."),
        HobbyItem("Calligraphy", "Art & Creativity", "Make everyday writing more expressive.", "Practise drawing five slow, even lines.", "Consistent pen angle and pressure matter more than writing quickly."),
        HobbyItem("Watercolour", "Art & Creativity", "Explore colour with a small, simple study.", "Paint three light colour washes on scrap paper.", "Watercolour often looks brighter while wet and changes as it dries."),
        HobbyItem("Knitting", "Art & Creativity", "Create fabric one loop at a time.", "Learn how to make one basic loop.", "Knitting is built from two basic stitch families: knit and purl."),
        HobbyItem("Singing", "Music", "Explore your voice gently and comfortably.", "Hum a familiar tune for one minute.", "Gentle warm-ups help you notice pitch without forcing your voice."),
        HobbyItem("Keyboard", "Music", "Get comfortable with a few notes.", "Find and play the group of two black keys.", "The pattern of black keys helps you locate notes across the keyboard."),
        HobbyItem("Ukulele", "Music", "Start with a friendly four-string instrument.", "Practise holding the instrument and strumming slowly.", "A relaxed strumming hand often produces a clearer, more even sound."),
        HobbyItem("Yoga", "Physical", "Build a gentle movement routine.", "Try a comfortable seated stretch for one minute.", "Breathing steadily can help you avoid rushing through a pose."),
        HobbyItem("Cycling", "Physical", "Enjoy movement at a comfortable pace.", "Check your helmet and tyre pressure before a short ride.", "A correctly fitted helmet should sit level and snug on your head."),
        HobbyItem("Dancing", "Physical", "Use music to make movement enjoyable.", "Move to one song for two minutes.", "Repeating a short sequence helps movements become more familiar."),
        HobbyItem("Baking", "Practical Skills", "Learn how small measurements affect results.", "Read one simple recipe and identify its ingredients.", "Baking is sensitive to ratios, so measuring ingredients consistently matters."),
        HobbyItem("DIY Crafts", "Practical Skills", "Make something useful from simple materials.", "Turn a cardboard box into a small organiser.", "Prototyping with scrap material lets you test an idea before finishing it."),
        HobbyItem("Terrace Gardening", "Nature", "Grow something in the space you already have.", "Choose one container and check its drainage.", "Container plants need drainage holes so excess water can escape."),
        HobbyItem("Astronomy", "Exploration", "Look up and learn the sky a little at a time.", "Identify the Moon's current shape tonight.", "The Moon's phases are caused by the changing sunlit portion we see from Earth."),
        HobbyItem("Model Building", "Practical Skills", "Build patience through small precise steps.", "Sort the pieces before starting a simple model.", "Dry-fitting pieces before glue helps catch alignment problems early."),
        HobbyItem("Language Learning", "Learning", "Learn useful phrases before memorising long lists.", "Learn how to greet someone in a new language.", "Retrieving a word from memory helps strengthen recall more than only rereading it."),
        HobbyItem("Puzzles", "Mind & Brain", "Give your mind a small problem to solve.", "Solve one easy Sudoku row or mini puzzle.", "Writing down what you know can reduce repeated guessing."),
        HobbyItem("Origami Flowers", "Art & Creativity", "Turn simple folds into a decorative object.", "Fold one petal and repeat it later.", "Repeating identical modules can create complex-looking paper designs."),
        HobbyItem("Blogging", "Writing", "Share one useful idea in your own words.", "Write a three-line note about something you learned.", "A clear specific example often makes a short article more memorable."),
        HobbyItem("Video Editing", "Digital Skills", "Tell a tiny story with a few clips.", "Trim two short clips and place them in order.", "Good editing often comes from removing what the viewer does not need."),
        HobbyItem("3D Modelling", "Digital Skills", "Think of objects as simple 3D shapes.", "Create a cube and change its dimensions.", "Most complex models can be approached as combinations of simpler forms."),
        HobbyItem("Volunteering", "Exploration", "Use a little time to help your community.", "Find one local cause and learn what help it needs.", "Small, reliable contributions can be more useful than promises that are hard to sustain.")
    ) }

    private fun renderDiscover() {
        content.addView(tv("PERSONAL GROWTH · SMALL STEPS", 11f, true, true))
        content.addView(tv("Explore", 30f, true))
        content.addView(tv("Find an interest, learn one surprising thing and begin with just a few minutes.", 14f, muted = true))
        content.addView(btn("🎲  Surprise me with a hobby", true) { showRandomHobby() })
        content.addView(btn("☷  Pick a category for a random hobby", false) { randomHobbyCategoryDialog() })
        content.addView(btn("⏱  I have 1–3 minutes · Pick something quick", false) { showRandomHobby(maxMinutes=3) })
        content.addView(btn("📊  My hobby progress", false) { renderHobbyProgress() })
        content.addView(btn("＋  Add my own hobby", false) { addCustomHobby() })
        val custom = getSharedPreferences("pm_hobbies", MODE_PRIVATE).getStringSet("custom", emptySet()) ?: emptySet()
        val saved = getSharedPreferences("pm_hobbies", MODE_PRIVATE).getStringSet("selected", emptySet()) ?: emptySet()
        content.addView(tv("\nMY HOBBIES · ${saved.size + custom.size}", 11f, true, true))
        (saved + custom).sorted().forEach { name -> content.addView(btn("🌱  $name", false) { showHobbyDetails(hobbyCatalog.find { it.name == name } ?: customHobbyItem(name)) }) }
        content.addView(tv("\nHOBBY MOMENTUM", 11f, true, true))
        val sessions=getSharedPreferences("pm_hobbies",MODE_PRIVATE).getInt("completed_challenges",0)
        content.addView(cardRow(tv("$sessions challenges started",15f,true),tv("Keep it enjoyable",11f,muted=true)))
        content.addView(tv("\nEXPLORE THE LIBRARY", 11f, true, true))
        hobbyCatalog.groupBy { it.category }.forEach { (category, items) ->
            val catCard=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; background=rounded(Look.p(this@MainActivity).card,dp(17).toFloat()); setPadding(dp(13),dp(11),dp(13),dp(8)); layoutParams=LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(7) } }
            catCard.addView(tv(category,14f,true))
            catCard.addView(tv("${items.size} ideas · beginner friendly",10f,muted=true).apply { setPadding(0,dp(2),0,dp(5)) })
            items.take(3).forEach { h -> catCard.addView(tv("✦  ${h.name}  ›",12f).apply { setPadding(0,dp(5),0,dp(5)); setOnClickListener { showHobbyDetails(h) } }) }
            content.addView(catCard)
        }
        content.addView(tv("\nA NOTE TO KEEP GOING", 11f, true, true))
        content.addView(tv("You don't need a free afternoon to begin. One tiny attempt is a real beginning—and you can stop while it still feels enjoyable.", 16f, true))
    }

    private fun randomHobbyCategoryDialog() {
        val categories=hobbyCatalog.map{it.category}.distinct().toTypedArray()
        AlertDialog.Builder(this).setTitle("Choose a hobby category").setItems(categories){_,index->showHobbyDetails(hobbyCatalog.filter{it.category==categories[index]}.random())}.setNegativeButton("Cancel",null).show()
    }

    private fun renderHobbyProgress() {
        val prefs=getSharedPreferences("pm_hobbies",MODE_PRIVATE)
        val history=(prefs.getString("challenge_history","")?:"").split('|').filter{it.isNotBlank()}.mapNotNull{row->val parts=row.split(',',limit=2);if(parts.size==2) (parts[0].toLongOrNull()?:0L) to parts[1] else null}
        val now=System.currentTimeMillis();val today=history.count{Store.dayStr(Calendar.getInstance().apply{timeInMillis=it.first})==Store.today()};val week=history.count{it.first>=now-7L*24*60*60*1000};val month=history.count{it.first>=now-30L*24*60*60*1000}
        content.removeAllViews();content.addView(tv("YOUR PERSONAL GROWTH",11f,true,true));content.addView(tv("Hobby activity",28f,true))
        listOf(Triple(today,"Today","small steps"),Triple(week,"Last 7 days","keep exploring"),Triple(month,"Last 30 days","your journey" )).forEach{(n,label,sub)->content.addView(cardRow(tv("$n",24f,true),tv("$label · $sub",12f,muted=true)))}
        content.addView(tv("RECENT DISCOVERIES",11f,true,true).apply{setPadding(0,dp(16),0,dp(5))})
        history.takeLast(12).asReversed().forEach{(time,name)->content.addView(cardRow(tv(name,13f,true),tv(DateFormat.format("d MMM",time).toString(),11f,muted=true)))}
        if(history.isEmpty())content.addView(tv("Your first tiny challenge will appear here. Start with something enjoyable.",13f,muted=true))
        content.addView(btn("Back to Explore",true){render()})
    }

    private fun showRandomHobby(maxMinutes: Int = 99) {
        val saved=getSharedPreferences("pm_hobbies",MODE_PRIVATE).getStringSet("selected",emptySet()) ?: emptySet()
        val pool=hobbyCatalog.filter { maxMinutes >= 3 || it.firstStep.length < 150 }
        val unseen=pool.filter { it.name !in saved }
        showHobbyDetails((if(unseen.isNotEmpty()) unseen else pool).random())
    }

    private fun showHobbyDetails(h: HobbyItem) {
        val prefs = getSharedPreferences("pm_hobbies", MODE_PRIVATE)
        val saved = (prefs.getStringSet("selected", emptySet()) ?: emptySet()).toMutableSet()
        val custom = (prefs.getStringSet("custom", emptySet()) ?: emptySet()).toMutableSet()
        val isCustom = h.name in custom
        val story = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(8)) }
        val symbol=when(h.category){"Art & Creativity"->"🎨";"Learning"->"📚";"Music"->"🎵";"Nature"->"🌿";"Mind & Brain"->"🧠";"Physical"->"🏃";"Practical Skills"->"🛠";"Digital Skills"->"💻";"Writing"->"✍️";else->"✨"}
        val hero=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),dp(18),dp(18),dp(18));background=rounded(Look.p(this@MainActivity).card,dp(20).toFloat())}
        hero.addView(tv(symbol,34f,true))
        hero.addView(tv(h.name.uppercase(Locale.getDefault()),25f,true).apply{setPadding(0,dp(8),0,dp(5))})
        hero.addView(tv(h.category.uppercase(Locale.getDefault())+"  ·  BEGINNER FRIENDLY",10f,true,true))
        story.addView(hero)
        story.addView(tv("WHY YOU MIGHT LOVE THIS",10f,true,true).apply{setPadding(0,dp(14),0,dp(4))})
        story.addView(tv(h.intro,16f,false))
        story.addView(tv("\nTODAY'S TINY CHALLENGE", 11f, true, true))
        story.addView(tv(h.firstStep, 17f, true).apply { setPadding(0, dp(5), 0, dp(8)) })
        val factCard=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(14),dp(13),dp(14),dp(13));background=rounded(Look.p(this@MainActivity).card,dp(16).toFloat())}
        factCard.addView(tv("💡  DID YOU KNOW?",11f,true,true))
        factCard.addView(tv(h.fact,15f,false).apply{setPadding(0,dp(6),0,0)})
        story.addView(factCard)
        story.addView(tv("BEFORE YOU QUIT",11f,true,true).apply{setPadding(0,dp(14),0,dp(4))})
        story.addView(tv("Make the next step smaller, not the goal bigger. Repeat this tiny activity whenever you feel like returning.",14f,false))
        story.addView(tv("⏱  1–3 MINUTES  ·  NO PRESSURE",10f,true,true).apply{setPadding(0,dp(12),0,0)})
        story.addView(btn("⚡  Start 5-min Focus on this", wide = true) {
            confirmFocusStart(5 * 60, "5 min", 0L, "${h.name}: ${h.firstStep}")
        })
        story.addView(btn("＋  Add tiny step to My Day", wide = true) {
            val all = Store.tasks(this)
            all.add(Task(System.currentTimeMillis(), "${h.name}: ${h.firstStep}", 0, 0L, Store.today(), estimate = 5, category = "Hobby"))
            Store.save(this, all)
            Toast.makeText(this, "Added to My Day", Toast.LENGTH_SHORT).show()
            render()
        })
        val scroll = ScrollView(this).apply { addView(story) }
        AlertDialog.Builder(this).setView(scroll)
            .setPositiveButton(if (isCustom) "Delete custom hobby" else if (h.name in saved) "Remove hobby" else "Add to My Hobbies") { _, _ ->
                if (isCustom) {
                    custom.remove(h.name)
                    prefs.edit().putStringSet("custom", custom).remove("custom_${h.name}").apply()
                } else {
                    if (h.name in saved) saved.remove(h.name) else saved.add(h.name)
                    prefs.edit().putStringSet("selected", saved).apply()
                }
                render()
            }
            .setNeutralButton("Start 1-minute challenge") { _, _ ->
                val count=prefs.getInt("completed_challenges",0)+1
                val history=(prefs.getString("challenge_history","") ?: "")
                val entry="${System.currentTimeMillis()},${h.name.replace(","," ")}"
                prefs.edit().putInt("completed_challenges",count).putString("last_challenge",h.name).putLong("last_challenge_at",System.currentTimeMillis()).putString("challenge_history",(history.split('|').filter{it.isNotBlank()}+entry).takeLast(500).joinToString("|")).apply()
                Toast.makeText(this, "Challenge started: ${h.firstStep}", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Close", null).show()
    }

    private fun addCustomHobby() {
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(8),dp(20),0)}
        fun field(hintText:String, lines:Int=1)=EditText(this).apply{hint=hintText;inputType=InputType.TYPE_CLASS_TEXT or if(lines>1)InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0;minLines=lines;maxLines=lines+1}
        val name=field("Hobby name")
        val category=Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,listOf("Art & Creativity","Learning","Music","Nature","Mind & Brain","Physical","Practical Skills","Digital Skills","Writing","Exploration","My Hobbies"))}
        val intro=field("Why are you interested in it?",2)
        val step=field("Your first tiny activity (30 seconds to 3 minutes)",2)
        val fact=field("Interesting fact, trick or tip (optional)",2)
        val minutes=field("Starting duration in minutes (default 1)")
        minutes.inputType=InputType.TYPE_CLASS_NUMBER
        listOf(name,category,intro,step,fact,minutes).forEach{box.addView(it);box.addView(View(this).apply{layoutParams=LinearLayout.LayoutParams(1,dp(8))})}
        AlertDialog.Builder(this).setTitle("Create your own hobby").setView(ScrollView(this).apply{addView(box)})
            .setPositiveButton("Save hobby"){_,_->
                val n=name.text.toString().trim()
                if(n.isNotEmpty()){
                    val prefs=getSharedPreferences("pm_hobbies",MODE_PRIVATE)
                    val set=(prefs.getStringSet("custom",emptySet())?:emptySet()).toMutableSet();set.add(n)
                    val details=org.json.JSONObject().put("category",category.selectedItem.toString()).put("intro",intro.text.toString().trim().ifBlank{"Explore this interest one small step at a time."}).put("step",step.text.toString().trim().ifBlank{"Spend one minute exploring $n."}).put("fact",fact.text.toString().trim().ifBlank{"Try a small experiment and notice what you learn."}).put("minutes",(minutes.text.toString().toIntOrNull()?:1).coerceIn(1,60))
                    prefs.edit().putStringSet("custom",set).putString("custom_$n",details.toString()).apply();render()
                }
            }.setNegativeButton("Cancel",null).show()
    }

    private fun customHobbyItem(name:String): HobbyItem {
        val raw=getSharedPreferences("pm_hobbies",MODE_PRIVATE).getString("custom_$name",null)
        val j=PriorityLogic.safeJsonObject(raw)
        return HobbyItem(name,j.optString("category","My Hobbies"),j.optString("intro","Your personal hobby."),j.optString("step","Spend one minute exploring it."),j.optString("fact","Small, repeatable practice helps you return to an interest."))
    }

    private fun focusDurationDialog() {
        val prefs = getSharedPreferences("pm_focus_session", MODE_PRIVATE)
        if (prefs.getBoolean("active", false) && prefs.getLong("end_at", 0L) > System.currentTimeMillis()) { resumeFocusSession(); return }
        val completed = prefs.getInt("successful_sessions", 0)
        val choices = mutableListOf("30 seconds")
        if (completed >= 1) choices.add("1 minute")
        if (completed >= 3) choices.add("3 minutes")
        if (completed >= 5) choices.add("5 minutes")
        if (completed >= 8) choices.add("10 minutes")
        if (completed >= 12) choices.add("15 minutes")
        if (completed >= 16) choices.add("30 minutes")
        if (completed >= 20) choices.add("45 minutes")
        if (completed >= 25) choices.add("60 minutes")
        if (completed >= 30) choices.add("Custom duration")
        AlertDialog.Builder(this).setTitle("Choose your focus duration")
            .setMessage("Start small. Longer sessions unlock as you complete successful focus sessions.")
            .setItems(choices.toTypedArray()) { _, which ->
                val selected = choices[which]
                if (selected == "Custom duration") askText("Custom focus duration", "Minutes") { v -> val m = v.toIntOrNull()?.coerceIn(1,180) ?: 1; confirmFocusStart(m * 60, "$m minutes") }
                else { val seconds = when(selected) { "30 seconds" -> 30; "1 minute" -> 60; "3 minutes" -> 180; "5 minutes" -> 300; "10 minutes" -> 600; "15 minutes" -> 900; "30 minutes" -> 1800; "45 minutes" -> 2700; else -> 3600 }; confirmFocusStart(seconds, selected) }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun chooseFocusAppsDialog(onSaved: (() -> Unit)? = null) {
        val prefs = getSharedPreferences("pm_focus_session", MODE_PRIVATE)
        val current = (prefs.getStringSet("allowed_apps", null)
            ?: (getSharedPreferences("pm_home_essentials", MODE_PRIVATE).getStringSet("packages", emptySet()) ?: emptySet())).toMutableSet()
        val names = allApps.map { it.label }.toTypedArray()
        val checks = BooleanArray(allApps.size) { allApps[it].pkg in current }
        val dialog = AlertDialog.Builder(this).setTitle("Apps allowed during Focus")
            .setMessage("Choose apps you genuinely need. Social and commonly distracting apps require three confirmations.")
            .setMultiChoiceItems(names, checks) { d, index, checked ->
                val app = allApps[index]
                if (!checked) current.remove(app.pkg)
                else if (IntelligentLauncher.isDistracting(this, app.pkg)) {
                    (d as? AlertDialog)?.listView?.setItemChecked(index, false)
                    confirmDistractingApp(app.label, 1) { current.add(app.pkg) }
                } else current.add(app.pkg)
            }
            .setPositiveButton("Save") { _, _ -> prefs.edit().putStringSet("allowed_apps", current).apply(); onSaved?.invoke() }
            .setNegativeButton("Cancel", null).create()
        dialog.show()
    }

    private fun confirmDistractingApp(label: String, stage: Int, onConfirmed: () -> Unit) {
        val messages = arrayOf(
            "You selected $label, which may be distracting. Add it to your Focus allowed list?",
            "Confirmation 2 of 3: $label may pull attention away from your priority. Continue?",
            "Final confirmation: allow $label during Focus sessions?"
        )
        AlertDialog.Builder(this).setTitle("Review distracting app")
            .setMessage(messages[stage - 1])
            .setPositiveButton(if (stage == 3) "Yes, allow it" else "Continue") { _, _ -> if (stage < 3) confirmDistractingApp(label, stage + 1, onConfirmed) else onConfirmed() }
            .setNegativeButton("Keep restricted", null).show()
    }

    private fun confirmFocusStart(seconds: Int, label: String, taskId: Long = 0L, taskTitle: String = "") {
        val usageReady = hasUsageAccess()
        val message = buildString {
            if (taskTitle.isNotBlank()) append("Task: $taskTitle\n\n")
            append("Your $label session will keep counting down even if you leave this screen or reopen the app.\n\n")
            if (usageReady) append("Usage Access is enabled. Priority Mode can detect when you open apps outside your allowed list, but Android does not let a normal launcher forcibly block every app.\n\n")
            else append("Usage Access is not enabled. The timer and session history will still work, but app-switch detection will be unavailable. You can enable monitoring later in Settings.\n\n")
            append("Your session will not end early when tasks are completed.")
        }
        AlertDialog.Builder(this).setTitle("Ready to focus?")
            .setMessage(message)
            .setPositiveButton("Start session") { _, _ -> startFocusTimerSeconds(seconds, taskId, taskTitle) }
            .setNeutralButton(if (usageReady) "Allowed apps" else "Enable monitoring") { _, _ ->
                if (usageReady) chooseFocusAppsDialog { confirmFocusStart(seconds, label, taskId, taskTitle) }
                else {
                    try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    catch (_: Exception) { Toast.makeText(this, "Enable Usage Access for Priority Mode in Android Settings.", Toast.LENGTH_LONG).show() }
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun startFocusForTask(task: Task) {
        val mins = if (task.estimate > 0) task.estimate.coerceIn(1, 180) else 25
        confirmFocusStart(mins * 60, "$mins min", task.id, task.title)
    }

    private fun resumeFocusSession() {
        if (FocusSupport.settleIfExpired(this)) {
            Toast.makeText(this, "Your last Focus session completed!", Toast.LENGTH_LONG).show()
            render()
            return
        }
        if (!FocusSupport.isActive(this)) {
            focusDurationDialog()
            return
        }
        showActiveFocusDialog()
    }

    private fun settleExpiredFocusSession() {
        FocusSupport.settleIfExpired(this)
    }

    private fun startFocusTimerSeconds(seconds: Int, taskId: Long = 0L, taskTitle: String = "") {
        focusTimerRunning = true
        focusTimerSeconds = seconds
        val prefs = FocusSupport.prefs(this)
        prefs.edit()
            .putLong("end_at", System.currentTimeMillis() + seconds * 1000L)
            .putLong("duration_seconds", seconds.toLong())
            .putBoolean("active", true)
            .putInt("interruptions", 0)
            .putString("last_detected_pkg", "")
            .putLong("task_id", taskId)
            .putString("task_title", taskTitle)
            .putString("last_finished_task", taskTitle)
            .apply()
        try {
            ContextCompat.startForegroundService(this, Intent(this, FocusMonitorService::class.java))
        } catch (e: Exception) {
            android.util.Log.e("PriorityMode", "Could not start focus monitor", e)
        }
        PriorityWidgetProvider.refresh(this)
        selectedTab = "focus"
        focusSubTab = 0
        render()
        Toast.makeText(this, "Focus started (${seconds / 60}m${if (seconds % 60 > 0) " ${seconds % 60}s" else ""})", Toast.LENGTH_SHORT).show()
    }

    private fun showActiveFocusDialog() {
        focusRunnable?.let { focusHandler.removeCallbacks(it) }
        focusDialog?.let { try { it.dismiss() } catch (_: Exception) {} }
        focusTimerRunning = true

        val taskTitle = FocusSupport.activeTaskTitle(this)
        fun formatMsg(): String {
            val remain = FocusSupport.remainingSeconds(this)
            val base = "${remain / 60}:${(remain % 60).toString().padStart(2, '0')} remaining\nStay with your priority. Your session continues even if you close this popup."
            return if (taskTitle.isNotBlank()) "Task: $taskTitle\n\n$base" else base
        }

        val d = AlertDialog.Builder(this)
            .setTitle("FOCUS MODE ACTIVE")
            .setMessage(formatMsg())
            .setPositiveButton("Keep focusing", null)
            .setNeutralButton("+5 min") { _, _ ->
                FocusSupport.extendSession(this, 5)
                Toast.makeText(this, "Extended by 5 minutes", Toast.LENGTH_SHORT).show()
                showActiveFocusDialog()
            }
            .setNegativeButton("Stop session") { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle("End Focus session early?")
                    .setMessage("This session will stop without counting toward your streak.")
                    .setPositiveButton("End session") { _, _ ->
                        FocusSupport.stopSession(this)
                        focusTimerRunning = false
                        PriorityWidgetProvider.refresh(this)
                        render()
                    }
                    .setNegativeButton("Keep going") { _, _ -> showActiveFocusDialog() }
                    .show()
            }
            .create()
        focusDialog = d

        val tick = object : Runnable {
            override fun run() {
                if (!d.isShowing || isFinishing || isDestroyed) return
                val prefs = FocusSupport.prefs(this@MainActivity)
                if (!prefs.getBoolean("active", false)) {
                    focusTimerRunning = false
                    d.dismiss()
                    render()
                    return
                }
                val remain = FocusSupport.remainingSeconds(this@MainActivity)
                focusTimerSeconds = remain
                if (remain <= 0) {
                    FocusSupport.settleIfExpired(this@MainActivity)
                    focusTimerRunning = false
                    d.dismiss()
                    PriorityWidgetProvider.refresh(this@MainActivity)
                    Toast.makeText(this@MainActivity, "Focus session completed!", Toast.LENGTH_LONG).show()
                    render()
                    return
                }
                d.setMessage(formatMsg())
                focusHandler.postDelayed(this, 1000L)
            }
        }
        focusRunnable = tick
        d.setOnDismissListener {
            focusHandler.removeCallbacks(tick)
            if (focusDialog === d) focusDialog = null
        }
        d.show()
        focusHandler.post(tick)
    }

    private fun guessLauncherCategory(app: AppEntry): String {
        val n = (app.label + " " + app.pkg).lowercase(Locale.getDefault())
        return when {
            listOf("phone", "dialer", "contacts", "message", "sms", "whatsapp", "telegram", "signal", "gmail", "outlook").any { n.contains(it) } -> "Messaging"
            listOf("bank", "finance", "pay", "wallet", "upi", "stock", "trading").any { n.contains(it) } -> "Finance"
            listOf("calendar", "drive", "docs", "sheets", "office", "notion", "tasks", "keep", "notes", "clock", "files", "chrome", "browser").any { n.contains(it) } -> "Productivity"
            listOf("youtube", "music", "spotify", "podcast", "camera", "photos", "gallery", "video").any { n.contains(it) } -> "Media"
            listOf("instagram", "facebook", "reddit", "x.com", "twitter", "pinterest", "quora").any { n.contains(it) } -> "Social"
            else -> "Other"
        }
    }

    /** Minimal launcher grid: real app icons, quiet labels, generous touch targets. */
    private fun launcherIconTile(app: AppEntry): View {
        val pal = Look.p(this)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(dp(3), dp(8), dp(3), dp(8))
            background = roundedBordered(pal.card, dp(15).toFloat(), pal.border, dp(1))
            layoutParams = LinearLayout.LayoutParams(0, dp(112), 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
            isClickable = true
            isFocusable = true
            contentDescription = app.label
            setOnClickListener { launchApp(app) }
            setOnLongClickListener {
                AlertDialog.Builder(this@MainActivity).setTitle(app.label)
                    .setItems(arrayOf("Open app", "Assign category", "Hide app", "App info")) { _, choice ->
                        when (choice) {
                            0 -> launchApp(app)
                            1 -> askText("App category", V2Store.appGroups(this@MainActivity)[app.pkg] ?: "") { V2Store.setAppGroup(this@MainActivity, app.pkg, it); render() }
                            2 -> { val hidden = V2Store.hidden(this@MainActivity); hidden.add(app.pkg); V2Store.setHidden(this@MainActivity, hidden); render() }
                            3 -> try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))) } catch (_: Exception) {}
                        }
                    }.show()
                true
            }
            val iconWrap = LinearLayout(this@MainActivity).apply {
                gravity = android.view.Gravity.CENTER
                background = rounded(Color.TRANSPARENT, dp(19).toFloat())
                elevation = 0f
            }
            val image = ImageView(this@MainActivity).apply {
                cachedAppIcon(app.pkg)?.let { setImageDrawable(it) }
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = null
            }
            iconWrap.addView(image, LinearLayout.LayoutParams(dp(39), dp(39)))
            addView(iconWrap, LinearLayout.LayoutParams(dp(52), dp(52)))
            addView(tv(app.label, 11f, true).apply {
                gravity = android.view.Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, dp(5), 0, 0)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val out = android.util.TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
            foreground = if (Build.VERSION.SDK_INT >= 23) getDrawable(out.resourceId) else null
        }
    }

    private fun addAppGrid(apps: List<AppEntry>) {
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val columns = V2Store.int(this, "app_cols", 5).coerceIn(2, 5)
        apps.chunked(columns).forEach { group ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.TOP }
            group.forEach { app ->
                line.addView(launcherIconTile(app), LinearLayout.LayoutParams(0, dp(118), 1f))
            }
            repeat(columns - group.size) { line.addView(View(this), LinearLayout.LayoutParams(0, dp(118), 1f)) }
            grid.addView(line)
        }
        content.addView(grid)
    }

    private fun settingsGroup(title: String, items: List<Pair<String, () -> Unit>>, badges: Map<String, Pair<String, Boolean>> = emptyMap()) {
        val pal = Look.p(this)
        content.addView(tv(title.uppercase(Locale.getDefault()), 11f, true, true).apply { setPadding(0, dp(18), 0, dp(6)) })
        items.forEach { (label, action) ->
            val badge = badges[label]
            val views = mutableListOf<View>(tv(label, 14.5f, true).weighted())
            if (badge != null) {
                views.add(statusBadge(badge.first, badge.second).apply {
                    layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) }
                })
            }
            views.add(tv("›", 22f, true).apply { setTextColor(pal.accent) })
            val row = cardRow(*views.toTypedArray())
            row.isClickable = true
            row.isFocusable = true
            row.setOnClickListener { action() }
            content.addView(row)
        }
    }

    private fun addQuickLaunch() {
        content.addView(tv("Quick launch", 19f, true))
        content.addView(tv("Your favourite apps · tap to open", 12f, muted = true).apply { setPadding(0, 0, 0, dp(7)) })
        val selected = Store.apps(this)
        val hidden = V2Store.hidden(this)
        val mine = sortApps(allApps.filter { it.pkg in selected && it.pkg !in hidden })
        if (mine.isEmpty()) content.addView(tv("Add your favourite apps to build your home screen.", 14f, muted = true))
        else addAppGrid(mine)
        content.addView(btn("＋  Edit favourite apps", true) { chooseAppsDialog() })
        content.addView(tv("TODAY", 11f, true, true).apply { setPadding(0, dp(18), 0, dp(2)) })
    }

    private fun appTile(app: AppEntry): View {
        val pal = Look.p(this)
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            background = roundedBordered(pal.card, dp(16).toFloat(), pal.border, dp(1))
            setPadding(dp(12), dp(11), dp(10), dp(11))
            isClickable = true
            isFocusable = true
            setOnClickListener { launchApp(app) }
            setOnLongClickListener {
                AlertDialog.Builder(this@MainActivity).setTitle(app.label).setItems(arrayOf("Open app", "Assign category", "Hide app", "App info")) { _, choice ->
                    when (choice) {
                        0 -> launchApp(app)
                        1 -> askText("App category", V2Store.appGroups(this@MainActivity)[app.pkg] ?: "") { V2Store.setAppGroup(this@MainActivity, app.pkg, it); render() }
                        2 -> { val h = V2Store.hidden(this@MainActivity); h.add(app.pkg); V2Store.setHidden(this@MainActivity, h); render() }
                        3 -> try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))) } catch (_: Exception) {}
                    }
                }.show(); true
            }
            val out = android.util.TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
            foreground = if (Build.VERSION.SDK_INT >= 23) getDrawable(out.resourceId) else null
        }
        val iconView = ImageView(this).apply {
            cachedAppIcon(app.pkg)?.let { setImageDrawable(it) }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        tile.addView(iconView, LinearLayout.LayoutParams(dp(40), dp(40)))
        val label = tv(app.label, 13f, true).apply {
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(10), 0, 0, 0)
        }
        tile.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        tile.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply {
            setMargins(dp(3), dp(4), dp(3), dp(4))
        }
        return tile
    }

    private fun header(text: String, onClick: () -> Unit) = tv(text, 18f, true).apply {
        setPadding(0, dp(14), 0, dp(6))
        setOnClickListener { onClick() }
    }

    private fun icon(s: String, onClick: () -> Unit) = tv(s, 20f).apply {
        setPadding(dp(10), dp(8), dp(10), dp(8))
        setOnClickListener { onClick() }
    }

    private fun dueWords(days: Int) = when {
        days < 0 -> "passed"
        days == 0 -> "today"
        days == 1 -> "tomorrow"
        else -> "in $days days"
    }

    private fun chipRow(cats: List<String>): View {
        val p = Look.p(this)
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, dp(4))
        }
        (listOf("All") + cats).forEach { name ->
            val on = (name == "All" && filterCat.isEmpty()) || name == filterCat
            line.addView(tv(name, 13f, true).apply {
                setTextColor(if (on) p.onAccent else p.text)
                background = roundedBordered(if (on) p.accent else p.card, dp(18).toFloat(), if (on) p.accent else p.border, dp(1))
                setPadding(dp(14), dp(7), dp(14), dp(7))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, dp(8), 0) }
                setOnClickListener { filterCat = if (name == "All") "" else name; render() }
            })
        }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(line)
        }
    }

    /** One line of details under a task: due time, repeat, estimate, category, checklist progress, notes. */
    private fun meta(t: Task): String {
        val parts = mutableListOf<String>()
        if (t.due > 0) parts.add(DateFormat.format("EEE d MMM, h:mm a", t.due).toString())
        if (t.repeat > 0) parts.add("↻ " + arrayOf("", "Daily", "Weekly", "Monthly")[t.repeat])
        if (t.estimate > 0) parts.add(Store.fmtDur(t.estimate))
        if (t.category.isNotEmpty()) parts.add(t.category)
        if (t.subs.isNotEmpty()) parts.add("${t.subs.count { it.done }}/${t.subs.size} done")
        return parts.joinToString(" · ")
    }

    private fun taskRow(t: Task): View {
        val pal = Look.p(this)
        val overdue = t.due in 1 until System.currentTimeMillis()
        val barColor = if (overdue) pal.warn else Color.parseColor(PriorityLogic.priorityColorHex(t.priority))
        val m = meta(t)
        val stripe = View(this).apply { background = rounded(barColor, dp(3).toFloat()) }
        val cb = CheckBox(this).apply {
            text = t.title + (if (m.isNotEmpty()) "\n$m" else "")
            textSize = 15f
            setTextColor(if (overdue) pal.warn else pal.text)
            buttonTintList = ColorStateList.valueOf(pal.accent)
            setOnCheckedChangeListener { _, checked -> if (checked) complete(t) }
        }.weighted()
        val focusPlay = iconBtn(R.drawable.ic_action_play, pal.accent, "Focus on ${t.title}", 18) { startFocusForTask(t) }
        val moreBtn = tv("⋮", 19f, true).apply {
            setPadding(dp(8), dp(8), dp(6), dp(8))
            setTextColor(pal.sub)
            isClickable = true
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity).setTitle(t.title)
                    .setItems(arrayOf("Focus on this task", "Edit task", "Postpone", "Delete")) { _, which ->
                        when (which) {
                            0 -> startFocusForTask(t)
                            1 -> taskDialog(t)
                            2 -> postponeDialog(t)
                            3 -> deleteTask(t)
                        }
                    }.show()
            }
        }
        return swipeCardRow(
            { complete(t) }, { postponeDialog(t) },
            stripe.apply { layoutParams = LinearLayout.LayoutParams(dp(4), dp(42)).apply { marginEnd = dp(8) } },
            cb, focusPlay, moreBtn
        )
    }

    private fun doneRow(t: Task): View {
        val cb = CheckBox(this).apply {
            text = t.title + "\n✔ " + DateFormat.format("EEE d MMM, h:mm a", t.doneAt)
            textSize = 16f
            alpha = 0.85f
            setTextColor(Look.p(this@MainActivity).sub)
            paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            isChecked = true
            setOnCheckedChangeListener { _, checked -> if (!checked) restore(t) }   // untick = bring back
        }.weighted()
        return cardRow(cb, icon("✕") { deleteTask(t) })
    }

    private fun binRow(t: Task): View =
        cardRow(tv(t.title, 16f).weighted(), btn("Restore") { undelete(t) })

    private fun dateRow(d: ImportantDate): View {
        val days = Store.daysUntil(d.date)
        val label = d.title + "\n" + Store.typeLabel(d.type) + " · " + DateFormat.format("EEE d MMM yyyy", d.date) +
            " · " + dueWords(days) + (if (d.yearly) " · 🔁" else "")
        val text = tv(label, 16f).apply {
            if (days in 0..7) setTextColor(Look.p(this@MainActivity).warn)
        }.weighted()
        return cardRow(text, icon("✕") { deleteDate(d) })
    }

    // ---- undo bar ----
    private fun offerUndo(text: String, action: () -> Unit) {
        undoText = text
        undoAction = action
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ undoAction = null; render() }, 8000L)
    }

    private fun complete(t: Task) {
        val next = TaskOps.complete(this, t.id)
        Notifier.cancel(this, Notifier.nid(t.id))
        val extra = if (next != null) " · next " + DateFormat.format("EEE d MMM", next.due) else ""
        offerUndo("Completed “${t.title}”$extra") { TaskOps.undoComplete(this, t.id, next?.id) }
        render()
    }

    private fun restore(t: Task) {
        val list = Store.tasks(this)
        list.find { it.id == t.id }?.let {
            it.done = false; it.doneAt = 0L
            Scheduler.schedule(this, it)
        }
        Store.save(this, list)
        render()
    }

    /** Moves a task to the bin (kept 7 days). */
    private fun deleteTask(t: Task) {
        val all = Store.all(this)
        all.find { it.id == t.id }?.let { it.deletedAt = System.currentTimeMillis() }
        Store.saveAll(this, all)
        Scheduler.cancel(this, t)
        Notifier.cancel(this, Notifier.nid(t.id))
        offerUndo("Deleted “${t.title}”") { undelete(t, false) }
        render()
    }

    private fun undelete(t: Task, redraw: Boolean = true) {
        val all = Store.all(this)
        all.find { it.id == t.id }?.let {
            it.deletedAt = 0L
            if (!it.done) Scheduler.schedule(this, it)
        }
        Store.saveAll(this, all)
        if (redraw) render()
    }

    private fun postponeDialog(t: Task) {
        val opts = arrayOf("In 1 hour", "Tomorrow (same time)", "In 2 days", "Next week", "Pick date & time…")
        AlertDialog.Builder(this).setTitle("Postpone \"${t.title}\"").setItems(opts) { _, i ->
            when (i) {
                0 -> applyPostpone(t, System.currentTimeMillis() + 3_600_000L)
                1 -> applyPostpone(t, TaskOps.shift(t, 1))
                2 -> applyPostpone(t, TaskOps.shift(t, 2))
                3 -> applyPostpone(t, TaskOps.shift(t, 7))
                else -> pickDateTime { applyPostpone(t, it) }
            }
        }.setNegativeButton("Cancel", null).show()
    }

    private fun applyPostpone(t: Task, at: Long) {
        TaskOps.setDue(this, t.id, at)
        Notifier.cancel(this, Notifier.nid(t.id))
        render()
    }

    // ---------------- dialogs ----------------
    private fun askText(title: String, hint: String = "", onOk: (String) -> Unit) {
        val input = EditText(this).apply { this.hint = hint }
        AlertDialog.Builder(this).setTitle(title).setView(input)
            .setPositiveButton("OK") { _, _ ->
                val s = input.text.toString().trim()
                if (s.isNotEmpty()) onOk(s)
            }
            .setNegativeButton("Cancel", null).show()
    }

    /** One dialog for adding a new task (existing = null) or editing one. */
    private fun taskDialog(existing: Task?) {
        val t = existing?.copy(subs = existing.subs.map { Sub(it.title, it.done) }.toMutableList())
            ?: Task(System.currentTimeMillis(), "")
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(18))
            setBackgroundColor(Look.p(this@MainActivity).bg)
        }

        fun field(label: String, value: String = "", multiline: Boolean = false, numeric: Boolean = false): EditText {
            val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(5), 0, dp(7)) }
            wrap.addView(tv(label.uppercase(Locale.getDefault()), 10f, true, true).apply { setPadding(dp(2), 0, 0, dp(5)) })
            val edit = EditText(this).apply {
                hint = value.ifBlank { label }
                if (value.isNotBlank()) setText(value)
                inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or (if (multiline) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0)
                if (multiline) minLines = 3 else setSingleLine()
            }
            soft(edit)
            wrap.addView(edit)
            box.addView(wrap)
            return edit
        }

        box.addView(tv(if (existing == null) "Create a task" else "Update task", 22f, true).apply { setPadding(0, 0, 0, dp(4)) })
        box.addView(tv("Keep it clear, prioritised and easy to act on.", 12f, false, true).apply { setPadding(0, 0, 0, dp(10)) })
        val title = field("Task title", t.title)
        voiceTarget = title
        val voiceBtn = btn("🎙 Speak task") {
            try {
                voiceLauncher.launch(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                )
            } catch (e: Exception) { Toast.makeText(this, "Speech recognition is not available", Toast.LENGTH_SHORT).show() }
        }
        val prio = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("High priority", "Medium priority", "Low priority"))
            setSelection(2 - t.priority)
            background = rounded(Look.p(this@MainActivity).card, dp(12).toFloat())
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }

        fun styleTaskAction(button: Button) {
            button.isAllCaps = false
            button.textSize = 14f
            button.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            button.setTextColor(Look.p(this).accent)
            button.background = rounded(Look.p(this).card, dp(12).toFloat())
            button.minHeight = dp(48)
            button.setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        val catBtn = Button(this).also { styleTaskAction(it) }
        fun refreshCat() { catBtn.text = "Category  ·  " + t.category.ifEmpty { "None" } }
        catBtn.setOnClickListener {
            val names = Store.categories(this)
            val opts = arrayOf("None") + names.toTypedArray() + arrayOf("＋ New category…")
            AlertDialog.Builder(this).setItems(opts) { _, i ->
                when {
                    i == 0 -> { t.category = ""; refreshCat() }
                    i <= names.size -> { t.category = names[i - 1]; refreshCat() }
                    else -> askText("New category") { s -> Store.addCategory(this, s); t.category = s; refreshCat() }
                }
            }.show()
        }

        val projectBtn = Button(this).also { styleTaskAction(it) }
        fun refreshProject() { projectBtn.text = "Project  ·  " + t.project.ifBlank { "None" } }
        projectBtn.setOnClickListener {
            val projects = V2Store.projects(this)
            val options = arrayOf("No project") + projects.toTypedArray() + arrayOf("＋ New project…")
            AlertDialog.Builder(this).setItems(options) { _, i ->
                when {
                    i == 0 -> t.project = ""
                    i <= projects.size -> t.project = projects[i - 1]
                    else -> askText("New project", "Project name") { name ->
                        val updated = V2Store.projects(this)
                        if (updated.none { it.equals(name, true) }) updated.add(name)
                        V2Store.saveList(this, "projects", updated)
                        t.project = name
                        refreshProject()
                    }
                }
                refreshProject()
            }.show()
        }

        val dueBtn = Button(this).also { styleTaskAction(it) }
        fun refreshDue() {
            dueBtn.text = "Due date  ·  " + (if (t.due > 0) DateFormat.format("EEE d MMM, h:mm a", t.due).toString() else "Not set")
        }
        dueBtn.setOnClickListener {
            AlertDialog.Builder(this).setItems(arrayOf("Pick date & time…", "No due time")) { _, i ->
                if (i == 0) pickDateTime { t.due = it; refreshDue() } else { t.due = 0L; refreshDue() }
            }.show()
        }

        val repBtn = Button(this).also { styleTaskAction(it) }
        val repNames = arrayOf("Doesn't repeat", "Repeats daily", "Repeats weekly", "Repeats monthly")
        fun refreshRep() { repBtn.text = repNames[t.repeat] }
        repBtn.setOnClickListener {
            AlertDialog.Builder(this).setItems(repNames) { _, i -> t.repeat = i; refreshRep() }.show()
        }

        val est = field("Estimated minutes · optional", if (t.estimate > 0) t.estimate.toString() else "", numeric = true)
        val notes = field("Notes · optional", t.notes, multiline = true)

        val subBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun renderSubs() {
            val pal = Look.p(this)
            subBox.removeAllViews()
            t.subs.forEach { s ->
                subBox.addView(row(
                    CheckBox(this).apply {
                        text = s.title
                        isChecked = s.done
                        setTextColor(pal.text)
                        buttonTintList = ColorStateList.valueOf(pal.accent)
                        setOnCheckedChangeListener { _, on -> s.done = on }
                    }.weighted(),
                    tv("✕", 18f).apply {
                        setPadding(dp(12), dp(8), dp(8), dp(8))
                        setOnClickListener { t.subs.remove(s); renderSubs() }
                    }
                ))
            }
        }
        val subInput = EditText(this).apply {
            hint = "Add a subtask"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine()
        }.also { soft(it) }
        val subAdd = btn("Add") {
            val s = subInput.text.toString().trim()
            if (s.isNotEmpty()) { t.subs.add(Sub(s)); subInput.setText(""); renderSubs() }
        }

        box.addView(tv("PRIORITY", 10f, true, true).apply { setPadding(dp(2), dp(8), 0, dp(4)) })
        listOf<View>(voiceBtn, prio).forEach { box.addView(it) }
        box.addView(tv("ORGANISE", 10f, true, true).apply { setPadding(dp(2), dp(12), 0, dp(4)) })
        listOf<View>(catBtn, projectBtn, dueBtn, repBtn, tv("SUBTASKS", 10f, true, true), subBox, row(subInput.weighted(), subAdd)).forEach { box.addView(it) }
        refreshCat(); refreshProject(); refreshDue(); refreshRep(); renderSubs()

        val builder = AlertDialog.Builder(this)
            .setView(ScrollView(this).apply { isFillViewport = true; addView(box) })
            .setPositiveButton("Save") { _, _ ->
                val s = title.text.toString().trim()
                if (s.isEmpty()) return@setPositiveButton
                t.title = s
                t.priority = 2 - prio.selectedItemPosition
                t.estimate = est.text.toString().toIntOrNull() ?: 0
                t.notes = notes.text.toString().trim()
                if (t.repeat > 0 && t.due == 0L) t.due = TaskOps.nextDue(t)
                val all = Store.tasks(this)
                val idx = all.indexOfFirst { it.id == t.id }
                if (idx >= 0) all[idx] = t else all.add(t)
                Store.save(this, all)
                Scheduler.cancel(this, t)
                Scheduler.schedule(this, t)
                render()
            }
            .setNegativeButton("Cancel", null)
        if (existing != null && !existing.done) {
            builder.setNeutralButton("Focus on this") { _, _ ->
                startFocusForTask(existing)
            }
        }
        builder.create().also { dialog ->
            dialog.setOnShowListener {
                dialog.window?.setBackgroundDrawable(rounded(Look.p(this).card, dp(22).toFloat()))
                dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, (resources.displayMetrics.heightPixels * 0.88f).toInt())
                dialog.window?.setGravity(android.view.Gravity.BOTTOM)
                dialog.window?.attributes = dialog.window?.attributes?.apply { dimAmount = 0.48f }
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(Look.p(this).accent)
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setTextColor(Look.p(this).text)
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(Look.p(this).sub)
            }
        }.show()
    }

    // ---- templates ----
    private fun templatesDialog() {
        val list = Store.templates(this)
        val names = list.map { it.name }.toTypedArray() + arrayOf("＋ New template…")
        AlertDialog.Builder(this).setTitle("Templates").setItems(names) { _, i ->
            if (i < list.size) templateActions(list[i], list) else newTemplateDialog()
        }.setNegativeButton("Close", null).show()
    }

    private fun templateActions(tp: Template, list: MutableList<Template>) {
        AlertDialog.Builder(this).setTitle(tp.name)
            .setItems(arrayOf("Add as a task with checklist", "Delete template")) { _, i ->
                if (i == 0) {
                    val t = Task(System.currentTimeMillis(), tp.name)
                    t.subs = tp.items.map { Sub(it) }.toMutableList()
                    val all = Store.tasks(this)
                    all.add(t)
                    Store.save(this, all)
                    render()
                } else {
                    list.remove(tp)
                    Store.saveTemplates(this, list)
                }
            }.show()
    }

    private fun newTemplateDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val name = EditText(this).apply { hint = "Template name" }
        val items = EditText(this).apply {
            hint = "Items, one per line"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 4
        }
        box.addView(name); box.addView(items)
        AlertDialog.Builder(this).setTitle("New template").setView(box)
            .setPositiveButton("Save") { _, _ ->
                val n = name.text.toString().trim()
                val lines = items.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
                if (n.isNotEmpty() && lines.isNotEmpty()) {
                    val list = Store.templates(this)
                    list.add(Template(n, lines))
                    Store.saveTemplates(this, list)
                }
            }
            .setNegativeButton("Cancel", null).show()
    }

    // ---- important dates ----
    private fun dateDialog() {
        val d = ImportantDate(System.currentTimeMillis(), "", 2, 0L, false)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val title = EditText(this).apply { hint = "e.g. Passport expiry, Amma's birthday" }
        val yearly = CheckBox(this).apply { text = "Repeat every year" }
        val typeBtn = Button(this)
        val dateBtn = Button(this)
        fun refresh() {
            typeBtn.text = "Type: " + Store.typeLabel(d.type)
            dateBtn.text = "Date: " + (if (d.date > 0) DateFormat.format("EEE d MMM yyyy", d.date).toString() else "tap to pick")
        }
        typeBtn.setOnClickListener {
            AlertDialog.Builder(this).setItems(Store.TYPES) { _, i ->
                d.type = i
                yearly.isChecked = (i == 0)     // birthdays repeat by default
                refresh()
            }.show()
        }
        dateBtn.setOnClickListener {
            val k = Calendar.getInstance()
            if (d.date > 0) k.timeInMillis = d.date
            DatePickerDialog(this, { _, y, m, day ->
                val c = Calendar.getInstance()
                c.set(y, m, day, 9, 0, 0)
                c.set(Calendar.MILLISECOND, 0)
                d.date = c.timeInMillis
                refresh()
            }, k.get(Calendar.YEAR), k.get(Calendar.MONTH), k.get(Calendar.DAY_OF_MONTH)).show()
        }
        listOf<View>(title, typeBtn, dateBtn, yearly).forEach { box.addView(it) }
        refresh()

        AlertDialog.Builder(this).setTitle("New important date").setView(box)
            .setPositiveButton("Save") { _, _ ->
                val s = title.text.toString().trim()
                if (s.isEmpty() || d.date == 0L) {
                    Toast.makeText(this, "Enter a name and pick a date", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                d.title = s
                d.yearly = yearly.isChecked
                val k = Calendar.getInstance().apply { timeInMillis = d.date }
                while (d.yearly && k.timeInMillis < System.currentTimeMillis()) k.add(Calendar.YEAR, 1)
                d.date = k.timeInMillis
                val list = Store.dates(this)
                list.add(d)
                Store.saveDates(this, list)
                Scheduler.scheduleDate(this, d)
                showDates = true
                render()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun deleteDate(d: ImportantDate) {
        AlertDialog.Builder(this).setMessage("Delete \"${d.title}\"?")
            .setPositiveButton("Delete") { _, _ ->
                val list = Store.dates(this)
                list.removeAll { it.id == d.id }
                Store.saveDates(this, list)
                Scheduler.cancelDate(this, d)
                render()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun pickDateTime(onPicked: (Long) -> Unit) {
        val k = Calendar.getInstance()
        DatePickerDialog(this, { _, y, m, d ->
            TimePickerDialog(this, { _, h, min ->
                k.set(y, m, d, h, min, 0); k.set(Calendar.MILLISECOND, 0)
                onPicked(k.timeInMillis)
            }, k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE), false).show()
        }, k.get(Calendar.YEAR), k.get(Calendar.MONTH), k.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun pickTime(initial: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(this, { _, h, m -> onPicked(h * 60 + m) }, initial / 60, initial % 60, false).show()
    }

    private fun chooseAppsDialog(onSaved: (() -> Unit)? = null) {
        val current = Store.apps(this).toMutableSet()
        val checked = BooleanArray(allApps.size) { allApps[it].pkg in current }
        AlertDialog.Builder(this)
            .setTitle("Apps to show")
            .setMultiChoiceItems(allApps.map { it.label }.toTypedArray(), checked) { _, i, on ->
                if (on) current.add(allApps[i].pkg) else current.remove(allApps[i].pkg)
            }
            .setPositiveButton("Save") { _, _ -> Store.setApps(this, current); render(); onSaved?.invoke() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun withPin(action: () -> Unit) {
        if (!FeatureExtras.hasPin(this)) { pinDialog(setupOnly = true, onSuccess = action); return }
        pinDialog(setupOnly = false, onSuccess = action)
    }

    private fun pinDialog(setupOnly: Boolean, onSuccess: () -> Unit) {
        val input = EditText(this).apply { hint = if (setupOnly) "Create a 4–8 digit PIN" else "Enter PIN"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(12), dp(22), 0); addView(input) }
        AlertDialog.Builder(this).setTitle(if (setupOnly) "Protect Priority Mode" else "Enter PIN")
            .setMessage(if (setupOnly) "This PIN protects app-list changes and locked apps. Keep it safe; there is no cloud recovery." else null)
            .setView(box).setPositiveButton(if (setupOnly) "Continue" else "Unlock", null).setNegativeButton("Cancel", null).create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val pin = input.text.toString()
                        if (pin.length !in 4..8) { input.error = "Use 4 to 8 digits"; return@setOnClickListener }
                        if (setupOnly) {
                            val confirm = EditText(this).apply { hint = "Confirm PIN"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD }
                            AlertDialog.Builder(this).setTitle("Confirm PIN").setView(confirm)
                                .setPositiveButton("Save") { _, _ ->
                                    if (confirm.text.toString() == pin) { FeatureExtras.setPin(this, pin); actionSafe(onSuccess) }
                                    else Toast.makeText(this, "PINs did not match", Toast.LENGTH_LONG).show()
                                }.setNegativeButton("Cancel", null).show()
                        } else {
                            val valid = FeatureExtras.checkPin(this, pin)
                            if (valid) {
                                actionSafe(onSuccess)
                                dialog.dismiss()
                            } else input.error = "Incorrect PIN"
                        }
                        if (setupOnly) dialog.dismiss()
                    }
                }
                dialog.show()
            }
    }

    private fun actionSafe(action: () -> Unit) { try { action() } catch (e: Exception) { android.util.Log.e("PriorityMode", "Protected action failed", e) } }

    private fun changePin() {
        if (!FeatureExtras.hasPin(this)) { pinDialog(true) { Toast.makeText(this, "PIN saved", Toast.LENGTH_SHORT).show() }; return }
        pinDialog(false) {
            val next = EditText(this).apply { hint = "New 4–8 digit PIN"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD }
            AlertDialog.Builder(this).setTitle("Change security PIN").setView(next).setPositiveButton("Continue") { _, _ ->
                val value = next.text.toString()
                if (value.length !in 4..8) { Toast.makeText(this, "Use 4 to 8 digits", Toast.LENGTH_LONG).show(); return@setPositiveButton }
                val confirm = EditText(this).apply { hint = "Confirm new PIN"; inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD }
                AlertDialog.Builder(this).setTitle("Confirm new PIN").setView(confirm).setPositiveButton("Save") { _, _ ->
                    if (confirm.text.toString() == value) { FeatureExtras.setPin(this, value); Toast.makeText(this, "PIN changed", Toast.LENGTH_SHORT).show() }
                    else Toast.makeText(this, "PINs did not match", Toast.LENGTH_LONG).show()
                }.setNegativeButton("Cancel", null).show()
            }.setNegativeButton("Cancel", null).show()
        }
    }

    @Suppress("DEPRECATION")
    private fun hasUsageAccess(): Boolean {
        val op = getSystemService(APP_OPS_SERVICE) as AppOpsManager
        return op.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
    }

    private fun launchApp(app: AppEntry) {
        val limit = FeatureExtras.limits(this)[app.pkg] ?: 0
        val usedMs = if (hasUsageAccess()) FeatureExtras.usageToday(this, app.pkg) else 0L
        if (limit > 0) {
            if (!hasUsageAccess()) {
                AlertDialog.Builder(this).setMessage("Allow Usage access to enforce daily app limits.")
                    .setPositiveButton("Open settings") { _, _ -> try { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Exception) {} }
                    .setNegativeButton("Cancel", null).show()
                return
            }
            if (usedMs >= limit * 60_000L) {
                AlertDialog.Builder(this).setTitle("Daily limit reached")
                    .setMessage("${app.label} has reached its ${limit}-minute daily limit.")
                    .setPositiveButton("OK", null).show()
                return
            }
        }
        val proceed: () -> Unit = {
            if (app.pkg in FeatureExtras.lockedApps(this)) {
                withPin { try { startActivity(app.intent) } catch (_: Exception) {} }
            } else try { startActivity(app.intent) } catch (_: Exception) {}
        }
        if (V2Store.bool(this, "launch_pause_enabled", false) && IntelligentLauncher.isDistracting(this, app.pkg)) {
            showMindfulLaunchPause(app, usedMs, proceed)
        } else {
            proceed()
        }
    }

    private fun showMindfulLaunchPause(app: AppEntry, usedMs: Long, onOpen: () -> Unit) {
        val usedMin = (usedMs / 60_000L).toInt()
        val msg = buildString {
            append("Take a breath — is opening ${app.label} intentional right now?")
            if (usedMin > 0) append("\n\nAlready used today: ${Store.fmtDur(usedMin)}")
        }
        var secondsLeft = 5
        val dialog = AlertDialog.Builder(this)
            .setTitle("Mindful pause · $secondsLeft s")
            .setMessage(msg)
            .setPositiveButton("Open anyway") { _, _ -> onOpen() }
            .setNegativeButton("Back to priorities", null)
            .create()
        val pauseTick = object : Runnable {
            override fun run() {
                if (!dialog.isShowing) return
                if (secondsLeft > 0) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = false
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.text = "Wait ${secondsLeft}s"
                    dialog.setTitle("Mindful pause · ${secondsLeft}s")
                    secondsLeft--
                    handler.postDelayed(this, 1000L)
                } else {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = true
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.text = "Open anyway"
                    dialog.setTitle("Ready to decide")
                }
            }
        }
        dialog.setOnShowListener { handler.post(pauseTick) }
        dialog.setOnDismissListener { handler.removeCallbacks(pauseTick) }
        dialog.show()
    }

    private fun protectAppsDialog() = withPin {
        val locked = FeatureExtras.lockedApps(this).toMutableSet()
        val checks = BooleanArray(allApps.size) { allApps[it].pkg in locked }
        AlertDialog.Builder(this).setTitle("Require PIN for these apps")
            .setMultiChoiceItems(allApps.map { it.label }.toTypedArray(), checks) { _, i, on ->
                if (on) locked.add(allApps[i].pkg) else locked.remove(allApps[i].pkg)
            }.setPositiveButton("Save") { _, _ -> FeatureExtras.setLockedApps(this, locked) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun usageLimitsDialog() {
        val options = allApps.map { it.label }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Choose app for daily limit").setItems(options) { _, index ->
            val app = allApps[index]
            val current = FeatureExtras.limits(this)[app.pkg] ?: 0
            val input = EditText(this).apply { hint = "Minutes per day (0 = unlimited)"; inputType = InputType.TYPE_CLASS_NUMBER; if (current > 0) setText(current.toString()) }
            AlertDialog.Builder(this).setTitle("${app.label} daily limit").setMessage("Enforced when opening it from Priority Mode; Android does not let this launcher forcibly close other apps.")
                .setView(input).setPositiveButton("Save") { _, _ -> FeatureExtras.setLimit(this, app.pkg, input.text.toString().toIntOrNull() ?: 0) }
                .setNegativeButton("Cancel", null).show()
        }.setNegativeButton("Cancel", null).show()
    }

    private fun backupExport() {
        backupExportLauncher.launch(
            Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "priority-mode-backup.pmbackup")
        )
    }
    private fun backupImport() {
        backupImportLauncher.launch(
            Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE)
        )
    }

    private fun appearanceSettingsDialog() {
        val saver = Store.bool(this, "saver", false)
        val dim = Store.bool(this, "dim", true)
        val floating = Store.bool(this, "floating", false)
        val options = arrayOf(
            "Soft adaptive theme · ${if (saver) "Power-saving look is active" else "Default"}",
            "Black power-saving look: ${if (saver) "ON" else "OFF"}",
            "Dim screen in power-saving look: ${if (dim) "ON" else "OFF"}",
            "Floating task window: ${if (floating) "ON" else "OFF"}"
        )
        AlertDialog.Builder(this).setTitle("Appearance & power saving")
            .setItems(options) { _, which -> when (which) {
                0 -> { Store.setBool(this, "saver", false); recreate() }
                1 -> { Store.setBool(this, "saver", !saver); recreate() }
                2 -> { Store.setBool(this, "dim", !dim); recreate() }
                3 -> toggleFloating(!floating)
            } }.setNegativeButton("Close", null).show()
    }

    private fun bedtimeSettingsDialog() {
        val options = arrayOf(
            "Bedtime starts · ${Store.fmt(Store.winStart(this))}",
            "Bedtime ends · ${Store.fmt(Store.winEnd(this))}",
            "Wake-up time · ${Store.fmt(Store.wake(this))}"
        )
        AlertDialog.Builder(this).setTitle("Bedtime & wake-up")
            .setItems(options) { _, which -> when (which) {
                0 -> pickTime(Store.winStart(this)) { Store.setInt(this, "winStart", it); render() }
                1 -> pickTime(Store.winEnd(this)) { Store.setInt(this, "winEnd", it); render() }
                2 -> pickTime(Store.wake(this)) { Store.setInt(this, "wake", it); Scheduler.scheduleBriefing(this); render() }
            } }.setNegativeButton("Close", null).show()
    }

    private fun reminderSettingsDialog() {
        val beep = Store.bool(this, "beep", true)
        val quietHigh = Store.bool(this, "quietHigh", true)
        val options = arrayOf(
            "Reminder beep: ${if (beep) "ON" else "OFF"}",
            "Test reminder sound and notification",
            "Quiet hours start · ${Store.fmt(Store.quietStart(this))}",
            "Quiet hours end · ${Store.fmt(Store.quietEnd(this))}",
            "Allow high-priority alerts during quiet hours: ${if (quietHigh) "ON" else "OFF"}",
            "Missed reminders (${Store.missed(this).size})"
        )
        AlertDialog.Builder(this).setTitle("Quiet hours & reminders")
            .setItems(options) { _, which -> when (which) {
                0 -> Store.setBool(this, "beep", !beep)
                1 -> Notifier.test(this)
                2 -> pickTime(Store.quietStart(this)) { Store.setInt(this, "quietStart", it); render() }
                3 -> pickTime(Store.quietEnd(this)) { Store.setInt(this, "quietEnd", it); render() }
                4 -> Store.setBool(this, "quietHigh", !quietHigh)
                5 -> showMissedReminders()
            } }.setNegativeButton("Close", null).show()
    }

    private fun advancedSettingsDialog() {
        val items = arrayOf(
            "Permissions & reliability", "Security PIN", "Protect selected apps with PIN",
            "Daily app usage limits", "App layout & accessibility", "Bedtime custom questions", "Export backup",
            "Restore backup", "Missed reminders", "Floating task window", "Refresh home-screen widget",
            "Assistant, planning & sync tools", "Automation rules & quick actions"
        )
        AlertDialog.Builder(this).setTitle("Advanced settings")
            .setItems(items) { _, which -> when (which) {
                0 -> permissionsDialog()
                1 -> changePin()
                2 -> protectAppsDialog()
                3 -> usageLimitsDialog()
                4 -> appLayoutDialog()
                5 -> bedtimeQuestionsDialog()
                6 -> backupExport()
                7 -> backupImport()
                8 -> showMissedReminders()
                9 -> toggleFloating(!Store.bool(this, "floating", false))
                10 -> { PriorityWidgetProvider.refresh(this); Toast.makeText(this, "Widget refreshed", Toast.LENGTH_SHORT).show() }
                11 -> V3Hub.show(this)
                12 -> automationDialog()
            } }.setNegativeButton("Close", null).show()
    }

    private fun bedtimeQuestionsDialog() {
        val prefs = getSharedPreferences("pm_bedtime_questions", MODE_PRIVATE)
        val questions = (prefs.getString("questions", "") ?: "").split("\n").map { it.trim() }.filter { it.isNotBlank() }.toMutableList()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), 0) }
        val input = EditText(this).apply { hint = "e.g. What went well today?"; minLines = 2; maxLines = 3; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE }
        box.addView(tv("Add questions that Priority Mode should ask when you disconnect for the night.", 13f, muted = true))
        box.addView(input)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun refresh() {
            list.removeAllViews()
            questions.forEachIndexed { index, q ->
                list.addView(cardRow(tv(q, 14f, true).weighted(), btn("Remove") { questions.removeAt(index); refresh() }))
            }
        }
        box.addView(btn("Add question") { val q=input.text.toString().trim(); if(q.isNotBlank() && q !in questions && questions.size<10){questions.add(q);input.setText("");refresh()} else if(questions.size>=10) Toast.makeText(this,"You can add up to 10 questions",Toast.LENGTH_SHORT).show() })
        box.addView(tv("Your questions", 16f, true)); box.addView(list); refresh()
        AlertDialog.Builder(this).setTitle("Bedtime custom questions")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Save") { _, _ -> prefs.edit().putString("questions", questions.joinToString("\n")).apply(); Toast.makeText(this,"Bedtime questions saved",Toast.LENGTH_SHORT).show() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showMissedReminders() {
        val ids = Store.missed(this)
        val tasks = Store.tasks(this).filter { ids.contains(it.id) && !it.done }
        val lines = tasks.map { "• ${it.title}" }
        AlertDialog.Builder(this)
            .setTitle("Missed reminders")
            .setMessage(if (lines.isEmpty()) "No missed reminders." else lines.joinToString("\n"))
            .setPositiveButton("Clear history") { _, _ -> Store.clearMissed(this) }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun toggleFloating(on: Boolean) {
        if (!on) {
            Store.setBool(this, "floating", false)
            FloatingService.stop(this)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Allow \"Display over other apps\", then turn Floating window on again", Toast.LENGTH_LONG).show()
            try { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
            catch (e: Exception) {}
            return
        }
        Store.setBool(this, "floating", true)
        FloatingService.start(this)
    }

    private fun permissionsDialog() {
        FocusSupport.showOemReliabilityDialog(this)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        focusHandler.removeCallbacksAndMessages(null)
        focusDialog?.let { try { it.dismiss() } catch (_: Exception) {} }
        focusDialog = null
        super.onDestroy()
    }
}

package com.photoai.prioritymode

import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.speech.RecognizerIntent
import android.app.Activity
import android.widget.Toast
import android.text.InputType
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity

/** Shown when your internet goes off inside the bedtime window (or when you tap the bedtime notification). */
class BedtimeActivity : AppCompatActivity() {

    private lateinit var root: LinearLayout
    private var planInput: EditText? = null
    private val answerFields = mutableListOf<Pair<Int, EditText>>()
    private val VOICE_PLAN = 4301

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(if (Store.bool(this, "saver", false)) androidx.appcompat.R.style.Theme_AppCompat_NoActionBar else androidx.appcompat.R.style.Theme_AppCompat_DayNight_NoActionBar)
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        Notifier.cancel(this, 3)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(24), dp(20), dp(24)) }
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
        applySaverLook(scroll)
        applyEdgeToEdgeInsets(scroll)
        render()
    }

    override fun onPause() {
        saveAllAnswers()
        super.onPause()
    }

    private fun saveAllAnswers() {
        if (answerFields.isEmpty()) return
        val answerPrefs = getSharedPreferences("pm_bedtime_answers", MODE_PRIVATE)
        val todayKey = Store.today()
        val editor = answerPrefs.edit()
        answerFields.forEach { (index, field) ->
            editor.putString("${todayKey}_$index", field.text.toString())
        }
        editor.apply()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == VOICE_PLAN && resultCode == Activity.RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) planInput?.setText(spoken)
        }
    }

    private fun render() {
        saveAllAnswers()
        answerFields.clear()
        root.removeAllViews()
        val pal = Look.p(this)
        val day = Store.planDay()
        val label = if (day == Store.today()) "today" else "tomorrow"
        val all = Store.tasks(this)
        val plan = all.filter { !it.done && it.planDay == day }   // already-entered plan is prefilled

        root.addView(tv("Plan for $label", 28f, true))
        val mins = plan.sumOf { it.estimate }
        if (mins > 0) root.addView(tv("Estimated time: ${Store.fmtDur(mins)}", 14f, muted = true))

        // ---- top 3 + extras ----
        root.addView(tv("\n★ Top 3 must-dos", 18f, true))
        if (plan.isEmpty()) root.addView(tv("Add the three things that matter most"))
        plan.forEachIndexed { i, t ->
            if (i == 3) root.addView(tv("\nAlso", 18f, true))
            root.addView(row(
                tv("${if (i < 3) "★" else "•"} ${t.title}", 18f).weighted(),
                tv("✕", 20f).apply {
                    setPadding(24, 12, 24, 12)
                    setOnClickListener { t.planDay = ""; Store.save(this@BedtimeActivity, all); render() }
                }
            ))
        }

        val input = EditText(this).apply {
            hint = "Add to $label's plan"
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine()
        }.also { soft(it) }
        planInput = input
        root.addView(row(input.weighted(), btn("🎙") {
            try { startActivityForResult(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), VOICE_PLAN) }
            catch (_: Exception) { Toast.makeText(this, "Speech recognition is not available", Toast.LENGTH_SHORT).show() }
        }, btn("Add") {
            val s = input.text.toString().trim()
            if (s.isNotEmpty()) {
                all.add(Task(System.currentTimeMillis(), s, 2, 0L, day))
                Store.save(this, all)
                render()
            }
        }))

        // ---- quick-pick from unfinished tasks / evening review ----
        val rest = all.filter { !it.done && it.planDay != day }.take(8)
        if (rest.isNotEmpty()) {
            root.addView(tv("\nStill pending – finished any?", 18f, true))
            rest.forEach { t ->
                val cb = CheckBox(this).apply {
                    text = t.title
                    textSize = 16f
                    setTextColor(pal.text)
                    buttonTintList = android.content.res.ColorStateList.valueOf(pal.accent)
                    setOnCheckedChangeListener { _, on ->
                        if (on) {
                            TaskOps.complete(this@BedtimeActivity, t.id)
                            render()
                        }
                    }
                }.weighted()
                root.addView(row(cb, btn("+ $label") {
                    t.planDay = day; Store.save(this, all); render()
                }))
            }
        }

        // ---- user-customised evening reflection questions ----
        val qPrefs = getSharedPreferences("pm_bedtime_questions", MODE_PRIVATE)
        val questions = (qPrefs.getString("questions", "") ?: "").split("\n").map { it.trim() }.filter { it.isNotBlank() }
        if (questions.isNotEmpty()) {
            root.addView(tv("\nYour evening questions", 18f, true))
            val answerPrefs = getSharedPreferences("pm_bedtime_answers", MODE_PRIVATE)
            val todayKey = Store.today()
            questions.forEachIndexed { index, question ->
                root.addView(tv(question, 15f, true).apply { setPadding(0, dp(8), 0, dp(4)) })
                val answer = EditText(this).apply {
                    hint = "Your answer (optional)"
                    minLines = 2
                    maxLines = 4
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    setText(answerPrefs.getString("${todayKey}_$index", "") ?: "")
                }.also { soft(it) }
                answerFields.add(index to answer)
                root.addView(answer)
                answer.setOnFocusChangeListener { _, hasFocus -> if (!hasFocus) answerPrefs.edit().putString("${todayKey}_$index", answer.text.toString()).apply() }
            }
            root.addView(btn("Save my answers", wide = true) {
                saveAllAnswers()
                currentFocus?.clearFocus()
                val imm = getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                imm.hideSoftInputFromWindow(root.windowToken, 0)
                Toast.makeText(this, "Your answers are saved on this phone", Toast.LENGTH_SHORT).show()
            })
        }

        // ---- wake-up time and phone alarm ----
        val wake = Store.wake(this)
        root.addView(tv("\nWake-up time", 18f, true))
        root.addView(btn("${Store.fmt(wake)}  (tap to change)") {
            TimePickerDialog(this, { _, h, m ->
                Store.setInt(this, "wake", h * 60 + m)
                Scheduler.scheduleBriefing(this)
                render()
            }, wake / 60, wake % 60, false).show()
        })
        root.addView(btn("Set phone alarm for this time") {
            val w = Store.wake(this)
            try {
                startActivity(
                    Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, w / 60)
                        .putExtra(AlarmClock.EXTRA_MINUTES, w % 60)
                        .putExtra(AlarmClock.EXTRA_MESSAGE, "Priority Mode")
                )
            } catch (e: Exception) {}
        })

        root.addView(btn("Done – good night") { finish() })
    }
}

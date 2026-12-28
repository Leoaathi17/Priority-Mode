package com.photoai.prioritymode

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.content.Context

/**
 * Large circular countdown ring rendered directly inside the Focus tab.
 */
class FocusRingView(context: Context) : View(context) {
    var progressFraction: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }
    var centerText: String = "25:00"
        set(value) {
            field = value
            invalidate()
        }
    var subText: String = "Ready to focus"
        set(value) {
            field = value
            invalidate()
        }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val p = Look.p(context)
        val stroke = context.dp(12).toFloat()
        val pad = stroke + context.dp(8).toFloat()
        val side = minOf(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val r = (side / 2f - pad).coerceAtLeast(10f)
        val bounds = RectF(cx - r, cy - r, cx + r, cy + r)

        trackPaint.color = p.border
        trackPaint.strokeWidth = stroke
        progressPaint.color = p.accent
        progressPaint.strokeWidth = stroke

        canvas.drawArc(bounds, -90f, 360f, false, trackPaint)
        if (progressFraction > 0f) {
            canvas.drawArc(bounds, -90f, 360f * progressFraction, false, progressPaint)
        }

        timePaint.color = p.text
        timePaint.textSize = (side * 0.21f).coerceAtLeast(context.dp(24).toFloat())
        val baseline = cy - (timePaint.ascent() + timePaint.descent()) / 2f - context.dp(6)
        canvas.drawText(centerText, cx, baseline, timePaint)

        subPaint.color = p.sub
        subPaint.textSize = context.dp(12).toFloat()
        canvas.drawText(subText.take(26), cx, baseline + context.dp(24), subPaint)
    }
}

/**
 * Consistent dark-themed bottom sheet and quick-capture UI helpers so dialogs match the deep navy/OLED look.
 */
object AppDialogs {

    fun showBottomSheet(activity: Activity, title: String, contentView: View): AlertDialog {
        val pal = Look.p(activity)
        val wrap = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dp(18), activity.dp(14), activity.dp(18), activity.dp(18))
            background = roundedBordered(pal.card, activity.dp(24).toFloat(), pal.border, activity.dp(1))
        }
        val handle = View(activity).apply {
            background = rounded(pal.border, activity.dp(3).toFloat())
        }
        wrap.addView(handle, LinearLayout.LayoutParams(activity.dp(42), activity.dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = activity.dp(12)
        })
        wrap.addView(activity.tv(title, 20f, true).apply {
            setPadding(0, 0, 0, activity.dp(10))
        })
        wrap.addView(contentView)

        val dialog = AlertDialog.Builder(activity)
            .setView(ScrollView(activity).apply { addView(wrap) })
            .create()
        dialog.setOnShowListener {
            dialog.window?.apply {
                setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
                setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setGravity(Gravity.BOTTOM)
                attributes = attributes?.apply { dimAmount = 0.55f }
            }
        }
        dialog.show()
        return dialog
    }

    /** Sleek 1-tap Quick Capture sheet for Tasks, Expenses, Focus, and Notes. */
    fun showQuickCapture(
        activity: Activity,
        onQuickTask: (String) -> Unit,
        onOpenTaskEditor: () -> Unit,
        onAddExpense: () -> Unit,
        onStartFocus: (Int) -> Unit,
        onAddNote: () -> Unit
    ) {
        val pal = Look.p(activity)
        val body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        var sheetRef: AlertDialog? = null

        val input = EditText(activity).apply {
            hint = "Type task: e.g. Pay bill tomorrow 5pm !high 15m"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setSingleLine()
        }.also { activity.soft(it) }

        val addBtn = activity.btn("Add", primary = true) {
            val raw = input.text.toString().trim()
            if (raw.isNotEmpty()) {
                sheetRef?.dismiss()
                onQuickTask(raw)
            }
        }
        body.addView(activity.row(input.weighted(), View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(activity.dp(8), 1)
        }, addBtn))

        body.addView(activity.tv("QUICK ACTIONS", 10f, true, true).apply {
            setPadding(0, activity.dp(16), 0, activity.dp(8))
        })

        fun tile(label: String, sub: String, onClick: () -> Unit): View =
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBordered(pal.surface2, activity.dp(16).toFloat(), pal.border, activity.dp(1))
                setPadding(activity.dp(14), activity.dp(12), activity.dp(14), activity.dp(12))
                isClickable = true
                isFocusable = true
                addView(activity.tv(label, 14f, true))
                addView(activity.tv(sub, 11f, muted = true).apply { setPadding(0, activity.dp(2), 0, 0) })
                setOnClickListener {
                    sheetRef?.dismiss()
                    onClick()
                }
            }

        val r1 = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        r1.addView(tile("Full Task", "Date, subtasks, project") { onOpenTaskEditor() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = activity.dp(6) })
        r1.addView(tile("Log Expense ₹", "Track or import spend") { onAddExpense() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = activity.dp(6) })
        body.addView(r1)

        val r2 = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        r2.addView(tile("Quick Note", "Capture a thought") { onAddNote() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = activity.dp(6); topMargin = activity.dp(8) })
        r2.addView(tile("Focus 25m", "Start deep work now") { onStartFocus(25 * 60) },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = activity.dp(6); topMargin = activity.dp(8) })
        body.addView(r2)

        body.addView(activity.tv("INSTANT FOCUS", 10f, true, true).apply {
            setPadding(0, activity.dp(14), 0, activity.dp(6))
        })
        val focusRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(5 to "5 min", 15 to "15 min", 25 to "25 min", 45 to "45 min").forEachIndexed { idx, (m, lbl) ->
            focusRow.addView(activity.btn(lbl) {
                sheetRef?.dismiss()
                onStartFocus(m * 60)
            }, LinearLayout.LayoutParams(0, activity.dp(44), 1f).apply {
                if (idx > 0) marginStart = activity.dp(6)
            })
        }
        body.addView(focusRow)

        sheetRef = showBottomSheet(activity, "Quick capture", body)
    }

    /** Creates a clean dark-styled AlertDialog wrapper for standard text menus and confirmations. */
    fun darkTitleView(activity: Activity, title: String, subtitle: String? = null): View {
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dp(20), activity.dp(16), activity.dp(20), activity.dp(6))
        }
        box.addView(activity.tv(title, 18f, true))
        if (!subtitle.isNullOrBlank()) {
            box.addView(activity.tv(subtitle, 12f, muted = true).apply { setPadding(0, activity.dp(3), 0, 0) })
        }
        return box
    }
}

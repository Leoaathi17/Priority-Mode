package com.photoai.prioritymode

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.abs

/** Colours for one look. */
class Palette(val bg: Int, val card: Int, val text: Int, val sub: Int, val accent: Int, val warn: Int) {
    /** High-contrast foreground colour for text placed on top of [accent] surfaces. */
    val onAccent: Int get() = PriorityLogic.readableOn(accent, bg, text)
}

object Look {
    private fun h(s: String) = Color.parseColor(s)

    fun night(c: Context) =
        (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** Soft sage-teal on warm off-white by day, soft slate by night. Black/grey if power-saving look is on. */
    // V7.0 visual direction: deep navy surfaces, soft white typography,
    // and a restrained lime accent with high-contrast dark ink on lime controls.
    fun p(c: Context): Palette = when {
        Store.bool(c, "saver", false) ->
            Palette(h("#000000"), h("#101010"), h("#E0E0E0"), h("#858585"), h("#BDBDBD"), h("#BDBDBD"))
        else ->
            Palette(h("#101827"), h("#1B2A40"), h("#F4F7FC"), h("#A8B6C9"), h("#C9F29B"), h("#FF8B83"))
    }

    fun onAccent(c: Context): Int = p(c).onAccent
}

fun Context.dp(n: Int) = (n * resources.displayMetrics.density).toInt()

fun rounded(color: Int, radius: Float) = GradientDrawable().apply { setColor(color); cornerRadius = radius }

/** Bold text at 17-19sp is treated as a section heading and gets the accent colour. */
fun Context.tv(s: String, size: Float = 16f, bold: Boolean = false, muted: Boolean = false) = TextView(this).apply {
    val p = Look.p(context)
    text = s
    textSize = size * if (V2Store.bool(this@tv, "large_text", false)) 1.12f else 1f
    setTypeface(Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL))
    setTextColor(
        when {
            muted -> p.sub
            bold && size in 17f..19f -> p.accent
            else -> p.text
        }
    )
}

fun Context.btn(s: String, wide: Boolean = false, onClick: () -> Unit) =
    Button(this, null, android.R.attr.borderlessButtonStyle).apply {
        val p = Look.p(context)
        text = s
        isAllCaps = false
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(p.accent)
        background = rounded(p.card, dp(16).toFloat())
        minHeight = dp(50)
        elevation = dp(1).toFloat()
        setPadding(dp(18), dp(10), dp(18), dp(10))
        if (wide) layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(6), 0, dp(6)) }
        setOnClickListener { onClick() }
    }

fun Context.soft(e: EditText): EditText = e.apply {
    val p = Look.p(context)
    background = rounded(p.card, dp(12).toFloat())
    setPadding(dp(14), dp(12), dp(14), dp(12))
    textSize = 15f
    typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    setTextColor(p.text)
    setHintTextColor(p.sub)
}

fun Context.row(vararg views: View) = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    views.forEach { addView(it) }
}

/** A row inside a rounded card with a little space around it. */
fun Context.cardRow(vararg views: View) = row(*views).apply {
    background = rounded(Look.p(context).card, dp(16).toFloat())
    setPadding(dp(14), dp(8), dp(8), dp(8))
    layoutParams = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { setMargins(0, dp(6), 0, dp(6)) }
}

/** A row you can swipe: right calls [onRight], left calls [onLeft]. Taps and buttons inside still work. */
class SwipeRow(c: Context, private val onRight: () -> Unit, private val onLeft: () -> Unit) : LinearLayout(c) {
    private var downX = 0f
    private var downY = 0f
    private var swiping = false
    private val slop = ViewConfiguration.get(c).scaledTouchSlop

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; swiping = false }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downX
                val dy = e.rawY - downY
                if (!swiping && abs(dx) > slop * 2 && abs(dx) > abs(dy) * 1.5f) {
                    swiping = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
        }
        return swiping
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!swiping) return super.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> translationX = e.rawX - downX
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val dx = e.rawX - downX
                swiping = false
                animate().translationX(0f).setDuration(120).start()
                if (e.actionMasked == MotionEvent.ACTION_UP) {
                    if (dx > width * 0.35f) onRight() else if (dx < -width * 0.35f) onLeft()
                }
            }
        }
        return true
    }
}

fun Context.swipeCardRow(onRight: () -> Unit, onLeft: () -> Unit, vararg views: View): LinearLayout =
    SwipeRow(this, onRight, onLeft).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = rounded(Look.p(context).card, dp(16).toFloat())
        setPadding(dp(14), dp(8), dp(8), dp(8))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(6), 0, dp(6)) }
        views.forEach { addView(it) }
    }

/** Makes a view fill the remaining width inside a horizontal row. */
fun <T : View> T.weighted(): T {
    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    return this
}

data class AppEntry(val label: String, val pkg: String, val intent: Intent)

fun Context.launchableApps(): List<AppEntry> {
    val pm = packageManager
    val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(q, 0)
        .filter { it.activityInfo.packageName != packageName }
        .map {
            AppEntry(
                it.loadLabel(pm).toString(),
                it.activityInfo.packageName,
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(it.activityInfo.packageName, it.activityInfo.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        .distinctBy { it.pkg }
        .sortedBy { it.label.lowercase() }
}

/** Paints the window with the current look (soft by default; black + grey + dimmed if power-saving is on). */
@Suppress("DEPRECATION")
fun Activity.applySaverLook(root: View) {
    val p = Look.p(this)
    val saver = Store.bool(this, "saver", false)
    window.setBackgroundDrawable(ColorDrawable(p.bg))
    window.statusBarColor = p.bg
    window.navigationBarColor = p.bg
    root.setBackgroundColor(p.bg)
    val lightIcons = false // graphite launcher surfaces always use light system-bar icons
    WindowCompat.getInsetsController(window, root).apply {
        isAppearanceLightStatusBars = lightIcons
        isAppearanceLightNavigationBars = lightIcons
    }
    val lp = window.attributes
    if (saver) {
        val gray = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) }
        root.setLayerType(View.LAYER_TYPE_HARDWARE, gray)
        lp.screenBrightness =
            if (Store.bool(this, "dim", true)) 0.3f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    } else {
        root.setLayerType(View.LAYER_TYPE_NONE, null)
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    }
    window.attributes = lp
}

/**
 * Applies system-bar and display-cutout insets safely for Android 15/16 enforced edge-to-edge (targetSdk 36)
 * without clipping top/bottom chrome on older Android versions.
 */
fun Activity.applyEdgeToEdgeInsets(root: View, topPadExtraPx: Int = 0, bottomPadExtraPx: Int = 0) {
    val initLeft = root.paddingLeft
    val initTop = root.paddingTop
    val initRight = root.paddingRight
    val initBottom = root.paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        v.setPadding(
            initLeft + bars.left,
            initTop + bars.top + topPadExtraPx,
            initRight + bars.right,
            initBottom + bars.bottom + bottomPadExtraPx
        )
        insets
    }
    ViewCompat.requestApplyInsets(root)
}


/** Compact, accessible weekly task-completion chart used by Insights. */
class WeeklyBarChart(context: Context, private val values: List<Pair<String, Int>>) : View(context) {
    private val p = Look.p(context)
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.accent }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.card }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.sub; textSize = context.dp(11).toFloat(); textAlign = Paint.Align.CENTER }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.text; textSize = context.dp(11).toFloat(); textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (values.isEmpty()) return
        val w = width.toFloat(); val h = height.toFloat()
        val max = (values.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
        val slot = w / values.size
        val barW = slot * .48f
        val top = context.dp(18).toFloat()
        val bottom = h - context.dp(34)
        val chartH = (bottom - top).coerceAtLeast(1f)
        values.forEachIndexed { i, item ->
            val cx = slot * i + slot / 2f
            val bh = chartH * item.second / max.toFloat()
            val left = cx - barW / 2f
            val rect = android.graphics.RectF(left, bottom - chartH, left + barW, bottom)
            canvas.drawRoundRect(rect, barW / 2f, barW / 2f, trackPaint)
            if (item.second > 0) {
                val filled = android.graphics.RectF(left, bottom - bh, left + barW, bottom)
                canvas.drawRoundRect(filled, barW / 2f, barW / 2f, barPaint)
            }
            canvas.drawText(item.second.toString(), cx, (bottom - bh - context.dp(6)).coerceAtLeast(context.dp(12).toFloat()), valuePaint)
            canvas.drawText(item.first, cx, h - context.dp(10).toFloat(), textPaint)
        }
    }
}

/** Compact visual score ring for the Insights dashboard. */
class ProductivityScoreRing(context: Context, private val score: Int) : View(context) {
    private val palette = Look.p(context)
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.sub
        alpha = 55
        style = Paint.Style.STROKE
        strokeWidth = context.dp(8).toFloat()
        strokeCap = Paint.Cap.ROUND
    }
    private val progress = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.accent
        style = Paint.Style.STROKE
        strokeWidth = context.dp(8).toFloat()
        strokeCap = Paint.Cap.ROUND
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.text
        textAlign = Paint.Align.CENTER
        textSize = context.dp(22).toFloat()
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = minOf(width, height).toFloat()
        val pad = context.dp(9).toFloat()
        val rect = android.graphics.RectF(pad, pad, side - pad, side - pad)
        canvas.drawArc(rect, -90f, 360f, false, track)
        canvas.drawArc(rect, -90f, 360f * score.coerceIn(0, 100) / 100f, false, progress)
        val baseline = height / 2f - (label.ascent() + label.descent()) / 2f
        canvas.drawText("$score", width / 2f, baseline, label)
    }
}

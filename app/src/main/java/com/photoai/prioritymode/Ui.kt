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
class Palette(
    val bg: Int,
    val card: Int,
    val text: Int,
    val sub: Int,
    val accent: Int,
    val warn: Int,
    val border: Int = Color.argb(42, 255, 255, 255),
    val surface2: Int = card
) {
    /** High-contrast foreground colour for text placed on top of [accent] surfaces. */
    val onAccent: Int get() = PriorityLogic.readableOn(accent, bg, text)
}

object Look {
    private fun h(s: String) = Color.parseColor(s)

    fun night(c: Context) =
        (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** Syncs legacy screens (Tamil Calendar, Bedtime, Floating) with the active V10 ThemeStore preset. */
    fun p(c: Context): Palette {
        if (Store.bool(c, "saver", false)) {
            return Palette(
                bg = h("#000000"),
                card = h("#0E0E0E"),
                text = h("#E6E6E6"),
                sub = h("#8A8A8A"),
                accent = h("#C2C2C2"),
                warn = h("#C2C2C2"),
                border = h("#222222"),
                surface2 = h("#181818")
            )
        }
        return try {
            val cfg = com.photoai.prioritymode.v9.ThemeStore.effectiveConfig(
                c, com.photoai.prioritymode.v9.ThemeStore.load(c)
            )
            val pr = cfg.preset
            Palette(
                bg = pr.bg.toInt(),
                card = pr.surface.toInt(),
                text = pr.text.toInt(),
                sub = pr.muted.toInt(),
                accent = cfg.accentArgb.toInt(),
                warn = h("#E85D54"),
                border = pr.border.toInt(),
                surface2 = pr.surfaceSoft.toInt()
            )
        } catch (_: Exception) {
            Palette(
                bg = h("#0E1523"),
                card = h("#182438"),
                text = h("#F4F7FC"),
                sub = h("#9FB0C7"),
                accent = h("#C9F29B"),
                warn = h("#FF8B83"),
                border = h("#283A56"),
                surface2 = h("#203049")
            )
        }
    }

    fun onAccent(c: Context): Int = p(c).onAccent
}

fun Context.dp(n: Int) = (n * resources.displayMetrics.density).toInt()

fun rounded(color: Int, radius: Float) = GradientDrawable().apply { setColor(color); cornerRadius = radius }

fun roundedBordered(color: Int, radius: Float, strokeColor: Int, strokePx: Int = 1) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radius
    if (strokePx > 0) setStroke(strokePx, strokeColor)
}

/** Crisp 44dp+ icon action button using an Android vector drawable. */
fun Context.iconBtn(resId: Int, tint: Int, desc: String, sizeDp: Int = 22, onClick: () -> Unit): android.widget.ImageView =
    android.widget.ImageView(this).apply {
        setImageResource(resId)
        setColorFilter(tint)
        contentDescription = desc
        scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
        val pad = dp(10)
        setPadding(pad, pad, pad, pad)
        minimumWidth = dp(44)
        minimumHeight = dp(44)
        isClickable = true
        isFocusable = true
        val out = android.util.TypedValue()
        if (theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, out, true)) {
            setBackgroundResource(out.resourceId)
        }
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp + 20), dp(sizeDp + 20))
        setOnClickListener { onClick() }
    }

/** Compact pill badge showing live state such as ON / OFF / 3 due. */
fun Context.statusBadge(label: String, highlight: Boolean): TextView = TextView(this).apply {
    val p = Look.p(context)
    text = label
    textSize = 10f
    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    setPadding(dp(9), dp(3), dp(9), dp(3))
    setTextColor(if (highlight) p.onAccent else p.sub)
    background = roundedBordered(
        if (highlight) p.accent else p.surface2,
        dp(12).toFloat(),
        if (highlight) p.accent else p.border,
        dp(1)
    )
}

/** Sleek horizontal segmented control used inside Plan, Focus, and Money screens. */
fun Context.segmentedBar(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit): View {
    val p = Look.p(this)
    return LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), dp(4), dp(4), dp(4))
        background = roundedBordered(p.card, dp(16).toFloat(), p.border, dp(1))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(8), 0, dp(10)) }
        options.forEachIndexed { i, label ->
            val active = i == selectedIndex
            val tab = TextView(context).apply {
                text = label
                textSize = 12.5f
                gravity = Gravity.CENTER
                typeface = Typeface.create("sans-serif-medium", if (active) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (active) p.onAccent else p.sub)
                background = if (active) rounded(p.accent, dp(12).toFloat()) else null
                minimumHeight = dp(38)
                isClickable = true
                isFocusable = true
                setOnClickListener { if (!active) onSelect(i) }
            }
            addView(tab, LinearLayout.LayoutParams(0, dp(38), 1f))
        }
    }
}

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

fun Context.btn(s: String, wide: Boolean = false, primary: Boolean = false, onClick: () -> Unit) =
    Button(this, null, android.R.attr.borderlessButtonStyle).apply {
        val p = Look.p(context)
        text = s
        isAllCaps = false
        textSize = 13.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(if (primary) p.onAccent else p.accent)
        background = roundedBordered(
            if (primary) p.accent else p.card,
            dp(14).toFloat(),
            if (primary) p.accent else p.border,
            dp(1)
        )
        minHeight = dp(48)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        if (wide) layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(5), 0, dp(5)) }
        setOnClickListener { onClick() }
    }

fun Context.soft(e: EditText): EditText = e.apply {
    val p = Look.p(context)
    background = roundedBordered(p.surface2, dp(13).toFloat(), p.border, dp(1))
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

/** A row inside a rounded bordered card with comfortable touch spacing. */
fun Context.cardRow(vararg views: View) = row(*views).apply {
    val p = Look.p(context)
    background = roundedBordered(p.card, dp(16).toFloat(), p.border, dp(1))
    setPadding(dp(14), dp(10), dp(10), dp(10))
    layoutParams = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply { setMargins(0, dp(5), 0, dp(5)) }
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

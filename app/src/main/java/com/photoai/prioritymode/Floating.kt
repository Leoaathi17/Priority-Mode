package com.photoai.prioritymode

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import kotlin.math.abs

/**
 * Floating window shown over other apps: a small "★ 3" bubble you can drag.
 * Tap it to open today's plan with tick boxes. Needs "Display over other apps" permission.
 */
class FloatingService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var ctx: Context
    private lateinit var lp: WindowManager.LayoutParams
    private val handler = Handler(Looper.getMainLooper())
    private var root: View? = null
    private var expanded = false
    private var dragging = false

    private val refresh = object : Runnable {
        override fun run() {
            if (!dragging) build()
            handler.postDelayed(this, 60_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        try {
            val n = Notifier.service(this)
            if (Build.VERSION.SDK_INT >= 34)
                startForeground(6, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else
                startForeground(6, n)
            wm = getSystemService(WindowManager::class.java)
            ctx = ContextThemeWrapper(this, androidx.appcompat.R.style.Theme_AppCompat_DayNight_NoActionBar)
            lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = ctx.dp(12); y = ctx.dp(180)
            }
            build()
            handler.postDelayed(refresh, 60_000L)
        } catch (e: Exception) {
            android.util.Log.e("PriorityMode", "Floating window failed", e)
            Store.setBool(this, "floating", false)
            stopSelf()
        }
    }

    private fun build() {
        root?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        val p = Look.p(ctx)
        val pending = Store.tasks(this).filter { !it.done }
        val plan = pending.filter { it.planDay == Store.today() }
        val list = if (plan.isNotEmpty()) plan else pending

        val v: View = if (!expanded) {
            ctx.tv("★ ${list.size}", 15f, true).apply {
                setTextColor(p.bg)
                background = rounded(p.accent, ctx.dp(22).toFloat())
                setPadding(ctx.dp(16), ctx.dp(10), ctx.dp(16), ctx.dp(10))
                attachDrag(this) { expanded = true; build() }
            }
        } else {
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(p.card, ctx.dp(18).toFloat())
                setPadding(ctx.dp(14), ctx.dp(10), ctx.dp(14), ctx.dp(12))
                elevation = ctx.dp(8).toFloat()
            }
            val title = ctx.tv(if (plan.isNotEmpty()) "★ Today's plan" else "Pending work", 16f, true)
            attachDrag(title) { }
            val minimise = ctx.tv("–", 22f).apply {
                setPadding(ctx.dp(12), 0, ctx.dp(12), 0)
                setOnClickListener { expanded = false; build() }
            }
            val close = ctx.tv("✕", 18f).apply {
                setPadding(ctx.dp(8), 0, ctx.dp(4), 0)
                setOnClickListener {
                    Store.setBool(this@FloatingService, "floating", false)
                    stopSelf()
                }
            }
            card.addView(ctx.row(title.weighted(), minimise, close))
            if (list.isEmpty()) card.addView(ctx.tv("Nothing pending 🎉", 15f, muted = true))
            list.take(6).forEach { t ->
                card.addView(CheckBox(ctx).apply {
                    text = t.title
                    textSize = 15f
                    setTextColor(p.text)
                    buttonTintList = ColorStateList.valueOf(p.accent)
                    setOnCheckedChangeListener { _, on -> if (on) complete(t) }
                })
            }
            card.addView(ctx.row(
                ctx.btn("+ Expense") {
                    startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("pm_action", "new_expense"))
                    expanded = false
                    build()
                }.weighted(),
                ctx.btn("Open App") { openApp() }.weighted()
            ))
            card
        }

        lp.width = if (expanded) ctx.dp(280) else WindowManager.LayoutParams.WRAP_CONTENT
        root = v
        wm.addView(v, lp)
    }

    private fun complete(t: Task) {
        TaskOps.complete(this, t.id)
        Notifier.cancel(this, Notifier.nid(t.id))
        build()
    }

    private fun openApp() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        expanded = false
        build()
    }

    /** Lets the user drag the window by [handle]; a tap without movement calls [onTap]. */
    private fun attachDrag(handle: View, onTap: () -> Unit) {
        var startX = 0; var startY = 0; var touchX = 0f; var touchY = 0f; var moved = false
        handle.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x; startY = lp.y; touchX = e.rawX; touchY = e.rawY
                    moved = false; dragging = true
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - touchX).toInt()
                    val dy = (e.rawY - touchY).toInt()
                    if (abs(dx) > 12 || abs(dy) > 12) moved = true
                    lp.x = startX + dx; lp.y = startY + dy
                    root?.let { wm.updateViewLayout(it, lp) }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragging = false
                    if (!moved && e.action == MotionEvent.ACTION_UP) onTap()
                    true
                }
                else -> false
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacks(refresh)
        root?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(c: Context) {
            try { ContextCompat.startForegroundService(c, Intent(c, FloatingService::class.java)) }
            catch (e: Exception) { android.util.Log.e("PriorityMode", "Floating start refused", e) }
        }
        fun stop(c: Context) { c.stopService(Intent(c, FloatingService::class.java)) }
    }
}

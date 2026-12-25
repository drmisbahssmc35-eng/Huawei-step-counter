package com.progresspal.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.progresspal.app.data.SimpleTimeTracker
import com.progresspal.app.data.SttCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * A small stopwatch that floats over every screen (home screen and other apps) while a task runs in
 * Simple Time Tracker / Progress Pal. It appears by itself when a task starts and goes when it stops.
 * Drag it to move it; tap it to open the timeline. Needs "Display over other apps".
 */
object FloatingStopwatch {
    private const val PREFS = "floating_stopwatch"
    private val _on = MutableStateFlow(true)
    val on: StateFlow<Boolean> = _on

    fun enabled(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", true).also { _on.value = it }
    fun setEnabled(c: Context, v: Boolean) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", v).apply()
        _on.value = v
        if (v) LiveService.start(c)
        host?.let { render(it) }
    }
    fun permitted(c: Context) = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c)
    fun permissionIntent(c: Context) =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private var host: Context? = null
    private var scope: CoroutineScope? = null
    private var job: Job? = null
    private var view: LinearLayout? = null
    private var label: TextView? = null
    private var time: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { host?.let { render(it) }; handler.postDelayed(this, 1000) }
    }

    /** Called by LiveService (which keeps running in the background). */
    fun attach(c: Context) {
        host = c
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        job = s.launch { SimpleTimeTracker.cache.collect { render(c) } }
        handler.post(tick)
    }

    fun detach() {
        handler.removeCallbacks(tick)
        job?.cancel(); scope?.cancel(); scope = null
        host?.let { remove(it) }
        host = null
    }

    private fun render(c: Context) {
        val running = SimpleTimeTracker.cache.value.running.isNotEmpty()
        if (running && enabled(c) && permitted(c)) { show(c); update(c, SimpleTimeTracker.cache.value) } else remove(c)
    }

    private fun dp(c: Context, v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), c.resources.displayMetrics).toInt()

    private fun fmt(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0); val h = s / 3600; val m = (s % 3600) / 60; val ss = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, ss) else "%02d:%02d".format(m, ss)
    }

    private fun update(c: Context, cache: SttCache) {
        val v = view ?: return
        if (!(c.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive) return
        val r = cache.running.maxByOrNull { it.startedAt } ?: return
        val a = cache.activities.firstOrNull { it.id == r.id }
        val name = a?.name ?: "Task"
        val icon = a?.icon?.takeIf { it.isNotBlank() && it.length <= 4 } ?: "⏱"
        label?.text = "$icon ${if (name.length > 14) name.take(13) + "…" else name}" + if (cache.running.size > 1) " +${cache.running.size - 1}" else ""
        time?.text = fmt(System.currentTimeMillis() - r.startedAt)
        (v.background as? GradientDrawable)?.setColor(((a?.color ?: 0xFF263238L).toInt() and 0x00FFFFFF) or (0xE6 shl 24))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show(c: Context) {
        if (view != null) return
        val wm = c.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val prefs = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val root = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(c, 10), dp(c, 5), dp(c, 10), dp(c, 5))
            background = GradientDrawable().apply { cornerRadius = dp(c, 18).toFloat(); setColor(0xE6263238.toInt()); setStroke(dp(c, 1), 0x55FFFFFF) }
            elevation = dp(c, 6).toFloat()
        }
        val l = TextView(c).apply { setTextColor(0xFFFFFFFF.toInt()); textSize = 11f; maxLines = 1 }
        val t = TextView(c).apply {
            setTextColor(0xFFFFFFFF.toInt()); textSize = 14f; typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(dp(c, 8), 0, 0, 0); fontFeatureSettings = "tnum"
        }
        root.addView(l); root.addView(t)
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("x", dp(c, 12)); y = prefs.getInt("y", dp(c, 120))
        }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        root.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (abs(dx) > dp(c, 6) || abs(dy) > dp(c, 6)) moved = true
                    if (moved) { p.x = startX + dx.toInt(); p.y = startY + dy.toInt(); runCatching { wm.updateViewLayout(root, p) } }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) prefs.edit().putInt("x", p.x).putInt("y", p.y).apply()
                    else runCatching {
                        c.startActivity(Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "timetracker")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                    }
                    true
                }
                else -> false
            }
        }
        if (runCatching { wm.addView(root, p) }.isSuccess) { view = root; label = l; time = t; params = p }
    }

    private fun remove(c: Context) {
        val v = view ?: return
        runCatching { (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) }
        view = null; label = null; time = null; params = null
    }

    @Suppress("unused") private fun visible(v: View?) = v != null
}

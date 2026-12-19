package com.progresspal.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.TextPaint
import android.text.TextUtils
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.progresspal.app.ppt.Node
import com.progresspal.app.ppt.Tree
import com.progresspal.app.ppt.loadPptNodes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * "Project Progress Tracker" home-screen widget: every ongoing project with the same blue chevron
 * progress bar and red chevron time bar as in the app. Scrolls when there are more; tap a project to open it.
 */
class PptWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
        manager.notifyAppWidgetViewDataChanged(ids, R.id.ppt_list)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        render(context, manager, id)
        manager.notifyAppWidgetViewDataChanged(id, R.id.ppt_list)
    }

    companion object {
        fun refresh(context: Context) {
            PptBoardWidget.refresh(context)
            runCatching {
                val m = AppWidgetManager.getInstance(context)
                val ids = m.getAppWidgetIds(ComponentName(context, PptWidget::class.java))
                ids.forEach { render(context, m, it) }
                if (ids.isNotEmpty()) m.notifyAppWidgetViewDataChanged(ids, R.id.ppt_list)
            }
        }

        fun prefs(context: Context) = context.getSharedPreferences("ppt_widget", Context.MODE_PRIVATE)

        /** Ongoing projects first (soonest deadline first), then finished ones. */
        fun projects(context: Context): Pair<Tree, List<Node>> {
            val tree = Tree(runCatching { loadPptNodes(context) }.getOrDefault(emptyList()))
            val tops = tree.kids(null)
            val active = tops.filter { tree.completedAt(it) == null }.sortedBy { it.endMs }
            return tree to active
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val density = context.resources.displayMetrics.density
            val opts = manager.getAppWidgetOptions(id)
            val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0).takeIf { it > 0 }
                ?: opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: 340
            prefs(context).edit().putInt("w_$id", ((wDp - 40) * density).toInt()).apply()
            val (_, list) = projects(context)

            val svc = Intent(context, PptWidgetService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .apply { data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME)) }
            val open = { route: String, code: Int ->
                PendingIntent.getActivity(
                    context, id * 10 + code,
                    Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, route)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
            val views = RemoteViews(context.packageName, R.layout.widget_ppt).apply {
                setRemoteAdapter(R.id.ppt_list, svc)
                setEmptyView(R.id.ppt_list, R.id.ppt_empty)
                setTextViewText(R.id.ppt_subtitle, "${list.size} ongoing project" + (if (list.size == 1) "" else "s") + " · tap one to open it")
                setOnClickPendingIntent(R.id.ppt_header, open("ppt", 1))
                setOnClickPendingIntent(R.id.ppt_empty, open("ppt", 2))
                // Each row fills in its own route (ppt?open=<id>).
                setPendingIntentTemplate(R.id.ppt_list, PendingIntent.getActivity(
                    context, id * 10 + 3,
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                ))
                WidgetFabs.apply(context, this, 800_000 + id * 10)
            }
            manager.updateAppWidget(id, views)
        }

        // ---------- drawing the chevron bars (same look as in the app) ----------
        private val BLUE = intArrayOf(0xFF29C5FF.toInt(), 0xFF0091EA.toInt())
        private val RED = intArrayOf(0xFFFF6B6B.toInt(), 0xFFD50000.toInt())
        private const val GRAY = 0xFF4A4A4E.toInt()
        private const val GRAY_TEXT = 0xFFA8A8AE.toInt()

        private fun segPath(i: Int, n: Int, w: Float, h: Float, top: Float): Path {
            val seg = w / n; val tip = minOf(h * 0.45f, seg * 0.35f)
            val l = seg * i; val r = seg * (i + 1); val r0 = h / 2f
            return Path().apply {
                moveTo(if (i == 0) l + r0 else l, top)
                if (i == n - 1) { lineTo(r - r0, top); arcTo(RectF(r - 2 * r0, top, r, top + h), -90f, 180f, false) }
                else { lineTo(r, top); lineTo(r + tip, top + h / 2f); lineTo(r, top + h) }
                if (i == 0) { lineTo(l + r0, top + h); arcTo(RectF(l, top, l + 2 * r0, top + h), 90f, 180f, false) }
                else { lineTo(l, top + h); lineTo(l + tip, top + h / 2f); lineTo(l, top) }
                close()
            }
        }

        private fun drawChevron(c: Canvas, w: Float, top: Float, h: Float, fills: List<Float>, labels: List<String>, colors: IntArray, textPx: Float) {
            val n = fills.size.coerceAtLeast(1); val seg = w / n; val tip = minOf(h * 0.45f, seg * 0.35f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            for (i in 0 until n) {
                val p = segPath(i, n, w, h, top)
                paint.shader = null; paint.style = Paint.Style.FILL; paint.color = GRAY
                c.drawPath(p, paint)
                val f = fills.getOrElse(i) { 0f }.coerceIn(0f, 1f)
                if (f > 0f) {
                    c.save(); c.clipPath(p)
                    val fw = if (f >= 1f) seg + h else seg * f
                    paint.shader = LinearGradient(0f, top, 0f, top + h, colors[0], colors[1], Shader.TileMode.CLAMP)
                    c.drawRect(seg * i - 1f, top, seg * i + fw, top + h, paint)
                    paint.shader = LinearGradient(0f, top, 0f, top + h * 0.55f, 0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
                    c.drawRect(seg * i - 1f, top, seg * i + fw, top + h * 0.55f, paint)
                    c.restore()
                }
            }
            paint.shader = null; paint.style = Paint.Style.STROKE; paint.color = 0xFF000000.toInt(); paint.strokeWidth = h * 0.09f
            for (i in 1 until n) {
                val x = seg * i
                c.drawPath(Path().apply { moveTo(x, top); lineTo(x + tip, top + h / 2f); lineTo(x, top + h) }, paint)
            }
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = textPx }
            for (i in 0 until n) {
                val start = seg * i + if (i == 0) h * 0.3f else tip
                val avail = seg - (if (i == 0) h * 0.3f else tip) - 6f
                if (avail < textPx * 1.5f) continue
                val filled = fills.getOrElse(i) { 0f } >= 0.5f
                tp.color = if (filled) 0xFFFFFFFF.toInt() else GRAY_TEXT
                tp.typeface = if (filled) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                val t = TextUtils.ellipsize(labels.getOrElse(i) { "" }, tp, avail, TextUtils.TruncateAt.END).toString()
                val tw = tp.measureText(t)
                c.drawText(t, start + (avail - tw) / 2f, top + h / 2f - (tp.descent() + tp.ascent()) / 2f, tp)
            }
        }

        /** The two bars for one project: blue work progress (28dp) and red time (22dp), 2dp apart — same sizes as in the app. */
        fun barsBitmap(context: Context, widthPx: Int, tree: Tree, project: Node, now: Long): Bitmap {
            val d = context.resources.displayMetrics.density
            val sd = context.resources.displayMetrics.scaledDensity
            val ph = 28 * d; val th = 22 * d; val gap = 2 * d
            val w = widthPx.coerceAtLeast((200 * d).toInt())
            val bmp = Bitmap.createBitmap(w, (ph + gap + th).toInt() + 1, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val kids = tree.kids(project.id)
            if (kids.isNotEmpty()) {
                val labels = kids.map { it.title }
                drawChevron(c, w.toFloat(), 0f, ph, kids.map { tree.progress(it) }, labels, BLUE, 10 * sd)
                drawChevron(c, w.toFloat(), ph + gap, th, kids.map { k ->
                    val kc = tree.completedAt(k) ?: now
                    ((kc - k.startMs).toFloat() / maxOf(1L, k.endMs - k.startMs)).coerceIn(0f, 1f)
                }, labels, RED, 9 * sd)
            } else {
                // No tasks inside: one segment each.
                drawChevron(c, w.toFloat(), 0f, ph, listOf(tree.progress(project)), listOf(project.title), BLUE, 10 * sd)
                val tf = ((now - project.startMs).toFloat() / maxOf(1L, project.endMs - project.startMs)).coerceIn(0f, 1f)
                drawChevron(c, w.toFloat(), ph + gap, th, listOf(tf), listOf("Time"), RED, 9 * sd)
            }
            return bmp
        }

        fun timeText(project: Node, now: Long): Pair<String, Int> {
            val f = SimpleDateFormat("d MMM, h:mm a", Locale.US)
            fun span(ms: Long): String {
                val m = ms / 60_000; val dd = m / 1440; val hh = (m % 1440) / 60; val mm = m % 60
                return when { dd > 0 -> "${dd}d ${hh}h"; hh > 0 -> "${hh}h ${mm}m"; else -> "${mm}m" }
            }
            return when {
                now > project.endMs -> "⚠ Overdue by ${span(now - project.endMs)} · due ${f.format(Date(project.endMs))}" to 0xFFFF6B6B.toInt()
                now < project.startMs -> "🗓 Starts ${f.format(Date(project.startMs))}" to 0xFFFFC857.toInt()
                else -> "⏱ ${span(project.endMs - now)} left · due ${f.format(Date(project.endMs))}" to 0xFFB8C0CF.toInt()
            }
        }
    }
}

class PptWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        PptFactory(applicationContext, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
}

private class PptFactory(private val context: Context, private val widgetId: Int) : RemoteViewsService.RemoteViewsFactory {
    private var tree = Tree(emptyList())
    private var items: List<Node> = emptyList()

    override fun onCreate() {}
    override fun onDataSetChanged() {
        val (t, l) = PptWidget.projects(context); tree = t; items = l
    }
    override fun onDestroy() {}
    override fun getCount() = items.size
    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount() = 1
    override fun getItemId(position: Int) = items.getOrNull(position)?.id ?: position.toLong()
    override fun hasStableIds() = true

    override fun getViewAt(position: Int): RemoteViews {
        val p = items.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_ppt_item)
        val now = System.currentTimeMillis()
        val d = context.resources.displayMetrics.density
        val w = PptWidget.prefs(context).getInt("w_$widgetId", (320 * d).toInt())
        val progress = tree.progress(p)
        val (time, timeColor) = PptWidget.timeText(p, now)
        val kids = tree.kids(p.id)
        return RemoteViews(context.packageName, R.layout.widget_ppt_item).apply {
            setTextViewText(R.id.ppt_item_title, p.title)
            setTextViewText(R.id.ppt_item_pct, String.format(Locale.US, "%d%%", Math.round(progress * 100f)))
            setTextViewText(R.id.ppt_item_sub, if (kids.isEmpty()) "No tasks yet" else "${kids.count { tree.completedAt(it) != null }}/${kids.size} tasks done")
            setInt(R.id.ppt_item_dot, "setColorFilter", com.progresspal.app.ppt.colorOf(p))
            setImageViewBitmap(R.id.ppt_item_bars, PptWidget.barsBitmap(context, w, tree, p, now))
            setTextViewText(R.id.ppt_item_time, time)
            setTextColor(R.id.ppt_item_time, timeColor)
            setOnClickFillInIntent(R.id.ppt_item_root, Intent().putExtra(MainActivity.EXTRA_OPEN, "ppt?open=${p.id}"))
        }
    }
}

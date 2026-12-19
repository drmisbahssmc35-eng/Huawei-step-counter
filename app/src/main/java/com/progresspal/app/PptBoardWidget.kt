package com.progresspal.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.progresspal.app.ppt.Node
import com.progresspal.app.ppt.Tree
import com.progresspal.app.ppt.colorOf
import com.progresspal.app.ppt.loadPptNodes
import java.util.Locale

/**
 * "Project Board" home-screen widget, made to fill the whole screen: every Project Progress Tracker
 * project as a colourful tile with a progress ring, tasks done and time left. Tap a tile to open it.
 */
class PptBoardWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
        manager.notifyAppWidgetViewDataChanged(ids, R.id.board_grid)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        render(context, manager, id)
        manager.notifyAppWidgetViewDataChanged(id, R.id.board_grid)
    }

    companion object {
        fun refresh(context: Context) {
            runCatching {
                val m = AppWidgetManager.getInstance(context)
                val ids = m.getAppWidgetIds(ComponentName(context, PptBoardWidget::class.java))
                ids.forEach { render(context, m, it) }
                if (ids.isNotEmpty()) m.notifyAppWidgetViewDataChanged(ids, R.id.board_grid)
            }
        }

        fun prefs(context: Context) = context.getSharedPreferences("ppt_board_widget", Context.MODE_PRIVATE)

        /** Ongoing projects (soonest deadline first), then finished ones (latest first). */
        fun projects(context: Context): Pair<Tree, List<Node>> {
            val tree = Tree(runCatching { loadPptNodes(context) }.getOrDefault(emptyList()))
            val tops = tree.kids(null)
            val active = tops.filter { tree.completedAt(it) == null }.sortedBy { it.endMs }
            val done = tops.filter { tree.completedAt(it) != null }.sortedByDescending { tree.completedAt(it) }
            return tree to (active + done)
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int) {
            val d = context.resources.displayMetrics.density
            val opts = manager.getAppWidgetOptions(id)
            val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0).takeIf { it > 0 }
                ?: opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: 360
            val cols = if (wDp >= 560) 3 else 2
            // Tile width: widget width minus padding (2 × 10dp) and gaps (8dp each), split into columns.
            prefs(context).edit().putInt("tile_$id", (((wDp - 20 - 8 * (cols - 1)) / cols) * d).toInt()).apply()

            val (tree, list) = projects(context)
            val active = list.filter { tree.completedAt(it) == null }
            val now = System.currentTimeMillis()
            val overdue = active.count { now > it.endMs }
            val avg = if (active.isEmpty()) 0f else active.map { tree.progress(it) }.average().toFloat()

            val svc = Intent(context, PptBoardWidgetService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .apply { data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME)) }
            val open = { code: Int ->
                PendingIntent.getActivity(
                    context, 900_000 + id * 10 + code,
                    Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "ppt")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
            val views = RemoteViews(context.packageName, R.layout.widget_ppt_board).apply {
                setRemoteAdapter(R.id.board_grid, svc)
                setEmptyView(R.id.board_grid, R.id.board_empty)
                setInt(R.id.board_grid, "setNumColumns", cols)
                setImageViewBitmap(R.id.board_ring, ring(context, 48, avg, 0xFF29C5FF.toInt(), 0xFF7C4DFF.toInt()))
                setTextViewText(
                    R.id.board_subtitle,
                    "${active.size} ongoing · ${list.size - active.size} done" + (if (overdue > 0) " · ⚠ $overdue overdue" else "") + " · overall ${Math.round(avg * 100)}%",
                )
                setOnClickPendingIntent(R.id.board_header, open(1))
                setOnClickPendingIntent(R.id.board_empty, open(2))
                setPendingIntentTemplate(R.id.board_grid, PendingIntent.getActivity(
                    context, 900_000 + id * 10 + 3,
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                ))
            }
            manager.updateAppWidget(id, views)
        }

        /** A progress ring with the % in the middle. */
        fun ring(context: Context, sizeDp: Int, p: Float, c1: Int, c2: Int): Bitmap {
            val d = context.resources.displayMetrics.density
            val s = (sizeDp * d).toInt()
            val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            drawRing(c, s / 2f, s / 2f, s / 2f - 4 * d, 5 * d, p, c1, c2, 0x33FFFFFF, 13 * context.resources.displayMetrics.scaledDensity)
            return bmp
        }

        private fun drawRing(c: Canvas, cx: Float, cy: Float, r: Float, stroke: Float, p: Float, c1: Int, c2: Int, track: Int, textPx: Float) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
            val box = RectF(cx - r, cy - r, cx + r, cy + r)
            paint.color = track
            c.drawArc(box, 0f, 360f, false, paint)
            if (p > 0f) {
                paint.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, c1, c2, Shader.TileMode.CLAMP)
                c.drawArc(box, -90f, 360f * p.coerceIn(0f, 1f), false, paint)
            }
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = textPx; typeface = Typeface.DEFAULT_BOLD }
            val t = "${Math.round(p * 100)}%"
            c.drawText(t, cx - tp.measureText(t) / 2f, cy - (tp.descent() + tp.ascent()) / 2f, tp)
        }

        private fun darken(c: Int, f: Float) = Color.rgb((Color.red(c) * f).toInt(), (Color.green(c) * f).toInt(), (Color.blue(c) * f).toInt())

        private fun span(ms: Long): String {
            val m = ms / 60_000; val dd = m / 1440; val hh = (m % 1440) / 60; val mm = m % 60
            return when { dd > 0 -> "${dd}d ${hh}h"; hh > 0 -> "${hh}h ${mm}m"; else -> "${mm}m" }
        }

        /** One project tile: colour gradient card, progress ring, title, tasks done, time bar and time left. */
        fun tile(context: Context, widthPx: Int, tree: Tree, p: Node, now: Long): Bitmap {
            val d = context.resources.displayMetrics.density
            val sd = context.resources.displayMetrics.scaledDensity
            val w = widthPx.coerceAtLeast((140 * d).toInt())
            val h = (172 * d).toInt()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val base = colorOf(p)
            val finished = tree.completedAt(p) != null
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val card = RectF(0f, 0f, w.toFloat(), h.toFloat())
            val rad = 20 * d

            // Card: diagonal gradient from the project colour to a deep shade, with soft glow circles.
            paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), darken(base, if (finished) 0.45f else 0.95f), darken(base, if (finished) 0.18f else 0.32f), Shader.TileMode.CLAMP)
            c.drawRoundRect(card, rad, rad, paint)
            paint.shader = null
            c.save()
            c.clipRect(card)
            paint.color = 0x1AFFFFFF
            c.drawCircle(w - 18 * d, 14 * d, 52 * d, paint)
            paint.color = 0x10FFFFFF
            c.drawCircle(w - 60 * d, h + 10 * d, 60 * d, paint)
            c.restore()
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.2f * d; paint.color = 0x40FFFFFF
            c.drawRoundRect(RectF(0.6f * d, 0.6f * d, w - 0.6f * d, h - 0.6f * d), rad, rad, paint)
            paint.style = Paint.Style.FILL

            val pad = 12 * d
            val progress = tree.progress(p)
            // Progress ring, top-left.
            val r = 24 * d
            drawRing(c, pad + r, pad + r, r - 3 * d, 6 * d, progress, Color.WHITE, 0xFFFFE082.toInt(), 0x40FFFFFF, 12.5f * sd)

            // Tasks done, top-right.
            val kids = tree.kids(p.id)
            val doneKids = kids.count { tree.completedAt(it) != null }
            val big = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 20 * sd; typeface = Typeface.DEFAULT_BOLD }
            val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xD9FFFFFF.toInt(); textSize = 10.5f * sd }
            val tasksT = if (kids.isEmpty()) "—" else "$doneKids/${kids.size}"
            val lbl = if (finished) "✓ DONE" else "TASKS"
            c.drawText(tasksT, w - pad - big.measureText(tasksT), pad + 22 * d, big)
            c.drawText(lbl, w - pad - small.measureText(lbl), pad + 38 * d, small)

            // Title (up to 2 lines).
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 15 * sd; typeface = Typeface.DEFAULT_BOLD }
            val tw = (w - 2 * pad).toInt()
            val layout = StaticLayout.Builder.obtain(p.title, 0, p.title.length, tp, tw)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0f, 1.05f).build()
            c.save(); c.translate(pad, pad + 2 * r + 8 * d); layout.draw(c); c.restore()

            // Time bar and time left at the bottom.
            val barH = 6 * d
            val barTop = h - pad - barH
            val tf = if (finished) 1f else ((now - p.startMs).toFloat() / maxOf(1L, p.endMs - p.startMs)).coerceIn(0f, 1f)
            paint.color = 0x33FFFFFF
            c.drawRoundRect(RectF(pad, barTop, w - pad, barTop + barH), barH / 2, barH / 2, paint)
            val fillColor = when { finished -> 0xFF69F0AE.toInt(); now > p.endMs -> 0xFFFF5252.toInt(); tf > progress + 0.15f -> 0xFFFFC400.toInt(); else -> Color.WHITE }
            if (tf > 0f) { paint.color = fillColor; c.drawRoundRect(RectF(pad, barTop, pad + (w - 2 * pad) * tf, barTop + barH), barH / 2, barH / 2, paint) }
            val timeT = when {
                finished -> "✓ Completed"
                now > p.endMs -> "⚠ Overdue ${span(now - p.endMs)}"
                now < p.startMs -> "🗓 Starts in ${span(p.startMs - now)}"
                else -> "⏱ ${span(p.endMs - now)} left"
            }
            val tt = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = if (!finished && now > p.endMs) 0xFFFFCDD2.toInt() else 0xE6FFFFFF.toInt(); textSize = 11.5f * sd; typeface = Typeface.DEFAULT_BOLD }
            c.drawText(TextUtils.ellipsize(timeT, tt, w - 2 * pad, TextUtils.TruncateAt.END).toString(), pad, barTop - 6 * d, tt)
            return bmp
        }
    }
}

class PptBoardWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        PptBoardFactory(applicationContext, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
}

private class PptBoardFactory(private val context: Context, private val widgetId: Int) : RemoteViewsService.RemoteViewsFactory {
    private var tree = Tree(emptyList())
    private var items: List<Node> = emptyList()

    override fun onCreate() {}
    override fun onDataSetChanged() { val (t, l) = PptBoardWidget.projects(context); tree = t; items = l }
    override fun onDestroy() {}
    override fun getCount() = items.size
    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount() = 1
    override fun getItemId(position: Int) = items.getOrNull(position)?.id ?: position.toLong()
    override fun hasStableIds() = true

    override fun getViewAt(position: Int): RemoteViews {
        val p = items.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_ppt_tile)
        val d = context.resources.displayMetrics.density
        val w = PptBoardWidget.prefs(context).getInt("tile_$widgetId", (170 * d).toInt())
        return RemoteViews(context.packageName, R.layout.widget_ppt_tile).apply {
            setImageViewBitmap(R.id.tile_img, PptBoardWidget.tile(context, w, tree, p, System.currentTimeMillis()))
            setContentDescription(R.id.tile_img, "${p.title}, ${Math.round(tree.progress(p) * 100)} percent")
            setOnClickFillInIntent(R.id.tile_root, Intent().putExtra(MainActivity.EXTRA_OPEN, "ppt?open=${p.id}"))
        }
    }
}

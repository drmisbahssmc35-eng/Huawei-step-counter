package com.progresspal.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.AppData
import com.progresspal.app.data.Frac
import com.progresspal.app.data.Planner
import com.progresspal.app.data.PointKind
import com.progresspal.app.data.SimpleTimeTracker
import com.progresspal.app.data.WeeklyGoals
import com.progresspal.app.data.TaskInsights
import com.progresspal.app.data.GridRowSpec
import androidx.compose.foundation.verticalScroll
import com.progresspal.app.data.dailyTasksFor
import com.progresspal.app.data.firstPlanDay
import com.progresspal.app.data.occurrencesOn
import com.progresspal.app.data.planCovered
import com.progresspal.app.data.planScoreOn
import com.progresspal.app.data.plannedMsOn
import com.progresspal.app.data.productivityEvents
import com.progresspal.app.data.salatOn
import com.progresspal.app.data.salatSlot
import com.progresspal.app.data.salatTasks
import com.progresspal.app.data.isPunctualityTask
import com.progresspal.app.data.punctualityOn
import com.progresspal.app.data.weekStart
import com.progresspal.app.ui.components.AppCard
import com.progresspal.app.ui.theme.Pal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

// ───────────────────────── Chart look (rising bars + trend arrow) ─────────────────────────

/** Bar colours from the reference picture: blue, teal, sage green, orange, yellow. */
private val BarColors = listOf(
    Color(0xFF2F5FC4), Color(0xFF26A3B5), Color(0xFF6E9E6B), Color(0xFFF47B20), Color(0xFFF7B718),
)
private val ArrowNavy = Color(0xFF1F3B63)

data class TBar(val label: String, val sub: String?, val value: Double, val current: Boolean)

/**
 * Bar chart drawn like the reference picture: rounded glossy bars in blue → teal → green → orange →
 * yellow, a baseline, and a smooth trend arrow sweeping over the tops of the bars.
 */
@Composable
fun TrendBarChart(bars: List<TBar>, fmt: (Double) -> String, height: Dp = 230.dp) {
    if (bars.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val dark = Pal.c.background.lum() < .5f
    val arrow = if (dark) Color(0xFF8FB4FF) else ArrowNavy
    val labelColor = Pal.c.mutedForeground
    val valueColor = Pal.c.foreground
    val gold = Color(0xFFFFC400)
    val wide = bars.size > 12
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val slot = if (wide) 30.dp else maxWidth / bars.size
        val totalW = slot * bars.size
        Box(Modifier.fillMaxWidth().then(if (wide) Modifier.horizontalScroll(rememberScrollState(Int.MAX_VALUE)) else Modifier)) {
            Canvas(Modifier.width(totalW).height(height)) {
                val n = bars.size
                val sw = size.width / n
                val labelH = 30.dp.toPx()
                val top = 46.dp.toPx() // room for the arrow over the tallest bar
                val base = size.height - labelH
                val chartH = base - top
                val max = (bars.maxOf { it.value }).coerceAtLeast(1e-9)
                val bw = sw * .62f
                val r = CornerRadius(minOf(bw * .22f, 7.dp.toPx()))
                val tops = ArrayList<Offset>()
                bars.forEachIndexed { i, b ->
                    val c = BarColors[i % BarColors.size]
                    val h = (b.value / max * chartH).toFloat().coerceAtLeast(if (b.value > 0) 4f else 2f)
                    val x = i * sw + (sw - bw) / 2
                    val y = base - h
                    drawRoundRect(
                        Brush.verticalGradient(listOf(lerp(c, Color.White, .28f), c, lerp(c, Color.Black, .18f)), startY = y, endY = base),
                        topLeft = Offset(x, y), size = Size(bw, h), cornerRadius = r,
                    )
                    // Glossy edge.
                    drawRoundRect(Color.White.copy(alpha = .22f), topLeft = Offset(x, y), size = Size(bw, h), cornerRadius = r, style = Stroke(1.2f))
                    if (b.current) drawRoundRect(gold, topLeft = Offset(x - 2f, y - 2f), size = Size(bw + 4f, h + 4f), cornerRadius = r, style = Stroke(2.5f))
                    if (b.value > 0 && (!wide || sw > 24.dp.toPx())) {
                        val t = measurer.measure(fmt(b.value), TextStyle(fontSize = if (n > 8) 9.sp else 11.sp, fontWeight = FontWeight.Bold, color = valueColor))
                        drawText(t, topLeft = Offset(i * sw + (sw - t.size.width) / 2, y - t.size.height - 2f))
                    }
                    tops += Offset(i * sw + sw / 2, y - 20.dp.toPx())
                    val lt = measurer.measure(b.label, TextStyle(fontSize = 10.sp, color = if (b.current) gold else labelColor, fontWeight = if (b.current) FontWeight.Bold else FontWeight.Normal))
                    drawText(lt, topLeft = Offset(i * sw + (sw - lt.size.width) / 2, base + 4f))
                    b.sub?.let { s ->
                        val st = measurer.measure(s, TextStyle(fontSize = 9.sp, color = labelColor))
                        drawText(st, topLeft = Offset(i * sw + (sw - st.size.width) / 2, base + 4f + lt.size.height))
                    }
                }
                // Baseline.
                drawLine(arrow, Offset(0f, base), Offset(size.width, base), strokeWidth = 3f, cap = StrokeCap.Round)
                // Trend arrow: a smoothed curve over the bar tops, ending in an arrow head.
                if (tops.size >= 2) {
                    val pts = smooth(tops)
                    val path = Path().apply {
                        moveTo(pts.first().x, pts.first().y)
                        for (k in 1 until pts.size) {
                            val p0 = pts[k - 1]; val p1 = pts[k]
                            val mx = (p0.x + p1.x) / 2
                            cubicTo(mx, p0.y, mx, p1.y, p1.x, p1.y)
                        }
                    }
                    drawPath(path, arrow, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
                    val end = pts.last(); val prev = pts[pts.size - 2]
                    val ang = kotlin.math.atan2((end.y - prev.y).toDouble(), (end.x - prev.x).toDouble())
                    val len = 14.dp.toPx(); val spread = Math.toRadians(28.0)
                    val head = Path().apply {
                        moveTo(end.x + (kotlin.math.cos(ang) * 6f).toFloat(), end.y + (kotlin.math.sin(ang) * 6f).toFloat())
                        lineTo(end.x - (kotlin.math.cos(ang - spread) * len).toFloat(), end.y - (kotlin.math.sin(ang - spread) * len).toFloat())
                        lineTo(end.x - (kotlin.math.cos(ang + spread) * len).toFloat(), end.y - (kotlin.math.sin(ang + spread) * len).toFloat())
                        close()
                    }
                    drawPath(head, arrow)
                }
            }
        }
    }
}

private fun Color.lum(): Float = .2126f * red + .7152f * green + .0722f * blue

/** A gently smoothed trend (3-point moving average) so the arrow sweeps like the picture. */
private fun smooth(p: List<Offset>): List<Offset> {
    if (p.size < 3) return p
    return p.indices.map { i ->
        val a = p[maxOf(0, i - 1)].y; val b = p[i].y; val c = p[minOf(p.lastIndex, i + 1)].y
        Offset(p[i].x, (a + 2 * b + c) / 4)
    }
}

// ───────────────────────── Metrics by period ─────────────────────────

enum class PMode(val label: String) { HOUR("Hourly"), DAY("Daily"), WEEK("Weekly"), MONTH("Monthly"), YEAR("Yearly"), LIFE("Lifetime") }

/**
 * A score that can be added up over any days: [percent] metrics are num ÷ den × 100 over the whole
 * period (planning, implementation); the others are plain totals (points, prayers).
 */
class Metric(
    val percent: Boolean,
    private val dayFn: (LocalDate) -> Frac,
    val hourFn: ((LocalDate, Int) -> Frac)?,
    val first: LocalDate,
    val last: LocalDate,
    val fmt: (Double) -> String,
) {
    private val memo = HashMap<LocalDate, Frac>()
    fun day(d: LocalDate): Frac = if (d.isBefore(first) || d.isAfter(last)) Frac() else memo.getOrPut(d) { dayFn(d) }
    fun range(a: LocalDate, b: LocalDate): Frac {
        var s = Frac(); var d = maxOf(a, first); val e = minOf(b, last)
        while (!d.isAfter(e)) { s += day(d); d = d.plusDays(1) }
        return s
    }
    fun value(f: Frac): Double = if (percent) (if (f.den <= 0) 0.0 else f.num / f.den * 100) else f.num
}

private data class PWindow(val title: String, val bars: List<TBar>, val canMove: Boolean)

private val fmtD = { p: String -> DateTimeFormatter.ofPattern(p) }
private fun hourLabel(h: Int) = when { h == 0 -> "12a"; h < 12 -> "${h}a"; h == 12 -> "12p"; else -> "${h - 12}p" }

private fun window(m: Metric, mode: PMode, offset: Int, today: LocalDate): PWindow = when (mode) {
    PMode.HOUR -> {
        val d = today.plusDays(offset.toLong())
        val nowH = LocalTime.now().hour
        PWindow(
            if (offset == 0) "Today by hour" else d.format(fmtD("EEE, d MMM yyyy")),
            (0..23).map { h -> TBar(if (h % 3 == 0) hourLabel(h) else "", null, m.value(m.hourFn?.invoke(d, h) ?: Frac()), offset == 0 && h == nowH) },
            true,
        )
    }
    PMode.DAY -> {
        val s = today.weekStart().plusWeeks(offset.toLong())
        PWindow(
            "${s.format(fmtD("d MMM"))} – ${s.plusDays(6).format(fmtD("d MMM yyyy"))}",
            (0..6).map { s.plusDays(it.toLong()) }.map { d -> TBar(d.format(fmtD("EEE")), "${d.dayOfMonth}", m.value(m.day(d)), d == today) },
            true,
        )
    }
    PMode.WEEK -> {
        val end = today.weekStart().plusWeeks(offset.toLong() * 12)
        val weeks = (11 downTo 0).map { end.minusWeeks(it.toLong()) }
        PWindow(
            "12 weeks to ${end.plusDays(6).format(fmtD("d MMM yyyy"))}",
            weeks.map { w -> TBar(w.format(fmtD("d MMM")), null, m.value(m.range(w, w.plusDays(6))), w == today.weekStart()) },
            true,
        )
    }
    PMode.MONTH -> {
        val y = today.year + offset
        PWindow(
            "$y",
            (1..12).map { LocalDate.of(y, it, 1) }.map { mm -> TBar(mm.format(fmtD("MMM")), null, m.value(m.range(mm, mm.withDayOfMonth(mm.lengthOfMonth()))), y == today.year && mm.month == today.month) },
            true,
        )
    }
    PMode.YEAR -> {
        val years = (minOf(m.first.year, today.year - 4)..today.year).toList()
        PWindow("By year", years.map { y -> TBar("$y", null, m.value(m.range(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31))), y == today.year) }, false)
    }
    PMode.LIFE -> {
        val start = m.first.withDayOfMonth(1)
        val months = generateSequence(start) { it.plusMonths(1) }.takeWhile { !it.isAfter(today) }.toList().takeLast(24)
        var run = m.range(m.first, months.first().minusDays(1))
        PWindow(
            "Lifetime growth (running total)",
            months.map { mm ->
                run += m.range(mm, mm.withDayOfMonth(mm.lengthOfMonth()))
                TBar(mm.format(fmtD("MMM")), mm.format(fmtD("yy")), m.value(run), mm.year == today.year && mm.month == today.month)
            },
            false,
        )
    }
}

/** One score card: big today figure, period tiles, Hourly…Lifetime chips and the trend chart. */
@Composable
fun ScoreCard(
    title: String, emoji: String, subtitle: String, accent: List<Color>, metric: Metric,
    modes: List<PMode> = PMode.entries, todayLabel: String = "today",
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    val today = LocalDate.now()
    var modeName by rememberSaveable(title) { mutableStateOf(PMode.DAY.name) }
    val mode = PMode.valueOf(modeName).takeIf { it in modes } ?: modes.first()
    var offset by rememberSaveable(title) { mutableIntStateOf(0) }
    fun v(a: LocalDate, b: LocalDate) = metric.fmt(metric.value(metric.range(a, b)))

    AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(accent)).padding(horizontal = 9.dp, vertical = 5.dp)) { Text(emoji, fontSize = 16.sp) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Pal.c.foreground)
                Text(subtitle, fontSize = 11.sp, color = Pal.c.mutedForeground)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(v(today, today), color = accent.first(), fontSize = 46.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(8.dp))
            Text(todayLabel, fontSize = 13.sp, color = Pal.c.mutedForeground, modifier = Modifier.padding(bottom = 10.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniTile("This week", v(today.weekStart(), today), BarColors[0], Modifier.weight(1f))
            MiniTile("This month", v(today.withDayOfMonth(1), today), BarColors[1], Modifier.weight(1f))
            MiniTile("This year", v(today.withDayOfYear(1), today), BarColors[3], Modifier.weight(1f))
            MiniTile("Lifetime", v(metric.first, today), BarColors[4], Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            modes.forEach { m ->
                val sel = m == mode
                Text(
                    m.label,
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (sel) Brush.horizontalGradient(accent) else Brush.horizontalGradient(listOf(Pal.c.muted, Pal.c.muted)))
                        .clickable { modeName = m.name; offset = 0 }.padding(horizontal = 13.dp, vertical = 7.dp),
                    color = if (sel) Color.White else Pal.c.foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        val w = window(metric, mode, offset, today)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (w.canMove) IconButton(onClick = { offset-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Earlier", tint = Pal.c.foreground) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(w.title, color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.Center)
                if (!metric.percent && mode != PMode.LIFE) Text("Total ${metric.fmt(w.bars.sumOf { it.value })}", fontSize = 12.sp, color = Pal.c.mutedForeground)
            }
            if (w.canMove) IconButton(onClick = { if (offset < 0) offset++ }, enabled = offset < 0) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Later", tint = if (offset < 0) Pal.c.foreground else Pal.c.mutedForeground)
            }
        }
        TrendBarChart(w.bars, metric.fmt)
        extra()
    }
}

@Composable
private fun MiniTile(label: String, value: String, c: Color, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp))
            .background(Brush.verticalGradient(listOf(c.copy(alpha = .30f), c.copy(alpha = .08f))))
            .border(1.dp, c.copy(alpha = .5f), RoundedCornerShape(12.dp)).padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Black, color = Pal.c.foreground, maxLines = 1)
        Text(label, fontSize = 10.sp, color = Pal.c.mutedForeground, maxLines = 1)
    }
}

// ───────────────────────── Page 1: the score sections ─────────────────────────

private const val HOUR_MS = 3_600_000L
private fun dayStart(d: LocalDate) = d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
private fun intFmt(v: Double) = v.roundToInt().toString()
private fun pctFmt(v: Double) = "${v.roundToInt()}%"

/** Salat performed / missed on one day (missed = past its time and not ticked). */
internal fun salatDay(app: AppData, d: LocalDate, today: LocalDate, nowT: LocalTime): Pair<List<String>, List<String>> {
    val e = app.salatOn(d)
    val done = e.filter { it.completed }.mapNotNull { salatSlot(it.task.title) }
    val missed = e.filter { en ->
        !en.completed && (d.isBefore(today) || (d == today && en.task.dueTime?.let { t -> runCatching { LocalTime.parse(t) }.getOrNull()?.isBefore(nowT) } == true))
    }.mapNotNull { salatSlot(it.task.title) }
    return done to missed
}

/** Analytics page 1, in the order asked for: scores, salat tracker, best day, best hour. */
@Composable
fun AnalyticsScores(app: AppData) {
    val planner by Planner.data.collectAsStateWithLifecycle()
    val stt by SimpleTimeTracker.cache.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val now = System.currentTimeMillis()
    LaunchedEffect(Unit) { SimpleTimeTracker.syncSoon() }

    // Productivity Score: each salat = 10, each completed task = 1.
    val events = remember(app, planner, stt) { productivityEvents(app, planner, stt, now).filter { it.kind != PointKind.PLAN } }
    val prod = remember(events) {
        val byDay = events.groupBy { it.date }.mapValues { (_, l) -> l.sumOf { it.points } }
        val byHour = events.groupBy { it.date to it.hour }.mapValues { (_, l) -> l.sumOf { it.points } }
        Metric(
            false, { d -> Frac((byDay[d] ?: 0).toDouble(), 1.0) }, { d, h -> Frac((byHour[d to h] ?: 0).toDouble(), 1.0) },
            byDay.keys.minOrNull() ?: today, today, ::intFmt,
        )
    }
    val firstPlan = firstPlanDay(planner)?.let { minOf(it, today) } ?: today
    // Planning Score: share of the 24 hours (or of each hour) that is planned.
    val plan = remember(planner) {
        Metric(
            true, { d -> Frac(plannedMsOn(planner, d).toDouble(), 24.0 * HOUR_MS) },
            { d, h ->
                val a = dayStart(d) + h * HOUR_MS; val b = a + HOUR_MS
                var covered = 0L; var cs = Long.MIN_VALUE; var ce = Long.MIN_VALUE
                occurrencesOn(planner, d).map { maxOf(it.start, a) to minOf(it.end, b) }.filter { it.second > it.first }.sortedBy { it.first }
                    .forEach { (s, e) -> if (s > ce) { if (ce > cs) covered += ce - cs; cs = s; ce = e } else ce = maxOf(ce, e) }
                if (ce > cs) covered += ce - cs
                Frac(covered.toDouble(), HOUR_MS.toDouble())
            },
            firstPlan, today.plusDays(30), ::pctFmt,
        )
    }
    // Implementation Score: of the planned time so far, how much was tracked on the planned activity.
    val impl = remember(planner, stt) {
        Metric(
            true, { d -> planScoreOn(planner, stt, d, now).let { Frac(it.matchedMs.toDouble(), it.plannedMs.toDouble()) } },
            { d, h ->
                val a = dayStart(d) + h * HOUR_MS; val b = minOf(a + HOUR_MS, now)
                if (b <= a) Frac() else occurrencesOn(planner, d).fold(Frac()) { acc, p ->
                    val s = maxOf(p.start, a); val e = minOf(p.end, b)
                    if (e <= s) acc else acc + Frac(planCovered(p.copy(start = s, end = e), stt, now).toDouble(), (e - s).toDouble())
                }
            },
            firstPlan, today, ::pctFmt,
        )
    }
    // Salat: performed and missed prayers per day.
    val nowT = LocalTime.now()
    val salatFirst = remember(app) {
        val ids = app.salatTasks().map { it.id }.toSet()
        app.dateCompletions.filter { it.value && it.key.substringBefore(':') in ids }.keys
            .mapNotNull { runCatching { LocalDate.parse(it.substringAfter(':')) }.getOrNull() }.minOrNull()?.let { minOf(it, today) } ?: today
    }
    val salatMemo = remember(app) { HashMap<LocalDate, Pair<List<String>, List<String>>>() }
    fun sd(d: LocalDate) = salatMemo.getOrPut(d) { salatDay(app, d, today, nowT) }
    val performed = remember(app) { Metric(false, { d -> Frac(sd(d).first.size.toDouble(), 1.0) }, null, salatFirst, today, ::intFmt) }
    val missed = remember(app) { Metric(false, { d -> Frac(sd(d).second.size.toDouble(), 1.0) }, null, salatFirst, today, ::intFmt) }

    ScoreCard(
        "Productivity Score", "⚡", "Each salat = 10 points · each completed task = 1 point",
        listOf(Color(0xFF7C4DFF), Color(0xFF00E5FF)), prod,
    )
    // Punctuality Score: of the "Go for …" tasks due each day, how many were done (or checked in).
    val punctFirst = remember(app) {
        val ids = app.projects.flatMap { it.tasks }.filter { isPunctualityTask(it.title) }
        ids.minOfOrNull { it.createdAt }?.let { java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }?.let { minOf(it, today) } ?: today
    }
    val punct = remember(app, stt) {
        Metric(true, { d -> punctualityOn(app, stt, d).let { Frac(it.first.toDouble(), it.second.toDouble()) } }, null, punctFirst, today, ::pctFmt)
    }
    ScoreCard(
        "Punctuality Score", "⏰", "\"Go for …\" tasks done on time (ticked or checked in) out of those due",
        listOf(Color(0xFF00C853), Color(0xFF2979FF)), punct, listOf(PMode.DAY, PMode.WEEK, PMode.MONTH, PMode.YEAR, PMode.LIFE),
    ) {
        Spacer(Modifier.height(8.dp))
        fun frac(a: LocalDate, b: LocalDate) = punct.range(a, b).let { "${it.num.roundToInt()}/${it.den.roundToInt()}" }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniTile("Today", frac(today, today), BarColors[2], Modifier.weight(1f))
            MiniTile("Week", frac(today.weekStart(), today), BarColors[0], Modifier.weight(1f))
            MiniTile("Month", frac(today.withDayOfMonth(1), today), BarColors[1], Modifier.weight(1f))
            MiniTile("Year", frac(today.withDayOfYear(1), today), BarColors[3], Modifier.weight(1f))
            MiniTile("Lifetime", frac(punctFirst, today), BarColors[4], Modifier.weight(1f))
        }
    }
    // 6-hourly planning: planned at 6 am, 12 pm, 6 pm and 11:30 pm? (4 a day)
    val ctx6 = androidx.compose.ui.platform.LocalContext.current
    val sixDone by com.progresspal.app.PlanningCheck.done.collectAsStateWithLifecycle()
    val sixFirst = remember { com.progresspal.app.PlanningCheck.firstDay(ctx6) }
    val six = remember(sixDone) {
        Metric(true, { d -> com.progresspal.app.PlanningCheck.dayScore(d).let { Frac(it.first.toDouble(), it.second.toDouble()) } }, null, sixFirst, today, ::pctFmt)
    }
    ScoreCard(
        "6-hourly Planning Score", "🕕", "Planned the next 6 hours at 6 am · 12 pm · 6 pm · 11:30 pm (4 a day)",
        listOf(Color(0xFF00E5FF), Color(0xFF7C4DFF)), six, listOf(PMode.DAY, PMode.WEEK, PMode.MONTH, PMode.YEAR, PMode.LIFE),
    ) {
        Spacer(Modifier.height(8.dp))
        fun frac(a: LocalDate, b: LocalDate) = six.range(a, b).let { "${it.num.roundToInt()}/${it.den.roundToInt()}" }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniTile("Today", frac(today, today), BarColors[2], Modifier.weight(1f))
            MiniTile("Week", frac(today.weekStart(), today), BarColors[0], Modifier.weight(1f))
            MiniTile("Month", frac(today.withDayOfMonth(1), today), BarColors[1], Modifier.weight(1f))
            MiniTile("Year", frac(today.withDayOfYear(1), today), BarColors[3], Modifier.weight(1f))
            MiniTile("Lifetime", frac(sixFirst, today), BarColors[4], Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.progresspal.app.PlanningCheck.LABELS.forEachIndexed { i, l ->
                val ok = "$today#$i" in sixDone
                val due = !java.time.LocalDateTime.now().isBefore(com.progresspal.app.PlanningCheck.blockStart(today, i))
                MiniTile(l, if (ok) "✓" else if (due) "✗" else "–", if (ok) Color(0xFF00C853) else if (due) Color(0xFFFF5252) else BarColors[i], Modifier.weight(1f))
            }
        }
        var alarm by remember { mutableStateOf(com.progresspal.app.PlanningCheck.alarmOn(ctx6)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Alarm + \"Plan for next 6 hours\" pop-up", Modifier.weight(1f), fontSize = 13.sp, color = Pal.c.foreground)
            androidx.compose.material3.Switch(checked = alarm, onCheckedChange = { alarm = it; com.progresspal.app.PlanningCheck.setAlarmOn(ctx6, it) })
        }
    }
    ScoreCard(
        "Planning Score", "📋", "How much of the day (or hour) you planned",
        listOf(Color(0xFF00B8D4), Color(0xFF2979FF)), plan,
    )
    ScoreCard(
        "Implementation Score", "🎯", "Planned time actually spent on the planned task, at the planned time",
        listOf(Color(0xFFFF4FA3), Color(0xFFFFC400)), impl,
    )

    // ── Salat tracker ──
    SectionTitle("🕌 Salat Tracker")
    val salatModes = listOf(PMode.DAY, PMode.WEEK, PMode.MONTH, PMode.YEAR, PMode.LIFE)
    ScoreCard("Salat performed", "✅", "Prayers performed: daily, weekly, monthly, yearly, lifetime", listOf(Color(0xFF00C853), Color(0xFF00BFA5)), performed, salatModes)
    ScoreCard("Salat missed", "⚠️", "Prayers whose time passed without being ticked", listOf(Color(0xFFFF5252), Color(0xFFFF9100)), missed, salatModes, "missed today")
    // The salat streak beads and streak cards, unchanged.
    SalatAnalytics(app)
    SalatWiseCard(salatFirst, today, ::sd)

    // ── Best day / best hour ──
    BestCard(
        "🏆 Best Day", "Your highest Productivity Score in a day",
        listOf("This week" to today.weekStart(), "This month" to today.withDayOfMonth(1), "This year" to today.withDayOfYear(1), "Lifetime" to LocalDate.MIN),
    ) { from ->
        events.filter { !it.date.isBefore(from) }.groupBy { it.date }.mapValues { (_, l) -> l.sumOf { it.points } }
            .maxWithOrNull(compareBy<Map.Entry<LocalDate, Int>> { it.value }.thenBy { it.key })
            ?.let { it.key.format(fmtD("EEEE, d MMMM yyyy")) to "${it.value} points" }
    }
    BestPunctualDays(punct, punctFirst, today)
    // Best week (Sat → Fri), best month and best year by total Productivity Score.
    fun <K> bestBy(from: LocalDate, key: (LocalDate) -> K): Pair<K, Int>? =
        events.filter { !it.date.isBefore(from) }.groupBy { key(it.date) }.mapValues { (_, l) -> l.sumOf { it.points } }
            .entries.maxByOrNull { it.value }?.let { it.key to it.value }
    BestCard(
        "📅 Best Week", "Your highest Productivity Score in a week (Saturday → Friday)",
        listOf("This month" to today.withDayOfMonth(1), "This year" to today.withDayOfYear(1), "Lifetime" to LocalDate.MIN),
    ) { from ->
        bestBy(from) { it.weekStart() }?.let { (w, v) ->
            "${w.format(fmtD("EEE d MMM"))} – ${w.plusDays(6).format(fmtD("EEE d MMM yyyy"))}" to "$v points"
        }
    }
    BestCard(
        "🗓 Best Month", "Your highest Productivity Score in a month",
        listOf("This year" to today.withDayOfYear(1), "Lifetime" to LocalDate.MIN),
    ) { from ->
        bestBy(from) { java.time.YearMonth.from(it) }?.let { (m, v) -> m.format(fmtD("MMMM yyyy")) to "$v points" }
    }
    BestCard("🌟 Best Year", "Your highest Productivity Score in a year", listOf("Lifetime" to LocalDate.MIN)) { from ->
        bestBy(from) { it.year }?.let { (y, v) -> "$y" to "$v points" }
    }
    BestCard(
        "⏰ Best Hour", "Your most productive hour (most points in one hour)",
        listOf("This week" to today.weekStart(), "This month" to today.withDayOfMonth(1), "This year" to today.withDayOfYear(1), "Lifetime" to LocalDate.MIN),
    ) { from ->
        events.filter { !it.date.isBefore(from) }.groupBy { it.date to it.hour }.mapValues { (_, l) -> l.sumOf { it.points } }
            .maxWithOrNull(compareBy<Map.Entry<Pair<LocalDate, Int>, Int>> { it.value }.thenBy { it.key.first })
            ?.let { (k, v) ->
                val (d, h) = k
                "${clock(h)} – ${clock((h + 1) % 24)} · ${d.format(fmtD("EEE, d MMM yyyy"))}" to "$v points"
            }
    }
    // ── Most unproductive day / hours / social media hours ──
    UnproductiveSection(events, stt)
    // ── Social media, "Step towards sin", "Destroying your duniya and Akhirah" from the timeline ──
    WATCHED_HABITS.forEach { HabitSection(stt, it) }
}

private fun clock(h: Int) = when { h == 0 -> "12 am"; h < 12 -> "$h am"; h == 12 -> "12 pm"; else -> "${h - 12} pm" }

@Composable
fun SectionTitle(t: String) {
    Text(t, fontWeight = FontWeight.Black, fontSize = 20.sp, color = Pal.c.foreground, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
}

private val SALAT_NAMES = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")

/** Salat-wise comparison: which prayer is performed regularly and which is missed most. */
@Composable
private fun SalatWiseCard(first: LocalDate, today: LocalDate, sd: (LocalDate) -> Pair<List<String>, List<String>>) {
    val periods = listOf("This week" to today.weekStart(), "This month" to today.withDayOfMonth(1), "This year" to today.withDayOfYear(1), "Lifetime" to first)
    var sel by rememberSaveable { mutableIntStateOf(1) }
    val from = maxOf(periods[sel].second, first)
    val done = IntArray(5); val miss = IntArray(5)
    var d = from
    while (!d.isAfter(today)) {
        val (p, m) = sd(d)
        p.forEach { s -> SALAT_NAMES.indexOf(s).takeIf { it >= 0 }?.let { done[it]++ } }
        m.forEach { s -> SALAT_NAMES.indexOf(s).takeIf { it >= 0 }?.let { miss[it]++ } }
        d = d.plusDays(1)
    }
    fun pct(i: Int) = if (done[i] + miss[i] == 0) 0.0 else done[i] * 100.0 / (done[i] + miss[i])
    AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text("📊 Salat-wise comparison", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Pal.c.foreground)
        Text("Which prayer is performed regularly, which is missed most", fontSize = 11.sp, color = Pal.c.mutedForeground)
        Row(Modifier.padding(vertical = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            periods.forEachIndexed { i, (l, _) ->
                Text(
                    l, Modifier.clip(RoundedCornerShape(50)).background(if (i == sel) Color(0xFF00BFA5) else Pal.c.muted)
                        .clickable { sel = i }.padding(horizontal = 12.dp, vertical = 6.dp),
                    color = if (i == sel) Color.White else Pal.c.foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        TrendBarChart(SALAT_NAMES.indices.map { TBar(SALAT_NAMES[it], "${done[it]}/${done[it] + miss[it]}", pct(it), false) }, ::pctFmt, 210.dp)
        Spacer(Modifier.height(8.dp))
        SALAT_NAMES.indices.forEach { i ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(BarColors[i]))
                Spacer(Modifier.width(8.dp))
                Text(SALAT_NAMES[i], Modifier.width(70.dp), color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("✓ ${done[i]}", Modifier.width(60.dp), color = Color(0xFF00C853), fontSize = 13.sp)
                Text("✗ ${miss[i]}", Modifier.width(60.dp), color = Color(0xFFFF5252), fontSize = 13.sp)
                Text(pctFmt(pct(i)), Modifier.weight(1f), color = Pal.c.mutedForeground, fontSize = 13.sp, textAlign = TextAlign.End)
            }
        }
        val worst = SALAT_NAMES.indices.filter { miss[it] > 0 }.maxByOrNull { miss[it] }
        val best = SALAT_NAMES.indices.filter { done[it] + miss[it] > 0 }.maxByOrNull { pct(it) }
        Text(
            listOfNotNull(
                best?.let { "🌟 Most regular: ${SALAT_NAMES[it]} (${pctFmt(pct(it))})" },
                worst?.let { "⚠️ Missed most: ${SALAT_NAMES[it]} (${miss[it]} times)" },
            ).joinToString("\n").ifEmpty { "No prayers recorded in this period yet." },
            fontSize = 13.sp, color = Pal.c.foreground, modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun BestCard(title: String, subtitle: String, periods: List<Pair<String, LocalDate>>, best: (LocalDate) -> Pair<String, String>?) {
    AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text(title, fontWeight = FontWeight.Black, fontSize = 19.sp, color = Pal.c.foreground)
        Text(subtitle, fontSize = 11.sp, color = Pal.c.mutedForeground)
        Spacer(Modifier.height(8.dp))
        periods.forEachIndexed { i, (label, from) ->
            val r = best(from)
            val c = BarColors[(i + 1) % BarColors.size]
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp))
                    .background(Brush.horizontalGradient(listOf(c.copy(alpha = .28f), c.copy(alpha = .06f)))).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(label, color = c, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(r?.first ?: "No points yet", color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
                if (r != null) Text(r.second, color = Pal.c.foreground, fontWeight = FontWeight.Black, fontSize = 15.sp)
            }
        }
    }
}

// ───────────────────────── Page 2: weekly task grid ─────────────────────────

private fun has(n: String, vararg w: String) = w.any { n.contains(it) }
private fun isQuran(n: String) = has(n, "quran", "qur'an", "kuran", "কুরআন", "কোরআন", "কোরান")
private fun isListen(n: String) = has(n, "listen", "শোন", "শুন", "শ্রবণ")

/** The built-in rows that find their activity by name. */
private val BUILTIN_MATCH: Map<String, (String) -> Boolean> = mapOf(
    "Quran Tilawat" to { n -> isQuran(n) && !isListen(n) && !has(n, "class") },
    "Al Hadith" to { n -> has(n, "hadith", "hadis", "হাদিস") },
    "Zikir" to { n -> has(n, "zikir", "zikr", "dhikr", "jikir", "জিকির", "যিকির") },
    "Quran Listening" to { n -> isQuran(n) && isListen(n) },
    "Islamic Lecture" to { n -> has(n, "lecture", "লেকচার", "ওয়াজ") },
    "Study" to { n -> has(n, "study", "পড়াশোনা") },
    "Dr. Vinay Singh Video" to { n -> has(n, "vinay") },
    "Arthroscopy Learning" to { n -> has(n, "arthroscop") },
    "Approach Learning" to { n -> has(n, "approach") },
)

val ROW_COLORS = listOf(
    0xFF42A5F5, 0xFFFFCA28, 0xFFFF7043, 0xFFAB47BC, 0xFF5C6BC0, 0xFF2E7D32, 0xFF00897B, 0xFF26C6DA, 0xFF66BB6A, 0xFF8D6E63,
    0xFF1E88E5, 0xFFE53935, 0xFF3949AB, 0xFFD81B60, 0xFF2F5FC4, 0xFF26A3B5, 0xFF6E9E6B, 0xFFF47B20, 0xFFF7B718, 0xFF7C4DFF,
)

fun defaultGridRows(): List<GridRowSpec> {
    val salat = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha").map { GridRowSpec("salat", it, it, 0) }
    val built = BUILTIN_MATCH.keys.map { GridRowSpec("builtin", it, it, 0) }
    val proj = (0..5).map { GridRowSpec("project", "$it", "Project task ${it + 1}", 0) }
    return (salat + built + proj).mapIndexed { i, s -> s.copy(color = ROW_COLORS[i % ROW_COLORS.size]) }
}

/** What happened in one cell: done or not, and a short note for a tap. */
private data class Cell(val done: Boolean, val note: String = "")

/**
 * Analytics page 2: a Sat → Fri grid of up to 20 rows. Rows can be changed (tap a row's name):
 * salat, a Simple Time Tracker activity, a Progress Pal task, a Project Progress task or an
 * automatic "project task" slot. Cells fill by themselves.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WeeklyTaskGrid(app: AppData) {
    val ctx = LocalContext.current
    val stt by SimpleTimeTracker.cache.collectAsStateWithLifecycle()
    val ppt by WeeklyGoals.ppt.collectAsStateWithLifecycle()
    val insights by TaskInsights.data.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { TaskInsights.init(ctx); WeeklyGoals.refreshPpt(ctx); SimpleTimeTracker.syncSoon() }
    val defaults = remember { defaultGridRows() }
    val rows = insights.gridRows ?: defaults
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val today = LocalDate.now()
    val ws = today.weekStart().plusWeeks(offset.toLong())
    val days = (0..6).map { ws.plusDays(it.toLong()) }
    val nowT = LocalTime.now()
    var detail by remember { mutableStateOf<String?>(null) }
    var editRow by remember { mutableStateOf<Int?>(null) }

    val grid: List<List<Cell>> = remember(app, stt, ppt, ws, rows) {
        val names = stt.activities.associate { it.id to it.name }
        val zone = ZoneId.systemDefault()
        val parents = ppt.mapNotNull { it.parentId }.toSet()
        val pptById = ppt.associateBy { it.id }
        val kids = ppt.groupBy { it.parentId }
        fun under(id: Long): Set<Long> { val s = mutableSetOf(id); val q = ArrayDeque(listOf(id)); while (q.isNotEmpty()) kids[q.removeFirst()].orEmpty().forEach { if (s.add(it.id)) q.add(it.id) }; return s }
        days.map { d ->
            val ds = d.toString()
            val entries = if (d.isAfter(today)) emptyList() else dailyTasksFor(app, d)
            val salat = if (d.isAfter(today)) (emptyList<String>() to emptyList<String>()) else salatDay(app, d, today, nowT)
            val recs = stt.days[ds].orEmpty().map { Triple(it.activityId, (names[it.activityId] ?: it.activityName ?: "").lowercase(), it.endedAt - it.startedAt) }
            val running = if (d == today) stt.running.map { Triple<Long?, String, Long>(it.id, (names[it.id] ?: "").lowercase(), System.currentTimeMillis() - it.startedAt) } else emptyList()
            val tracked = (recs + running).filter { it.third >= 60_000 }
            val ticked = entries.filter { it.completed && salatSlot(it.task.title) == null }.map { it.task.title.lowercase() }
            val pptDoneToday = ppt.filter { it.done && it.doneAt != null && Instant.ofEpochMilli(it.doneAt).atZone(zone).toLocalDate() == d }
            // Project tasks done this day: only Project Progress Tracker ticks (a project = a Project Progress project).
            val projectDone = pptDoneToday.filter { it.id !in parents }
                .sortedBy { it.doneAt }.map { n ->
                    var r = n
                    while (true) { val pid = r.parentId ?: break; r = pptById[pid] ?: break }
                    n.title + if (r.id != n.id) "  (${r.title})" else ""
                }
            rows.map { row ->
                when (row.kind) {
                    "salat" -> when (row.key) {
                        in salat.first -> Cell(true, "${row.label} performed ✓")
                        in salat.second -> Cell(false, "${row.label} missed")
                        else -> Cell(false, "${row.label}: not yet")
                    }
                    "builtin", "activity" -> {
                        val m = BUILTIN_MATCH[row.key]
                        val aid = row.key.toLongOrNull()
                        val aName = (names[aid] ?: row.label).lowercase()
                        val mine = tracked.filter { if (row.kind == "builtin") m?.invoke(it.second) == true else it.first == aid }
                        val ms = mine.sumOf { it.third }
                        val tick = ticked.any { if (row.kind == "builtin") m?.invoke(it) == true else it == aName }
                        Cell(ms > 0 || tick, if (ms > 0) "${row.label}: ${ms / 60_000} min tracked" else if (tick) "${row.label}: ticked done" else "${row.label}: not done")
                    }
                    "task" -> {
                        val done = entries.any { it.task.id == row.key && it.completed } || app.dateCompletions["${row.key}:$ds"] == true ||
                            app.completions.any { it.taskId == row.key && it.date == ds && it.completed }
                        Cell(done, "${row.label}: ${if (done) "done ✓" else "not done"}")
                    }
                    "ppt" -> {
                        val ids = row.key.toLongOrNull()?.let { under(it) }.orEmpty()
                        val got = pptDoneToday.filter { it.id in ids }
                        Cell(got.isNotEmpty(), if (got.isEmpty()) "${row.label}: nothing ticked" else "${row.label}: " + got.joinToString { it.title } + " ✓")
                    }
                    "project" -> projectDone.getOrNull(row.key.toIntOrNull() ?: 0)?.let { Cell(true, it) } ?: Cell(false, "No project task yet")
                    else -> Cell(false, "Empty row")
                }
            }
        }
    }

    AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp), padding = 10.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { offset-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Earlier week", tint = Pal.c.foreground) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🗓 Weekly task box", fontWeight = FontWeight.Black, fontSize = 17.sp, color = Pal.c.foreground)
                Text("${ws.format(fmtD("d MMM"))} – ${ws.plusDays(6).format(fmtD("d MMM yyyy"))}", fontSize = 12.sp, color = Pal.c.mutedForeground)
            }
            IconButton(onClick = { if (offset < 0) offset++ }, enabled = offset < 0) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Later week", tint = if (offset < 0) Pal.c.foreground else Pal.c.mutedForeground)
            }
        }
        // Header: Sat … Fri with dates.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Task ✎", Modifier.width(104.dp), color = Pal.c.mutedForeground, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            days.forEach { d ->
                val isToday = d == today
                Column(
                    Modifier.weight(1f).padding(1.dp).clip(RoundedCornerShape(6.dp)).background(if (isToday) Color(0xFFFFC400).copy(alpha = .25f) else Color.Transparent).padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(d.format(fmtD("EEE")), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isToday) Color(0xFFFFC400) else Pal.c.foreground)
                    Text("${d.dayOfMonth}", fontSize = 10.sp, color = Pal.c.mutedForeground)
                }
            }
        }
        fun group(k: String) = when (k) { "salat" -> 0; "project", "ppt" -> 2; else -> 1 }
        rows.forEachIndexed { r, row ->
            if (r > 0 && group(rows[r - 1].kind) != group(row.kind)) Spacer(Modifier.height(6.dp))
            val color = Color(row.color)
            val count = grid.count { it[r].done }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.width(104.dp).clip(RoundedCornerShape(6.dp)).clickable { editRow = r }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                    Spacer(Modifier.width(4.dp))
                    Text(row.label, Modifier.weight(1f), fontSize = 11.sp, color = Pal.c.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 12.sp)
                    Text("$count", fontSize = 10.sp, color = color, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(3.dp))
                }
                days.forEachIndexed { i, d ->
                    val cell = grid[i][r]
                    val future = d.isAfter(today)
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).padding(2.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (cell.done) color else color.copy(alpha = if (future) .04f else .10f))
                            .border(1.dp, color.copy(alpha = if (cell.done) .9f else .35f), RoundedCornerShape(6.dp))
                            .clickable { detail = "${d.format(fmtD("EEE, d MMM"))}\n${cell.note}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (cell.done) Text("✓", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                        else if (row.kind == "salat" && cell.note.endsWith("missed")) Text("✗", color = color, fontSize = 11.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (rows.size < TaskInsights.MAX_ROWS) Text(
                "+ Add row (${rows.size}/${TaskInsights.MAX_ROWS})",
                Modifier.clip(RoundedCornerShape(50)).background(Pal.c.primary).clickable { editRow = rows.size }.padding(horizontal = 12.dp, vertical = 7.dp),
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            )
            if (insights.gridRows != null) Text(
                "Reset to default rows",
                Modifier.clip(RoundedCornerShape(50)).background(Pal.c.muted).clickable { TaskInsights.setGridRows(null) }.padding(horizontal = 12.dp, vertical = 7.dp),
                color = Pal.c.foreground, fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(6.dp))
        val total = grid.sumOf { day -> day.count { it.done } }
        Text(
            "This week: $total boxes filled · today ${if (offset == 0) grid[days.indexOf(today)].count { it.done } else 0}",
            fontSize = 12.sp, color = Pal.c.mutedForeground,
        )
        detail?.let { Text(it, fontSize = 13.sp, color = Pal.c.foreground, modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(Pal.c.muted).padding(10.dp).fillMaxWidth()) }
        Text(
            "Tap a task name to change that row (up to ${TaskInsights.MAX_ROWS} rows). Boxes fill by themselves: salat from your ticks, activities from Simple Time Tracker time (1 min or more) or ticking the task, project tasks from Project Progress ticks. Tap a box for details.",
            fontSize = 11.sp, color = Pal.c.mutedForeground, modifier = Modifier.padding(top = 6.dp),
        )
    }

    editRow?.let { idx ->
        RowEditor(
            app = app, current = rows.getOrNull(idx), canRemove = idx < rows.size,
            onSave = { spec ->
                val list = rows.toMutableList()
                val withColor = if (spec.color == 0L) spec.copy(color = rows.getOrNull(idx)?.color ?: ROW_COLORS[idx % ROW_COLORS.size]) else spec
                if (idx < list.size) list[idx] = withColor else list.add(withColor)
                TaskInsights.setGridRows(list); editRow = null
            },
            onRemove = { TaskInsights.setGridRows(rows.filterIndexed { i, _ -> i != idx }); editRow = null },
            onDismiss = { editRow = null },
        )
    }
}

/** Choose what a weekly-box row shows. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RowEditor(app: AppData, current: GridRowSpec?, canRemove: Boolean, onSave: (GridRowSpec) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    val stt by SimpleTimeTracker.cache.collectAsStateWithLifecycle()
    var pick by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(current?.color ?: 0L) }
    fun save(s: GridRowSpec) = onSave(s.copy(color = color))
    when (pick) {
        "activity" -> { ActivityPicker(stt.activities, null, { a -> save(GridRowSpec("activity", "${a.id}", a.name, 0)) }, { pick = "" }, title = "Row: choose an activity"); return }
        "ppt" -> { PptTaskPicker({ p -> save(GridRowSpec("ppt", "${p.id}", p.title, 0)) }, { pick = "" }); return }
        "task" -> { PpTaskPicker(app, { t, _ -> save(GridRowSpec("task", t.id, t.title, 0)) }, { pick = "" }); return }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Pal.c.card,
        title = { Text(if (current == null) "Add a row" else "Change row: ${current.label}", color = Pal.c.foreground, fontSize = 17.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                @Composable fun Opt(t: String, sub: String, onClick: () -> Unit) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp)).background(Pal.c.muted).clickable(onClick = onClick).padding(10.dp)) {
                        Text(t, color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(sub, color = Pal.c.mutedForeground, fontSize = 11.sp)
                    }
                }
                Opt("⏱ Simple Time Tracker activity", "Done when tracked 1 min or more, or its task is ticked") { pick = "activity" }
                Opt("✅ Progress Pal task", "Done when that task is ticked that day") { pick = "task" }
                Opt("📁 Project Progress task / subtask", "Done when it (or a subtask under it) is ticked that day") { pick = "ppt" }
                Text("Salat", color = Pal.c.mutedForeground, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha").forEach { s ->
                        Text(s, Modifier.clip(RoundedCornerShape(50)).background(Pal.c.muted).clickable { save(GridRowSpec("salat", s, s, 0)) }.padding(horizontal = 12.dp, vertical = 6.dp), color = Pal.c.foreground, fontSize = 13.sp)
                    }
                    Text("Any project task (auto)", Modifier.clip(RoundedCornerShape(50)).background(Pal.c.muted).clickable { save(GridRowSpec("project", "0", "Project task", 0)) }.padding(horizontal = 12.dp, vertical = 6.dp), color = Pal.c.foreground, fontSize = 13.sp)
                }
                Text("Colour", color = Pal.c.mutedForeground, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ROW_COLORS.forEach { c ->
                        Box(Modifier.size(26.dp).clip(CircleShape).background(Color(c)).border(if (c == color) 3.dp else 0.dp, Pal.c.foreground, CircleShape).clickable {
                            color = c
                            if (current != null) onSave(current.copy(color = c))
                        })
                    }
                }
            }
        },
        confirmButton = { if (canRemove) androidx.compose.material3.TextButton(onClick = onRemove) { Text("Remove row", color = Pal.c.destructive) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** Days that were 100% punctual (every "Go for …" task due that day done), newest first. */
@Composable
private fun BestPunctualDays(m: Metric, first: LocalDate, today: LocalDate) {
    val perfect = remember(m) {
        generateSequence(today) { it.minusDays(1) }.takeWhile { !it.isBefore(first) }
            .filter { d -> m.day(d).let { it.den > 0 && it.num >= it.den } }.toList()
    }
    var showAll by remember { mutableStateOf(false) }
    AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text("⏰ Best Punctual Days", fontWeight = FontWeight.Black, fontSize = 19.sp, color = Pal.c.foreground)
        Text("Days you were 100% punctual · ${perfect.size} so far · this month ${perfect.count { !it.isBefore(today.withDayOfMonth(1)) }}", fontSize = 11.sp, color = Pal.c.mutedForeground)
        Spacer(Modifier.height(8.dp))
        if (perfect.isEmpty()) Text("No 100% punctual day yet.", fontSize = 13.sp, color = Pal.c.foreground)
        (if (showAll) perfect else perfect.take(10)).forEachIndexed { i, d ->
            val c = BarColors[i % BarColors.size]
            val f = m.day(d)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp))
                    .background(Brush.horizontalGradient(listOf(c.copy(alpha = .28f), c.copy(alpha = .06f)))).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(d.format(fmtD("EEEE, d MMMM yyyy")), Modifier.weight(1f), color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("100% · ${f.num.roundToInt()}/${f.den.roundToInt()}", color = Pal.c.foreground, fontWeight = FontWeight.Black, fontSize = 13.sp)
            }
        }
        if (perfect.size > 10) Text(
            if (showAll) "Show less" else "Show all ${perfect.size}",
            Modifier.padding(top = 6.dp).clickable { showAll = !showAll }, color = Pal.c.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}

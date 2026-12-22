package com.progresspal.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.PointEvent
import com.progresspal.app.data.ScreenTime
import com.progresspal.app.data.SttCache
import com.progresspal.app.data.weekStart
import com.progresspal.app.ui.components.AppCard
import com.progresspal.app.ui.theme.Pal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

// ───────────────────────── Most unproductive day / hours / social media hours ─────────────────────────

private enum class UPeriod(val label: String) { WEEK("Weekly"), MONTH("Monthly"), YEAR("Yearly"), LIFE("Lifetime") }

private val uf = { p: String -> DateTimeFormatter.ofPattern(p) }
private fun uClock(h: Int) = when (h % 24) { 0 -> "12 am"; in 1..11 -> "${h % 24} am"; 12 -> "12 pm"; else -> "${h % 24 - 12} pm" }
private fun uHour(h: Int) = when { h == 0 -> "12a"; h < 12 -> "${h}a"; h == 12 -> "12p"; else -> "${h - 12}p" }
private fun uMin(v: Double): String { val m = v.roundToInt(); return if (m < 60) "${m}m" else "${m / 60}h ${m % 60}m" }

/** Activities that are not productive work (sleep, social media, idle …) don't count as productive time. */
private fun notProductive(name: String): Boolean {
    val n = name.lowercase()
    return listOf("sleep", "ঘুম", "nap", "facebook", "social", "youtube", "tiktok", "instagram", "waste", "idle", "gossip", "আড্ডা", "mobile", "phone", "scroll", "game", "movie", "drama", "unproductive")
        .any { n.contains(it) }
}
private fun unnecessary(name: String): Boolean = notProductive(name) && listOf("sleep", "ঘুম", "nap").none { name.lowercase().contains(it) }

/** Minutes of each STT record falling in each (day, hour). */
internal fun hourMinutes(stt: SttCache, from: LocalDate, to: LocalDate, keep: (String) -> Boolean): HashMap<Pair<LocalDate, Int>, Double> {
    val zone = ZoneId.systemDefault()
    val names = stt.activities.associate { it.id to it.name }
    val out = HashMap<Pair<LocalDate, Int>, Double>()
    var d = from.minusDays(1)
    while (!d.isAfter(to)) {
        stt.days[d.toString()].orEmpty().forEach { r ->
            if (!keep(names[r.activityId] ?: r.activityName ?: "")) return@forEach
            var t = r.startedAt
            while (t < r.endedAt) {
                val z = Instant.ofEpochMilli(t).atZone(zone)
                val nextHour = z.withMinute(0).withSecond(0).withNano(0).plusHours(1).toInstant().toEpochMilli()
                val stop = minOf(nextHour, r.endedAt)
                val day = z.toLocalDate()
                if (!day.isBefore(from) && !day.isAfter(to)) {
                    val k = day to z.hour
                    out[k] = (out[k] ?: 0.0) + (stop - t) / 60_000.0
                }
                t = stop
            }
        }
        d = d.plusDays(1)
    }
    return out
}

/** The 3-hour stretch (inside waking hours 6 am – 12 am) with the highest or lowest total. */
private fun block(perHour: List<Double>, highest: Boolean, len: Int = 3): Int? {
    val starts = (6..(24 - len))
    val scored = starts.map { s -> s to (s until s + len).sumOf { perHour[it] } }
    return (if (highest) scored.maxByOrNull { it.second } else scored.minByOrNull { it.second })?.first
}

private class UCalc(
    val byWd: List<Triple<Int, Int, Pair<Double, Double>>>,
    val prodHour: List<Double>,
    val phone: List<Double>,
    val sttWaste: List<Double>,
    val worstDays: List<Triple<LocalDate, Int, Double>>,
)

@Composable
fun UnproductiveSection(events: List<PointEvent>, stt: SttCache) {
    val screen by ScreenTime.data.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    var periodName by rememberSaveable { mutableStateOf(UPeriod.MONTH.name) }
    val period = UPeriod.valueOf(periodName)
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val firstData = remember(events, stt) {
        listOfNotNull(events.minOfOrNull { it.date }, stt.days.keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.minOrNull()).minOrNull() ?: today
    }
    val (from, to, title) = when (period) {
        UPeriod.WEEK -> today.weekStart().plusWeeks(offset.toLong()).let { s -> Triple(s, s.plusDays(6), "${s.format(uf("d MMM"))} – ${s.plusDays(6).format(uf("d MMM yyyy"))}") }
        UPeriod.MONTH -> today.withDayOfMonth(1).plusMonths(offset.toLong()).let { s -> Triple(s, s.plusMonths(1).minusDays(1), s.format(uf("MMMM yyyy"))) }
        UPeriod.YEAR -> LocalDate.of(today.year + offset, 1, 1).let { s -> Triple(s, s.plusYears(1).minusDays(1), "${s.year}") }
        UPeriod.LIFE -> Triple(firstData, today, "Since ${firstData.format(uf("d MMM yyyy"))}")
    }
    // Only finished days count (today is still going on).
    val start = maxOf(from, firstData)
    val end = minOf(to, today.minusDays(1))
    val days = if (end.isBefore(start)) emptyList() else generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()

    val calc = remember(events, stt, screen, start, end) {
        val pts = events.filter { !it.date.isBefore(start) && !it.date.isAfter(end) }.groupBy { it.date }.mapValues { (_, l) -> l.sumOf { it.points } }
        val prodMin = hourMinutes(stt, start, end) { !notProductive(it) }
        val wasteMin = hourMinutes(stt, start, end) { unnecessary(it) }
        val prodDay = prodMin.entries.groupBy { it.key.first }.mapValues { (_, l) -> l.sumOf { it.value } }
        // Weekday averages (Sat → Fri): points and productive minutes.
        val order = listOf(6, 7, 1, 2, 3, 4, 5) // java DayOfWeek values Sat..Fri
        val byWd = order.map { wd ->
            val ds = days.filter { it.dayOfWeek.value == wd }
            val avgPts = if (ds.isEmpty()) 0.0 else ds.sumOf { pts[it] ?: 0 }.toDouble() / ds.size
            val avgMin = if (ds.isEmpty()) 0.0 else ds.sumOf { prodDay[it] ?: 0.0 } / ds.size
            Triple(wd, ds.size, avgPts to avgMin)
        }
        val n = days.size.coerceAtLeast(1).toDouble()
        val prodHour = (0..23).map { h -> days.sumOf { prodMin[it to h] ?: 0.0 } / n }
        val phone = (0..23).map { h ->
            days.sumOf { d ->
                val sd = screen.days[d.toString()]
                when {
                    sd == null -> 0.0
                    sd.distract.size == 24 -> sd.distract[h] / 60.0
                    // Older days: share the day's distracting time over the hours the phone was used.
                    else -> {
                        val bad = sd.apps.filter { ScreenTime.category(it.key) == -1 }.values.sum().toDouble()
                        if (sd.total > 0) sd.hours.getOrElse(h) { 0 } / 60.0 * bad / sd.total else 0.0
                    }
                }
            } / n
        }
        val sttWaste = (0..23).map { h -> days.sumOf { wasteMin[it to h] ?: 0.0 } / n }
        val worstDays = days.sortedWith(compareBy<LocalDate> { pts[it] ?: 0 }.thenBy { prodDay[it] ?: 0.0 }.thenByDescending { it }).take(7)
            .map { Triple(it, pts[it] ?: 0, prodDay[it] ?: 0.0) }
        UCalc(byWd, prodHour, phone, sttWaste, worstDays)
    }

    SectionTitle("😴 Most unproductive")
    AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            UPeriod.entries.forEach { p ->
                val sel = p == period
                Text(
                    p.label,
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (sel) Brush.horizontalGradient(listOf(Color(0xFFFF5252), Color(0xFFFF9100))) else Brush.horizontalGradient(listOf(Pal.c.muted, Pal.c.muted)))
                        .clickable { periodName = p.name; offset = 0 }.padding(horizontal = 13.dp, vertical = 7.dp),
                    color = if (sel) Color.White else Pal.c.foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (period != UPeriod.LIFE) IconButton(onClick = { offset-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Earlier", tint = Pal.c.foreground) }
            Text(title, Modifier.weight(1f), color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.Center)
            if (period != UPeriod.LIFE) IconButton(onClick = { if (offset < 0) offset++ }, enabled = offset < 0) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Later", tint = if (offset < 0) Pal.c.foreground else Pal.c.mutedForeground)
            }
        }
        if (days.isEmpty()) {
            Text("No finished days in this period yet.", fontSize = 13.sp, color = Pal.c.mutedForeground)
            return@AppCard
        }

        // ── Weekday ──
        val counted = calc.byWd.filter { it.second > 0 }
        val worstWd = counted.minWithOrNull(compareBy<Triple<Int, Int, Pair<Double, Double>>> { it.third.first }.thenBy { it.third.second })
        val bestWd = counted.maxWithOrNull(compareBy<Triple<Int, Int, Pair<Double, Double>>> { it.third.first }.thenBy { it.third.second })
        fun wdName(v: Int) = java.time.DayOfWeek.of(v).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.US)
        Headline("📉 Most unproductive day", worstWd?.let { wdName(it.first) } ?: "—",
            worstWd?.let { "avg ${it.third.first.roundToInt()} points · ${uMin(it.third.second)} productive time · ${it.second} ${wdName(it.first)}s counted" } ?: "",
            Color(0xFFFF5252))
        bestWd?.let { Text("Most productive: ${wdName(it.first)} (avg ${it.third.first.roundToInt()} points)", fontSize = 12.sp, color = Pal.c.mutedForeground, modifier = Modifier.padding(top = 4.dp)) }
        Text("Average Productivity Score by weekday (lowest = most unproductive, marked)", fontSize = 11.sp, color = Pal.c.mutedForeground, modifier = Modifier.padding(top = 8.dp))
        TrendBarChart(
            calc.byWd.map { (wd, _, v) -> TBar(wdName(wd).take(3), null, v.first, wd == worstWd?.first) },
            { "%.1f".format(it) }, 190.dp,
        )

        // ── Worst days ──
        Text("📅 Most unproductive days", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Pal.c.foreground, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        calc.worstDays.forEach { (d, p, m) ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(10.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0x33FF5252), Color(0x0DFF5252)))).padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(d.format(uf("EEEE, d MMM yyyy")), Modifier.weight(1f), fontSize = 13.sp, color = Pal.c.foreground)
                Text("$p pts · ${uMin(m)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Pal.c.foreground)
            }
        }
    }

    // ── Hours ──
    if (days.isNotEmpty()) AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        val worst = block(calc.prodHour, highest = false)
        Headline("🕰 Most unproductive hours", worst?.let { "${uClock(it)} – ${uClock(it + 3)}" } ?: "—",
            worst?.let { "least productive time tracked in Simple Time Tracker (avg ${uMin((it until it + 3).sumOf { h -> calc.prodHour[h] })} in those 3 hours a day) · $title" } ?: "",
            Color(0xFFFF9100))
        val best = block(calc.prodHour, highest = true)
        best?.let { Text("Most productive hours: ${uClock(it)} – ${uClock(it + 3)}", fontSize = 12.sp, color = Pal.c.mutedForeground, modifier = Modifier.padding(top = 4.dp)) }
        Text("Average productive minutes in each hour (6 am – 12 am; sleep, social media and idle time not counted)", fontSize = 11.sp, color = Pal.c.mutedForeground, modifier = Modifier.padding(top = 8.dp))
        TrendBarChart((6..23).map { h -> TBar(if (h % 2 == 0) uHour(h) else "", null, calc.prodHour[h], worst != null && h in worst until worst + 3) }, { uMin(it) }, 190.dp)
    }

    // ── Social media / unnecessary use ──
    if (days.isNotEmpty()) AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        val waste = (0..23).map { calc.phone[it] + calc.sttWaste[it] }
        val top = block(waste, highest = true)
        val total = waste.sum()
        Headline("📱 Social media & unnecessary use", if (total < 0.5 || top == null) "—" else "${uClock(top)} – ${uClock(top + 3)}",
            if (total < 0.5) "No social media time found. Turn on Screen Time (Home → Screen Time) so phone use can be read."
            else "your strongest pull towards social media / unnecessary things · avg ${uMin(total)} a day in all",
            Color(0xFFAA00FF))
        if (total >= 0.5) {
            val peaks = (0..23).sortedByDescending { waste[it] }.take(3).filter { waste[it] > 0.1 }
            Text("Peak hours: " + peaks.joinToString(" · ") { "${uClock(it)} (${uMin(waste[it])})" }, fontSize = 12.sp, color = Pal.c.mutedForeground, modifier = Modifier.padding(top = 4.dp))
            Text("Average minutes a day in each hour: social media / video / game apps (Screen Time) + time tracked as Facebook, YouTube, idle… in Simple Time Tracker", fontSize = 11.sp, color = Pal.c.mutedForeground, modifier = Modifier.padding(top = 8.dp))
            TrendBarChart((0..23).map { h -> TBar(if (h % 3 == 0) uHour(h) else "", null, waste[h], top != null && h in top until top + 3) }, { uMin(it) }, 190.dp)
            Spacer(Modifier.height(4.dp))
            Text("An app counts as distracting by its type (social, video, game) or as you set it in Screen Time.", fontSize = 11.sp, color = Pal.c.mutedForeground)
        }
    }
}

@Composable
private fun Headline(label: String, value: String, sub: String, c: Color) {
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(c.copy(alpha = .32f), c.copy(alpha = .06f)))).padding(12.dp),
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = c)
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Black, color = Pal.c.foreground)
        if (sub.isNotBlank()) Text(sub, fontSize = 11.sp, color = Pal.c.mutedForeground)
    }
}

package com.progresspal.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import com.progresspal.app.data.Frac
import com.progresspal.app.data.SttCache
import com.progresspal.app.data.weekStart
import com.progresspal.app.ui.components.AppCard
import com.progresspal.app.ui.theme.Pal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

// ───────────── Bad-habit activities from the Progress Pal / STT timeline ─────────────
// Social media, "Step towards sin", "Destroying your duniya and Akhirah".

/** A habit to watch: its title and which timeline activities belong to it. */
class Habit(val title: String, val emoji: String, val colors: List<Color>, val matches: (String) -> Boolean)

val WATCHED_HABITS = listOf(
    Habit("Social media", "📱", listOf(Color(0xFF7C4DFF), Color(0xFFFF4FA3))) { n ->
        val s = n.lowercase()
        listOf("social", "facebook", "youtube", "instagram", "tiktok", "messenger", "reels", "সোশ্যাল", "ফেসবুক").any { s.contains(it) }
    },
    Habit("Step towards sin", "⚠️", listOf(Color(0xFFFF5252), Color(0xFFFF9100))) { n ->
        val s = n.lowercase()
        s.contains("towards sin") || s.contains("toward sin") || Regex("""\bsin\b""").containsMatchIn(s) || s.contains("গুনাহ") || s.contains("পাপ")
    },
    Habit("Destroying your duniya and Akhirah", "💔", listOf(Color(0xFF8E24AA), Color(0xFF263238))) { n ->
        val s = n.lowercase()
        listOf("duniya", "dunia", "akhirah", "akhira", "akherat", "destroying", "দুনিয়া", "আখিরাত").any { s.contains(it) }
    },
)

private const val SLOT_MIN = 30 // the day in 48 half-hours
private val hf = { p: String -> DateTimeFormatter.ofPattern(p) }
private fun hMin(v: Double): String { val m = v.roundToInt(); return if (m < 60) "${m}m" else "${m / 60}h ${m % 60}m" }
private fun slotClock(slot: Int): String {
    val m = (slot * SLOT_MIN) % (24 * 60); val h = m / 60; val mm = m % 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "$h12${if (mm > 0) ":%02d".format(mm) else ""} ${if (h < 12) "am" else "pm"}"
}
private fun ordinal(i: Int) = when (i) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${i}th" }

/** Minutes of the habit per (day, half-hour slot), split across slot and day borders. */
private fun habitSlots(stt: SttCache, habit: Habit, now: Long): HashMap<Pair<LocalDate, Int>, Double> {
    val zone = ZoneId.systemDefault()
    val names = stt.activities.associate { it.id to it.name }
    val out = HashMap<Pair<LocalDate, Int>, Double>()
    fun add(a: Long, b: Long) {
        var t = a
        while (t < b) {
            val z = Instant.ofEpochMilli(t).atZone(zone)
            val slot = (z.hour * 60 + z.minute) / SLOT_MIN
            val slotEnd = z.toLocalDate().atStartOfDay(zone).plusMinutes(((slot + 1) * SLOT_MIN).toLong()).toInstant().toEpochMilli()
            val stop = minOf(slotEnd, b).coerceAtLeast(t + 1)
            val k = z.toLocalDate() to slot
            out[k] = (out[k] ?: 0.0) + (stop - t) / 60_000.0
            t = stop
        }
    }
    stt.days.values.flatten().distinctBy { it.activityId to it.startedAt }.forEach { r ->
        if (habit.matches(names[r.activityId] ?: r.activityName ?: "")) add(r.startedAt, r.endedAt)
    }
    stt.running.forEach { r -> if (habit.matches(names[r.id] ?: "")) add(r.startedAt, now) }
    return out
}

private enum class HPeriod(val label: String) { WEEK("Weekly"), MONTH("Monthly"), YEAR("Yearly"), LIFE("Lifetime") }

/** One habit: time by day … lifetime, weekdays ranked 1st…7th, and the most vulnerable times. */
@Composable
fun HabitSection(stt: SttCache, habit: Habit) {
    val today = LocalDate.now()
    val now = System.currentTimeMillis()
    val slots = remember(stt, habit) { habitSlots(stt, habit, now) }
    val known = stt.activities.filter { habit.matches(it.name) }.map { it.name }

    SectionTitle("${habit.emoji} ${habit.title}")
    if (slots.isEmpty()) {
        AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text(
                if (known.isEmpty()) "No activity for \"${habit.title}\" in Simple Time Tracker yet. Make one with this name and track it on the timeline; it will be analysed here."
                else "No time tracked yet on ${known.joinToString()}.",
                fontSize = 13.sp, color = Pal.c.mutedForeground,
            )
        }
        return
    }
    val perDay = remember(slots) { slots.entries.groupBy { it.key.first }.mapValues { (_, l) -> l.sumOf { it.value } } }
    val first = perDay.keys.min().let { minOf(it, today) }
    val metric = remember(slots) {
        Metric(
            false, { d -> Frac(perDay[d] ?: 0.0, 1.0) },
            { d, h -> Frac((slots[d to h * 2] ?: 0.0) + (slots[d to h * 2 + 1] ?: 0.0), 1.0) },
            first, today, ::hMin,
        )
    }
    ScoreCard(
        "${habit.title} time", habit.emoji, "From your timeline (${known.joinToString().ifBlank { habit.title }}): hourly, daily, weekly, monthly, yearly, lifetime",
        habit.colors, metric,
    )

    // ── Weekdays ranked and vulnerable times, for a chosen period ──
    var periodName by rememberSaveable(habit.title) { mutableStateOf(HPeriod.LIFE.name) }
    val period = HPeriod.valueOf(periodName)
    var offset by rememberSaveable(habit.title) { mutableIntStateOf(0) }
    val (from, to, title) = when (period) {
        HPeriod.WEEK -> today.weekStart().plusWeeks(offset.toLong()).let { s -> Triple(s, s.plusDays(6), "${s.format(hf("d MMM"))} – ${s.plusDays(6).format(hf("d MMM yyyy"))}") }
        HPeriod.MONTH -> today.withDayOfMonth(1).plusMonths(offset.toLong()).let { s -> Triple(s, s.plusMonths(1).minusDays(1), s.format(hf("MMMM yyyy"))) }
        HPeriod.YEAR -> LocalDate.of(today.year + offset, 1, 1).let { s -> Triple(s, s.plusYears(1).minusDays(1), "${s.year}") }
        HPeriod.LIFE -> Triple(first, today, "Since ${first.format(hf("d MMM yyyy"))}")
    }
    val start = maxOf(from, first); val end = minOf(to, today)
    val days = if (end.isBefore(start)) emptyList() else generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()

    AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HPeriod.entries.forEach { p ->
                val sel = p == period
                Text(
                    p.label,
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (sel) Brush.horizontalGradient(habit.colors) else Brush.horizontalGradient(listOf(Pal.c.muted, Pal.c.muted)))
                        .clickable { periodName = p.name; offset = 0 }.padding(horizontal = 13.dp, vertical = 7.dp),
                    color = if (sel) Color.White else Pal.c.foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (period != HPeriod.LIFE) IconButton(onClick = { offset-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Earlier", tint = Pal.c.foreground) }
            Text(title, Modifier.weight(1f), color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.Center)
            if (period != HPeriod.LIFE) IconButton(onClick = { if (offset < 0) offset++ }, enabled = offset < 0) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Later", tint = if (offset < 0) Pal.c.foreground else Pal.c.mutedForeground)
            }
        }
        if (days.isEmpty()) { Text("Nothing in this period.", fontSize = 13.sp, color = Pal.c.mutedForeground); return@AppCard }
        val total = days.sumOf { perDay[it] ?: 0.0 }
        val usedDays = days.count { (perDay[it] ?: 0.0) >= 1.0 }
        Text("Total ${hMin(total)} · on $usedDays of ${days.size} days · avg ${hMin(total / days.size)} a day", fontSize = 12.sp, color = Pal.c.mutedForeground)

        // Weekdays ranked by average minutes.
        val week = listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        val byWd = week.map { wd ->
            val ds = days.filter { it.dayOfWeek == wd }
            Triple(wd, if (ds.isEmpty()) 0.0 else ds.sumOf { perDay[it] ?: 0.0 } / ds.size, ds.count { (perDay[it] ?: 0.0) >= 1.0 } to ds.size)
        }
        val ranked = byWd.sortedByDescending { it.second }
        Text("📅 Most addicted days", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Pal.c.foreground, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        val topAvg = ranked.first().second.coerceAtLeast(0.01)
        ranked.forEachIndexed { i, (wd, avg, cnt) ->
            val c = habit.colors.first()
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ordinal(i + 1), Modifier.width(36.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (i == 0) c else Pal.c.mutedForeground)
                Text(wd.getDisplayName(TextStyle.FULL, Locale.US), Modifier.width(92.dp), fontSize = 13.sp, color = Pal.c.foreground, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal)
                androidx.compose.foundation.layout.Box(Modifier.weight(1f).padding(end = 6.dp).clip(RoundedCornerShape(5.dp)).background(Pal.c.muted)) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxWidth((avg / topAvg).toFloat().coerceIn(0f, 1f)).padding(vertical = 5.dp).clip(RoundedCornerShape(5.dp))
                            .background(Brush.horizontalGradient(habit.colors)),
                    )
                }
                Text("${hMin(avg)} avg · ${cnt.first}/${cnt.second}d", fontSize = 11.sp, color = Pal.c.foreground)
            }
        }
        Text("Average a day on that weekday · days it happened / days counted", fontSize = 10.sp, color = Pal.c.mutedForeground)
        TrendBarChart(byWd.map { (wd, avg, _) -> TBar(wd.getDisplayName(TextStyle.SHORT, Locale.US), null, avg, wd == ranked.first().first) }, ::hMin, 180.dp)

        // Most vulnerable times: half-hours in which it happened on the most days, joined into stretches.
        val daySet = days.toSet()
        val dayCount = IntArray(48); val minutes = DoubleArray(48)
        slots.forEach { (k, v) -> if (k.first in daySet && v >= 1.0) { dayCount[k.second]++; minutes[k.second] += v } }
        val used = BooleanArray(48)
        val windows = mutableListOf<Triple<Int, Int, Int>>() // start slot, end slot (excl), days
        (0 until 48).sortedWith(compareByDescending<Int> { dayCount[it] }.thenByDescending { minutes[it] }).forEach { s ->
            if (used[s] || dayCount[s] == 0 || windows.size >= 5) return@forEach
            val limit = (dayCount[s] * 0.6).coerceAtLeast(1.0)
            var a = s; var b = s + 1
            while (a > 0 && !used[a - 1] && dayCount[a - 1] >= limit) a--
            while (b < 48 && !used[b] && dayCount[b] >= limit) b++
            for (i in a until b) used[i] = true
            windows += Triple(a, b, (a until b).maxOf { dayCount[it] })
        }
        Text("⏰ Most vulnerable times", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Pal.c.foreground, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        if (windows.isEmpty()) Text("Not enough data yet.", fontSize = 12.sp, color = Pal.c.mutedForeground)
        windows.forEachIndexed { i, (a, b, n) ->
            val c = habit.colors[i % habit.colors.size]
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(10.dp))
                    .background(Brush.horizontalGradient(listOf(c.copy(alpha = if (i == 0) .38f else .22f), c.copy(alpha = .05f)))).padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(ordinal(i + 1), Modifier.width(36.dp), fontSize = 13.sp, fontWeight = FontWeight.Black, color = Pal.c.foreground)
                Text("${slotClock(a)} – ${slotClock(b)}", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Pal.c.foreground)
                Text("on $n day${if (n == 1) "" else "s"} · ${hMin((a until b).sumOf { minutes[it] })}", fontSize = 11.sp, color = Pal.c.foreground)
            }
        }
        Text("Days it happened in each hour of the day", fontSize = 10.sp, color = Pal.c.mutedForeground, modifier = Modifier.padding(top = 8.dp))
        val top = windows.firstOrNull()
        TrendBarChart(
            (0..23).map { h ->
                val v = maxOf(dayCount[h * 2], dayCount[h * 2 + 1]).toDouble()
                TBar(if (h % 3 == 0) slotClock(h * 2).replace(" ", "") else "", null, v, top != null && h * 2 + 1 > top.first && h * 2 < top.second)
            },
            { it.roundToInt().toString() }, 180.dp,
        )
    }
}

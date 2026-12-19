package com.progresspal.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.AppData
import com.progresspal.app.data.Frac
import com.progresspal.app.data.OrthoExam
import com.progresspal.app.data.Project
import com.progresspal.app.data.SimpleTimeTracker
import com.progresspal.app.data.Task
import com.progresspal.app.data.TaskInsights
import com.progresspal.app.data.WatchTracker
import com.progresspal.app.data.salatSlot
import com.progresspal.app.data.salatTasks
import com.progresspal.app.ui.components.AppCard
import com.progresspal.app.ui.theme.Pal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

// ───────────────────────── Page 3: task-wise improvement ─────────────────────────

/** One task in the improvement list. [key]: salat:Fajr · act:<id> · task:<id> · vinay · mcq */
private class TItem(val key: String, val title: String, val sub: String, val color: Color)

/** A task's history: amount per day (minutes, waqt or questions) and whether it was done. */
private class TSeries(
    val first: LocalDate,
    val amount: Map<LocalDate, Double>,
    val done: (LocalDate) -> Boolean,
    /** "min", "waqt", "questions" or "times". */
    val unit: String,
)

private data class Streak(val from: LocalDate, val to: LocalDate) {
    val days get() = ChronoUnit.DAYS.between(from, to).toInt() + 1
}

private val tf = { p: String -> DateTimeFormatter.ofPattern(p) }
private fun minFmt(v: Double): String { val m = v.roundToInt(); return if (m < 60) "${m}m" else "${m / 60}h ${m % 60}m" }
private fun numFmt(v: Double) = v.roundToInt().toString()

private fun parseDay(s: String) = runCatching { LocalDate.parse(s) }.getOrNull()

/** Every streak of consecutive done days, oldest first. Today not done yet doesn't break the streak. */
private fun streaks(s: TSeries, today: LocalDate): List<Streak> {
    val out = mutableListOf<Streak>()
    var start: LocalDate? = null
    var d = s.first
    while (!d.isAfter(today)) {
        if (s.done(d)) { if (start == null) start = d }
        else if (d != today) { start?.let { out += Streak(it, d.minusDays(1)) }; start = null }
        d = d.plusDays(1)
    }
    val st = start
    if (st != null) {
        val end = if (s.done(today)) today else today.minusDays(1)
        if (!end.isBefore(st)) out += Streak(st, end)
    }
    return out
}

@Composable
fun TaskImprovementPage(app: AppData) {
    val ctx = LocalContext.current
    val stt by SimpleTimeTracker.cache.collectAsStateWithLifecycle()
    val watch by WatchTracker.data.collectAsStateWithLifecycle()
    val ortho by OrthoExam.data.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { TaskInsights.init(ctx); SimpleTimeTracker.syncSoon() }
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }

    val items = remember(app, stt) {
        val salat = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha").mapIndexed { i, s -> TItem("salat:$s", s, "Salat · waqt performed", Color(ROW_COLORS[i])) }
        val special = listOf(
            TItem("vinay", "Dr. Vinay Singh videos", "Minutes watched · videos watched", Color(0xFFE53935)),
            TItem("mcq", "Orthopaedic MCQ", "Questions solved", Color(0xFF3949AB)),
        )
        val acts = stt.activities.map { TItem("act:${it.id}", it.name, "Simple Time Tracker activity", Color(it.color.toInt()).copy(alpha = 1f)) }
        val actNames = stt.activities.map { it.name.trim().lowercase() }.toSet()
        val tasks = app.projects.flatMap { p -> p.tasks.filter { it.repeat.isRecurring && it.sourceTaskId == null && salatSlot(it.title) == null && it.title.trim().lowercase() !in actNames }.map { it to p } }
            .distinctBy { it.first.title.trim().lowercase() }
            .map { (t, p) -> TItem("task:${t.id}", t.title, "Progress Pal task · ${p.name}", Color(0xFF26A3B5)) }
        salat + special + acts + tasks
    }

    val open = items.firstOrNull { it.key == openKey }
    if (open != null) {
        TaskDetail(app, open, stt, watch, ortho) { openKey = null }
        return
    }

    AppCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Text("📈 Task-wise improvement", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Pal.c.foreground)
        Text("Tap a task to see how it grew since you started: daily, weekly, monthly, yearly and lifetime, with streaks.", fontSize = 12.sp, color = Pal.c.mutedForeground)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Search tasks") })
    }
    val q = query.trim()
    val shown = if (q.isEmpty()) items else items.filter { it.title.contains(q, ignoreCase = true) }
    var lastSection = ""
    shown.forEach { t ->
        val section = when {
            t.key.startsWith("salat:") -> "🕌 Salat"
            t.key == "vinay" || t.key == "mcq" -> "📚 Learning"
            t.key.startsWith("act:") -> "⏱ Simple Time Tracker activities"
            else -> "✅ Progress Pal tasks"
        }
        if (section != lastSection) { lastSection = section; Text(section, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Pal.c.mutedForeground, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp))
                .background(Brush.horizontalGradient(listOf(t.color.copy(alpha = .30f), t.color.copy(alpha = .06f))))
                .clickable { openKey = t.key }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(t.color))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title, color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t.sub, color = Pal.c.mutedForeground, fontSize = 11.sp)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Pal.c.mutedForeground)
        }
    }
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun TaskDetail(
    app: AppData, item: TItem, stt: com.progresspal.app.data.SttCache,
    watch: com.progresspal.app.data.WatchData, ortho: com.progresspal.app.data.OrthoData, onBack: () -> Unit,
) {
    val today = LocalDate.now()
    val nowT = LocalTime.now()
    val insights by TaskInsights.data.collectAsStateWithLifecycle()
    val zone = ZoneId.systemDefault()

    val series: TSeries = remember(item.key, app, stt, watch, ortho) {
        fun ticks(ids: Set<String>): Set<LocalDate> =
            (app.dateCompletions.filter { it.value && it.key.substringBefore(':') in ids }.keys.mapNotNull { parseDay(it.substringAfter(':')) } +
                app.completions.filter { it.completed && it.taskId in ids }.mapNotNull { parseDay(it.date) }).toSet()
        fun sttMinutes(match: (Long?, String) -> Boolean): Map<LocalDate, Double> {
            val names = stt.activities.associate { it.id to it.name }
            val m = HashMap<LocalDate, Double>()
            stt.days.forEach { (ds, recs) ->
                val d = parseDay(ds) ?: return@forEach
                val ms = recs.filter { match(it.activityId, (names[it.activityId] ?: it.activityName ?: "").lowercase()) }.sumOf { it.endedAt - it.startedAt }
                if (ms > 0) m[d] = (m[d] ?: 0.0) + ms / 60_000.0
            }
            val run = stt.running.filter { match(it.id, (names[it.id] ?: "").lowercase()) }.sumOf { System.currentTimeMillis() - it.startedAt }
            if (run > 0) m[today] = (m[today] ?: 0.0) + run / 60_000.0
            return m
        }
        when {
            item.key.startsWith("salat:") -> {
                val slot = item.key.substringAfter(':')
                val ids = app.salatTasks().filter { salatSlot(it.title) == slot }.map { it.id }.toSet()
                val memo = HashMap<LocalDate, Boolean>()
                val done = { d: LocalDate -> memo.getOrPut(d) { slot in salatDay(app, d, today, nowT).first } }
                val first = ticks(ids).minOrNull()?.let { minOf(it, today) } ?: today
                val amount = HashMap<LocalDate, Double>()
                var d = first
                while (!d.isAfter(today)) { if (done(d)) amount[d] = 1.0; d = d.plusDays(1) }
                TSeries(first, amount, done, "waqt")
            }
            item.key == "vinay" -> {
                val m = HashMap<LocalDate, Double>()
                watch.sessions.forEach { s -> parseDay(s.date)?.let { d -> m[d] = (m[d] ?: 0.0) + s.seconds / 60.0 } }
                // Also time tracked on a "Vinay" activity; the larger of the two counts for a day.
                sttMinutes { _, n -> n.contains("vinay") }.forEach { (d, v) -> m[d] = maxOf(m[d] ?: 0.0, v) }
                TSeries(m.keys.minOrNull()?.let { minOf(it, today) } ?: today, m, { d -> (m[d] ?: 0.0) >= 1.0 }, "min")
            }
            item.key == "mcq" -> {
                val m = OrthoExam.daily(ortho).mapValues { it.value.toDouble() }
                TSeries(m.keys.minOrNull()?.let { minOf(it, today) } ?: today, m, { d -> (m[d] ?: 0.0) > 0 }, "questions")
            }
            item.key.startsWith("act:") -> {
                val id = item.key.substringAfter(':').toLongOrNull()
                val name = item.title.trim().lowercase()
                val m = sttMinutes { aid, _ -> aid == id }
                // Ticking the paired Progress Pal task also counts as done.
                val ids = app.projects.flatMap { it.tasks }.filter { it.title.trim().lowercase() == name }.map { it.id }.toSet()
                val ticked = ticks(ids)
                val first = (m.keys + ticked).minOrNull()?.let { minOf(it, today) } ?: today
                TSeries(first, m, { d -> (m[d] ?: 0.0) >= 1.0 || d in ticked }, "min")
            }
            else -> {
                val id = item.key.substringAfter(':')
                val name = item.title.trim().lowercase()
                val ids = app.projects.flatMap { it.tasks }.filter { it.id == id || it.title.trim().lowercase() == name }.map { it.id }.toSet()
                val ticked = ticks(ids)
                val created = app.projects.flatMap { it.tasks }.firstOrNull { it.id == id }?.createdAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                val first = (ticked + listOfNotNull(created)).minOrNull()?.let { minOf(it, today) } ?: today
                TSeries(first, ticked.associateWith { 1.0 }, { d -> d in ticked }, "times")
            }
        }
    }
    val all = remember(series) { streaks(series, today) }
    val best = all.maxWithOrNull(compareBy<Streak> { it.days }.thenBy { it.to })
    val current = all.lastOrNull()?.takeIf { it.to == today || it.to == today.minusDays(1) }
    val doneDays = all.sumOf { it.days }
    val spanDays = ChronoUnit.DAYS.between(series.first, today).toInt() + 1

    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "All tasks", tint = Pal.c.foreground) }
        Column(Modifier.weight(1f)) {
            Text(item.title, fontWeight = FontWeight.Black, fontSize = 20.sp, color = Pal.c.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("Since ${series.first.format(tf("d MMM yyyy"))} · ${item.sub}", fontSize = 11.sp, color = Pal.c.mutedForeground)
        }
    }

    // ── Streaks ──
    AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatBox("🔥 Current streak", "${current?.days ?: 0} days", current?.let { "${it.from.format(tf("d MMM"))} – ${it.to.format(tf("d MMM"))}" } ?: "Start today", Color(0xFFF47B20), Modifier.weight(1f))
            StatBox("🏆 Best streak", "${best?.days ?: 0} days", best?.let { "${it.from.format(tf("d MMM yy"))} – ${it.to.format(tf("d MMM yy"))}" } ?: "—", Color(0xFF2F5FC4), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Done on $doneDays of $spanDays days (${if (spanDays > 0) (doneDays * 100 / spanDays) else 0}%) · ${all.size} streaks so far",
            fontSize = 12.sp, color = Pal.c.mutedForeground,
        )
        val earlier = all.filter { it != current && it.days >= 2 }.sortedWith(compareByDescending<Streak> { it.days }.thenByDescending { it.to }).take(12)
        if (earlier.isNotEmpty()) {
            Text("Earlier streaks", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Pal.c.foreground, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            val top = earlier.first().days.toFloat()
            earlier.forEach { s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${s.from.format(tf("d MMM yy"))} – ${s.to.format(tf("d MMM yy"))}", fontSize = 12.sp, color = Pal.c.foreground, modifier = Modifier.width(150.dp))
                    Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Pal.c.muted)) {
                        Box(Modifier.fillMaxWidth(s.days / top).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Brush.horizontalGradient(listOf(item.color, Color(0xFFF7B718)))))
                    }
                    Text("  ${s.days}d", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Pal.c.foreground)
                }
            }
        }
    }

    // ── Main amount by period ──
    val modes = listOf(PMode.DAY, PMode.WEEK, PMode.MONTH, PMode.YEAR, PMode.LIFE)
    val main = remember(series) { Metric(false, { d -> Frac(series.amount[d] ?: 0.0, 1.0) }, null, series.first, today, if (series.unit == "min") ::minFmt else ::numFmt) }
    val (mainTitle, emoji) = when (series.unit) {
        "min" -> "Time spent" to "⏱"
        "waqt" -> "Waqt performed" to "🕌"
        "questions" -> "Questions solved" to "📝"
        else -> "Times done" to "✅"
    }
    ScoreCard(mainTitle, emoji, "${item.title}: daily, weekly, monthly, yearly and lifetime", listOf(item.color, Color(0xFFF7B718)), main, modes)
    if (series.unit == "min") {
        val days = remember(series) { Metric(false, { d -> Frac(if (series.done(d)) 1.0 else 0.0, 1.0) }, null, series.first, today, ::numFmt) }
        ScoreCard("Days done", "📅", "Days with at least 1 minute (or the task ticked)", listOf(Color(0xFF26A3B5), Color(0xFF6E9E6B)), days, modes, "today (1 = done)")
    }

    // ── Hand-entered count (e.g. hadith read) ──
    if (!item.key.startsWith("salat:") && item.key != "mcq") CountSection(item, series, insights.counts[item.key], today)

    // ── Extras ──
    if (item.key == "vinay") VinayVideos(watch)
    if (item.key == "mcq") {
        val ans = OrthoExam.answered(ortho)
        val correct = ans.count { it.isCorrect == true }
        AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text("📝 MCQ summary", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Pal.c.foreground)
            Text("Solved ${ans.size} questions · correct $correct (${if (ans.isNotEmpty()) correct * 100 / ans.size else 0}%)", fontSize = 13.sp, color = Pal.c.foreground)
        }
    }
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun StatBox(label: String, value: String, sub: String, c: Color, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(Brush.verticalGradient(listOf(c.copy(alpha = .35f), c.copy(alpha = .08f)))).padding(10.dp),
    ) {
        Text(label, fontSize = 12.sp, color = Pal.c.foreground, fontWeight = FontWeight.SemiBold)
        Text(value, fontSize = 24.sp, color = Pal.c.foreground, fontWeight = FontWeight.Black)
        Text(sub, fontSize = 11.sp, color = Pal.c.mutedForeground)
    }
}

/** Count per done day (e.g. 5 hadith a day) times the days done, with any single day corrected by hand. */
@Composable
private fun CountSection(item: TItem, series: TSeries, count: com.progresspal.app.data.TaskCount?, today: LocalDate) {
    var perDayText by remember(item.key, count?.perDay) { mutableStateOf(count?.perDay?.takeIf { it > 0 }?.toString() ?: "") }
    var unitText by remember(item.key, count?.unit) { mutableStateOf(count?.unit ?: "") }
    var day by remember(item.key) { mutableStateOf(today) }
    val unit = count?.unit?.ifBlank { null } ?: "count"
    fun countOn(d: LocalDate): Int = count?.manual?.get(d.toString()) ?: if (series.done(d)) (count?.perDay ?: 0) else 0

    AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text("🔢 Count (entered by you)", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Pal.c.foreground)
        Text("e.g. hadith read: 5 per day × the days you did it. Fix any day's number below.", fontSize = 11.sp, color = Pal.c.mutedForeground)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(perDayText, { perDayText = it.filter(Char::isDigit).take(5) }, Modifier.weight(1f), singleLine = true,
                label = { Text("Per day") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(unitText, { unitText = it.take(20) }, Modifier.weight(1f), singleLine = true, label = { Text("What (hadith…)") })
        }
        TextButton(onClick = { TaskInsights.setPerDay(item.key, perDayText.toIntOrNull() ?: 0, unitText) }) { Text("Save") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (day.isAfter(series.first)) day = day.minusDays(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Earlier day", tint = Pal.c.foreground) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(day.format(tf("EEE, d MMM yyyy")), fontSize = 13.sp, color = Pal.c.foreground, fontWeight = FontWeight.SemiBold)
                Text("${countOn(day)} $unit${if (count?.manual?.containsKey(day.toString()) == true) " (entered)" else ""}", fontSize = 12.sp, color = Pal.c.mutedForeground)
            }
            IconButton(onClick = { if (day.isBefore(today)) day = day.plusDays(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Later day", tint = Pal.c.foreground) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            val c = countOn(day)
            TextButton(onClick = { TaskInsights.setManual(item.key, day.toString(), (c - 1).coerceAtLeast(0)) }) { Text("− 1") }
            TextButton(onClick = { TaskInsights.setManual(item.key, day.toString(), c + 1) }) { Text("+ 1") }
            TextButton(onClick = { TaskInsights.setManual(item.key, day.toString(), c + 5) }) { Text("+ 5") }
            if (count?.manual?.containsKey(day.toString()) == true) TextButton(onClick = { TaskInsights.setManual(item.key, day.toString(), null) }) { Text("Auto") }
        }
    }
    if ((count?.perDay ?: 0) > 0 || count?.manual?.isNotEmpty() == true) {
        val m = remember(series, count) { Metric(false, { d -> Frac(countOn(d).toDouble(), 1.0) }, null, series.first, today, ::numFmt) }
        ScoreCard(
            "${unit.replaceFirstChar { it.uppercase() }} total", "🔢", "${item.title}: $unit by day, week, month, year and lifetime",
            listOf(Color(0xFF6E9E6B), Color(0xFF26A3B5)), m, listOf(PMode.DAY, PMode.WEEK, PMode.MONTH, PMode.YEAR, PMode.LIFE),
        )
    }
}

/** The videos watched, with time spent on each. */
@Composable
private fun VinayVideos(watch: com.progresspal.app.data.WatchData) {
    val byVideo = watch.sessions.groupBy { it.videoId }
    val vids = watch.videos.associateBy { it.id }
    val rows = byVideo.map { (id, s) -> Triple(vids[id], s.sumOf { it.seconds }, s.maxOf { it.date }) }.sortedByDescending { it.third }
    AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text("🎬 Videos watched (${rows.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Pal.c.foreground)
        if (rows.isEmpty()) Text("No videos watched in the Watch tracker yet.", fontSize = 12.sp, color = Pal.c.mutedForeground)
        rows.forEach { (v, sec, last) ->
            val pct = v?.takeIf { it.durationS > 0 }?.let { (it.watchedS * 100 / it.durationS).coerceIn(0, 100) }
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp)).background(Pal.c.muted).padding(10.dp)) {
                Text(v?.title ?: "Deleted video", fontSize = 13.sp, color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${minFmt(sec / 60.0)} watched · last ${parseDay(last)?.format(tf("d MMM yyyy")) ?: last}" + (pct?.let { " · $it% of video" } ?: ""),
                    fontSize = 11.sp, color = Pal.c.mutedForeground,
                )
            }
        }
    }
}

/** Full-screen list of Progress Pal tasks (all projects), to pick one. */
@Composable
fun PpTaskPicker(app: AppData, onPick: (Task, Project) -> Unit, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Pal.c.background).safeDrawingPadding().padding(top = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Choose a Progress Pal task", Modifier.weight(1f), color = Pal.c.foreground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
            OutlinedTextField(q, { q = it }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp), placeholder = { Text("Search") })
            val list = app.projects.sortedBy { if (it.name == "Daily Tasks") 0 else 1 }.flatMap { p ->
                p.tasks.filter { it.sourceTaskId == null && (q.isBlank() || it.title.contains(q.trim(), true)) }.distinctBy { it.title.trim().lowercase() }.map { it to p }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp)) {
                items(list, key = { it.first.id }) { (t, p) ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp)).background(Pal.c.card).clickable { onPick(t, p) }.padding(12.dp)) {
                        Text(t.title, color = Pal.c.foreground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("${p.name} · ${t.repeat.label}", color = Pal.c.mutedForeground, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

package com.progresspal.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import com.progresspal.app.data.AppData
import com.progresspal.app.data.PlanItem
import com.progresspal.app.data.PlanState
import com.progresspal.app.data.Planner
import com.progresspal.app.data.planState
import com.progresspal.app.data.occurrencesOn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.SimpleTimeTracker
import com.progresspal.app.data.SttCache
import com.progresspal.app.data.SttRecord
import com.progresspal.app.data.SttStatus
import com.progresspal.app.ui.components.rememberNow
import com.progresspal.app.ui.components.SttIcon
import com.progresspal.app.ui.components.SttActivityRow
import com.progresspal.app.ui.components.toast
import com.progresspal.app.ui.components.TLItem
import com.progresspal.app.ui.components.ZoomTimeline
import com.progresspal.app.ui.theme.Pal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val HOUR_MS = 3_600_000L

private fun Long.asColor() = Color(this.toInt())
private fun contentOn(bg: Color): Color =
    if (0.299 * bg.red + 0.587 * bg.green + 0.114 * bg.blue > 0.62) Color(0xFF111111) else Color.White

/** Simple Time Tracker icons are either text/emoji or a drawable name we can't show here. */
private fun iconText(icon: String?, name: String?): String =
    if (icon.isNullOrBlank() || icon.startsWith("ic_") || icon.all { it.isLetterOrDigit() || it == '_' } && icon.length > 3)
        (name ?: "?").replace(Regex("^\\d+\\s*[.)\\-:]?\\s*"), "").ifBlank { name ?: "?" }.take(1).uppercase()
    else icon

private fun dur(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return when { h > 0 -> "${h}h ${m}m ${sec}s"; m > 0 -> "${m}m ${sec}s"; else -> "${sec}s" }
}
private fun shortDur(ms: Long): String {
    val m = (ms / 60_000).coerceAtLeast(0)
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}
private fun timer(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
}
private fun clock(ms: Long, is24: Boolean): String =
    DateTimeFormatter.ofPattern(if (is24) "HH:mm:ss" else "h:mm:ss a").format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
private fun LocalDate.startMs(): Long = atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

@Composable
fun TimeTrackerScreen(app: AppData, onBack: () -> Unit, onOpenAutoTimers: () -> Unit = {}) {
    val ctx = LocalContext.current
    val cache by SimpleTimeTracker.cache.collectAsStateWithLifecycle()
    val status by SimpleTimeTracker.status.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var dayEpoch by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }

    LaunchedEffect(Unit) { SimpleTimeTracker.syncSoon() }

    Column(Modifier.fillMaxSize().background(Pal.c.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground) }
            Column(Modifier.weight(1f)) {
                Text("Time Tracker", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Pal.c.foreground)
                Text(
                    when (status) {
                        SttStatus.SYNCING -> "Syncing with Simple Time Tracker…"
                        else -> if (cache.lastSync > 0) "Simple Time Tracker · synced " +
                            DateTimeFormatter.ofPattern("d MMM, HH:mm").format(Instant.ofEpochMilli(cache.lastSync).atZone(ZoneId.systemDefault()))
                        else "Simple Time Tracker"
                    },
                    fontSize = 12.sp, color = Pal.c.mutedForeground,
                )
            }
            IconButton(onClick = onOpenAutoTimers) { Icon(Icons.Filled.Tune, "Automatic timers", tint = Pal.c.foreground) }
            IconButton(onClick = { SimpleTimeTracker.syncSoon(7) }) { Icon(Icons.Filled.Refresh, "Sync now", tint = Pal.c.foreground) }
            IconButton(onClick = { SimpleTimeTracker.openApp(ctx) }) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open Simple Time Tracker", tint = Pal.c.foreground)
            }
        }

        StatusBanner(status)

        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Timeline", "Activity List", "Stats").forEachIndexed { i, label ->
                val sel = i == tab
                Text(
                    label,
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (sel) Pal.c.primary else Pal.c.muted)
                        .clickable { tab = i }.padding(vertical = 8.dp),
                    color = if (sel) Color.White else Pal.c.foreground,
                    textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                )
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> TimelineTab(cache, app, dayEpoch, onOpenTimers = { tab = 1 }) { dayEpoch = it }
                1 -> TimersTab(cache)
                else -> StatsTab(cache)
            }
        }
    }
}

@Composable
private fun StatusBanner(status: SttStatus) {
    val text = when (status) {
        SttStatus.NOT_INSTALLED -> "Simple Time Tracker is not installed. Install it from the Play Store (version 1.61 or newer)."
        SttStatus.NO_ANSWER ->
            "Simple Time Tracker did not answer. Open it → Settings → Automated tracking → turn on \"Answer queries\", " +
                "then tap ⟳. On Huawei, also allow it to auto-launch (Settings → Apps → App launch)."
        else -> return
    }
    Text(
        text,
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(RoundedCornerShape(10.dp))
            .background(Pal.c.destructive.copy(alpha = .12f)).padding(12.dp),
        color = Pal.c.foreground, fontSize = 13.sp,
    )
}

/* ---------------- Timers ---------------- */

@Composable
private fun TimersTab(cache: SttCache) {
    val now by rememberNow()
    val todayTotals = totals(cache.days[LocalDate.now().toString()].orEmpty())
    val byId = cache.activities.associateBy { it.id }

    LazyVerticalGrid(
        columns = GridCells.Fixed(1),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (cache.running.size > 1) item {
            OutlinedButton(onClick = { SimpleTimeTracker.stopAll() }) { Text("Stop all (${cache.running.size} running)", color = Pal.c.foreground) }
        }
        if (cache.activities.isEmpty()) item {
            Text(
                "No activities yet. They appear here after the first sync with Simple Time Tracker.",
                Modifier.padding(16.dp), color = Pal.c.mutedForeground,
            )
        }
        // One full-width coloured bar per activity, like Simple Time Tracker. Tap = start / stop.
        items(cache.activities, key = { it.id }) { a ->
            val run = cache.running.firstOrNull { it.id == a.id }
            SttActivityRow(a, selected = run != null, onClick = { SimpleTimeTracker.tap(a) }) {
                if (run != null) {
                    Text(timer(now - run.startedAt), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Filled.Stop, "Stop", tint = Color.White)
                } else {
                    val g = SimpleTimeTracker.sttGoalMinutes(a.id, cache)
                    val t = todayTotals[a.id] ?: 0L
                    if (g != null) Column(horizontalAlignment = Alignment.End) {
                        Text(shortDur(t), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("goal ${fmtMinutes(g)} · ${((t * 100) / (g * 60_000L)).toInt()}%", color = Color.White.copy(alpha = .85f), fontSize = 12.sp)
                    } else if (t > 0) Text(shortDur(t), color = Color.White.copy(alpha = .85f), fontSize = 13.sp)
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Pal.c.muted)
                    .clickable { SimpleTimeTracker.setSwitchMode(!cache.switchMode) }.padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Switch mode", color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (cache.switchMode) "Tap an activity to switch to it (the running one stops)"
                        else "Tap an activity to run it alongside the others",
                        color = Pal.c.mutedForeground, fontSize = 12.sp,
                    )
                }
                Switch(checked = cache.switchMode, onCheckedChange = { SimpleTimeTracker.setSwitchMode(it) })
            }
        }
        item {
            val ctx = LocalContext.current
            val missing = remember(cache.activities, cache.linkedTasks) { SimpleTimeTracker.dailyTasksMissingInStt() }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Pal.c.muted)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().clickable { SimpleTimeTracker.setSyncDailyTasks(!cache.syncDailyTasks) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Sync Daily Tasks", color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Pairs Daily Tasks with activities of the same name. Add them from the suggestions in Daily Tasks.",
                            color = Pal.c.mutedForeground, fontSize = 12.sp,
                        )
                    }
                    Switch(checked = cache.syncDailyTasks, onCheckedChange = { SimpleTimeTracker.setSyncDailyTasks(it) })
                }
                if (cache.syncDailyTasks) {
                    Text("Tick the Daily Task when tracked for at least", color = Pal.c.foreground, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 5, 15, 30, 0).forEach { m ->
                            val sel = cache.autoCompleteMinutes == m
                            Text(
                                if (m == 0) "Off" else "${m}m",
                                Modifier.clip(RoundedCornerShape(50))
                                    .background(if (sel) Pal.c.primary else Pal.c.card)
                                    .clickable { SimpleTimeTracker.setAutoCompleteMinutes(m) }
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                color = if (sel) Color.White else Pal.c.foreground, fontSize = 13.sp,
                            )
                        }
                    }
                }
                var showMissing by remember { mutableStateOf(false) }
                if (cache.syncDailyTasks && missing.isNotEmpty() && cache.activities.isNotEmpty()) TextButton(onClick = { showMissing = !showMissing }) {
                    Text(
                        "${missing.size} Daily Task${if (missing.size == 1) " has" else "s have"} no activity in Simple Time Tracker " +
                            if (showMissing) "▲" else "▼",
                        color = Pal.c.mutedForeground, fontSize = 12.sp,
                    )
                }
                if (showMissing && cache.syncDailyTasks && missing.isNotEmpty() && cache.activities.isNotEmpty()) {
                    Text(
                        missing.joinToString(", ") +
                            ". Simple Time Tracker doesn't let other apps create activities — add them there with the same name and they will pair automatically.",
                        color = Pal.c.mutedForeground, fontSize = 12.sp, modifier = Modifier.padding(vertical = 4.dp),
                    )
                    TextButton(onClick = { SimpleTimeTracker.openApp(ctx) }) { Text("Open Simple Time Tracker") }
                }
            }
        }
        item {
            val ctx = LocalContext.current
            var liveOn by remember { mutableStateOf(com.progresspal.app.LiveService.enabled(ctx)) }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Pal.c.muted)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("📡 Live widgets", color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "Widgets update every minute and the moment a timer starts or stops in Simple Time Tracker " +
                            "(turn on its Settings → Automated tracking → Send events). Shows a quiet notification.",
                        color = Pal.c.mutedForeground, fontSize = 12.sp,
                    )
                }
                Switch(checked = liveOn, onCheckedChange = { liveOn = it; com.progresspal.app.LiveService.setEnabled(ctx, it) })
            }
        }
        item {
            val ctx = LocalContext.current
            var azanOn by remember { mutableStateOf(com.progresspal.app.AzanScheduler.enabled(ctx)) }
            val next = remember(azanOn, cache) { com.progresspal.app.AzanScheduler.nextFajr() }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Pal.c.muted)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("🕌 Azan at Fajr", color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        if (azanOn) "Next: " + DateTimeFormatter.ofPattern("EEE d MMM, h:mm a").format(next) +
                            " · stops when you start Fajr" else "Off",
                        color = Pal.c.mutedForeground, fontSize = 12.sp,
                    )
                }
                Switch(checked = azanOn, onCheckedChange = { azanOn = it; com.progresspal.app.AzanScheduler.setEnabled(ctx, it) })
            }
        }
        item {
            val ctx = LocalContext.current
            var wakeOn by remember { mutableStateOf(com.progresspal.app.SleepAlarm.enabled(ctx)) }
            val next = remember(wakeOn, cache) { com.progresspal.app.SleepAlarm.nextWake() }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Pal.c.muted)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("⏰ Wake-up alarm after Sleep", color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        when {
                            !wakeOn -> "Off"
                            next == null -> "Plan a Sleep block (title or activity \"Sleep\") on the timeline to set it"
                            else -> "Next: " + DateTimeFormatter.ofPattern("EEE d MMM, h:mm a").format(next) + " · when your planned Sleep ends"
                        },
                        color = Pal.c.mutedForeground, fontSize = 12.sp,
                    )
                }
                Switch(checked = wakeOn, onCheckedChange = { wakeOn = it; com.progresspal.app.SleepAlarm.setEnabled(ctx, it) })
            }
        }
        item {
            val ctx = LocalContext.current
            val pick = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
            ) { uri -> if (uri != null) SimpleTimeTracker.setBackupFile(ctx, uri) }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Pal.c.muted)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text("Goals from Simple Time Tracker", color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                if (cache.backupUri != null) {
                    Text(
                        "${cache.sttGoals.size} daily goal${if (cache.sttGoals.size == 1) "" else "s"} synced" +
                            (if (cache.goalsReadAt > 0) " · " + DateTimeFormatter.ofPattern("d MMM, HH:mm").format(Instant.ofEpochMilli(cache.goalsReadAt).atZone(ZoneId.systemDefault())) else "") +
                            ". Daily Tasks use these goals; change them in Simple Time Tracker.",
                        color = Pal.c.mutedForeground, fontSize = 12.sp,
                    )
                    Row {
                        TextButton(onClick = { pick.launch(arrayOf("*/*")) }) { Text("Choose another file") }
                        TextButton(onClick = { SimpleTimeTracker.forgetBackupFile() }) { Text("Stop", color = Pal.c.destructive) }
                    }
                } else {
                    Text(
                        "Simple Time Tracker shares its goals only through its backup file. In Simple Time Tracker open " +
                            "Settings → Backup → Automatic backup, turn it on and choose a folder. Then tap below and pick " +
                            "\"stt_automatic.backup\" in that folder. Progress Pal refreshes and reads it on every sync.",
                        color = Pal.c.mutedForeground, fontSize = 12.sp,
                    )
                    TextButton(onClick = { pick.launch(arrayOf("*/*")) }) { Text("Choose backup file") }
                }
            }
        }
    }
}

private fun totals(records: List<SttRecord>): Map<Long, Long> =
    records.groupBy { it.activityId ?: -1 }.mapValues { (_, l) -> l.sumOf { it.endedAt - it.startedAt } }

/* ---------------- Timeline ---------------- */

private data class Block(val start: Long, val end: Long, val name: String, val icon: String, val color: Color, val live: Boolean, val activityId: Long? = null, val recordId: Long? = null)
private class Placed(val b: Block, val lane: Int) { var lanes = 1 }

@Composable
private fun TimelineTab(cache: SttCache, app: AppData, dayEpoch: Long, onOpenTimers: () -> Unit, onDay: (Long) -> Unit) {
    val ctx = LocalContext.current
    val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
    val now by rememberNow()
    val day = LocalDate.ofEpochDay(dayEpoch)
    val from = day.startMs(); val to = day.plusDays(1).startMs()
    LaunchedEffect(dayEpoch) { if (cache.days[day.toString()] == null) SimpleTimeTracker.syncDay(day) }

    val byId = cache.activities.associateBy { it.id }
    val blocks = buildList {
        cache.days[day.toString()].orEmpty().forEach { r ->
            val a = r.activityId?.let { byId[it] }
            add(Block(maxOf(r.startedAt, from), minOf(r.endedAt, to), a?.name ?: r.activityName ?: "?",
                iconText(a?.icon ?: r.activityIcon, a?.name ?: r.activityName), (a?.color ?: r.activityColor ?: 0xFF888888).asColor(), false, r.activityId, r.id))
        }
        cache.running.forEach { r ->
            val a = byId[r.id] ?: return@forEach
            if (r.startedAt < to && now > from) add(Block(maxOf(r.startedAt, from), minOf(now, to), a.name, iconText(a.icon, a.name), a.color.asColor(), true, a.id))
        }
    }
    val tracked = blocks.sumOf { it.end - it.start }
    val planner by Planner.data.collectAsStateWithLifecycle()
    val planOn = planner.enabled
    val plans = occurrencesOn(planner, day)
    val states = plans.associate { it.id to planState(it, cache, now) }
    val donePlans = plans.filter { states[it.id]?.first == PlanState.DONE }
    var editing by remember { mutableStateOf<Pair<PlanItem, Boolean>?>(null) }
    var deleting by remember { mutableStateOf<Any?>(null) }
    var converting by remember { mutableStateOf<Block?>(null) }
    var finishedTap by remember { mutableStateOf<Block?>(null) }
    var compare by rememberSaveable { mutableStateOf(false) }

    val items = blocks.map { b ->
        // An actual block that fulfils a plan gets a ✓.
        val fulfils = planOn && donePlans.any { p -> p.activityId != null && p.activityId == b.activityId && b.end > p.start && b.start < p.end }
        TLItem(
            key = b, start = b.start, end = b.end, color = b.color,
            title = "${b.icon} ${b.name}",
            right = (if (b.live) "▶ " else "") + dur(b.end - b.start),
            sub = clock(b.start, is24) + " - " + if (b.live) "now" else clock(b.end, is24),
            live = b.live, column = 0, badge = if (fulfils) "✓" else "",
        )
    } + if (!planOn) emptyList() else plans.map { p ->
        val (st, share) = states[p.id] ?: (PlanState.UPCOMING to 0f)
        val c = (p.color ?: 0xFF5B8DEF).asColor()
        TLItem(
            key = p, start = maxOf(p.start, from), end = minOf(p.end, to), color = c,
            title = p.title,
            right = when (st) {
                PlanState.DONE -> "Done"
                PlanState.MISSED -> "${(share * 100).toInt()}%"
                PlanState.ACTIVE -> "${(share * 100).toInt()}%"
                PlanState.UPCOMING -> fmtMinutes(((p.end - p.start) / 60_000).toInt())
            },
            sub = clock(p.start, is24).substringBeforeLast(":") + " - " + clock(p.end, is24).substringBeforeLast(":") +
                listOfNotNull(p.note.takeIf { it.isNotBlank() }?.let { "📝 $it" }, p.subtitle).let { if (it.isEmpty()) "" else "\n" + it.joinToString(" · ") },
            column = 1,
            alpha = when (st) { PlanState.MISSED -> 0.35f; PlanState.UPCOMING -> 0.9f; else -> 1f },
            badge = when (st) { PlanState.DONE -> "✓"; PlanState.MISSED -> "✗"; else -> "" },
            outlined = st == PlanState.UPCOMING || st == PlanState.ACTIVE,
        )
    }

    /** New plan: opens the Activity List; From = end of the latest plan still ahead, else now. */
    fun newPlan() {
        val nowMin = (now / 60_000L) * 60_000L
        val lastEnd = plans.maxOfOrNull { it.end }
        val isToday = day == LocalDate.now()
        val base = when {
            lastEnd != null && (!isToday || lastEnd > nowMin) -> lastEnd
            isToday -> nowMin
            else -> day.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        editing = PlanItem(start = base, end = base + 30 * 60_000L, title = "") to true
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tracked ${shortDur(tracked)}", fontSize = 12.sp, color = Pal.c.mutedForeground)
                if (planOn) {
                    val done = states.values.count { it.first == PlanState.DONE }
                    val missed = states.values.count { it.first == PlanState.MISSED }
                    val left = plans.size - done - missed
                    Text(
                        if (plans.isEmpty()) "Tap a running block to switch it · tap the Planner column to plan · hold to delete" else "Plan: $done ✓ · $missed ✗ · $left to go",
                        fontSize = 12.sp, color = Pal.c.mutedForeground,
                    )
                }
            }
            TextButton(onClick = { compare = !compare }) {
                Text(if (compare) "✕ Compare" else "⇄ Compare", color = if (compare) Color(0xFFFF7043) else Pal.c.primary)
            }
            if (planOn && !compare) TextButton(onClick = { newPlan() }) { Text("+ Plan", color = Pal.c.primary) }
            Text("Planner", fontSize = 12.sp, color = Pal.c.mutedForeground)
            Switch(checked = planOn, onCheckedChange = { Planner.setEnabled(it) }, modifier = Modifier.padding(start = 4.dp))
        }
        if (compare) Box(Modifier.weight(1f).fillMaxWidth()) { CompareDays(cache, day, is24, now, onDay) }
        else Box(Modifier.weight(1f).fillMaxWidth()) {
            ZoomTimeline(
                from = from, items = items,
                nowMs = if (now in from until to) now else null,
                is24 = is24,
                lineColor = Pal.c.mutedForeground,
                labelColor = Pal.c.mutedForeground,
                onItem = { item ->
                    val plan = item.key as? PlanItem
                    val blk = item.key as? Block
                    when {
                        plan != null -> editing = plan to false
                        // Running block → switch it to another activity, keeping its start time.
                        blk != null && blk.live -> converting = blk
                        else -> finishedTap = blk
                    }
                },
                onItemLongPress = { item -> deleting = item.key },
                onItemDoubleTap = { item ->
                    val plan = item.key as? PlanItem
                    if (plan != null) {
                        val act = cache.activities.firstOrNull { it.id == plan.activityId }
                            ?: cache.activities.firstOrNull { it.name.equals(plan.title, true) }
                        if (act == null) toast(ctx, "Link this plan to an activity first (tap it → \"Counts as done when I track\")")
                        else if (SimpleTimeTracker.isRunning(act.id)) toast(ctx, "${act.name} is already running")
                        else { SimpleTimeTracker.start(act, plan.note.ifBlank { if (plan.kind == "ppt") plan.title else "" }); toast(ctx, "Started ${act.name}") }
                    }
                },
                onSwipeDay = { d -> onDay(dayEpoch + d) },
                columns = if (planOn) listOf("Actual", "Planner") else emptyList(),
                onEmptyTap = if (planOn) ({ col, _ -> if (col == 1) newPlan() }) else null,
                stateKey = "time_tracker", // keep zoom and position between visits
            )
        }
        // Day strip
        val today = LocalDate.now()
        Row(
            Modifier.fillMaxWidth().background(Pal.c.card).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            (-2..2).forEach { i ->
                val d = day.plusDays(i.toLong())
                val sel = i == 0
                val future = false
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (sel) Pal.c.muted else Color.Transparent)
                        .clickable(enabled = !future) { onDay(d.toEpochDay()) }.padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val col = when { future -> Pal.c.mutedForeground.copy(alpha = .4f); d == today -> Pal.c.primary; else -> Pal.c.foreground }
                    Text(if (sel) DateTimeFormatter.ofPattern("MMM").format(d) else " ", fontSize = 10.sp, color = Pal.c.mutedForeground)
                    Text(DateTimeFormatter.ofPattern("EEE").format(d), fontSize = 13.sp, color = col)
                    Text(d.dayOfMonth.toString(), fontSize = if (sel) 20.sp else 16.sp, fontWeight = FontWeight.Bold, color = col)
                }
            }
        }
    }
    editing?.let { (p, isNew) -> PlanEditor(p, isNew, app, cache) { editing = null } }
    deleting?.let { key -> DeleteDialog(key, is24, cache) { deleting = null } }
    converting?.let { b ->
        val ctx2 = LocalContext.current
        ActivityPicker(
            activities = cache.activities,
            selectedId = b.activityId,
            title = "Switch ${b.name} to…",
            onPick = { to ->
                val fromId = b.activityId
                if (fromId == null || !SimpleTimeTracker.convertRunning(fromId, to)) toast(ctx2, "${to.name} is already running")
                else toast(ctx2, "Switched to ${to.name}")
                converting = null
            },
            onDismiss = { converting = null },
        )
    }
    finishedTap?.let { b ->
        val ctx3 = LocalContext.current
        AlertDialog(
            onDismissRequest = { finishedTap = null },
            containerColor = Pal.c.card,
            title = { Text(b.name, color = Pal.c.foreground) },
            text = {
                Text(
                    (if (plansFor(b).isNotEmpty()) "Finished before the planned time? Tap ✓ Done and the plan counts as 100% done.\n\n" else "") +
                        "Only a running activity can be switched from here. Simple Time Tracker doesn't let other apps " +
                        "change a finished record, so open it there to change this one.",
                    color = Pal.c.foreground, fontSize = 14.sp,
                )
            },
            confirmButton = {
                if (plansFor(b).isNotEmpty()) TextButton(onClick = { markBlockDone(ctx3, b, cache); finishedTap = null }) {
                    Text("✓ Done (plan complete)", color = Pal.c.primary)
                } else TextButton(onClick = { SimpleTimeTracker.openApp(ctx3); finishedTap = null }) { Text("Open Simple Time Tracker") }
            },
            dismissButton = {
                Row {
                    if (plansFor(b).isNotEmpty()) TextButton(onClick = { SimpleTimeTracker.openApp(ctx3); finishedTap = null }) { Text("Open STT") }
                    TextButton(onClick = { finishedTap = null; onOpenTimers() }) { Text("Activity List") }
                    TextButton(onClick = { finishedTap = null }) { Text("Close") }
                }
            },
        )
    }
}

/** Plans that an actual block belongs to: same activity, overlapping it (else the next one still open that day). */
private fun plansFor(b: Block): List<PlanItem> {
    if (b.activityId == null) return emptyList()
    val date = Instant.ofEpochMilli(b.start).atZone(ZoneId.systemDefault()).toLocalDate()
    val same = occurrencesOn(Planner.data.value, date).filter { it.activityId == b.activityId || it.title.equals(b.name, true) }
    val overlap = same.filter { it.end > b.start && it.start < b.end }
    return overlap.ifEmpty { same.filter { it.end > System.currentTimeMillis() }.take(1) }
}

/** Marks the block's plans done (full planned time counts); stops the timer if it is still running. */
private fun markBlockDone(ctx: android.content.Context, b: Block, cache: SttCache) {
    val plans = plansFor(b)
    plans.forEach { Planner.markDone(it.id, Instant.ofEpochMilli(it.start).atZone(ZoneId.systemDefault()).toLocalDate()) }
    if (plans.isNotEmpty()) com.progresspal.app.ui.components.Sounds.done(ctx)
    if (b.live) cache.activities.firstOrNull { it.id == b.activityId }?.let { SimpleTimeTracker.toggle(it) }
    toast(ctx, if (plans.isEmpty()) "No plan for ${b.name} to complete" else "✓ ${b.name} done — counts as 100% of the plan")
}

/** Long-press menu: delete a plan, or hide / stop an actual block. */
@Composable
private fun DeleteDialog(key: Any, is24: Boolean, cache: SttCache, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val hm: (Long) -> String = { clock(it, is24).substringBeforeLast(":") }
    when (key) {
        is PlanItem -> AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = Pal.c.card,
            title = { Text("${key.title}", color = Pal.c.foreground) },
            text = {
                Text(
                    "\"${key.title}\" · ${hm(key.start)} – ${hm(key.end)}" +
                        if (key.repeat != "NONE") "\nThis plan repeats." else "",
                    color = Pal.c.foreground,
                )
            },
            confirmButton = {
                if (key.repeat != "NONE") Row {
                    TextButton(onClick = {
                        Planner.skipDay(key.id, Instant.ofEpochMilli(key.start).atZone(ZoneId.systemDefault()).toLocalDate())
                        toast(ctx, "Removed for this day"); onDismiss()
                    }) { Text("This day", color = Pal.c.destructive) }
                    TextButton(onClick = { Planner.delete(key.id); toast(ctx, "Plan deleted"); onDismiss() }) {
                        Text("All days", color = Pal.c.destructive)
                    }
                } else TextButton(onClick = { Planner.delete(key.id); toast(ctx, "Plan deleted"); onDismiss() }) {
                    Text("Delete", color = Pal.c.destructive)
                }
            },
            dismissButton = {
                Row {
                    // Finished before the planned time → count the plan as 100% done (or undo that).
                    val day = Instant.ofEpochMilli(key.start).atZone(ZoneId.systemDefault()).toLocalDate()
                    val isDone = day.toString() in key.doneOn
                    TextButton(onClick = {
                        Planner.markDone(key.id, day, !isDone)
                        if (!isDone) com.progresspal.app.ui.components.Sounds.done(ctx)
                        toast(ctx, if (isDone) "Done removed" else "✓ ${key.title} done — counts as 100%")
                        onDismiss()
                    }) { Text(if (isDone) "Undo done" else "✓ Done", color = Pal.c.primary) }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            },
        )
        is Block -> AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = Pal.c.card,
            title = { Text(if (key.live) "Stop ${key.name}?" else "Delete ${key.name}?", color = Pal.c.foreground) },
            text = {
                Text(
                    if (key.live) "This activity is running in Simple Time Tracker. Stop it now?"
                    else "${hm(key.start)} – ${hm(key.end)}\n\n" +
                        "Simple Time Tracker does not let other apps delete its records. " +
                        "\"Remove here\" hides it in Progress Pal (timeline, stats and plans). " +
                        "To delete it for good, open Simple Time Tracker and delete it there.",
                    color = Pal.c.foreground, fontSize = 14.sp,
                )
            },
            confirmButton = {
                if (key.live) TextButton(onClick = {
                    cache.activities.firstOrNull { it.id == key.activityId }?.let { SimpleTimeTracker.toggle(it) }
                    onDismiss()
                }) { Text("Stop", color = Pal.c.destructive) }
                else TextButton(onClick = {
                    key.recordId?.let { SimpleTimeTracker.hideRecord(it) }
                    toast(ctx, "Removed from Progress Pal")
                    onDismiss()
                }) { Text("Remove here", color = Pal.c.destructive) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { markBlockDone(ctx, key, cache); onDismiss() }) {
                        Text("✓ Done", color = Pal.c.primary)
                    }
                    if (!key.live) TextButton(onClick = { SimpleTimeTracker.openApp(ctx); onDismiss() }) { Text("Open STT") }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            },
        )
        else -> {}
    }
}

private fun lanes(blocks: List<Block>): List<Placed> {
    val out = mutableListOf<Placed>(); val cluster = mutableListOf<Placed>(); val ends = mutableListOf<Long>()
    var clusterEnd = Long.MIN_VALUE
    fun close() { val n = ends.size.coerceAtLeast(1); cluster.forEach { it.lanes = n }; out += cluster; cluster.clear(); ends.clear() }
    blocks.sortedBy { it.start }.forEach { b ->
        if (b.start >= clusterEnd && cluster.isNotEmpty()) close()
        var lane = ends.indexOfFirst { it <= b.start }
        if (lane < 0) { lane = ends.size; ends += b.end } else ends[lane] = b.end
        cluster += Placed(b, lane)
        clusterEnd = if (cluster.size == 1) b.end else maxOf(clusterEnd, b.end)
    }
    if (cluster.isNotEmpty()) close()
    return out
}

/* ---------------- Stats ---------------- */

@Composable
private fun StatsTab(cache: SttCache) {
    var range by rememberSaveable { mutableIntStateOf(0) } // 0 today, 1 week, 2 month, 3 all synced
    val today = LocalDate.now()
    val firstDay = when (range) { 0 -> today; 1 -> today.minusDays(6); 2 -> today.minusDays(29); else -> LocalDate.MIN }
    val records = cache.days.filterKeys { runCatching { !LocalDate.parse(it).isBefore(firstDay) }.getOrDefault(false) }.values.flatten()
    val byId = cache.activities.associateBy { it.id }
    val rows = records.groupBy { it.activityId ?: -1 }
        .map { (id, l) -> Triple(byId[id], l.first(), l.sumOf { it.endedAt - it.startedAt }) }
        .sortedByDescending { it.third }
    val total = rows.sumOf { it.third }.coerceAtLeast(1)
    val daysCount = cache.days.keys.count { runCatching { !LocalDate.parse(it).isBefore(firstDay) }.getOrDefault(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Today", "7 days", "30 days", "All synced").forEachIndexed { i, l ->
                Text(
                    l, Modifier.clip(RoundedCornerShape(50)).background(if (i == range) Pal.c.primary.copy(alpha = .2f) else Pal.c.muted)
                        .clickable { range = i }.padding(horizontal = 12.dp, vertical = 6.dp),
                    color = Pal.c.foreground, fontSize = 13.sp,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Total ${shortDur(rows.sumOf { it.third })} · $daysCount day(s) synced", color = Pal.c.mutedForeground, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        if (rows.isEmpty()) Text("Nothing synced for this period yet.", color = Pal.c.mutedForeground, modifier = Modifier.padding(vertical = 24.dp))
        rows.forEach { (a, sample, ms) ->
            val color = (a?.color ?: sample.activityColor ?: 0xFF888888).asColor()
            val name = a?.name ?: sample.activityName ?: "?"
            val frac = ms.toFloat() / total
            Column(Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).background(color.copy(alpha = .25f), CircleShape), contentAlignment = Alignment.Center) {
                        Text(iconText(a?.icon ?: sample.activityIcon, name), fontSize = 16.sp, color = Pal.c.foreground)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(name, Modifier.weight(1f), color = Pal.c.foreground, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(shortDur(ms), color = Pal.c.foreground, fontWeight = FontWeight.SemiBold)
                    Text("  ${(frac * 100).toInt()}%", color = Pal.c.mutedForeground, fontSize = 12.sp)
                }
                Box(Modifier.padding(start = 42.dp, top = 4.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Pal.c.muted)) {
                    Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).height(6.dp).background(color))
                }
            }
        }
    }
}

/** One-line summary for the Home card. */
fun timeTrackerSubtitle(cache: SttCache): String {
    val names = cache.activities.associate { it.id to it.name }
    val running = cache.running.mapNotNull { names[it.id] }
    return when {
        running.isNotEmpty() -> "Running: " + running.joinToString(", ")
        cache.activities.isNotEmpty() -> "Today: " + shortDur(cache.days[LocalDate.now().toString()].orEmpty().sumOf { it.endedAt - it.startedAt })
        else -> "Synced with Simple Time Tracker"
    }
}


/**
 * Comparison of days: every recorded day of the same weekday (all Tuesdays, all Fridays …) side by
 * side on one zoomable 24-hour timeline. Swipe sideways for older / newer ones.
 */
@Composable
private fun CompareDays(cache: SttCache, day: LocalDate, is24: Boolean, now: Long, onDay: (Long) -> Unit) {
    val ctx = LocalContext.current
    val today = LocalDate.now()
    var perPage by rememberSaveable { mutableIntStateOf(4) } // 0 = all
    var page by rememberSaveable(day.dayOfWeek) { mutableIntStateOf(0) } // 0 = newest
    // How far back to look: to the oldest synced day, at least 12 weeks; grows when you swipe past the end.
    val oldest = remember(cache.days.keys) { cache.days.keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.minOrNull() }
    var extraWeeks by rememberSaveable(day.dayOfWeek) { mutableIntStateOf(0) }
    val baseWeeks = oldest?.let { ((day.toEpochDay() - it.toEpochDay()) / 7 + 1).toInt() } ?: 1
    val weeks = maxOf(baseWeeks, 12) + extraWeeks
    val latest = generateSequence(minOf(day, today)) { it.minusDays(1) }.first { it.dayOfWeek == day.dayOfWeek }
    val all = (0 until weeks).map { latest.minusWeeks(it.toLong()) } // newest first
    val size = if (perPage == 0) all.size else perPage
    val pages = ((all.size + size - 1) / size).coerceAtLeast(1)
    val pg = page.coerceIn(0, pages - 1)
    val shown = all.drop(pg * size).take(size).reversed() // oldest on the left
    LaunchedEffect(shown) { shown.forEach { d -> if (cache.days[d.toString()] == null) SimpleTimeTracker.syncDay(d) } }

    val base = day.startMs()
    val byId = cache.activities.associateBy { it.id }
    val items = mutableListOf<TLItem>()
    val titles = shown.mapIndexed { col, d ->
        val f = d.startMs(); val t = d.plusDays(1).startMs(); val shift = base - f
        var total = 0L
        cache.days[d.toString()].orEmpty().forEach { r ->
            val a = r.activityId?.let { byId[it] }
            val s0 = maxOf(r.startedAt, f); val e0 = minOf(r.endedAt, t)
            if (e0 <= s0) return@forEach
            total += e0 - s0
            val name = a?.name ?: r.activityName ?: "?"
            items += TLItem(
                key = Triple(d, name, e0 - s0), start = s0 + shift, end = e0 + shift,
                color = (a?.color ?: r.activityColor ?: 0xFF888888).asColor(),
                title = "${iconText(a?.icon ?: r.activityIcon, name)} $name", right = shortDur(e0 - s0),
                sub = clock(s0, is24) + " - " + clock(e0, is24), column = col,
            )
        }
        if (d == today) cache.running.forEach { r ->
            val a = byId[r.id] ?: return@forEach
            val s0 = maxOf(r.startedAt, f); val e0 = minOf(now, t)
            if (e0 <= s0) return@forEach
            total += e0 - s0
            items += TLItem(
                key = Triple(d, a.name, e0 - s0), start = s0 + shift, end = e0 + shift, color = a.color.asColor(),
                title = "${iconText(a.icon, a.name)} ${a.name}", right = "▶ " + shortDur(e0 - s0),
                sub = clock(s0, is24) + " - now", live = true, column = col,
            )
        }
        val label = if (shown.size > 5) DateTimeFormatter.ofPattern("d/M").format(d) else DateTimeFormatter.ofPattern("d MMM").format(d)
        if (cache.days[d.toString()] == null && d != today) "$label …" else if (shown.size > 5) label else "$label · ${shortDur(total)}"
    }

    Column(Modifier.fillMaxSize()) {
        // Weekday chips (Sat → Fri) and how many days side by side.
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(java.time.DayOfWeek.SATURDAY, java.time.DayOfWeek.SUNDAY, java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.TUESDAY,
                java.time.DayOfWeek.WEDNESDAY, java.time.DayOfWeek.THURSDAY, java.time.DayOfWeek.FRIDAY).forEach { wd ->
                val sel = wd == day.dayOfWeek
                Text(
                    wd.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.US),
                    Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (sel) Pal.c.primary else Pal.c.muted)
                        .clickable {
                            val d = generateSequence(today) { it.minusDays(1) }.first { it.dayOfWeek == wd }
                            onDay(d.toEpochDay())
                        }.padding(vertical = 6.dp),
                    color = if (sel) Color.White else Pal.c.foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "All ${day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.US)}s · ${shown.firstOrNull()?.let { DateTimeFormatter.ofPattern("d MMM yy").format(it) }} – ${shown.lastOrNull()?.let { DateTimeFormatter.ofPattern("d MMM yy").format(it) }}" +
                    if (pages > 1) " · swipe for ${if (pg < pages - 1) "older" else "newer"}" else "",
                Modifier.weight(1f), fontSize = 11.sp, color = Pal.c.mutedForeground, maxLines = 1,
            )
            listOf(3, 4, 7, 0).forEach { n ->
                Text(
                    if (n == 0) "All" else "$n",
                    Modifier.padding(start = 4.dp).clip(RoundedCornerShape(50)).background(if (perPage == n) Pal.c.primary.copy(alpha = .25f) else Color.Transparent)
                        .clickable { perPage = n; page = 0 }.padding(horizontal = 8.dp, vertical = 3.dp),
                    fontSize = 12.sp, color = Pal.c.foreground, fontWeight = if (perPage == n) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            ZoomTimeline(
                from = base, items = items,
                nowMs = null, is24 = is24,
                lineColor = Pal.c.mutedForeground, labelColor = Pal.c.mutedForeground,
                onItem = { item ->
                    @Suppress("UNCHECKED_CAST") val k = item.key as? Triple<LocalDate, String, Long>
                    if (k != null) toast(ctx, "${DateTimeFormatter.ofPattern("EEE d MMM yyyy").format(k.first)} · ${k.second} · ${dur(k.third)}")
                },
                // Swipe right = older days, swipe left = newer days.
                onSwipeDay = { d ->
                    if (d < 0) { if (pg >= pages - 1) extraWeeks += size; page = pg + 1 }
                    else if (pg > 0) page = pg - 1
                },
                columns = titles,
                stateKey = "time_tracker_compare",
            )
        }
    }
}

package com.progresspal.app.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.ScreenData
import com.progresspal.app.data.ScreenDay
import com.progresspal.app.data.ScreenTime
import com.progresspal.app.ui.theme.Pal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val SAccent = Color(0xFF7C4DFF)
private val SProd = Color(0xFF26A69A)
private val SNeutral = Color(0xFF90A4AE)
private val SDistract = Color(0xFFEF5350)
private val SNight = Color(0xFF5C6BC0)

private fun catColor(c: Int) = when (c) { 1 -> SProd; -1 -> SDistract; else -> SNeutral }
private fun catName(c: Int) = when (c) { 1 -> "Productive"; -1 -> "Distracting"; else -> "Neutral" }
private fun dur(s: Int) = ScreenTime.dur(s)

private fun short(s: Float): String = when {
    s >= 3600 -> "%.1fh".format(s / 3600)
    s >= 60 -> "${(s / 60).toInt()}m"
    else -> "0"
}

/** App icons, loaded once per app. */
private val iconCache = HashMap<String, ImageBitmap?>()

@Composable
private fun AppIcon(pkg: String, size: Int = 36) {
    val ctx = LocalContext.current
    var img by remember(pkg) { mutableStateOf(iconCache[pkg]) }
    LaunchedEffect(pkg) {
        if (!iconCache.containsKey(pkg)) {
            img = withContext(Dispatchers.IO) {
                runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
            }
            iconCache[pkg] = img
        }
    }
    val i = img
    if (i != null) Image(i, null, Modifier.size(size.dp).clip(RoundedCornerShape(9.dp)))
    else Box(Modifier.size(size.dp).clip(RoundedCornerShape(9.dp)).background(SAccent.copy(alpha = .2f)), contentAlignment = Alignment.Center) {
        Text(ScreenTime.label(pkg).take(1), color = SAccent, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ScreenTimeScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val d by ScreenTime.data.collectAsStateWithLifecycle()
    var access by remember { mutableStateOf(ScreenTime.hasAccess(ctx)) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<String?>(null) }

    LifecycleResumeEffect(Unit) {
        access = ScreenTime.hasAccess(ctx)
        onPauseOrDispose { }
    }
    LaunchedEffect(access) {
        if (access) withContext(Dispatchers.IO) { ScreenTime.sync(); ScreenTime.checkLimits() }
    }

    Column(Modifier.fillMaxSize().background(Pal.c.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground) }
            Column(Modifier.weight(1f)) {
                Text("Screen Time", fontWeight = FontWeight.Bold, fontSize = 21.sp, color = Pal.c.foreground)
                Text("📱 How much you use your phone, and on what", fontSize = 12.sp, color = Pal.c.mutedForeground)
            }
        }
        if (!access) {
            NoAccess { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return@Column
        }
        Row(Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(CircleShape).background(Pal.c.card).padding(4.dp)) {
            listOf("📅 Today", "📈 Trends", "⏳ Limits").forEachIndexed { i, t ->
                Text(
                    t, Modifier.weight(1f).clip(CircleShape).background(if (tab == i) SAccent else Color.Transparent)
                        .clickable { tab = i }.padding(vertical = 9.dp),
                    color = if (tab == i) Color.White else Pal.c.foreground, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, fontSize = 14.sp,
                )
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (tab) {
                0 -> TodayTab(d) { editing = it }
                1 -> TrendsTab(d) { editing = it }
                else -> LimitsTab(d) { editing = it }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    editing?.let { AppDialog(it, d) { editing = null } }
}

@Composable
private fun NoAccess(onAllow: () -> Unit) {
    Column(
        Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(SAccent.copy(alpha = .18f), SAccent.copy(alpha = .05f)))).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("📱", fontSize = 40.sp)
        Text("Turn on Usage access", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Pal.c.foreground)
        Text(
            "Progress Pal reads Android's record of which apps you used and for how long, the same way YourHour does. " +
                "Everything stays on this phone.\n\nTap the button, find Progress Pal in the list and switch it on, then come back.",
            color = Pal.c.mutedForeground, fontSize = 13.sp,
        )
        Box(
            Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp)).background(SAccent).clickable(onClick = onAllow),
            contentAlignment = Alignment.Center,
        ) { Text("Allow usage access", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
    }
}

// ---------------- Today ----------------

@Composable
private fun TodayTab(d: ScreenData, onApp: (String) -> Unit) {
    val today = LocalDate.now()
    val oldest = d.days.keys.minOrNull()?.let { LocalDate.parse(it) } ?: today
    var date by rememberSaveable { mutableStateOf(today.toString()) }
    val day = LocalDate.parse(date)
    val sd = d.days[date] ?: ScreenDay(date)
    val prev = d.days[day.minusDays(1).toString()]

    // Day picker
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { date = day.minusDays(1).toString() }, enabled = day > oldest) { Text("‹", fontSize = 22.sp, color = SAccent) }
        Text(
            when (day) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> day.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")) },
            Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, color = Pal.c.foreground,
        )
        TextButton(onClick = { date = day.plusDays(1).toString() }, enabled = day < today) { Text("›", fontSize = 22.sp, color = SAccent) }
    }

    // Hero
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF5E35B1), Color(0xFF8E24AA)))).padding(18.dp),
    ) {
        Text("Screen time", color = Color.White.copy(alpha = .8f), fontSize = 13.sp)
        Text(dur(sd.total), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Black)
        if (prev != null && prev.total > 0) {
            val diff = sd.total - prev.total
            val pct = (diff * 100f / prev.total).toInt()
            Text(
                (if (diff >= 0) "▲ " else "▼ ") + "${dur(kotlin.math.abs(diff))} (${kotlin.math.abs(pct)}%) vs the day before",
                color = Color.White.copy(alpha = .85f), fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeroStat("🔓 Unlocks", sd.unlocks.toString(), Modifier.weight(1f))
            HeroStat("👆 App opens", sd.opens.values.sum().toString(), Modifier.weight(1f))
            HeroStat("📲 Apps used", sd.apps.size.toString(), Modifier.weight(1f))
        }
    }

    // Productive vs distracting
    val split = sd.apps.entries.groupBy({ ScreenTime.category(it.key) }, { it.value }).mapValues { it.value.sum() }
    Card("Productive vs distracting") { SplitBar(split) }

    // Hour by hour
    Card("Hour by hour") {
        val night = setOf(0, 1, 2, 3, 4, 5, 23)
        Bars(
            labels = List(24) { h -> if (h % 6 == 0) "${if (h == 0) 12 else if (h > 12) h - 12 else h}${if (h < 12) "a" else "p"}" else "" },
            tips = List(24) { h -> "%02d:00–%02d:00".format(h, (h + 1) % 24) },
            stacks = sd.hours.mapIndexed { h, s -> listOf((if (h in night) SNight else SAccent) to s) },
            goal = null, height = 150,
        )
        val late = night.sumOf { sd.hours.getOrElse(it) { 0 } }
        if (late > 0) Text("🌙 Late night (11 pm – 6 am): ${dur(late)}", color = SNight, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }

    // Apps
    Card("Apps") {
        if (sd.apps.isEmpty()) Text("Nothing recorded for this day.", color = Pal.c.mutedForeground, fontSize = 13.sp)
        val top = sd.apps.values.maxOrNull() ?: 1
        sd.apps.entries.sortedByDescending { it.value }.forEach { (p, s) ->
            AppRow(p, s, top, "${sd.opens[p] ?: 0} opens", d.limits[p]) { onApp(p) }
        }
        if (sd.apps.isNotEmpty()) Text("Tap an app to set its type or a daily limit.", color = Pal.c.mutedForeground, fontSize = 11.sp)
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .16f)).padding(10.dp)) {
        Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(label, color = Color.White.copy(alpha = .8f), fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Pal.c.card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Pal.c.foreground)
        content()
    }
}

@Composable
private fun SplitBar(split: Map<Int, Int>) {
    val total = split.values.sum()
    if (total == 0) { Text("No use yet.", color = Pal.c.mutedForeground, fontSize = 13.sp); return }
    Row(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape)) {
        listOf(1, 0, -1).forEach { c -> val v = split[c] ?: 0; if (v > 0) Box(Modifier.weight(v.toFloat()).fillMaxHeight().background(catColor(c))) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(1, 0, -1).forEach { c ->
            val v = split[c] ?: 0
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(dur(v), color = catColor(c), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("${catName(c)} · ${v * 100 / total}%", color = Pal.c.mutedForeground, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun AppRow(pkg: String, secs: Int, top: Int, sub: String, limitMin: Int?, onClick: () -> Unit) {
    val c = catColor(ScreenTime.category(pkg))
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(pkg)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ScreenTime.label(pkg), Modifier.weight(1f), color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(dur(secs), color = Pal.c.foreground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Pal.c.muted)) {
                Box(Modifier.fillMaxWidth((secs.toFloat() / top).coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(c))
            }
            Spacer(Modifier.height(2.dp))
            val lim = limitMin?.let { if (secs >= it * 60) " · ⛔ over ${dur(it * 60)} limit" else " · ⏳ limit ${dur(it * 60)}" } ?: ""
            Text(sub + lim, color = if (limitMin != null && secs >= limitMin * 60) SDistract else Pal.c.mutedForeground, fontSize = 11.sp)
        }
    }
}

// ---------------- Trends ----------------

@Composable
private fun TrendsTab(d: ScreenData, onApp: (String) -> Unit) {
    var month by rememberSaveable { mutableStateOf(false) }
    val n = if (month) 30 else 7
    val today = LocalDate.now()
    val dates = (n - 1 downTo 0).map { today.minusDays(it.toLong()) }
    val days = dates.map { d.days[it.toString()] }
    val recorded = days.filterNotNull().filter { it.total > 0 }

    Row(Modifier.fillMaxWidth().clip(CircleShape).background(Pal.c.card).padding(4.dp)) {
        listOf("Last 7 days" to false, "Last 30 days" to true).forEach { (t, m) ->
            Text(
                t, Modifier.weight(1f).clip(CircleShape).background(if (month == m) SAccent.copy(alpha = .85f) else Color.Transparent)
                    .clickable { month = m }.padding(vertical = 8.dp),
                color = if (month == m) Color.White else Pal.c.foreground, textAlign = TextAlign.Center, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }

    val total = recorded.sumOf { it.total }
    val avg = if (recorded.isEmpty()) 0 else total / recorded.size
    val busiest = recorded.maxByOrNull { it.total }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile("Daily average", dur(avg), Modifier.weight(1f))
        Tile("Total", dur(total), Modifier.weight(1f))
        Tile("Unlocks / day", if (recorded.isEmpty()) "0" else (recorded.sumOf { it.unlocks } / recorded.size).toString(), Modifier.weight(1f))
    }
    if (busiest != null) Text(
        "Busiest day: ${LocalDate.parse(busiest.date).format(DateTimeFormatter.ofPattern("EEE d MMM"))} · ${dur(busiest.total)}" +
            if (recorded.size < n) "   (history starts ${LocalDate.parse(recorded.first().date).format(DateTimeFormatter.ofPattern("d MMM"))})" else "",
        color = Pal.c.mutedForeground, fontSize = 12.sp,
    )

    Card("Screen time per day") {
        Bars(
            labels = dates.mapIndexed { i, dt -> if (!month) dt.format(DateTimeFormatter.ofPattern("EEE")) else if (i % 5 == 4 || i == n - 1) dt.dayOfMonth.toString() else "" },
            tips = dates.map { it.format(DateTimeFormatter.ofPattern("EEE d MMM")) },
            stacks = days.map { sd ->
                val split = sd?.apps?.entries?.groupBy({ ScreenTime.category(it.key) }, { it.value })?.mapValues { it.value.sum() } ?: emptyMap()
                listOf(1, 0, -1).map { catColor(it) to (split[it] ?: 0) }
            },
            goal = avg.takeIf { it > 0 }, height = 180,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(1, 0, -1).forEach { c -> Legend(catColor(c), catName(c)) }
            Legend(Color(0xFFFFB300), "Average", dashed = true)
        }
    }

    val split = recorded.flatMap { it.apps.entries }.groupBy({ ScreenTime.category(it.key) }, { it.value }).mapValues { it.value.sum() }
    Card("Productive vs distracting") { SplitBar(split) }

    Card("When you use your phone (average per hour)") {
        val hrs = List(24) { h -> if (recorded.isEmpty()) 0 else recorded.sumOf { it.hours.getOrElse(h) { 0 } } / recorded.size }
        Bars(
            labels = List(24) { h -> if (h % 6 == 0) "${if (h == 0) 12 else if (h > 12) h - 12 else h}${if (h < 12) "a" else "p"}" else "" },
            tips = List(24) { h -> "%02d:00–%02d:00 on average".format(h, (h + 1) % 24) },
            stacks = hrs.mapIndexed { h, s -> listOf((if (h <= 5 || h == 23) SNight else SAccent) to s) },
            goal = null, height = 130,
        )
    }

    Card("Top apps") {
        val apps = recorded.flatMap { it.apps.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        val opens = recorded.flatMap { it.opens.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        val top = apps.values.maxOrNull() ?: 1
        if (apps.isEmpty()) Text("No history yet.", color = Pal.c.mutedForeground, fontSize = 13.sp)
        apps.entries.sortedByDescending { it.value }.take(15).forEach { (p, s) ->
            AppRow(p, s, top, "${dur(s / maxOf(recorded.size, 1))}/day · ${opens[p] ?: 0} opens", d.limits[p]) { onApp(p) }
        }
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(SAccent.copy(alpha = .10f)).padding(10.dp)) {
        Text(value, color = Pal.c.foreground, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
        Text(label, color = Pal.c.mutedForeground, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun Legend(c: Color, t: String, dashed: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(if (dashed) 12.dp else 9.dp, if (dashed) 3.dp else 9.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(4.dp))
        Text(t, color = Pal.c.mutedForeground, fontSize = 10.sp)
    }
}

// ---------------- Limits ----------------

@Composable
private fun LimitsTab(d: ScreenData, onApp: (String) -> Unit) {
    val today = d.days[LocalDate.now().toString()] ?: ScreenDay(LocalDate.now().toString())
    Card("Daily limits") {
        Text(
            "Set how long you want to use an app each day. When you reach it, Progress Pal sends a warning " +
                "(checked about every 15 minutes, and whenever you open this screen).",
            color = Pal.c.mutedForeground, fontSize = 12.sp,
        )
        if (d.limits.isEmpty()) Text("No limits yet. Pick an app below.", color = Pal.c.foreground, fontSize = 13.sp)
        d.limits.entries.sortedBy { ScreenTime.label(it.key) }.forEach { (p, min) ->
            val used = today.apps[p] ?: 0
            val f = used / (min * 60f)
            val c = when { f >= 1f -> SDistract; f >= .8f -> Color(0xFFFFB300); else -> SProd }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onApp(p) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(p)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(ScreenTime.label(p), Modifier.weight(1f), color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                        Text("${dur(used)} / ${dur(min * 60)}", color = c, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Pal.c.muted)) {
                        Box(Modifier.fillMaxWidth(f.coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(c))
                    }
                    Text(if (f >= 1f) "⛔ Limit reached" else "${dur(min * 60 - used)} left today", color = c, fontSize = 11.sp)
                }
            }
        }
    }
    // Apps used in the last week, to pick from.
    val week = (0..6).mapNotNull { d.days[LocalDate.now().minusDays(it.toLong()).toString()] }
    val apps = week.flatMap { it.apps.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        .filterKeys { it !in d.limits }
    if (apps.isNotEmpty()) Card("Add a limit") {
        apps.entries.sortedByDescending { it.value }.take(20).forEach { (p, s) ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onApp(p) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(p, 30)
                Spacer(Modifier.width(10.dp))
                Text(ScreenTime.label(p), Modifier.weight(1f), color = Pal.c.foreground, fontSize = 14.sp, maxLines = 1)
                Text("${dur(s / maxOf(week.size, 1))}/day", color = Pal.c.mutedForeground, fontSize = 12.sp)
                Text("  ＋", color = SAccent, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ---------------- App settings dialog ----------------

@Composable
private fun AppDialog(pkg: String, d: ScreenData, onDone: () -> Unit) {
    var cat by remember { mutableIntStateOf(ScreenTime.category(pkg)) }
    var limit by remember { mutableStateOf(d.limits[pkg]?.toString() ?: "") }
    AlertDialog(
        onDismissRequest = onDone,
        icon = { AppIcon(pkg, 44) },
        title = { Text(ScreenTime.label(pkg), textAlign = TextAlign.Center) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Type", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 0, -1).forEach { c ->
                        Text(
                            catName(c), Modifier.weight(1f).clip(CircleShape)
                                .background(if (cat == c) catColor(c) else catColor(c).copy(alpha = .12f))
                                .clickable { cat = c }.padding(vertical = 8.dp),
                            color = if (cat == c) Color.White else catColor(c), textAlign = TextAlign.Center, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Text("Daily limit (minutes)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Off" to "", "15m" to "15", "30m" to "30", "1h" to "60", "2h" to "120").forEach { (t, v) ->
                        Text(
                            t, Modifier.weight(1f).clip(CircleShape).background(if (limit == v) SAccent else SAccent.copy(alpha = .12f))
                                .clickable { limit = v }.padding(vertical = 8.dp),
                            color = if (limit == v) Color.White else SAccent, textAlign = TextAlign.Center, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                OutlinedTextField(
                    limit, { limit = it.filter(Char::isDigit).take(4) }, singleLine = true,
                    label = { Text("Minutes per day (empty = no limit)") }, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                ScreenTime.setCategory(pkg, cat)
                ScreenTime.setLimit(pkg, limit.toIntOrNull())
                onDone()
            }) { Text("Save", color = SAccent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

// ---------------- Chart ----------------

/** Bar chart, one stacked bar per slot. Tap a bar to see its value. */
@Composable
private fun Bars(labels: List<String>, tips: List<String>, stacks: List<List<Pair<Color, Int>>>, goal: Int?, height: Int) {
    val measurer = rememberTextMeasurer()
    val muted = Pal.c.mutedForeground
    val grid = Pal.c.muted
    var sel by remember(labels, tips) { mutableIntStateOf(-1) }
    val totals = stacks.map { s -> s.sumOf { it.second } }
    val max = maxOf(totals.maxOrNull() ?: 0, goal ?: 0, 60).toFloat() * 1.08f
    Column {
        Text(
            if (sel in totals.indices) "${tips[sel]} · ${dur(totals[sel])}" else "Tap a bar for details",
            color = if (sel in totals.indices) Pal.c.foreground else muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Canvas(
            Modifier.fillMaxWidth().height(height.dp).pointerInput(labels.size) {
                detectTapGestures { p ->
                    val left = 36.dp.toPx()
                    val slot = (size.width - left) / labels.size
                    val i = ((p.x - left) / slot).toInt()
                    sel = if (i in labels.indices && i != sel) i else -1
                }
            },
        ) {
            val left = 36.dp.toPx(); val bottom = size.height - 18.dp.toPx()
            val slot = (size.width - left) / labels.size
            val bw = (slot * if (labels.size <= 12) .6f else .72f).coerceAtLeast(2f)
            listOf(0f, .5f, 1f).forEach { f ->
                val y = bottom - bottom * f / 1.08f
                drawLine(grid, Offset(left, y), Offset(size.width, y), 1f)
                val lab = measurer.measure(short(max / 1.08f * f), TextStyle(fontSize = 9.sp, color = muted))
                drawText(lab, topLeft = Offset(0f, y - lab.size.height / 2))
            }
            stacks.forEachIndexed { i, s ->
                val x = left + slot * i + (slot - bw) / 2
                var y = bottom
                if (i == sel) drawRoundRect(SAccent.copy(alpha = .12f), Offset(left + slot * i, 0f), Size(slot, bottom), CornerRadius(6f, 6f))
                val last = s.indexOfLast { it.second > 0 }
                s.forEachIndexed { k, (c, v) ->
                    val h = bottom * v / max
                    if (h <= 0f) return@forEachIndexed
                    drawRoundRect(c, Offset(x, y - h), Size(bw, h), if (k == last) CornerRadius(bw / 3, bw / 3) else CornerRadius.Zero)
                    y -= h
                }
                if (labels[i].isNotEmpty()) {
                    val lab = measurer.measure(labels[i], TextStyle(fontSize = 9.sp, color = muted))
                    drawText(lab, topLeft = Offset(left + slot * i + slot / 2 - lab.size.width / 2, bottom + 3.dp.toPx()))
                }
            }
            if (goal != null && goal > 0) {
                val gy = bottom - bottom * goal / max
                drawLine(Color(0xFFFFB300), Offset(left, gy), Offset(size.width, gy), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            }
        }
    }
}

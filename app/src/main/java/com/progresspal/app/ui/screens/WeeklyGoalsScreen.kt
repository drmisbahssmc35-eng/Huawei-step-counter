package com.progresspal.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.AppStore
import com.progresspal.app.data.ClaudeAnalysis
import com.progresspal.app.data.GoalKind
import com.progresspal.app.data.GoalTarget
import com.progresspal.app.data.label
import com.progresspal.app.data.SimpleTimeTracker
import com.progresspal.app.data.Subtasks
import com.progresspal.app.data.WeeklyGoal
import com.progresspal.app.data.WeeklyGoals
import com.progresspal.app.ppt.ChevronBar
import com.progresspal.app.ppt.ChevronBlue
import com.progresspal.app.ppt.ChevronRed
import com.progresspal.app.ui.components.rememberNow
import com.progresspal.app.ui.theme.Pal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val WAccent = Color(0xFF7C4DFF)
private val WGood = Color(0xFF00C853)
private val WBad = Color(0xFFFF5252)
private val DayNames = listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")
private val AvatarColors = listOf(Color(0xFF7C4DFF), Color(0xFF00C853), Color(0xFF2979FF), Color(0xFFFF6D00), Color(0xFFD500F9), Color(0xFF00B8D4))

private val AI_SYSTEM =
    "তুমি একজন অভিজ্ঞ habit ও productivity বিশেষজ্ঞ কোচ (James Clear-এর Atomic Habits, BJ Fogg-এর Tiny Habits, Cal Newport, Stephen Covey-র দৃষ্টিভঙ্গি জানো)। " +
        "ব্যবহারকারী একজন ব্যস্ত মুসলিম ডাক্তার (অর্থোপেডিক সার্জারির ছাত্র)। তাঁর সাপ্তাহিক লক্ষ্যের সংখ্যা দেওয়া হলো। সপ্তাহ শনিবার শুরু, শুক্রবার শেষ। " +
        "এই সপ্তাহকে গত সপ্তাহের সাথে তুলনা করো; ন্যায্য তুলনার জন্য 'last_week_same_days' (একই দিন পর্যন্ত) দেখো, আর বাকি দিনে লক্ষ্য পূরণ সম্ভব কি না বলো। " +
        "ভালো করলে আন্তরিক উৎসাহ দাও। খারাপ করলে দোষারোপ নয়: কেন পিছিয়ে পড়তে পারে (কোন দিনগুলোতে ফাঁক) তা বলো এবং উন্নতির বাস্তব, ছোট, নির্দিষ্ট উপায় দাও " +
        "(যেমন নামাজের জন্য আগে ঘুমানো, অ্যালার্ম, অভ্যাস জোড়া লাগানো; ব্যায়ামের জন্য নির্দিষ্ট সময় ও ছোট শুরু)। " +
        "সহজ, প্রাণবন্ত, কথ্য বাংলায় ('আপনি' সম্বোধন), বাংলা সংখ্যায় লিখবে। কিছু বানিয়ে বলবে না। " +
        "headline: এক বাক্যে অবস্থা। comment: ৩–৫ বাক্যে তুলনামূলক বিশ্লেষণ। tips: ৩–৫টি ছোট, করণীয় পরামর্শ।"

private fun timeLeft(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 86400}d ${s % 86400 / 3600}h ${s % 3600 / 60}m ${s % 60}s"
}

private fun fmt(d: LocalDate, p: String) = d.format(DateTimeFormatter.ofPattern(p))

@Composable
fun WeeklyGoalsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val d by WeeklyGoals.data.collectAsStateWithLifecycle()
    // Read so the screen refreshes when tasks, subtasks or tracked time change.
    val app by AppStore.data.collectAsStateWithLifecycle()
    val subs by Subtasks.data.collectAsStateWithLifecycle()
    val stt by SimpleTimeTracker.cache.collectAsStateWithLifecycle()
    val now by rememberNow()
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<WeeklyGoal?>(null) }
    var opened by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { ClaudeAnalysis.init(ctx); WeeklyGoals.init(ctx); SimpleTimeTracker.syncSoon(16) }

    val ws = WeeklyGoals.weekStart().plusWeeks(offset.toLong())
    // Tie the numbers to the data they come from.
    val pptNodes by WeeklyGoals.ppt.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { WeeklyGoals.refreshPpt(ctx); onPauseOrDispose { } }
    val tick = Triple(app.hashCode(), subs.hashCode(), stt.hashCode() * 31 + pptNodes.hashCode())

    Box(Modifier.fillMaxSize().background(Pal.c.background)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground) }
                Column(Modifier.weight(1f)) {
                    Text("Weekly Goals", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Pal.c.foreground)
                    Text("Saturday 12:00 am → Friday 11:59 pm", fontSize = 12.sp, color = Pal.c.mutedForeground)
                }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Week picker + time left
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { offset-- }) { Text("‹", fontSize = 24.sp, color = WAccent) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            when (offset) { 0 -> "This week"; -1 -> "Last week"; else -> "${-offset} weeks ago" },
                            fontWeight = FontWeight.Bold, color = Pal.c.foreground,
                        )
                        Text("${fmt(ws, "EEE dd MMM")} → ${fmt(ws.plusDays(6), "EEE dd MMM yyyy")}", fontSize = 12.sp, color = Pal.c.mutedForeground)
                    }
                    TextButton(onClick = { offset++ }, enabled = offset < 0) { Text("›", fontSize = 24.sp, color = if (offset < 0) WAccent else Pal.c.muted) }
                }
                if (offset == 0) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("⏱ Week ends in", color = Color(0xFF40C4FF), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(timeLeft(WeeklyGoals.weekEndMs(ws) - now), color = Color(0xFF40C4FF), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }

                if (d.goals.isEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Pal.c.card).padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("🎯", fontSize = 40.sp)
                        Text("No weekly goals yet", fontWeight = FontWeight.Bold, color = Pal.c.foreground, fontSize = 17.sp)
                        Text(
                            "Tap “Add weekly goal”, choose a project, task or subtask, and set a goal: minutes (Exercise 15 min a day = 105 min a week) " +
                                "or a number (Fajr 1 a day = 7 a week).",
                            color = Pal.c.mutedForeground, fontSize = 13.sp, textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    HowIsTheWeek(ws, offset == 0, tick)
                    Text("Goals (${d.goals.size})", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Pal.c.mutedForeground)
                    d.goals.forEachIndexed { i, g -> GoalCard(g, ws, now, AvatarColors[i % AvatarColors.size], tick) { opened = g.id } }
                }
                Spacer(Modifier.height(90.dp))
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(18.dp).safeDrawingPadding().clip(RoundedCornerShape(22.dp)).background(WAccent)
                .clickable { adding = true }.padding(horizontal = 22.dp, vertical = 16.dp),
        ) { Text("＋  Add weekly goal", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
    }

    if (adding) GoalEditor(null) { adding = false }
    editing?.let { g -> GoalEditor(g) { editing = null } }
    opened?.let { id ->
        val g = d.goals.firstOrNull { it.id == id }
        if (g != null) GoalDetail(g, ws, tick, onEdit = { opened = null; editing = g }) { opened = null }
        else LaunchedEffect(id) { opened = null }
    }
}

// ---------------- Goal card ----------------

@Composable
private fun GoalCard(g: WeeklyGoal, ws: LocalDate, now: Long, color: Color, tick: Any, onOpen: () -> Unit) {
    val week = remember(g, ws, tick) { WeeklyGoals.week(g, ws) }
    val last = remember(g, ws, tick) { WeeklyGoals.week(g, ws.minusWeeks(1)).sum() }
    val total = week.sum()
    val pct = if (g.perWeek > 0) (total * 100 / g.perWeek) else 0
    val sec = g.perWeek / 7f
    val blueFills = (0..6).map { i -> if (sec <= 0f) 0f else ((total - i * sec) / sec).coerceIn(0f, 1f) }
    val blueLabels = (0..6).map { i -> WeeklyGoals.unit(g, Math.round(g.perWeek * (i + 1) / 7f)) }
    val redFills = (0..6).map { i ->
        val start = WeeklyGoals.weekStartMs(ws.plusDays(i.toLong()))
        ((now - start) / 86_400_000f).coerceIn(0f, 1f)
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(Brush.verticalGradient(listOf(Pal.c.card, Pal.c.card.copy(alpha = .85f))))
            .border(2.dp, color.copy(alpha = .8f), RoundedCornerShape(26.dp))
            .clickable(onClick = onOpen).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(color.copy(alpha = .7f), color))),
                contentAlignment = Alignment.Center,
            ) { Text(g.title.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(g.title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Pal.c.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        g.target.label(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color).padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("${WeeklyGoals.unit(g, g.perDay)}/day · ${WeeklyGoals.unit(g, g.perWeek)}/week", color = Pal.c.mutedForeground, fontSize = 12.sp)
                }
            }
            Text("›", color = color, fontSize = 26.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PROGRESS", color = Pal.c.mutedForeground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("$pct%", color = if (pct >= 100) WGood else color, fontWeight = FontWeight.Black, fontSize = 20.sp)
        }
        Spacer(Modifier.height(6.dp))
        ChevronBar(blueLabels, blueFills, ChevronBlue, 30.dp, 10)
        Spacer(Modifier.height(4.dp))
        ChevronBar(DayNames, redFills, ChevronRed, 24.dp, 9)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("This week ${WeeklyGoals.unit(g, total)} / ${WeeklyGoals.unit(g, g.perWeek)}", color = Pal.c.foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            val diff = total - last
            Text(
                "Last week ${WeeklyGoals.unit(g, last)} " + when { diff > 0 -> "▲"; diff < 0 -> "▼"; else -> "=" },
                color = when { diff > 0 -> WGood; diff < 0 -> WBad; else -> Pal.c.mutedForeground }, fontSize = 12.sp,
            )
        }
        if (ws == WeeklyGoals.weekStart()) {
            val left = (g.perWeek - total).coerceAtLeast(0)
            Text(
                if (left == 0) "✅ Weekly goal reached" else "⏱ ${WeeklyGoals.unit(g, left)} left · ${timeLeft(WeeklyGoals.weekEndMs(ws) - now)}",
                color = if (left == 0) WGood else Color(0xFF40C4FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

// ---------------- কেমন যাচ্ছে আপনার এই সপ্তাহ ----------------

private data class AiNote(val headline: String, val comment: String, val tips: List<String>)

private fun parseNote(text: String): AiNote? = runCatching {
    val o = Json.parseToJsonElement(text).jsonObject
    AiNote(
        o["headline"]?.jsonPrimitive?.content.orEmpty(),
        o["comment"]?.jsonPrimitive?.content.orEmpty(),
        o["tips"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
    )
}.getOrNull()

@Composable
private fun HowIsTheWeek(ws: LocalDate, current: Boolean, tick: Any) {
    val d by WeeklyGoals.data.collectAsStateWithLifecycle()
    val stats = remember(d.goals, ws, tick) {
        d.goals.map { g ->
            val t = WeeklyGoals.week(g, ws).sum()
            val same = if (current) WeeklyGoals.sameTimeLastWeek(g, ws) else WeeklyGoals.week(g, ws.minusWeeks(1)).sum()
            Triple(g, t, same)
        }
    }
    val thisPct = if (stats.isEmpty()) 0 else stats.sumOf { (g, t, _) -> (t * 100 / g.perWeek.coerceAtLeast(1)).coerceAtMost(100) } / stats.size
    val lastPct = if (stats.isEmpty()) 0 else stats.sumOf { (g, _, s) -> (s * 100 / g.perWeek.coerceAtLeast(1)).coerceAtMost(100) } / stats.size
    val better = thisPct >= lastPct
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(if (better) listOf(Color(0xFF1B5E20), Color(0xFF2E7D32), Color(0xFF00897B)) else listOf(Color(0xFF4A148C), Color(0xFF6A1B9A), Color(0xFFAD1457))))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("কেমন যাচ্ছে আপনার এই সপ্তাহ", color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WeekStat(if (current) "এই সপ্তাহ" else "এই সপ্তাহ", "$thisPct%", Modifier.weight(1f))
            WeekStat(if (current) "গত সপ্তাহ (এই সময় পর্যন্ত)" else "আগের সপ্তাহ", "$lastPct%", Modifier.weight(1f))
        }
        stats.forEach { (g, t, s) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(g.title, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${WeeklyGoals.unit(g, s)} → ${WeeklyGoals.unit(g, t)} " + when { t > s -> "▲"; t < s -> "▼"; else -> "=" },
                    color = when { t > s -> Color(0xFFB9F6CA); t < s -> Color(0xFFFF8A80); else -> Color.White }, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        AiBox("week:$ws", null, ws, light = true)
    }
}

@Composable
private fun WeekStat(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .15f)).padding(10.dp)) {
        Text(value, color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp)
        Text(label, color = Color.White.copy(alpha = .85f), fontSize = 11.sp, maxLines = 1)
    }
}

/** Specialist comment from the AI (kept per week), with a refresh button. */
@Composable
private fun AiBox(key: String, goal: WeeklyGoal?, ws: LocalDate, light: Boolean) {
    val d by WeeklyGoals.data.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val note = d.notes[key]?.let { parseNote(it.text) }
    val fg = if (light) Color.White else Pal.c.foreground
    val sub = if (light) Color.White.copy(alpha = .85f) else Pal.c.mutedForeground
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (light) Color.Black.copy(alpha = .18f) else WAccent.copy(alpha = .10f)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🧑‍⚕️ বিশেষজ্ঞের মন্তব্য (AI)", color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = fg, strokeWidth = 2.dp)
            else Text(
                if (note == null) "✨ লিখুন" else "↻ নতুন করে", color = fg, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(CircleShape).background(fg.copy(alpha = .15f)).clickable {
                    if (!ClaudeAnalysis.hasKey) { error = "AI-এর key দেওয়া নেই। Home → বিশ্লেষণ (Analysis) পেজে 🔑 চেপে key দিন।"; return@clickable }
                    busy = true; error = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) {
                            runCatching {
                                ClaudeAnalysis.askSmall(
                                    AI_SYSTEM,
                                    (if (goal != null) "এই একটি লক্ষ্য আলাদাভাবে বিশ্লেষণ করো:\n" else "সব লক্ষ্য মিলিয়ে পুরো সপ্তাহটা বিশ্লেষণ করো, তারপর প্রতিটি লক্ষ্যের জন্য ছোট মন্তব্য দাও:\n") +
                                        WeeklyGoals.summaryJson(goal, ws),
                                    listOf("headline", "comment"), listOf("tips"),
                                )
                            }
                        }
                        r.onSuccess { if (parseNote(it) != null) WeeklyGoals.saveNote(key, it) else error = "উত্তর বোঝা গেল না, আবার চেষ্টা করুন।" }
                            .onFailure { error = "AI থেকে উত্তর আসেনি: ${it.message?.take(120)}" }
                        busy = false
                    }
                }.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        if (note != null) {
            Text(note.headline, color = fg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(note.comment, color = fg, fontSize = 14.sp)
            note.tips.forEach { Text("👉 $it", color = fg, fontSize = 13.sp) }
            Text("লেখা হয়েছে: " + java.time.Instant.ofEpochMilli(d.notes[key]!!.at).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, h:mm a")), color = sub, fontSize = 10.sp)
        } else if (!busy) Text("“✨ লিখুন” চাপলে গত সপ্তাহের সাথে তুলনা করে উৎসাহ বা উন্নতির পরামর্শ লেখা হবে।", color = sub, fontSize = 12.sp)
        error?.let { Text(it, color = if (light) Color(0xFFFFCDD2) else WBad, fontSize = 12.sp) }
    }
}

// ---------------- One goal in detail ----------------

@Composable
private fun GoalDetail(g: WeeklyGoal, ws: LocalDate, tick: Any, onEdit: () -> Unit, onClose: () -> Unit) {
    val d by WeeklyGoals.data.collectAsStateWithLifecycle()
    val thisW = remember(g, ws, tick, d.manual) { WeeklyGoals.week(g, ws) }
    val lastW = remember(g, ws, tick, d.manual) { WeeklyGoals.week(g, ws.minusWeeks(1)) }
    var confirmDelete by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Pal.c.background).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground) }
                Column(Modifier.weight(1f)) {
                    Text(g.title, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Pal.c.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${WeeklyGoals.unit(g, g.perDay)}/day · ${WeeklyGoals.unit(g, g.perWeek)}/week", fontSize = 12.sp, color = Pal.c.mutedForeground)
                }
                TextButton(onClick = onEdit) { Text("Edit", color = WAccent) }
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Totals
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        "গত সপ্তাহ" to lastW.sum(),
                        "এই সপ্তাহ" to thisW.sum(),
                        "লক্ষ্য" to g.perWeek,
                    ).forEach { (l, v) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Pal.c.card).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(WeeklyGoals.unit(g, v), fontWeight = FontWeight.Black, fontSize = 20.sp, color = Pal.c.foreground)
                            Text(l, fontSize = 11.sp, color = Pal.c.mutedForeground)
                        }
                    }
                }
                // Day by day
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Pal.c.card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row {
                        Text("Day", Modifier.weight(1f), color = Pal.c.mutedForeground, fontSize = 12.sp)
                        Text("Last week", Modifier.width(76.dp), color = Pal.c.mutedForeground, fontSize = 12.sp, textAlign = TextAlign.Center)
                        Text("This week", Modifier.width(140.dp), color = Pal.c.mutedForeground, fontSize = 12.sp, textAlign = TextAlign.Center)
                    }
                    WeeklyGoals.days(ws).forEachIndexed { i, day ->
                        val future = day.isAfter(today)
                        val v = thisW[i]; val l = lastW[i]
                        val met = v >= g.perDay
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(DayNames[i] + if (day == today) " • today" else "", color = Pal.c.foreground, fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp)
                                Text(fmt(day, "d MMM"), color = Pal.c.mutedForeground, fontSize = 10.sp)
                            }
                            Text(WeeklyGoals.unit(g, l), Modifier.width(76.dp), color = Pal.c.mutedForeground, textAlign = TextAlign.Center, fontSize = 14.sp)
                            Row(Modifier.width(140.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                if (!future) Text("−", Modifier.clip(CircleShape).clickable { WeeklyGoals.addManual(g.id, day, if (g.kind == GoalKind.MINUTES) -5 else -1) }.padding(horizontal = 10.dp, vertical = 2.dp), color = Pal.c.mutedForeground, fontSize = 18.sp)
                                Text(
                                    if (future) "—" else WeeklyGoals.unit(g, v) + if (met) " ✓" else "",
                                    Modifier.width(62.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                    color = when { future -> Pal.c.mutedForeground; met -> WGood; v > l -> Color(0xFF40C4FF); else -> Pal.c.foreground },
                                )
                                if (!future) Text("+", Modifier.clip(CircleShape).clickable { WeeklyGoals.addManual(g.id, day, if (g.kind == GoalKind.MINUTES) 5 else 1) }.padding(horizontal = 10.dp, vertical = 2.dp), color = WAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text(
                        "Filled automatically from " + when {
                            g.kind == GoalKind.MINUTES -> "time tracked in Simple Time Tracker" + WeeklyGoals.activities(g).takeIf { it.isNotEmpty() }?.let { " (${it.joinToString { a -> a.name }})" }.orEmpty()
                            g.activityId != null -> "Simple Time Tracker records"
                            g.target == GoalTarget.SUBTASK -> "ticked subtasks"
                            g.target == GoalTarget.PPT -> "items ticked in Project Progress"
                            else -> "ticked tasks"
                        } + ". Use − / + to correct a day" + if (g.kind == GoalKind.MINUTES) " (5 minutes each)." else ".",
                        color = Pal.c.mutedForeground, fontSize = 11.sp,
                    )
                }
                // Comments
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Pal.c.card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("গত সপ্তাহ বনাম এই সপ্তাহ", fontWeight = FontWeight.Bold, color = Pal.c.foreground, fontSize = 15.sp)
                    Text(remember(g, ws, tick, d.manual) { WeeklyGoals.localComment(g, ws) }, color = Pal.c.foreground, fontSize = 14.sp)
                }
                AiBox("${g.id}:$ws", g, ws, light = false)
                TextButton(onClick = { confirmDelete = true }) { Text("Delete this weekly goal", color = WBad) }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete “${g.title}”?") },
        text = { Text("Only the weekly goal is removed. The task itself stays.") },
        confirmButton = { TextButton(onClick = { WeeklyGoals.delete(g.id); confirmDelete = false; onClose() }) { Text("Delete", color = WBad) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

// ---------------- Add / edit ----------------

private data class Pick(val target: GoalTarget, val id: String, val title: String, val activityId: Long? = null)

@Composable
private fun GoalEditor(existing: WeeklyGoal?, onDone: () -> Unit) {
    var pick by remember { mutableStateOf(existing?.let { Pick(it.target, it.targetId, it.title, it.activityId) }) }
    var picking by remember { mutableStateOf(existing == null) }
    var kind by remember { mutableStateOf(existing?.kind ?: GoalKind.MINUTES) }
    var perDay by remember { mutableStateOf(existing?.perDay?.toString() ?: "15") }
    var perWeek by remember { mutableStateOf(existing?.perWeek?.toString() ?: "105") }
    var weekEdited by remember { mutableStateOf(existing != null && existing.perWeek != existing.perDay * 7) }
    var activityId by remember { mutableStateOf(existing?.activityId) }
    var pickAct by remember { mutableStateOf(false) }
    val acts = SimpleTimeTracker.cache.value.activities

    if (picking) {
        TaskTreePicker(onPick = {
            pick = it; picking = false
            if (it.activityId != null || it.target == GoalTarget.ACTIVITY) activityId = it.activityId
            // New goal: minutes when the task has a Simple Time Tracker activity, otherwise a number.
            if (existing == null && !weekEdited) {
                val probe = WeeklyGoal(target = it.target, targetId = it.id, title = it.title, kind = GoalKind.MINUTES, perDay = 1, perWeek = 7)
                kind = when {
                    it.activityId != null -> if (WeeklyGoals.looksTimed(it.activityId)) GoalKind.MINUTES else GoalKind.COUNT
                    WeeklyGoals.activities(probe).isNotEmpty() -> GoalKind.MINUTES
                    else -> GoalKind.COUNT
                }
                perDay = if (kind == GoalKind.MINUTES) "15" else "1"
                perWeek = ((perDay.toIntOrNull() ?: 0) * 7).toString()
            }
        }, onDismiss = { picking = false; if (pick == null) onDone() })
        return
    }
    val p = pick ?: return
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (existing == null) "New weekly goal" else "Edit weekly goal") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(WAccent.copy(alpha = .10f)).clickable { picking = true }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(p.target.label(), color = WAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(p.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text("Change", color = WAccent, fontSize = 12.sp)
                }
                Text("Goal type", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(GoalKind.MINUTES to "⏱ Minutes", GoalKind.COUNT to "🔢 Number").forEach { (k, t) ->
                        Text(
                            t, Modifier.weight(1f).clip(CircleShape).background(if (kind == k) WAccent else WAccent.copy(alpha = .12f))
                                .clickable {
                                    kind = k
                                    if (!weekEdited) { perDay = if (k == GoalKind.MINUTES) "15" else "1"; perWeek = ((perDay.toIntOrNull() ?: 0) * 7).toString() }
                                }.padding(vertical = 9.dp),
                            color = if (kind == k) Color.White else WAccent, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                OutlinedTextField(
                    perDay, { v -> perDay = v.filter(Char::isDigit).take(4); if (!weekEdited) perWeek = ((perDay.toIntOrNull() ?: 0) * 7).toString() },
                    label = { Text(if (kind == GoalKind.MINUTES) "Minutes per day" else "Times per day") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    perWeek, { v -> perWeek = v.filter(Char::isDigit).take(5); weekEdited = true },
                    label = { Text(if (kind == GoalKind.MINUTES) "Minutes per week (7 days)" else "Times per week (7 days)") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Counted from: " + when {
                        activityId != null -> "Simple Time Tracker · " + (acts.firstOrNull { it.id == activityId }?.name ?: "activity")
                        kind == GoalKind.MINUTES -> "time in the Simple Time Tracker activity with the same name"
                        p.target == GoalTarget.SUBTASK -> "ticking this subtask / its subtasks"
                        p.target == GoalTarget.PROJECT -> "tasks of this project ticked each day"
                        p.target == GoalTarget.ACTIVITY -> "Simple Time Tracker records"
                        p.target == GoalTarget.PPT -> "ticking this item / its subtasks in Project Progress"
                        else -> "ticking this task each day"
                    },
                    fontSize = 12.sp, color = Pal.c.mutedForeground,
                )
                Row {
                    TextButton(onClick = { pickAct = true }) { Text("Choose STT activity", color = WAccent) }
                    if (activityId != null) TextButton(onClick = { activityId = null }) { Text("Automatic", color = Pal.c.mutedForeground) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val pd = perDay.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val pw = perWeek.toIntOrNull()?.coerceAtLeast(1) ?: pd * 7
                val g = WeeklyGoal(
                    id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                    target = p.target, targetId = p.id, title = p.title, kind = kind, perDay = pd, perWeek = pw, activityId = activityId,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                )
                if (existing == null) WeeklyGoals.add(g) else WeeklyGoals.edit(g)
                onDone()
            }) { Text("Save", color = WAccent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
    if (pickAct) ActivityPicker(acts, activityId, onPick = { activityId = it.id; pickAct = false }, onDismiss = { pickAct = false }, title = "Count time / records of")
}

/**
 * Task menu for a weekly goal: first "Project tasks" or "Daily tasks". Daily tasks are shown like
 * Simple Time Tracker's activity list; project tasks are the unfinished tasks (and their subtasks) of
 * unfinished projects. A project itself can be chosen too.
 */
@Composable
private fun TaskTreePicker(onPick: (Pick) -> Unit, onDismiss: () -> Unit) {
    val app by AppStore.data.collectAsStateWithLifecycle()
    val stt by SimpleTimeTracker.cache.collectAsStateWithLifecycle()
    val ppt by WeeklyGoals.ppt.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val open = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Pal.c.background).safeDrawingPadding().padding(top = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (mode != null) { mode = null; query = "" } else onDismiss() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground)
                }
                Text(
                    when (mode) { "daily" -> "Daily tasks"; "project" -> "Project tasks"; else -> "Add weekly goal" },
                    Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Pal.c.foreground,
                )
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
            when (mode) {
                null -> Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("What do you want a weekly goal for?", color = Pal.c.mutedForeground, fontSize = 14.sp)
                    ModeButton("📁", "Project tasks", "Tasks and subtasks from Project Progress tracker", Color(0xFF2979FF)) { mode = "project" }
                    ModeButton("🔁", "Daily tasks", "All your Simple Time Tracker tasks", Color(0xFF00C853)) { mode = "daily" }
                }
                "daily" -> {
                    // Every Simple Time Tracker activity, in the same order as the Time Tracker screen.
                    val q = query.trim()
                    val allTasks = remember(app) { app.projects.flatMap { it.tasks }.filter { it.sourceTaskId == null } }
                    OutlinedTextField(query, { query = it }, placeholder = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (stt.activities.isEmpty()) Text(
                            "No Simple Time Tracker activities yet. Open Time Tracker once so Progress Pal can read them.",
                            color = Pal.c.mutedForeground, modifier = Modifier.padding(8.dp),
                        )
                        stt.activities.filter { q.isEmpty() || it.name.contains(q, true) }.forEach { a ->
                            // The Progress Pal task paired with this activity (if any), so ticking it counts too.
                            val task = stt.linkedTasks[a.id]?.let { id -> allTasks.firstOrNull { it.id == id } }
                                ?: allTasks.firstOrNull { com.progresspal.app.data.normName(it.title) == com.progresspal.app.data.normName(a.name) }
                            com.progresspal.app.ui.components.SttActivityRow(a, onClick = {
                                onPick(
                                    if (task != null) Pick(GoalTarget.TASK, task.id, a.name, a.id)
                                    else Pick(GoalTarget.ACTIVITY, a.id.toString(), a.name, a.id),
                                )
                            }) {
                                task?.let { Text(it.repeat.label, color = Color.White.copy(alpha = .85f), fontSize = 11.sp) }
                            }
                        }
                    }
                }
                else -> {
                    // The Project Progress tracker: unfinished projects, tasks and subtasks (any level).
                    val tree = remember(ppt) { com.progresspal.app.ppt.Tree(ppt) }
                    val q = query.trim()
                    val projects = tree.kids(null).filter { tree.progress(it) < 1f && pptMatches(it, tree, q) }
                    // Projects start opened, so their tasks show straight away.
                    LaunchedEffect(tree) { tree.kids(null).forEach { if ("ppt${it.id}" !in open) open["ppt${it.id}"] = true } }
                    OutlinedTextField(query, { query = it }, placeholder = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (projects.isEmpty()) Text(
                            if (ppt.isEmpty()) "No projects in Project Progress yet." else "No unfinished projects.",
                            color = Pal.c.mutedForeground,
                        )
                        projects.forEach { p ->
                            Spacer(Modifier.height(6.dp))
                            val kids = tree.kids(p.id).any { tree.progress(it) < 1f }
                            PickRow(0, p.title, "PROJECT", kids, "ppt${p.id}", open, { onPick(Pick(GoalTarget.PPT, p.id.toString(), p.title)) })
                            if (!kids) Text("All tasks done", color = Pal.c.mutedForeground, fontSize = 12.sp, modifier = Modifier.padding(start = 40.dp))
                            if (kids && (open["ppt${p.id}"] == true || q.isNotEmpty())) PptRows(p.id, 1, tree, q, open, onPick)
                        }
                    }
                }
            }
        }
    }
}

/** True when [n] or anything under it contains [q]. */
private fun pptMatches(n: com.progresspal.app.ppt.Node, tree: com.progresspal.app.ppt.Tree, q: String): Boolean =
    q.isEmpty() || n.title.contains(q, true) || tree.kids(n.id).any { pptMatches(it, tree, q) }

@Composable
private fun PptRows(parentId: Long, level: Int, tree: com.progresspal.app.ppt.Tree, q: String, open: MutableMap<String, Boolean>, onPick: (Pick) -> Unit) {
    tree.kids(parentId).filter { tree.progress(it) < 1f && pptMatches(it, tree, q) }.forEach { n ->
        val kids = tree.kids(n.id).any { tree.progress(it) < 1f }
        val tag = com.progresspal.app.ppt.levelNames.getOrElse(level) { "Subtask" }.uppercase()
        PickRow(level, n.title, tag, kids, "ppt${n.id}", open, { onPick(Pick(GoalTarget.PPT, n.id.toString(), n.title)) })
        if (kids && (open["ppt${n.id}"] == true || q.isNotEmpty())) PptRows(n.id, level + 1, tree, q, open, onPick)
    }
}

@Composable
private fun ModeButton(emoji: String, title: String, sub: String, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(color.copy(alpha = .85f), color))).clickable(onClick = onClick).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(emoji, fontSize = 34.sp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp)
            Text(sub, color = Color.White.copy(alpha = .9f), fontSize = 13.sp)
        }
        Text("›", color = Color.White, fontSize = 30.sp)
    }
}

@Composable
private fun PickRow(level: Int, title: String, tag: String, hasKids: Boolean, key: String, open: MutableMap<String, Boolean>, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = (level * 18).dp).clip(RoundedCornerShape(10.dp))
            .background(if (level == 0) Pal.c.card else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasKids) Text(
            if (open[key] == true) "▾" else "▸", color = WAccent, fontSize = 18.sp,
            modifier = Modifier.clip(CircleShape).clickable { open[key] = open[key] != true }.padding(horizontal = 6.dp),
        ) else Spacer(Modifier.width(22.dp))
        Text(
            title, Modifier.weight(1f), color = Pal.c.foreground, fontSize = if (level == 0) 15.sp else 14.sp,
            fontWeight = if (level == 0) FontWeight.Bold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(tag, color = WAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}


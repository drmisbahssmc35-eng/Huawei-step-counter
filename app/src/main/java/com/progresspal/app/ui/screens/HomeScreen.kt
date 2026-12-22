package com.progresspal.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.ui.graphics.Color
import com.progresspal.app.data.SttCache
import com.progresspal.app.ui.components.rememberNow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.SportsMartialArts
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.SimpleTimeTracker
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.progresspal.app.data.AppData
import com.progresspal.app.data.activeProjects
import com.progresspal.app.data.dailyTasksFor
import com.progresspal.app.data.overallProgress
import com.progresspal.app.data.today
import com.progresspal.app.ui.components.AddProjectDialog
import com.progresspal.app.ui.components.DailyTaskCard
import com.progresspal.app.ui.components.IconTile
import com.progresspal.app.ui.components.LinkCard
import com.progresspal.app.ui.components.ProjectCard
import com.progresspal.app.ui.components.SalatCard
import com.progresspal.app.ui.components.WeekStrip
import com.progresspal.app.ui.theme.Brand
import com.progresspal.app.data.weekStart
import com.progresspal.app.ui.theme.Pal
import java.time.LocalDate

@Composable
fun HomeScreen(
    data: AppData,
    onOpenProject: (String) -> Unit,
    onOpenDaily: (LocalDate) -> Unit,
    onOpenChallenge: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenCompleted: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenTimeTracker: () -> Unit,
    onOpenAutoTimers: () -> Unit = {},
    onOpenWeeklyGoals: () -> Unit = {},
    onOpenIdeaBox: () -> Unit = {},
    onOpenPortfolio: () -> Unit,
    onOpenWatch: () -> Unit,
    onOpenOrtho: () -> Unit,
    onOpenReading: () -> Unit,
    onOpenHadith: () -> Unit = {},
    onOpenIslamicBooks: () -> Unit = {},
    onOpenZikir: () -> Unit,
    onOpenQuran: () -> Unit = {},
    onOpenLectures: () -> Unit = {},
    onOpenScreenTime: () -> Unit = {},
    onOpenArthro: () -> Unit,
    onOpenApproach: () -> Unit = {},
    onOpenPpt: () -> Unit,
    onOpenOt: () -> Unit,
    onOpenMoney: () -> Unit,
    onOpenBnAnalysis: () -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf(today()) }
    var showAdd by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val stt by SimpleTimeTracker.cache.collectAsStateWithLifecycle()

    val projects = data.projects
    val (done, total, overall) = data.overallProgress()
    val active = activeProjects(projects)
    val doneCount = projects.count { it.completedAt != null }

    Box(Modifier.fillMaxSize()) {
    Screen {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 20.dp)) {
            IconTile(Icons.Filled.BarChart, Pal.c.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Progress", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Pal.c.foreground)
                Text("$done/$total tasks · $overall% complete", fontSize = 12.sp, color = Pal.c.mutedForeground)
            }
            Button(onClick = { showAdd = true }, shape = RoundedCornerShape(10.dp)) {
                Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Project")
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = Pal.c.mutedForeground) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Account & backup") }, onClick = { menu = false; onOpenBackup() })
                }
            }
        }

        WeekStrip(selected) { selected = it }
        DailyTaskCard(selected, dailyTasksFor(data, selected)) { onOpenDaily(selected) }
        SalatCard(data, selected)
        PunctualityHomeCard(data, stt, selected, onOpenAnalytics)

        if (projects.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                IconTile(Icons.Filled.BarChart, Pal.c.mutedForeground, size = 64.dp, background = Pal.c.muted)
                Spacer(Modifier.height(16.dp))
                Text("No projects yet", fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Pal.c.foreground)
                Text(
                    "Create your first project to start tracking progress", fontSize = 14.sp,
                    color = Pal.c.mutedForeground, textAlign = TextAlign.Center,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                active.forEach { p -> ProjectCard(p) { onOpenProject(p.id) } }
            }
        }

        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppUpdateCard()
            LinkCard(Icons.Filled.Insights, Brand.purple, "বিশ্লেষণ (Analysis)", "বিশেষজ্ঞদের চোখে আপনার কাজ ও টাকা · প্রতি ঘণ্টায়", onOpenBnAnalysis)
            val wg by com.progresspal.app.data.WeeklyGoals.data.collectAsStateWithLifecycle()
            LinkCard(
                Icons.Filled.EmojiEvents, Brand.accent, "Weekly Goals",
                if (wg.goals.isEmpty()) "Minutes or times per week · Sat → Fri · কেমন যাচ্ছে আপনার এই সপ্তাহ"
                else "${wg.goals.size} goals · this week " + run {
                    val ws = com.progresspal.app.data.WeeklyGoals.weekStart()
                    wg.goals.sumOf { g -> (com.progresspal.app.data.WeeklyGoals.week(g, ws).sum() * 100 / g.perWeek.coerceAtLeast(1)).coerceAtMost(100) } / wg.goals.size
                } + "% done",
                onOpenWeeklyGoals,
            )
            val ideas by com.progresspal.app.data.IdeaBox.data.collectAsStateWithLifecycle()
            LinkCard(
                Icons.Filled.Lightbulb, Brand.amber, "Idea Box",
                if (ideas.ideas.isEmpty()) "Note ideas for future projects · date & time · mind map"
                else "${ideas.ideas.size} ideas · latest: ${ideas.ideas.maxBy { it.createdAt }.title}",
                onOpenIdeaBox,
            )
            LinkCard(Icons.Filled.SportsMartialArts, Brand.coral, "Time vs Task Challenge", "Beat the clock, complete your tasks!", onOpenChallenge)
            LinkCard(Icons.Filled.Timeline, Brand.blue, "Project Portfolio", "All ongoing projects on one timeline", onOpenPortfolio)
            val autoOn by com.progresspal.app.data.AutoTimers.state.collectAsStateWithLifecycle()
            LinkCard(Icons.Filled.Tune, Brand.amber, "Automatic timers", "Auto start/stop STT tasks · ${com.progresspal.app.data.AutoTimers.FEATURES.count { autoOn[it.key] ?: true }} of ${com.progresspal.app.data.AutoTimers.FEATURES.size} features on", onOpenAutoTimers)
            LinkCard(Icons.Filled.OndemandVideo, Brand.coral, "Vinay Watch Tracker", "Dr. Vinay Singh's videos · watch time, streaks, ranks", onOpenWatch)
            LinkCard(Icons.Filled.Quiz, Brand.green, "Orthopaedic Genius", "AI ortho MCQ exams · daily goal, streaks, ranks", onOpenOrtho)
            LinkCard(Icons.AutoMirrored.Filled.MenuBook, Brand.blue, "Reading Tracker", "Read PDF books · stamp date & time · pages per day", onOpenReading)
            LinkCard(Icons.AutoMirrored.Filled.MenuBook, Brand.green, "Hadith Reading Tracker", "Hadith books · pages per day · goal, streak, statistics", onOpenHadith)
            LinkCard(Icons.AutoMirrored.Filled.MenuBook, Brand.purple, "Islamic Book Reading Tracker", "Islamic books · pages per day · goal, streak, statistics", onOpenIslamicBooks)
            LinkCard(Icons.Filled.Fingerprint, Brand.green, "Zikir Tracker", "Tasbih counter · hourly to yearly progress", onOpenZikir)
            val qlCtx = androidx.compose.ui.platform.LocalContext.current
            LinkCard(Icons.AutoMirrored.Filled.MenuBook, Brand.green, "Quran learning", "Opens Rihlatul Arabiyya", {
                val launch = qlCtx.packageManager.getLaunchIntentForPackage("com.rihlatularabiyya.twa")
                runCatching {
                    if (launch != null) qlCtx.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    else qlCtx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://rihlatularabiyya.com/?source=app")))
                }.onFailure { android.widget.Toast.makeText(qlCtx, "Rihlatul Arabiyya app not found", android.widget.Toast.LENGTH_SHORT).show() }
            })
            LinkCard(Icons.Filled.Headphones, Brand.green, "Listening Quran", "Continue where you stopped · daily listening analytics", onOpenQuran)
            LinkCard(Icons.Filled.School, Brand.blue, "Islamic Lectures", "Your topic playlists · watch time from hours to lifetime", onOpenLectures)
            val stData by com.progresspal.app.data.ScreenTime.data.collectAsStateWithLifecycle()
            LinkCard(Icons.Filled.PhoneAndroid, Brand.purple, "Screen Time", stData.let { com.progresspal.app.data.ScreenTime.summary() } ?: "Time per app, unlocks, hourly pattern and daily limits", onOpenScreenTime)
            LinkCard(Icons.Filled.MedicalServices, Brand.blue, "Arthroscopy Master", "30-day knee arthroscopy course (Bengali)", onOpenArthro)
            val approachCtx = androidx.compose.ui.platform.LocalContext.current
            LinkCard(Icons.Filled.MedicalServices, Brand.green, "Ortho Approach Guru", OrthoApproach.summary(approachCtx) ?: "20 surgical approaches step by step (Bengali) · 30-day plan", onOpenApproach)
            LinkCard(Icons.Filled.AccountTree, Brand.purple, "Project Progress Tracker", "Projects › tasks › 3 sub-levels · live time bars", onOpenPpt)
            LinkCard(Icons.Filled.LocalHospital, Brand.coral, "Operation Theatre Logbook", "OT timer · case log · prepare for OT", onOpenOt)
            LinkCard(Icons.Filled.AccountBalanceWallet, Brand.green, "Money Management", "Wallets, budgets, reports · syncs with Money Lover", onOpenMoney)
            LinkCard(Icons.AutoMirrored.Filled.TrendingUp, Brand.purple, "Analytics", "View your productivity insights", onOpenAnalytics)
            if (doneCount > 0) {
                Spacer(Modifier.height(12.dp))
                LinkCard(
                    Icons.Filled.EmojiEvents, Pal.c.primary, "Completed Projects",
                    "$doneCount project${if (doneCount > 1) "s" else ""} finished", onOpenCompleted,
                )
            }
        }
        // Room so the floating button never covers the last card.
        Spacer(Modifier.height(88.dp))
    }
    TimeTrackerFab(stt, onOpenTimeTracker, Modifier.align(Alignment.BottomCenter))
    }
    if (showAdd) AddProjectDialog { showAdd = false }
}

/** Floating Time Tracker button in the middle at the bottom of Home; shows what is running. */
@Composable
private fun TimeTrackerFab(stt: SttCache, onClick: () -> Unit, modifier: Modifier) {
    val now by rememberNow()
    val names = stt.activities.associateBy { it.id }
    val running = stt.running.mapNotNull { r -> names[r.id]?.let { it to r } }
    val first = running.firstOrNull()
    val bg = first?.first?.color?.let { Color(it.toInt()) } ?: Brand.blue
    val fg = if (0.299 * bg.red + 0.587 * bg.green + 0.114 * bg.blue > 0.62) Color(0xFF111111) else Color.White
    ExtendedFloatingActionButton(
        onClick = onClick,
        containerColor = bg,
        contentColor = fg,
        shape = RoundedCornerShape(28.dp),
        modifier = modifier.navigationBarsPadding().padding(bottom = 16.dp),
        icon = { Icon(Icons.Filled.Timer, null) },
        text = {
            if (first == null) Text("Time Tracker", fontWeight = FontWeight.SemiBold)
            else {
                val (a, r) = first
                val s = ((now - r.startedAt) / 1000).coerceAtLeast(0)
                val t = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
                Text(
                    a.name + "  " + t + if (running.size > 1) "  +${running.size - 1}" else "",
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
            }
        },
    )
}

/** Home: today's Punctuality Score (the "Go for …" tasks), e.g. 75% · 3/4, and this week. */
@Composable
private fun PunctualityHomeCard(data: com.progresspal.app.data.AppData, stt: com.progresspal.app.data.SttCache, date: java.time.LocalDate, onOpen: () -> Unit) {
    val (done, due) = remember(data, stt, date) { com.progresspal.app.data.punctualityOn(data, stt, date) }
    val week = remember(data, stt, date) {
        val ws = date.weekStart()
        (0..6).map { ws.plusDays(it.toLong()) }.filter { !it.isAfter(java.time.LocalDate.now()) }
            .map { com.progresspal.app.data.punctualityOn(data, stt, it) }.fold(0 to 0) { a, b -> (a.first + b.first) to (a.second + b.second) }
    }
    if (due == 0 && week.second == 0) return
    val pct = if (due > 0) done * 100 / due else 0
    val wPct = if (week.second > 0) week.first * 100 / week.second else 0
    val c = when { pct >= 100 -> androidx.compose.ui.graphics.Color(0xFF00C853); pct >= 50 -> androidx.compose.ui.graphics.Color(0xFFFFA000); else -> androidx.compose.ui.graphics.Color(0xFFFF5252) }
    com.progresspal.app.ui.components.AppCard(Modifier.fillMaxWidth().padding(bottom = 16.dp), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("⏰", fontSize = 26.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Punctuality Score", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Pal.c.foreground)
                Text("This week $wPct% · ${week.first}/${week.second}", fontSize = 12.sp, color = Pal.c.mutedForeground)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (due > 0) "$pct%" else "—", fontSize = 26.sp, fontWeight = FontWeight.Black, color = c)
                Text("$done/$due", fontSize = 12.sp, color = Pal.c.mutedForeground)
            }
        }
    }
}

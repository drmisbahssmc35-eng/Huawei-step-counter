package com.progresspal.app.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.QVideo
import com.progresspal.app.data.QuranListen
import com.progresspal.app.data.SimpleTimeTracker
import com.progresspal.app.ui.components.toast
import com.progresspal.app.ui.theme.Pal
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

private val QGreen = Color(0xFF10B981)
private val QDeep = Color(0xFF065F46)
private val QGold = Color(0xFFF5C451)

private fun clock(s: Int): String {
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

private fun dur(s: Int): String {
    val h = s / 3600; val m = (s % 3600) / 60
    return when { h > 0 -> "${h}h ${m}m"; m > 0 -> "${m}m"; else -> "${s}s" }
}

/** Listening Quran: the playlist's videos with saved places, today's listening time, streak and a 7-day chart. */
@Composable
fun QuranScreen(onBack: () -> Unit) {
    val d by QuranListen.data.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var syncing by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf<String?>(null) }
    var editTarget by remember { mutableStateOf(false) }

    fun sync(quiet: Boolean) {
        if (syncing) return
        syncing = true
        scope.launch {
            runCatching { QuranListen.sync() }
                .onSuccess { if (!quiet) toast(ctx, "Playlist updated · $it videos") }
                .onFailure { if (!quiet || d.videos.isEmpty()) toast(ctx, "Couldn't load the playlist: ${it.message}") }
            syncing = false
        }
    }
    // Load the playlist the first time, and refresh it once a day.
    LaunchedEffect(Unit) { if (d.videos.isEmpty() || System.currentTimeMillis() - d.syncedAt > 24 * 3600_000L) sync(quiet = d.videos.isNotEmpty()) }

    val today = QuranListen.today(d)
    val total = QuranListen.total(d)
    val streak = QuranListen.streak(d)
    val cont = QuranListen.continueVideo(d)
    val done = d.videos.count { it.completed }

    Column(Modifier.fillMaxSize().background(Pal.c.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground) }
            Column(Modifier.weight(1f)) {
                Text("Listening Quran", fontWeight = FontWeight.Bold, fontSize = 21.sp, color = Pal.c.foreground)
                Text("📖 $done/${d.videos.size} done · ${dur(total)} listened in all", fontSize = 12.sp, color = Pal.c.mutedForeground)
            }
            if (syncing) CircularProgressIndicator(Modifier.padding(12.dp).size(20.dp), strokeWidth = 2.dp, color = QGreen)
            else TextButton(onClick = { sync(quiet = false) }) { Text("↻ Sync", color = QGreen) }
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                // Today card
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(QDeep, QGreen))).padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("TODAY", color = Color.White.copy(alpha = .75f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(dur(today), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                            Text("of ${dur(d.dailyTargetS)} goal ✎", color = Color.White.copy(alpha = .85f), fontSize = 12.sp, modifier = Modifier.clickable { editTarget = true })
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("🔥 $streak day" + if (streak == 1) "" else "s", color = QGold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("streak", color = Color.White.copy(alpha = .75f), fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val f = (today.toFloat() / d.dailyTargetS.coerceAtLeast(1)).coerceIn(0f, 1f)
                    Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Color.Black.copy(alpha = .25f))) {
                        Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(CircleShape).background(QGold))
                    }
                }
            }
            item { QuranAnalytics(d) }
            if (cont != null) item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Pal.c.card).clickable { playing = cont.ytId }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(QGreen), contentAlignment = Alignment.Center) {
                        Text("▶", color = Color.White, fontSize = 22.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (cont.positionS > 0) "Continue listening" else "Start listening", color = QGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(cont.title, color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (cont.positionS > 0) Text("from ${clock(cont.positionS)}" + if (cont.durationS > 0) " / ${clock(cont.durationS)}" else "", color = Pal.c.mutedForeground, fontSize = 12.sp)
                    }
                }
            }
            if (d.videos.isEmpty()) item {
                Text(if (syncing) "Loading the playlist…" else "Tap ↻ Sync to load the playlist.", Modifier.fillMaxWidth().padding(30.dp),
                    color = Pal.c.mutedForeground, textAlign = TextAlign.Center)
            }
            items(d.videos.sortedBy { it.order }, key = { it.ytId }) { v ->
                QRow(v, current = v.ytId == cont?.ytId, onPlay = { playing = v.ytId }, onRestart = { QuranListen.restart(v.ytId) }, onDone = { QuranListen.markDone(v.ytId) })
            }
        }
    }

    // A timer left running by a player that was killed (app closed, phone restarted) is stopped here.
    LaunchedEffect(playing) { if (playing == null) QuranListen.stopLeftoverTimer() }

    playing?.let { id -> QuranPlayer(id, onChange = { playing = it }) { playing = null } }

    if (editTarget) {
        var t by remember { mutableStateOf((d.dailyTargetS / 60).toString()) }
        AlertDialog(
            onDismissRequest = { editTarget = false },
            title = { Text("Daily goal") },
            text = { OutlinedTextField(t, { t = it.filter(Char::isDigit) }, label = { Text("Minutes per day") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { t.toIntOrNull()?.let { QuranListen.setTarget(it * 60) }; editTarget = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editTarget = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun QRow(v: QVideo, current: Boolean, onPlay: () -> Unit, onRestart: () -> Unit, onDone: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (current) QGreen.copy(alpha = .12f) else Pal.c.card)
            .clickable(onClick = onPlay).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(if (v.completed) QGreen else Pal.c.muted), contentAlignment = Alignment.Center) {
            Text(if (v.completed) "✓" else "${v.order + 1}", color = if (v.completed) Color.White else Pal.c.foreground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(v.title, color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(5.dp))
            val f = when { v.completed -> 1f; v.durationS > 0 -> (v.positionS.toFloat() / v.durationS).coerceIn(0f, 1f); else -> 0f }
            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Pal.c.muted)) {
                Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(CircleShape).background(QGreen))
            }
            Text(
                when {
                    v.completed -> "Completed" + if (v.durationS > 0) " · ${clock(v.durationS)}" else ""
                    v.positionS > 0 -> "Saved at ${clock(v.positionS)}" + if (v.durationS > 0) " / ${clock(v.durationS)}" else ""
                    v.durationS > 0 -> clock(v.durationS)
                    else -> ""
                },
                color = Pal.c.mutedForeground, fontSize = 11.sp,
            )
        }
        Box {
            TextButton(onClick = { menu = true }) { Text("⋮", color = Pal.c.mutedForeground, fontSize = 18.sp) }
            androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                androidx.compose.material3.DropdownMenuItem(text = { Text("Listen from the beginning") }, onClick = { menu = false; onRestart() })
                if (!v.completed) androidx.compose.material3.DropdownMenuItem(text = { Text("Mark as completed") }, onClick = { menu = false; onDone() })
            }
        }
    }
}

/**
 * Plays the video inside the app from its saved place. Every 3 s the position is saved and the time
 * really played is added to today's listening; at the end the next video starts by itself.
 * While it is open, a "Quran" activity in Simple Time Tracker (if there is one) is running.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun QuranPlayer(ytId: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val d by QuranListen.data.collectAsStateWithLifecycle()
    val v = d.videos.firstOrNull { it.ytId == ytId } ?: return
    // Simple Time Tracker follows the player: running while the video plays, stopped when it is paused or closed.
    val act = remember {
        SimpleTimeTracker.cache.value.activities.firstOrNull {
            it.name.contains("quran", ignoreCase = true) || it.name.contains("কুরআন") || it.name.contains("কোরআন")
        } ?: com.progresspal.app.data.SttActivity(-7L, "Listening Quran")
    }
    var sttOn by remember { mutableStateOf(SimpleTimeTracker.isRunning(act.id)) }
    var closed by remember { mutableStateOf(false) }
    fun stt(on: Boolean) {
        if (on && closed) return // a late player reading after closing must not start the timer again
        if (on && !com.progresspal.app.data.AutoTimers.on("quran")) return // automatic timer turned off for this feature
        if (on == sttOn) return
        sttOn = on
        if (on) {
            QuranListen.timerStarted(act.name)
            if (!SimpleTimeTracker.isRunning(act.id)) SimpleTimeTracker.start(act, "Listening Quran")
        } else {
            QuranListen.timerStopped()
            SimpleTimeTracker.stop(act)
        }
    }
    var lastSeen by remember { mutableStateOf(System.currentTimeMillis()) }

    var web by remember { mutableStateOf<WebView?>(null) }
    var fullView by remember { mutableStateOf<android.view.View?>(null) }
    var fullCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var lastT by remember(ytId) { mutableStateOf(-1) }
    var ended by remember(ytId) { mutableStateOf(false) }
    val pick = "var v=document.querySelector('.html5-main-video')||document.querySelector('#movie_player video')||document.querySelector('video');"
    val readJs = "(function(){" + pick + "if(!v)return '';" +
        "return Math.floor(v.currentTime)+','+Math.floor(v.duration||0)+','+(v.ended?1:0)+','+(v.paused?1:0)+','+location.href;})()"

    fun urlFor(x: QVideo) = "https://m.youtube.com/watch?v=${x.ytId}" + if (!x.completed && x.positionS > 5) "&t=${x.positionS}s" else ""

    fun poll(w: WebView) {
        w.evaluateJavascript(readJs) { r ->
            if (closed) return@evaluateJavascript
            val parts = r?.trim('"')?.split(',', limit = 5) ?: return@evaluateJavascript
            val t = parts.getOrNull(0)?.toIntOrNull() ?: return@evaluateJavascript
            val dur = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val href = parts.getOrNull(4).orEmpty()
            if (!href.contains(ytId)) return@evaluateJavascript // another video was opened on the page
            val paused = parts.getOrNull(3) == "1"
            lastSeen = System.currentTimeMillis()
            val step = t - lastT
            val listened = if (lastT >= 0 && !paused && step in 1..12) step else 0
            if (t > 0) QuranListen.progress(ytId, t, dur, listened)
            stt(!paused || (lastT >= 0 && t != lastT))
            lastT = t
            if (parts.getOrNull(2) == "1" && !ended) {
                ended = true
                QuranListen.complete(ytId)
                val nx = QuranListen.next(ytId)
                if (nx != null) {
                    toast(ctx, "Next: ${nx.title}")
                    onChange(nx.ytId)
                    w.loadUrl(urlFor(nx))
                } else toast(ctx, "Alhamdulillah — playlist completed 🎉")
            }
        }
    }
    LaunchedEffect(web, ytId) {
        val w = web ?: return@LaunchedEffect
        while (true) {
            delay(3_000); poll(w)
            // No answer from the player for 20 s: treat it as stopped.
            if (System.currentTimeMillis() - lastSeen > 20_000) stt(false)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            closed = true
            stt(false)
            if (com.progresspal.app.data.AutoTimers.on("quran")) { QuranListen.timerStopped(); SimpleTimeTracker.stop(act) }
            web?.let { w ->
                // Save the place, stop the sound, then close the player.
                w.evaluateJavascript("(function(){" + pick + "if(!v)return '';var t=Math.floor(v.currentTime);v.pause();return t+','+Math.floor(v.duration||0)+','+location.href;})()") { r ->
                    val p = r?.trim('"')?.split(',', limit = 3)
                    val t = p?.getOrNull(0)?.toIntOrNull()
                    if (t != null && t > 0 && p.getOrNull(2).orEmpty().contains(ytId) && !ended)
                        QuranListen.progress(ytId, t, p.getOrNull(1)?.toIntOrNull() ?: 0, 0)
                    runCatching { w.destroy() }
                }
                w.onPause()
                w.postDelayed({ runCatching { w.destroy() } }, 2_000)
            }
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(16.dp)).background(Pal.c.card).padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(v.title, fontWeight = FontWeight.Bold, color = Pal.c.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("Today ${dur(QuranListen.today(d))}" + if (sttOn) " · ⏱ ${act.name} running" else " · ⏸ timer stopped", fontSize = 11.sp, color = if (sttOn) QGreen else Pal.c.mutedForeground)
                }
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Close", tint = Pal.c.foreground) }
            }
            Box(Modifier.fillMaxWidth().height(460.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black)) {
                AndroidView(
                    factory = { c ->
                        WebView(c).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : android.webkit.WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, req: android.webkit.WebResourceRequest): Boolean {
                                    val host = req.url.host ?: return false
                                    if (host.endsWith("youtube.com") || host.endsWith("google.com") || host.endsWith("youtu.be")) return false
                                    runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, req.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    return true
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onShowCustomView(view: android.view.View, callback: CustomViewCallback) { fullView = view; fullCallback = callback }
                                override fun onHideCustomView() { fullView = null; fullCallback = null }
                            }
                            loadUrl(urlFor(v))
                            web = this
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            fullView?.let { fv ->
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { fullCallback?.onCustomViewHidden(); fullView = null },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                ) {
                    AndroidView(factory = { (fv.parent as? android.view.ViewGroup)?.removeView(fv); fv }, modifier = Modifier.fillMaxSize().background(Color.Black))
                }
            }
            Text(
                "Saved at ${clock(v.positionS)}" + (if (v.durationS > 0) " / ${clock(v.durationS)}" else "") + " · saves every 3 s, the next video starts by itself",
                Modifier.padding(top = 6.dp), fontSize = 11.sp, color = Pal.c.mutedForeground,
            )
        }
    }
}

/** Analytics: daily listening for the last 7/30/90 days, with the goal line and a few totals. */
@Composable
private fun QuranAnalytics(d: com.progresspal.app.data.QuranData) {
    var range by remember { mutableStateOf(7) }
    val today = LocalDate.now()
    val map = d.days.associate { it.date to it.seconds }
    val days = (range - 1 downTo 0).map { today.minusDays(it.toLong()) }
    val vals = days.map { map[it.toString()] ?: 0 }
    val sum = vals.sum()
    val active = vals.count { it > 0 }
    val best = vals.maxOrNull() ?: 0
    val bestDay = days.getOrNull(vals.indexOf(best))
    val hit = vals.count { it >= d.dailyTargetS }
    val month = d.days.filter { it.date.startsWith(today.toString().take(7)) }.sumOf { it.seconds }
    val max = maxOf(best, d.dailyTargetS, 60).toFloat()
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val muted = Pal.c.mutedForeground
    val grid = Pal.c.muted

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Pal.c.card).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("📊 Daily listening", fontWeight = FontWeight.Bold, color = Pal.c.foreground, modifier = Modifier.weight(1f))
            listOf(7, 30, 90).forEach { r ->
                Text(
                    "${r}d", Modifier.padding(start = 4.dp).clip(CircleShape)
                        .background(if (r == range) QGreen else Pal.c.muted).clickable { range = r }.padding(horizontal = 10.dp, vertical = 4.dp),
                    color = if (r == range) Color.White else Pal.c.foreground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(170.dp)) {
            val left = 34.dp.toPx(); val bottom = size.height - 18.dp.toPx()
            val w = size.width - left
            val slot = w / days.size
            val bw = (slot * if (range == 7) .55f else .7f).coerceAtLeast(2f)
            // grid lines with minute labels
            listOf(0f, .5f, 1f).forEach { f ->
                val y = bottom - bottom * f
                drawLine(grid, androidx.compose.ui.geometry.Offset(left, y), androidx.compose.ui.geometry.Offset(size.width, y), 1f)
                val lab = measurer.measure("${(max * f / 60).toInt()}m", androidx.compose.ui.text.TextStyle(fontSize = 9.sp, color = muted))
                drawText(lab, topLeft = androidx.compose.ui.geometry.Offset(0f, y - lab.size.height / 2))
            }
            vals.forEachIndexed { i, v ->
                val h = bottom * v / max
                val x = left + slot * i + (slot - bw) / 2
                if (v > 0) drawRoundRect(
                    Brush.verticalGradient(listOf(if (v >= d.dailyTargetS) QGold else Color(0xFF34D399), QDeep), startY = bottom - h, endY = bottom),
                    topLeft = androidx.compose.ui.geometry.Offset(x, bottom - h),
                    size = androidx.compose.ui.geometry.Size(bw, h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(bw / 3, bw / 3),
                )
                val showLabel = range == 7 || (range == 30 && i % 5 == 4) || (range == 90 && i % 15 == 14)
                if (showLabel) {
                    val txt = if (range == 7) days[i].dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() } else "${days[i].dayOfMonth}/${days[i].monthValue}"
                    val lab = measurer.measure(txt, androidx.compose.ui.text.TextStyle(fontSize = 9.sp, color = muted))
                    drawText(lab, topLeft = androidx.compose.ui.geometry.Offset(left + slot * i + slot / 2 - lab.size.width / 2, bottom + 3.dp.toPx()))
                }
                if (range == 7 && v > 0) {
                    val lab = measurer.measure("${(v + 30) / 60}m", androidx.compose.ui.text.TextStyle(fontSize = 9.sp, color = muted, fontWeight = FontWeight.Bold))
                    drawText(lab, topLeft = androidx.compose.ui.geometry.Offset(left + slot * i + slot / 2 - lab.size.width / 2, bottom - h - lab.size.height - 2f))
                }
            }
            // goal line
            val gy = bottom - bottom * d.dailyTargetS / max
            drawLine(QGold, androidx.compose.ui.geometry.Offset(left, gy), androidx.compose.ui.geometry.Offset(size.width, gy), 2.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QStat("Total", dur(sum), Modifier.weight(1f))
            QStat("Avg / day", dur(sum / range), Modifier.weight(1f))
            QStat("Goal met", "$hit/$range", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QStat("Days listened", "$active", Modifier.weight(1f))
            QStat("Best day", if (best > 0 && bestDay != null) "${dur(best)} · ${bestDay.dayOfMonth}/${bestDay.monthValue}" else "—", Modifier.weight(1f))
            QStat("This month", dur(month), Modifier.weight(1f))
        }
    }
}

@Composable
private fun QStat(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(QGreen.copy(alpha = .10f)).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(value, color = Pal.c.foreground, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, color = Pal.c.mutedForeground, fontSize = 10.sp)
    }
}

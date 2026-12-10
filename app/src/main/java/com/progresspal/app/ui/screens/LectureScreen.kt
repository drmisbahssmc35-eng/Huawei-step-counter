package com.progresspal.app.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.LVideo
import com.progresspal.app.data.LectureData
import com.progresspal.app.data.Lectures
import com.progresspal.app.data.QuranListen
import com.progresspal.app.data.SimpleTimeTracker
import com.progresspal.app.data.YtItem
import com.progresspal.app.ui.components.toast
import com.progresspal.app.ui.theme.Pal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

private val LAccent = Color(0xFF14B8A6)
private val LDeep = Color(0xFF1E3A8A)
private val LGold = Color(0xFFF5C451)

private fun clock(s: Int): String {
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** 2h 05m · 45m · 30s */
private fun dur(s: Int): String {
    val h = s / 3600; val m = (s % 3600) / 60
    return when { h > 0 -> "${h}h %02dm".format(m); m > 0 -> "${m}m"; else -> "${s}s" }
}

private fun shortDur(s: Float): String = when {
    s >= 3600 -> (if (s % 3600 == 0f) "%.0fh" else "%.1fh").format(s / 3600)
    s >= 60 -> "%.0fm".format(s / 60)
    else -> "%.0fs".format(s)
}

private val thumbCache = android.util.LruCache<String, ImageBitmap>(120)

/** YouTube thumbnail, loaded once and kept in memory. */
@Composable
private fun YtThumb(id: String, modifier: Modifier) {
    val bmp by produceState<ImageBitmap?>(thumbCache.get(id), id) {
        if (value == null) value = withContext(Dispatchers.IO) {
            runCatching {
                java.net.URL("https://i.ytimg.com/vi/$id/mqdefault.jpg").openStream().use { android.graphics.BitmapFactory.decodeStream(it) }?.asImageBitmap()
            }.getOrNull()
        }?.also { thumbCache.put(id, it) }
    }
    Box(modifier.background(Color(0xFF111827)), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text("▶", color = Color.White.copy(alpha = .5f))
    }
}

/** Islamic Lectures: topic playlists of YouTube lectures, watched inside the app with time tracking and analytics. */
@Composable
fun LectureScreen(onBack: () -> Unit) {
    val d by Lectures.data.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf<String?>(null) }
    val share by Lectures.pendingShare.collectAsStateWithLifecycle()
    LaunchedEffect(share) { share?.let { adding = it; Lectures.pendingShare.value = null } }
    LaunchedEffect(playing) { if (playing == null) Lectures.stopLeftoverTimer() }
    val total = d.buckets.sumOf { it.seconds }

    Column(Modifier.fillMaxSize().background(Pal.c.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground) }
            Column(Modifier.weight(1f)) {
                Text("Islamic Lectures", fontWeight = FontWeight.Bold, fontSize = 21.sp, color = Pal.c.foreground)
                Text("🎓 ${d.videos.size} lectures · ${d.playlists.size} playlists · ${dur(total)} in all", fontSize = 12.sp, color = Pal.c.mutedForeground)
            }
            TextButton(onClick = { adding = "" }) { Text("＋ Add", color = LAccent, fontWeight = FontWeight.Bold) }
        }
        Row(
            Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(CircleShape).background(Pal.c.card).padding(4.dp),
        ) {
            listOf("📚 Library", "📊 Analytics").forEachIndexed { i, t ->
                Text(
                    t, Modifier.weight(1f).clip(CircleShape).background(if (tab == i) LAccent else Color.Transparent)
                        .clickable { tab = i }.padding(vertical = 9.dp),
                    color = if (tab == i) Color.White else Pal.c.foreground, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, fontSize = 14.sp,
                )
            }
        }
        if (tab == 0) Library(d, onPlay = { playing = it }, onAdd = { adding = "" }) else LectureAnalytics(d)
    }

    playing?.let { id -> LecturePlayer(id, onChange = { playing = it }) { playing = null } }
    adding?.let { txt -> AddDialog(d, txt) { adding = null } }
}

@Composable
private fun Library(d: LectureData, onPlay: (String) -> Unit, onAdd: () -> Unit) {
    var sel by rememberSaveable { mutableStateOf<Long?>(null) }
    var editGoal by remember { mutableStateOf(false) }
    var editList by remember { mutableStateOf<Long?>(null) }
    var newList by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var syncing by remember { mutableStateOf(false) }
    if (sel != null && d.playlists.none { it.id == sel }) sel = null
    val today = Lectures.today(d)
    val cont = Lectures.continueVideo(d)
    val list = Lectures.playlistVideos(d, sel)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(LDeep, LAccent))).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("TODAY", color = Color.White.copy(alpha = .75f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(dur(today), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                        Text("of ${dur(d.dailyTargetS)} goal ✎", color = Color.White.copy(alpha = .85f), fontSize = 12.sp, modifier = Modifier.clickable { editGoal = true })
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        val st = Lectures.streak(d)
                        Text("🔥 $st day" + if (st == 1) "" else "s", color = LGold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("streak", color = Color.White.copy(alpha = .75f), fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                val f = (today.toFloat() / d.dailyTargetS.coerceAtLeast(1)).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Color.Black.copy(alpha = .25f))) {
                    Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(CircleShape).background(LGold))
                }
            }
        }
        if (cont != null) item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Pal.c.card).clickable { onPlay(cont.ytId) }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    YtThumb(cont.ytId, Modifier.width(120.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)))
                    Box(Modifier.align(Alignment.Center).size(36.dp).clip(CircleShape).background(LAccent), contentAlignment = Alignment.Center) {
                        Text("▶", color = Color.White, fontSize = 16.sp)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Continue watching", color = LAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(cont.title, color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                    Text("from ${clock(cont.positionS)}" + if (cont.durationS > 0) " / ${clock(cont.durationS)}" else "", color = Pal.c.mutedForeground, fontSize = 11.sp)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PlaylistButton("All lectures", d.videos.size, d.buckets.sumOf { it.seconds }, LAccent, sel == null) { sel = null }
                d.playlists.forEach { p ->
                    PlaylistButton(
                        p.name, d.videos.count { it.playlistId == p.id },
                        d.buckets.filter { it.playlistId == p.id }.sumOf { it.seconds }, Color(p.color), sel == p.id,
                    ) { sel = if (sel == p.id) null else p.id }
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { newList = true }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Text("＋  New playlist", color = LAccent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
            }
        }
        sel?.let { id ->
            val p = d.playlists.first { it.id == id }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(p.color)))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.Bold, color = Pal.c.foreground, fontSize = 17.sp)
                        val secs = d.buckets.filter { it.playlistId == id }.sumOf { it.seconds }
                        val vids = d.videos.filter { it.playlistId == id }
                        Text("${vids.count { it.completed }}/${vids.size} done · ${dur(secs)} watched", fontSize = 11.sp, color = Pal.c.mutedForeground)
                    }
                    if (p.ytListId != null) {
                        if (syncing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LAccent)
                        else TextButton(onClick = {
                            syncing = true
                            scope.launch {
                                runCatching { QuranListen.fetchPlaylist(p.ytListId) }
                                    .onSuccess { toast(ctx, "${Lectures.addVideos(p.id, it)} new videos") }
                                    .onFailure { toast(ctx, "Couldn't load: ${it.message}") }
                                syncing = false
                            }
                        }) { Text("↻", color = LAccent, fontSize = 18.sp) }
                    }
                    TextButton(onClick = { editList = id }) { Text("✎ Edit", color = LAccent) }
                }
            }
        }
        if (list.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🎓", fontSize = 40.sp)
                Text("No lectures here yet", color = Pal.c.foreground, fontWeight = FontWeight.Bold)
                Text(
                    "Tap ＋ Add and paste a YouTube video or playlist link — or in the YouTube app tap Share → Progress Pal.",
                    color = Pal.c.mutedForeground, textAlign = TextAlign.Center, fontSize = 13.sp,
                )
                TextButton(onClick = onAdd) { Text("＋ Add lectures", color = LAccent, fontWeight = FontWeight.Bold) }
            }
        }
        items(list, key = { it.ytId }) { v -> LRow(v, d, showList = sel == null, onPlay = { onPlay(v.ytId) }) }
    }

    if (editGoal) {
        var t by remember { mutableStateOf((d.dailyTargetS / 60).toString()) }
        AlertDialog(
            onDismissRequest = { editGoal = false },
            title = { Text("Daily goal") },
            text = { OutlinedTextField(t, { t = it.filter(Char::isDigit) }, label = { Text("Minutes per day") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { t.toIntOrNull()?.let { Lectures.setTarget(it * 60) }; editGoal = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editGoal = false }) { Text("Cancel") } },
        )
    }
    if (newList) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newList = false },
            title = { Text("New playlist") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Topic (e.g. Tafsir, Seerah, Fiqh)") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { sel = Lectures.addPlaylist(name); newList = false }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { newList = false }) { Text("Cancel") } },
        )
    }
    editList?.let { id ->
        val p = d.playlists.firstOrNull { it.id == id }
        if (p == null) { editList = null; return@let }
        var name by remember(id) { mutableStateOf(p.name) }
        var color by remember(id) { mutableStateOf(p.color) }
        var confirmDel by remember(id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { editList = null },
            title = { Text("Edit playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Lectures.COLORS.forEach { c ->
                            Box(
                                Modifier.size(if (c == color) 30.dp else 24.dp).clip(CircleShape).background(Color(c)).clickable { color = c },
                            )
                        }
                    }
                    if (confirmDel) Text("Delete \"${p.name}\"? Its videos move to another playlist; watch time is kept.", color = Color(0xFFEF4444), fontSize = 13.sp)
                    TextButton(onClick = {
                        if (!confirmDel) confirmDel = true else { Lectures.deletePlaylist(id); editList = null }
                    }) { Text(if (confirmDel) "Yes, delete playlist" else "🗑 Delete playlist", color = Color(0xFFEF4444)) }
                }
            },
            confirmButton = { TextButton(onClick = { Lectures.renamePlaylist(id, name); Lectures.setColor(id, color); editList = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editList = null }) { Text("Cancel") } },
        )
    }
}

/** One playlist as a full-width button: colour, name, number of lectures and time watched. */
@Composable
private fun PlaylistButton(name: String, count: Int, seconds: Int, color: Color, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (selected) color.copy(alpha = .18f) else Pal.c.card)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(4.dp).height(28.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = Pal.c.foreground, fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$count lecture" + (if (count == 1) "" else "s") + " · ${dur(seconds)} watched", color = Pal.c.mutedForeground, fontSize = 11.sp)
        }
        Text(if (selected) "✓" else "›", color = if (selected) color else Pal.c.mutedForeground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Chip(text: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(if (selected) color else Pal.c.card).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!selected) { Box(Modifier.size(8.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(6.dp)) }
        Text(text, color = if (selected) Color.White else Pal.c.foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun LRow(v: LVideo, d: LectureData, showList: Boolean, onPlay: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var moveMenu by remember { mutableStateOf(false) }
    val p = d.playlists.firstOrNull { it.id == v.playlistId }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Pal.c.card).clickable(onClick = onPlay).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(112.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))) {
            YtThumb(v.ytId, Modifier.fillMaxSize())
            if (v.durationS > 0) Text(
                clock(v.durationS), Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = .75f)).padding(horizontal = 4.dp),
                color = Color.White, fontSize = 10.sp,
            )
            if (v.completed) Box(Modifier.align(Alignment.TopStart).padding(4.dp).size(20.dp).clip(CircleShape).background(LAccent), contentAlignment = Alignment.Center) {
                Text("✓", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            val f = when { v.completed -> 1f; v.durationS > 0 -> (v.positionS.toFloat() / v.durationS).coerceIn(0f, 1f); else -> 0f }
            if (f > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(f).height(3.dp).background(Color(0xFFEF4444)))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(v.title, color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (showList && p != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color(p.color)))
                Spacer(Modifier.width(4.dp))
                Text(p.name, color = Pal.c.mutedForeground, fontSize = 11.sp, maxLines = 1)
            }
            Text(
                when {
                    v.completed -> "Watched"
                    v.positionS > 0 && v.durationS > 0 -> "▶ ${v.positionS * 100 / v.durationS}% watched · saved at ${clock(v.positionS)}"
                    v.positionS > 0 -> "Saved at ${clock(v.positionS)}"
                    else -> "Not started"
                },
                color = if (v.completed) LAccent else Pal.c.mutedForeground, fontSize = 11.sp,
            )
        }
        Box {
            TextButton(onClick = { menu = true }) { Text("⋮", color = Pal.c.mutedForeground, fontSize = 18.sp) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Watch from the beginning") }, onClick = { menu = false; Lectures.restart(v.ytId) })
                if (!v.completed) DropdownMenuItem(text = { Text("Mark as watched") }, onClick = { menu = false; Lectures.markDone(v.ytId) })
                if (d.playlists.size > 1) DropdownMenuItem(text = { Text("Move to playlist…") }, onClick = { menu = false; moveMenu = true })
                DropdownMenuItem(text = { Text("Remove", color = Color(0xFFEF4444)) }, onClick = { menu = false; Lectures.remove(v.ytId) })
            }
            DropdownMenu(expanded = moveMenu, onDismissRequest = { moveMenu = false }) {
                d.playlists.filter { it.id != v.playlistId }.forEach { pl ->
                    DropdownMenuItem(text = { Text(pl.name) }, onClick = { moveMenu = false; Lectures.move(v.ytId, pl.id) })
                }
            }
        }
    }
}

/** Add YouTube videos or a whole YouTube playlist to one of the topic playlists. */
@Composable
private fun AddDialog(d: LectureData, initial: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(initial) }
    var target by remember { mutableStateOf<Long?>(d.playlists.firstOrNull()?.id) }
    var newName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val ids = Lectures.ids(text)
    val listId = Lectures.listId(text)
    var whole by remember(listId) { mutableStateOf(listId != null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDone() },
        title = { Text("Add lectures") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth().height(110.dp),
                    label = { Text("YouTube link(s) — video or playlist") },
                )
                Text(
                    when {
                        listId != null && whole -> "📃 YouTube playlist — all its videos will be added"
                        ids.isNotEmpty() -> "🎬 ${ids.size} video" + if (ids.size > 1) "s found" else " found"
                        text.isBlank() -> "Paste one or more links (one per line)."
                        else -> "No YouTube link found"
                    },
                    fontSize = 12.sp, color = Pal.c.mutedForeground,
                )
                if (listId != null && ids.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { whole = !whole }) {
                    Checkbox(whole, { whole = it })
                    Text("Add the whole playlist", fontSize = 13.sp)
                }
                Text("Add to", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(d.playlists, key = { it.id }) { p -> Chip(p.name, Color(p.color), target == p.id) { target = p.id } }
                    item { Chip("＋ New", LAccent, target == null) { target = null } }
                }
                if (target == null) OutlinedTextField(newName, { newName = it }, label = { Text("New playlist name") }, singleLine = true)
                if (busy) Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LAccent)
                    Spacer(Modifier.width(8.dp)); Text("Reading YouTube…", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && (ids.isNotEmpty() || listId != null), onClick = {
                busy = true
                scope.launch {
                    runCatching {
                        val items: List<YtItem> = if (listId != null && (whole || ids.isEmpty())) QuranListen.fetchPlaylist(listId)
                        else ids.map { YtItem(it, QuranListen.videoTitle(it) ?: "Lecture", 0) }
                        val pid = target ?: Lectures.addPlaylist(
                            newName.ifBlank { if (listId != null && whole) "Imported playlist" else "New playlist" },
                            if (listId != null && whole) listId else null,
                        )
                        Lectures.addVideos(pid, items) to items.size
                    }.onSuccess { (n, all) -> toast(ctx, if (n == all) "Added $n lecture" + (if (n == 1) "" else "s") else "Added $n new · ${all - n} already in the library"); onDone() }
                        .onFailure { toast(ctx, "Couldn't add: ${it.message}") }
                    busy = false
                }
            }) { Text("Add", color = LAccent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDone) { Text("Cancel") } },
    )
}

// ───────────────────────────── Analytics ─────────────────────────────

private enum class LRange(val label: String) { HOUR("Hour"), DAY("Day"), WEEK("Week"), MONTH("Month"), YEAR("Year"), LIFE("Lifetime") }

/** One chart window: its slots, which slot an hour falls in, and its title. */
private class LWindow(val title: String, val labels: List<String>, val tips: List<String>, val unit: String, val index: (LocalDateTime) -> Int)

private val dm = DateTimeFormatter.ofPattern("d MMM")
private val dmy = DateTimeFormatter.ofPattern("d MMM yyyy")

private fun window(r: LRange, offset: Int): LWindow {
    val now = LocalDate.now()
    return when (r) {
        LRange.HOUR -> {
            val day = now.minusDays(offset.toLong())
            LWindow(
                if (offset == 0) "Today · ${day.format(dm)}" else if (offset == 1) "Yesterday · ${day.format(dm)}" else day.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")),
                (0..23).map { if (it % 3 == 0) "%02d".format(it) else "" },
                (0..23).map { "%02d:00–%02d:00".format(it, (it + 1) % 24) }, "hour",
            ) { t -> if (t.toLocalDate() == day) t.hour else -1 }
        }
        LRange.DAY -> {
            val end = now.minusDays(30L * offset); val start = end.minusDays(29)
            val days = (0..29).map { start.plusDays(it.toLong()) }
            LWindow(
                "${start.format(dm)} – ${end.format(dmy)}",
                days.mapIndexed { i, x -> if (i % 5 == 4 || i == 0) "${x.dayOfMonth}/${x.monthValue}" else "" },
                days.map { it.format(DateTimeFormatter.ofPattern("EEE, d MMM")) }, "day",
            ) { t -> ChronoUnit.DAYS.between(start, t.toLocalDate()).toInt().takeIf { it in 0..29 } ?: -1 }
        }
        LRange.WEEK -> {
            val endW = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY)).minusWeeks(12L * offset)
            val startW = endW.minusWeeks(11)
            val weeks = (0..11).map { startW.plusWeeks(it.toLong()) }
            LWindow(
                "${startW.format(dm)} – ${endW.plusDays(6).format(dmy)}",
                weeks.mapIndexed { i, x -> if (i % 2 == 0) "${x.dayOfMonth}/${x.monthValue}" else "" },
                weeks.map { "Week of ${it.format(dm)}" }, "week",
            ) { t -> (ChronoUnit.DAYS.between(startW, t.toLocalDate()) / 7).toInt().takeIf { ChronoUnit.DAYS.between(startW, t.toLocalDate()) >= 0 && it in 0..11 } ?: -1 }
        }
        LRange.MONTH -> {
            val endM = now.withDayOfMonth(1).minusMonths(12L * offset); val startM = endM.minusMonths(11)
            val months = (0..11).map { startM.plusMonths(it.toLong()) }
            LWindow(
                "${startM.format(DateTimeFormatter.ofPattern("MMM yyyy"))} – ${endM.format(DateTimeFormatter.ofPattern("MMM yyyy"))}",
                months.map { it.format(DateTimeFormatter.ofPattern("MMM")).take(3) },
                months.map { it.format(DateTimeFormatter.ofPattern("MMMM yyyy")) }, "month",
            ) { t -> ((t.year - startM.year) * 12 + t.monthValue - startM.monthValue).takeIf { it in 0..11 } ?: -1 }
        }
        else -> {
            val endY = now.year - 6 * offset; val startY = endY - 5
            LWindow("$startY – $endY", (startY..endY).map { "$it" }, (startY..endY).map { "Year $it" }, "year") { t -> (t.year - startY).takeIf { it in 0..5 } ?: -1 }
        }
    }
}

private fun slotTotals(d: LectureData, w: LWindow): List<Map<Long, Int>> {
    val out = List(w.labels.size) { mutableMapOf<Long, Int>() }
    d.buckets.forEach { b ->
        val t = Lectures.hourOf(b) ?: return@forEach
        val i = w.index(t)
        if (i >= 0) out[i][b.playlistId] = (out[i][b.playlistId] ?: 0) + b.seconds
    }
    return out
}

@Composable
private fun LectureAnalytics(d: LectureData) {
    var range by rememberSaveable { mutableStateOf(LRange.DAY) }
    var offset by remember(range) { mutableIntStateOf(0) }
    val colorOf = d.playlists.associate { it.id to Color(it.color) }
    var editTime by remember { mutableStateOf(false) }
    if (editTime) EditTimeDialog(d) { editTime = false }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(LRange.values().toList()) { r -> Chip(r.label, LAccent, r == range) { range = r } }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Pal.c.card).clickable { editTime = true }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("✎", fontSize = 18.sp, color = LAccent)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Add / edit watch time", fontWeight = FontWeight.SemiBold, color = Pal.c.foreground, fontSize = 14.sp)
                    Text("For time watched outside the app, or to correct a day", fontSize = 11.sp, color = Pal.c.mutedForeground)
                }
                Text("›", fontSize = 18.sp, color = Pal.c.mutedForeground)
            }
        }
        if (range == LRange.LIFE) {
            item { Lifetime(d, colorOf) }
        } else {
            val w = window(range, offset)
            val slots = slotTotals(d, w)
            val vals = slots.map { it.values.sum() }
            val prev = slotTotals(d, window(range, offset + 1)).sumOf { it.values.sum() }
            val sum = vals.sum()
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Pal.c.card).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { offset++ }) { Text("‹", fontSize = 22.sp, color = LAccent) }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(w.title, fontWeight = FontWeight.SemiBold, color = Pal.c.foreground, fontSize = 13.sp, textAlign = TextAlign.Center)
                            Text(dur(sum), fontWeight = FontWeight.ExtraBold, color = Pal.c.foreground, fontSize = 26.sp)
                            if (prev > 0 || sum > 0) {
                                val ch = if (prev == 0) null else ((sum - prev) * 100f / prev)
                                Text(
                                    when { ch == null -> "new this period"; ch >= 0 -> "▲ %.0f%% vs previous".format(ch); else -> "▼ %.0f%% vs previous".format(-ch) },
                                    color = if (ch == null || ch >= 0) LAccent else Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        TextButton(onClick = { if (offset > 0) offset-- }, enabled = offset > 0) { Text("›", fontSize = 22.sp, color = if (offset > 0) LAccent else Pal.c.muted) }
                    }
                    Spacer(Modifier.height(8.dp))
                    StackedBars(
                        w.labels, w.tips,
                        slots.map { m -> d.playlists.mapNotNull { p -> m[p.id]?.let { colorOf[p.id]!! to it } } + m.filterKeys { k -> d.playlists.none { it.id == k } }.values.map { Color.Gray to it } },
                        goal = if (range == LRange.DAY) d.dailyTargetS else null,
                    )
                    Spacer(Modifier.height(12.dp))
                    val active = vals.count { it > 0 }
                    val best = vals.maxOrNull() ?: 0
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Stat("Avg / ${w.unit}", dur(sum / vals.size.coerceAtLeast(1)), Modifier.weight(1f))
                        Stat("Active ${w.unit}s", "$active / ${vals.size}", Modifier.weight(1f))
                        Stat("Best ${w.unit}", if (best > 0) dur(best) else "—", Modifier.weight(1f), if (best > 0) w.tips[vals.indexOf(best)] else null)
                    }
                    if (range == LRange.DAY) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Stat("Goal met", "${vals.count { it >= d.dailyTargetS }} days", Modifier.weight(1f))
                            Stat("Avg active day", if (active > 0) dur(sum / active) else "—", Modifier.weight(1f))
                            Stat("Lectures done", "${d.videos.count { it.completed }}", Modifier.weight(1f))
                        }
                    }
                }
            }
            item { Topics(d, slots.fold(mutableMapOf<Long, Int>()) { acc, m -> m.forEach { (k, v) -> acc[k] = (acc[k] ?: 0) + v }; acc }, "Topics in this period") }
        }
    }
}

/** Type the minutes watched per playlist on any day; saved into the analytics. */
@Composable
private fun EditTimeDialog(d: LectureData, onDone: () -> Unit) {
    var date by remember { mutableStateOf(LocalDate.now()) }
    var hour by remember { mutableStateOf(LocalDateTime.now().hour.toString()) }
    val fields = remember(date) {
        androidx.compose.runtime.mutableStateMapOf<Long, String>().apply {
            d.playlists.forEach { p -> put(p.id, (Lectures.daySeconds(d, date, p.id) / 60).toString()) }
        }
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Watch time") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.androidxVerticalScroll()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { date = date.minusDays(1) }) { Text("‹", fontSize = 22.sp, color = LAccent) }
                    Text(
                        if (date == LocalDate.now()) "Today · ${date.format(dm)}" else date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")),
                        Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(onClick = { if (date < LocalDate.now()) date = date.plusDays(1) }, enabled = date < LocalDate.now()) { Text("›", fontSize = 22.sp, color = LAccent) }
                }
                Text("Minutes watched on this day, per playlist:", fontSize = 12.sp, color = Pal.c.mutedForeground)
                d.playlists.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(p.color)))
                        Spacer(Modifier.width(8.dp))
                        Text(p.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                        OutlinedTextField(
                            fields[p.id].orEmpty(), { v -> fields[p.id] = v.filter(Char::isDigit).take(4) },
                            Modifier.width(96.dp), singleLine = true, suffix = { Text("min") },
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Added time counts at hour (0–23)", Modifier.weight(1f), fontSize = 12.sp, color = Pal.c.mutedForeground)
                    OutlinedTextField(
                        hour, { v -> hour = v.filter(Char::isDigit).take(2) }, Modifier.width(96.dp), singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val h = hour.toIntOrNull()?.coerceIn(0, 23) ?: 12
                d.playlists.forEach { p ->
                    val m = fields[p.id]?.toIntOrNull() ?: return@forEach
                    if (m != Lectures.daySeconds(d, date, p.id) / 60) Lectures.setDay(date, p.id, m * 60, h)
                }
                onDone()
            }) { Text("Save", color = LAccent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

@Composable
private fun Modifier.androidxVerticalScroll(): Modifier = this.verticalScroll(rememberScrollState())

@Composable
private fun Lifetime(d: LectureData, colorOf: Map<Long, Color>) {
    val total = d.buckets.sumOf { it.seconds }
    val byDay = d.buckets.groupBy { it.hour.take(10) }.mapValues { e -> e.value.sumOf { it.seconds } }.filterValues { it > 0 }
    val first = byDay.keys.minOrNull()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val bestDay = byDay.maxByOrNull { it.value }
    val sinceDays = first?.let { ChronoUnit.DAYS.between(it, LocalDate.now()).toInt() + 1 } ?: 0
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(LDeep, LAccent))).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("LIFETIME", color = Color.White.copy(alpha = .75f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(dur(total), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                if (first != null) "of Islamic lectures since ${first.format(dmy)}" else "Start a lecture to begin your record",
                color = Color.White.copy(alpha = .85f), fontSize = 12.sp,
            )
            Text("≈ %.1f hours".format(total / 3600f), color = LGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("Days active", "${byDay.size}", Modifier.weight(1f))
            Stat("Avg / active day", if (byDay.isNotEmpty()) dur(total / byDay.size) else "—", Modifier.weight(1f))
            Stat("Avg / day", if (sinceDays > 0) dur(total / sinceDays) else "—", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("Current streak", "${Lectures.streak(d)} days", Modifier.weight(1f))
            Stat("Longest streak", "${Lectures.longestStreak(d)} days", Modifier.weight(1f))
            Stat("Lectures done", "${d.videos.count { it.completed }}/${d.videos.size}", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("Best day", bestDay?.let { dur(it.value) } ?: "—", Modifier.weight(1f), bestDay?.let { runCatching { LocalDate.parse(it.key).format(dmy) }.getOrNull() })
            Stat("This year", dur(d.buckets.filter { it.hour.startsWith(LocalDate.now().year.toString()) }.sumOf { it.seconds }), Modifier.weight(1f))
            Stat("Playlists", "${d.playlists.size}", Modifier.weight(1f))
        }
        // When in the day
        val hours = List(24) { h -> d.buckets.filter { it.hour.takeLast(2).toIntOrNull() == h }.sumOf { it.seconds } }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Pal.c.card).padding(14.dp)) {
            Text("🕰 When you watch", fontWeight = FontWeight.Bold, color = Pal.c.foreground)
            val peak = hours.indexOf(hours.max())
            Text(if (total > 0) "Most often %02d:00–%02d:00".format(peak, (peak + 1) % 24) else "No data yet", fontSize = 11.sp, color = Pal.c.mutedForeground)
            Spacer(Modifier.height(8.dp))
            StackedBars(
                (0..23).map { if (it % 3 == 0) "%02d".format(it) else "" }, (0..23).map { "%02d:00–%02d:00 (all time)".format(it, (it + 1) % 24) },
                hours.map { listOf(LAccent to it) }, goal = null, height = 130,
            )
        }
        // By year
        val years = d.buckets.groupBy { it.hour.take(4) }.mapValues { e -> e.value.sumOf { it.seconds } }.toSortedMap()
        if (years.isNotEmpty()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Pal.c.card).padding(14.dp)) {
            Text("📅 By year", fontWeight = FontWeight.Bold, color = Pal.c.foreground)
            Spacer(Modifier.height(8.dp))
            StackedBars(years.keys.toList(), years.keys.map { "Year $it" }, years.values.map { listOf(LGold to it) }, goal = null, height = 130)
        }
        Topics(d, d.buckets.groupBy { it.playlistId }.mapValues { e -> e.value.sumOf { it.seconds } }, "Topics · all time")
    }
}

@Composable
private fun Topics(d: LectureData, secs: Map<Long, Int>, title: String) {
    val total = secs.values.sum()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Pal.c.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("🏷 $title", fontWeight = FontWeight.Bold, color = Pal.c.foreground)
        if (total == 0) Text("Nothing watched in this period.", color = Pal.c.mutedForeground, fontSize = 12.sp)
        d.playlists.map { it to (secs[it.id] ?: 0) }.filter { it.second > 0 }.sortedByDescending { it.second }.forEach { (p, s) ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(p.color)))
                    Spacer(Modifier.width(6.dp))
                    Text(p.name, Modifier.weight(1f), color = Pal.c.foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${dur(s)} · ${s * 100 / total}%", color = Pal.c.mutedForeground, fontSize = 12.sp)
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Pal.c.muted)) {
                    Box(Modifier.fillMaxWidth(s.toFloat() / total).fillMaxHeight().clip(CircleShape).background(Color(p.color)))
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, sub: String? = null) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(LAccent.copy(alpha = .10f)).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(value, color = Pal.c.foreground, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, color = Pal.c.mutedForeground, fontSize = 10.sp, maxLines = 1)
        if (sub != null) Text(sub, color = Pal.c.mutedForeground, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Bar chart with one stacked bar per slot (one colour per topic). Tap a bar to see its value. */
@Composable
private fun StackedBars(labels: List<String>, tips: List<String>, stacks: List<List<Pair<Color, Int>>>, goal: Int?, height: Int = 190) {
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
                val lab = measurer.measure(shortDur(max / 1.08f * f), TextStyle(fontSize = 9.sp, color = muted))
                drawText(lab, topLeft = Offset(0f, y - lab.size.height / 2))
            }
            stacks.forEachIndexed { i, s ->
                val x = left + slot * i + (slot - bw) / 2
                var y = bottom
                if (i == sel) drawRoundRect(LAccent.copy(alpha = .12f), Offset(left + slot * i, 0f), Size(slot, bottom), CornerRadius(6f, 6f))
                s.forEachIndexed { k, (c, v) ->
                    val h = bottom * v / max
                    if (h <= 0f) return@forEachIndexed
                    val top = k == s.lastIndex
                    drawRoundRect(c, Offset(x, y - h), Size(bw, h), if (top) CornerRadius(bw / 3, bw / 3) else CornerRadius.Zero)
                    y -= h
                }
                if (labels[i].isNotEmpty()) {
                    val lab = measurer.measure(labels[i], TextStyle(fontSize = 9.sp, color = muted))
                    drawText(lab, topLeft = Offset(left + slot * i + slot / 2 - lab.size.width / 2, bottom + 3.dp.toPx()))
                }
            }
            if (goal != null && goal > 0) {
                val gy = bottom - bottom * goal / max
                drawLine(LGold, Offset(left, gy), Offset(size.width, gy), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LecturePlayer(ytId: String, onChange: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val d by Lectures.data.collectAsStateWithLifecycle()
    val v = d.videos.firstOrNull { it.ytId == ytId } ?: return
    // Simple Time Tracker follows the player: running while the video plays, stopped when it is paused or closed.
    val act = remember {
        SimpleTimeTracker.cache.value.activities.firstOrNull {
            val n = it.name.lowercase()
            listOf("lecture", "bayan", "bayaan", "waz", "islamic", "লেকচার", "বয়ান", "বয়ান", "ওয়াজ", "ওয়াজ").any { k -> n.contains(k) }
        } ?: com.progresspal.app.data.SttActivity(-8L, "Islamic Lecture")
    }
    var sttOn by remember { mutableStateOf(SimpleTimeTracker.isRunning(act.id)) }
    var closed by remember { mutableStateOf(false) }
    fun stt(on: Boolean) {
        if (on && closed) return // a late player reading after closing must not start the timer again
        if (on && !com.progresspal.app.data.AutoTimers.on("lectures")) return // automatic timer turned off for this feature
        if (on == sttOn) return
        sttOn = on
        if (on) {
            Lectures.timerStarted(act.name)
            if (!SimpleTimeTracker.isRunning(act.id)) SimpleTimeTracker.start(act, v.title.take(80))
        } else {
            Lectures.timerStopped()
            SimpleTimeTracker.stop(act)
        }
    }
    var lastSeen by remember { mutableStateOf(System.currentTimeMillis()) }

    var web by remember { mutableStateOf<WebView?>(null) }
    var fullView by remember { mutableStateOf<android.view.View?>(null) }
    var fullCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var lastT by remember(ytId) { mutableStateOf(-1) }
    var ended by remember(ytId) { mutableStateOf(false) }
    var resumed by remember(ytId) { mutableStateOf(false) }
    val pick = "var v=document.querySelector('.html5-main-video')||document.querySelector('#movie_player video')||document.querySelector('video');"
    val readJs = "(function(){" + pick + "if(!v)return '';" +
        "return Math.floor(v.currentTime)+','+Math.floor(v.duration||0)+','+(v.ended?1:0)+','+(v.paused?1:0)+','+location.href;})()"

    fun urlFor(x: LVideo) = "https://m.youtube.com/watch?v=${x.ytId}" + if (!x.completed && x.positionS > 5) "&t=${x.positionS}s" else ""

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
            if (!resumed) {
                val want = Lectures.data.value.videos.firstOrNull { it.ytId == ytId }?.takeIf { !it.completed }?.positionS ?: 0
                if (want > 5 && t + 5 < want) {
                    // YouTube ignored the start time: jump to the saved place.
                    w.evaluateJavascript("(function(){" + pick + "if(v)v.currentTime=$want;})()", null)
                    resumed = true; lastT = want
                    return@evaluateJavascript
                }
                if (t > 0) resumed = true
            }
            val step = t - lastT
            val listened = if (lastT >= 0 && !paused && step in 1..12) step else 0
            if (t > 0) Lectures.progress(ytId, t, dur, listened)
            stt(!paused || (lastT >= 0 && t != lastT))
            lastT = t
            if (parts.getOrNull(2) == "1" && !ended) {
                ended = true
                Lectures.complete(ytId)
                val nx = Lectures.next(ytId)
                if (nx != null) {
                    toast(ctx, "Next: ${nx.title}")
                    onChange(nx.ytId)
                    w.loadUrl(urlFor(nx))
                } else toast(ctx, "Playlist finished — Alhamdulillah 🎉")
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
            if (com.progresspal.app.data.AutoTimers.on("lectures")) { Lectures.timerStopped(); SimpleTimeTracker.stop(act) }
            web?.let { w ->
                // Save the place, stop the sound, then close the player.
                w.evaluateJavascript("(function(){" + pick + "if(!v)return '';var t=Math.floor(v.currentTime);v.pause();return t+','+Math.floor(v.duration||0)+','+location.href;})()") { r ->
                    val p = r?.trim('"')?.split(',', limit = 3)
                    val t = p?.getOrNull(0)?.toIntOrNull()
                    if (t != null && t > 0 && p.getOrNull(2).orEmpty().contains(ytId) && !ended)
                        Lectures.progress(ytId, t, p.getOrNull(1)?.toIntOrNull() ?: 0, 0)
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
                    Text("Today ${dur(Lectures.today(d))}" + if (sttOn) " · ⏱ ${act.name} running" else " · ⏸ timer stopped", fontSize = 11.sp, color = if (sttOn) LAccent else Pal.c.mutedForeground)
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


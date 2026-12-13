package com.progresspal.app.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.Idea
import com.progresspal.app.data.IdeaBox
import com.progresspal.app.data.MindNode
import com.progresspal.app.ui.theme.Pal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val IdeaGold = Color(0xFFFFA000)
private fun ideaTime(ms: Long): String = SimpleDateFormat("EEE, d MMM yyyy · h:mm a", Locale.US).format(Date(ms))

/** Idea Box: ideas for future projects as notes with date & time, each with a mind map. */
@Composable
fun IdeaBoxScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { IdeaBox.init(ctx) }
    val d by IdeaBox.data.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var mapId by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Idea?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }

    mapId?.let { id ->
        val idea = d.ideas.firstOrNull { it.id == id }
        if (idea == null) LaunchedEffect(id) { mapId = null } else {
            BackHandler { mapId = null }
            MindMapScreen(idea, onBack = { mapId = null })
            return
        }
    }
    openId?.let { id ->
        val idea = d.ideas.firstOrNull { it.id == id }
        if (idea == null) LaunchedEffect(id) { openId = null } else {
            BackHandler { openId = null }
            IdeaDetail(idea, onBack = { openId = null }, onEdit = { editing = idea }, onMap = { mapId = idea.id })
            editing?.let { e -> IdeaEditor(e, onDone = { editing = null }) }
            return
        }
    }

    Box(Modifier.fillMaxSize().background(Pal.c.background)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground) }
                Column(Modifier.weight(1f)) {
                    Text("Idea Box 💡", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Pal.c.foreground)
                    Text("${d.ideas.size} ideas for future projects", fontSize = 12.sp, color = Pal.c.mutedForeground)
                }
            }
            OutlinedTextField(
                query, { query = it }, placeholder = { Text("Search ideas") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf("All") + IdeaBox.STATUSES).forEach { s ->
                    val n = if (s == "All") d.ideas.size else d.ideas.count { it.status == s }
                    Text(
                        "$s · $n", Modifier.clip(CircleShape).background(if (filter == s) IdeaGold else IdeaGold.copy(alpha = .12f))
                            .clickable { filter = s }.padding(horizontal = 12.dp, vertical = 6.dp),
                        color = if (filter == s) Color.White else IdeaGold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            val q = query.trim()
            val list = d.ideas
                .filter { filter == "All" || it.status == filter }
                .filter { q.isEmpty() || it.title.contains(q, true) || it.note.contains(q, true) || it.nodes.any { n -> n.text.contains(q, true) } }
                .sortedWith(compareByDescending<Idea> { it.pinned }.thenByDescending { it.createdAt })
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (d.ideas.isEmpty()) Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("💡", fontSize = 56.sp)
                    Text("No ideas yet", color = Pal.c.foreground, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(
                        "Tap ＋ New idea to note an idea for a future project. Each idea keeps its date & time and has its own mind map.",
                        color = Pal.c.mutedForeground, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp),
                    )
                } else if (list.isEmpty()) Text("Nothing matches.", color = Pal.c.mutedForeground, modifier = Modifier.padding(8.dp))
                list.forEach { i -> IdeaCard(i) { openId = i.id } }
                Spacer(Modifier.height(90.dp))
            }
        }
        ExtendedFloatingActionButton(
            onClick = { adding = true }, containerColor = IdeaGold, contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(18.dp),
        ) { Icon(Icons.Filled.Add, null); Spacer(Modifier.size(6.dp)); Text("New idea", fontWeight = FontWeight.Bold) }
    }
    if (adding) IdeaEditor(null, onDone = { id -> adding = false; if (id != null) openId = id })
}

@Composable
private fun IdeaCard(i: Idea, onClick: () -> Unit) {
    val c = Color(i.color)
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).clip(RoundedCornerShape(16.dp)).background(Pal.c.card).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxHeight().width(6.dp).background(c))
        Column(Modifier.weight(1f).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (i.pinned) Text("📌 ", fontSize = 13.sp)
                Text(i.title, Modifier.weight(1f), color = Pal.c.foreground, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                StatusChip(i.status)
            }
            if (i.note.isNotBlank()) Text(i.note, color = Pal.c.mutedForeground, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🕒 ${ideaTime(i.createdAt)}", color = c, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                val branches = i.nodes.count { it.parentId != null }
                if (branches > 0) Text("🧠 $branches", color = Pal.c.mutedForeground, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun StatusChip(s: String) {
    val c = when (s) { "Planning" -> Color(0xFF2979FF); "Started" -> Color(0xFFAA00FF); "Done" -> Color(0xFF00C853); else -> IdeaGold }
    Text(s, Modifier.clip(CircleShape).background(c.copy(alpha = .15f)).padding(horizontal = 8.dp, vertical = 3.dp), color = c, fontSize = 11.sp, fontWeight = FontWeight.Bold)
}

/** New idea (existing = null) or edit title / note / colour. Calls onDone with the idea's id, or null when cancelled. */
@Composable
private fun IdeaEditor(existing: Idea?, onDone: (String?) -> Unit) {
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var color by remember { mutableStateOf(existing?.color ?: IdeaBox.COLORS.first()) }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text(if (existing == null) "💡 New idea" else "Edit idea") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (existing == null) Text("🕒 " + ideaTime(System.currentTimeMillis()), color = Pal.c.mutedForeground, fontSize = 12.sp)
                OutlinedTextField(title, { title = it }, label = { Text("Idea (title)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text("Note: details, why, how…") }, minLines = 4, modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IdeaBox.COLORS.forEach { k ->
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(Color(k))
                                .border(if (k == color) 3.dp else 0.dp, Pal.c.foreground, CircleShape).clickable { color = k },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                if (existing == null) onDone(IdeaBox.add(title, note, color))
                else { IdeaBox.edit(existing.copy(title = title.trim(), note = note.trim(), color = color)); onDone(existing.id) }
            }) { Text("Save", color = IdeaGold, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel") } },
    )
}

@Composable
private fun IdeaDetail(i: Idea, onBack: () -> Unit, onEdit: () -> Unit, onMap: () -> Unit) {
    val ctx = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    val c = Color(i.color)
    Column(Modifier.fillMaxSize().background(Pal.c.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground) }
            Text("Idea", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Pal.c.foreground)
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, IdeaBox.asText(i, ideaTime(i.createdAt)))
                ctx.startActivity(Intent.createChooser(send, "Share idea"))
            }) { Icon(Icons.Filled.Share, "Share", tint = Pal.c.foreground) }
            TextButton(onClick = onEdit) { Text("Edit", color = IdeaGold) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(i.title, color = Pal.c.foreground, fontWeight = FontWeight.Bold, fontSize = 24.sp)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = .12f)).padding(10.dp)) {
                Text("🕒 Idea noted: ${ideaTime(i.createdAt)}", color = c, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                if (i.updatedAt - i.createdAt > 60_000) Text("✏️ Last edited: ${ideaTime(i.updatedAt)}", color = Pal.c.mutedForeground, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                IdeaBox.STATUSES.forEach { s ->
                    Text(
                        s, Modifier.clip(CircleShape).background(if (i.status == s) IdeaGold else IdeaGold.copy(alpha = .12f))
                            .clickable { IdeaBox.edit(i.copy(status = s)) }.padding(horizontal = 10.dp, vertical = 6.dp),
                        color = if (i.status == s) Color.White else IdeaGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Text(
                if (i.pinned) "📌 Pinned to top · tap to unpin" else "📌 Pin to top",
                Modifier.clickable { IdeaBox.edit(i.copy(pinned = !i.pinned), touch = false) }, color = Pal.c.mutedForeground, fontSize = 13.sp,
            )
            Text(i.note.ifBlank { "No note yet. Tap Edit to write the details." }, color = if (i.note.isBlank()) Pal.c.mutedForeground else Pal.c.foreground, fontSize = 15.sp)

            // Mind map preview: tap to open the full map.
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Pal.c.card).clickable(onClick = onMap).padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🧠 Mind map", Modifier.weight(1f), color = Pal.c.foreground, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Open ›", color = IdeaGold, fontWeight = FontWeight.SemiBold)
                }
                val nodes = IdeaBox.nodesOf(i)
                Text(
                    if (nodes.size <= 1) "Start branching this idea: add sub-ideas, steps, pros & cons…" else "${nodes.size - 1} branches",
                    color = Pal.c.mutedForeground, fontSize = 12.sp,
                )
                MiniMap(nodes, Modifier.fillMaxWidth().height(170.dp).padding(top = 8.dp))
            }
            TextButton(onClick = { confirmDelete = true }) { Text("Delete idea", color = Pal.c.destructive) }
            Spacer(Modifier.height(30.dp))
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this idea?") },
        text = { Text("\"${i.title}\" and its mind map will be deleted.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; IdeaBox.delete(i.id); onBack() }) { Text("Delete", color = Pal.c.destructive) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

/** Small picture of the map: lines and dots, scaled to fit. */
@Composable
private fun MiniMap(nodes: List<MindNode>, modifier: Modifier) {
    val line = Pal.c.mutedForeground.copy(alpha = .5f)
    Canvas(modifier) {
        val minX = nodes.minOf { it.x }; val maxX = nodes.maxOf { it.x }
        val minY = nodes.minOf { it.y }; val maxY = nodes.maxOf { it.y }
        val s = minOf(size.width / (maxX - minX + 200f), size.height / (maxY - minY + 120f), 1f)
        val cx = size.width / 2 - (minX + maxX) / 2 * s
        val cy = size.height / 2 - (minY + maxY) / 2 * s
        fun p(n: MindNode) = Offset(cx + n.x * s, cy + n.y * s)
        val byId = nodes.associateBy { it.id }
        nodes.forEach { n -> n.parentId?.let { byId[it] }?.let { drawLine(line, p(it), p(n), strokeWidth = 3f) } }
        nodes.forEach { n -> drawCircle(Color(n.color), radius = if (n.parentId == null) 16f else 10f, center = p(n)) }
    }
}

// ---------------- Mind map ----------------

/**
 * Full-screen mind map. Pinch to zoom, drag the background to move around, drag a bubble to move it
 * (its branches move with it). Tap a bubble to select it, then add a branch, rename, recolour or delete.
 */
@Composable
private fun MindMapScreen(idea: Idea, onBack: () -> Unit) {
    val nodes = remember(idea.id) { mutableStateListOf<MindNode>().apply { addAll(IdeaBox.nodesOf(idea)) } }
    var selected by remember { mutableStateOf<String?>(nodes.first { it.parentId == null }.id) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf<Offset?>(null) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var newChildOf by remember { mutableStateOf<String?>(null) }
    var askDelete by remember { mutableStateOf(false) }
    fun save() = IdeaBox.setNodes(idea.id, nodes.toList())
    fun idx(id: String) = nodes.indexOfFirst { it.id == id }
    fun subtree(id: String): Set<String> {
        val out = mutableSetOf(id); var grew = true
        while (grew) { grew = false; nodes.forEach { if (it.parentId in out && out.add(it.id)) grew = true } }
        return out
    }
    val density = LocalDensity.current

    Column(Modifier.fillMaxSize().background(Pal.c.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground) }
            Column(Modifier.weight(1f)) {
                Text("🧠 Mind map", fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Pal.c.foreground)
                Text(idea.title, fontSize = 12.sp, color = Pal.c.mutedForeground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = { offset = null; scale = 1f }) { Text("Center", color = IdeaGold) }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(0.dp)).background(Pal.c.card.copy(alpha = .35f))) {
            val wPx = with(density) { maxWidth.toPx() }
            val hPx = with(density) { maxHeight.toPx() }
            val o = offset ?: Offset(wPx / 2, hPx / 2)
            fun screen(n: MindNode) = Offset(o.x + n.x * scale, o.y + n.y * scale)
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures(onTap = { selected = null }) }
                    .pointerInput(Unit) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val cur = offset ?: Offset(size.width / 2f, size.height / 2f)
                            val ns = (scale * zoom).coerceIn(.3f, 3f)
                            offset = (cur - centroid) * (ns / scale) + centroid + pan
                            scale = ns
                        }
                    },
            ) {
                val byId = nodes.associateBy { it.id }
                Canvas(Modifier.fillMaxSize()) {
                    nodes.forEach { n ->
                        val p = n.parentId?.let { byId[it] } ?: return@forEach
                        val a = screen(p); val b = screen(n)
                        // A soft curve from parent to branch.
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(a.x, a.y)
                            val mx = (a.x + b.x) / 2
                            cubicTo(mx, a.y, mx, b.y, b.x, b.y)
                        }
                        drawPath(path, Color(n.color).copy(alpha = .8f), style = Stroke(width = 4f * scale.coerceAtLeast(.5f)))
                    }
                }
                nodes.forEach { n ->
                    val p = screen(n)
                    val root = n.parentId == null
                    val sel = selected == n.id
                    Box(
                        Modifier
                            .layout { m, c ->
                                val pl = m.measure(c.copy(minWidth = 0, minHeight = 0))
                                layout(pl.width, pl.height) { pl.place((p.x - pl.width / 2f).roundToInt(), (p.y - pl.height / 2f).roundToInt()) }
                            }
                            .widthIn(max = (200 * scale).dp)
                            .clip(RoundedCornerShape((if (root) 22 else 14).dp * scale))
                            .background(if (root) Color(n.color) else Color(n.color).copy(alpha = .9f))
                            .border(if (sel) 3.dp else 0.dp, if (sel) Color.White else Color.Transparent, RoundedCornerShape((if (root) 22 else 14).dp * scale))
                            .pointerInput(n.id) {
                                detectTapGestures(
                                    onTap = { if (selected == n.id) editingId = n.id else selected = n.id },
                                    onDoubleTap = { editingId = n.id },
                                )
                            }
                            .pointerInput(n.id) {
                                detectDragGestures(
                                    onDragStart = { selected = n.id },
                                    onDragEnd = { save() },
                                    onDragCancel = { save() },
                                ) { change, drag ->
                                    change.consume()
                                    val ids = subtree(n.id)
                                    val dx = drag.x / scale; val dy = drag.y / scale
                                    for (k in nodes.indices) if (nodes[k].id in ids) nodes[k] = nodes[k].copy(x = nodes[k].x + dx, y = nodes[k].y + dy)
                                }
                            }
                            .padding(horizontal = (14 * scale).dp, vertical = ((if (root) 12 else 8) * scale).dp),
                    ) {
                        Text(
                            n.text, color = Color.White, fontSize = ((if (root) 17 else 14) * scale).sp,
                            fontWeight = if (root) FontWeight.Bold else FontWeight.SemiBold, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        // Toolbar for the selected bubble.
        val sel = selected?.let { id -> nodes.firstOrNull { it.id == id } }
        Row(
            Modifier.fillMaxWidth().background(Pal.c.card).padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sel == null) Text("Tap a bubble to select it · pinch to zoom · drag to move", color = Pal.c.mutedForeground, fontSize = 12.sp, textAlign = TextAlign.Center)
            else {
                ToolButton("➕", "Branch") { newChildOf = sel.id }
                ToolButton("✏️", "Rename") { editingId = sel.id }
                if (sel.parentId != null) {
                    ToolButton("🎨", "Colour") {
                        val k = idx(sel.id)
                        if (k >= 0) { nodes[k] = sel.copy(color = IdeaBox.COLORS[(IdeaBox.COLORS.indexOf(sel.color) + 1) % IdeaBox.COLORS.size]); save() }
                    }
                    ToolButton("🗑", "Delete") { askDelete = true }
                }
            }
        }
    }

    // Rename a bubble (the centre bubble renames the idea).
    editingId?.let { id ->
        val n = nodes.firstOrNull { it.id == id }
        if (n == null) editingId = null else TextDialog(if (n.parentId == null) "Rename idea" else "Rename branch", n.text, onDismiss = { editingId = null }) { t ->
            val k = idx(id)
            if (k >= 0) nodes[k] = n.copy(text = t)
            save()
            if (n.parentId == null) IdeaBox.get(idea.id)?.let { IdeaBox.edit(it.copy(title = t)) }
            editingId = null
        }
    }
    // Add a branch: placed around its parent, pointing away from the centre.
    newChildOf?.let { pid ->
        TextDialog("New branch", "", onDismiss = { newChildOf = null }) { t ->
            val parent = nodes.firstOrNull { it.id == pid }
            if (parent != null) {
                val siblings = nodes.count { it.parentId == pid }
                val gp = parent.parentId?.let { g -> nodes.firstOrNull { it.id == g } }
                val angle = if (gp == null) {
                    Math.toRadians(-90.0 + siblings * 60.0 + (siblings / 6) * 30.0)
                } else {
                    val base = atan2((parent.y - gp.y).toDouble(), (parent.x - gp.x).toDouble())
                    val step = Math.toRadians(32.0)
                    base + (if (siblings % 2 == 0) 1 else -1) * ((siblings + 1) / 2) * step
                }
                val dist = if (gp == null) 190.0 + (siblings / 6) * 70.0 else 160.0
                val color = if (parent.parentId == null) IdeaBox.COLORS[(siblings + 1) % IdeaBox.COLORS.size] else parent.color
                val child = MindNode(
                    parentId = pid, text = t, color = color,
                    x = parent.x + (cos(angle) * dist).toFloat(), y = parent.y + (sin(angle) * dist).toFloat(),
                )
                nodes.add(child); selected = child.id; save()
            }
            newChildOf = null
        }
    }
    if (askDelete) {
        val n = selected?.let { id -> nodes.firstOrNull { it.id == id } }
        val count = n?.let { subtree(it.id).size - 1 } ?: 0
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("Delete this branch?") },
            text = { Text("\"${n?.text}\"" + if (count > 0) " and its $count sub-branches will be deleted." else " will be deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    n?.let { x -> val ids = subtree(x.id); nodes.removeAll { it.id in ids }; selected = x.parentId; save() }
                    askDelete = false
                }) { Text("Delete", color = Pal.c.destructive) }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ToolButton(emoji: String, label: String, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 20.sp)
        Text(label, color = Pal.c.foreground, fontSize = 11.sp)
    }
}

@Composable
private fun TextDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var t by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(t, { t = it }, modifier = Modifier.fillMaxWidth(), minLines = 1, maxLines = 4) },
        confirmButton = { TextButton(enabled = t.isNotBlank(), onClick = { onSave(t.trim()) }) { Text("Save", color = IdeaGold, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

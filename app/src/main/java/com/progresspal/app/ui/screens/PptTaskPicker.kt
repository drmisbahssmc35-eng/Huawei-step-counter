package com.progresspal.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.WeeklyGoals
import com.progresspal.app.ppt.Node
import com.progresspal.app.ppt.Tree
import com.progresspal.app.ppt.colorOf
import com.progresspal.app.ppt.levelNames
import com.progresspal.app.ui.theme.Pal

/** A Project Progress item chosen for the planner: its id, title and where it sits ("Project › Task"). */
data class PptPick(val id: Long, val title: String, val path: String, val color: Long)

/**
 * The Project Progress tracker as a list to pick from: unfinished projects (opened), their unfinished
 * tasks and subtasks at every level (▸ opens a level). Any row can be picked.
 */
@Composable
fun PptTaskPicker(onPick: (PptPick) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { WeeklyGoals.refreshPpt(ctx) }
    val nodes by WeeklyGoals.ppt.collectAsStateWithLifecycle()
    val tree = remember(nodes) { Tree(nodes) }
    var query by remember { mutableStateOf("") }
    val open = remember { mutableStateMapOf<Long, Boolean>() }
    LaunchedEffect(tree) { tree.kids(null).forEach { if (it.id !in open) open[it.id] = true } }

    fun pick(n: Node) {
        val chain = generateSequence(n) { c -> c.parentId?.let { tree.byId[it] } }.toList().reversed()
        val path = chain.dropLast(1).joinToString(" › ") { it.title }
        onPick(PptPick(n.id, n.title, path, colorOf(tree.root(n)).toLong() and 0xFFFFFFFFL))
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Pal.c.background).safeDrawingPadding().padding(top = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground) }
                Column(Modifier.weight(1f)) {
                    Text("📁 Projects", fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Pal.c.foreground)
                    Text("Pick a task or subtask to plan", fontSize = 12.sp, color = Pal.c.mutedForeground)
                }
            }
            OutlinedTextField(query, { query = it }, placeholder = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
            val q = query.trim()
            fun matches(n: Node): Boolean = q.isEmpty() || n.title.contains(q, true) || tree.kids(n.id).any { matches(it) }
            val projects = tree.kids(null).filter { tree.progress(it) < 1f && matches(it) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (projects.isEmpty()) Text(
                    if (nodes.isEmpty()) "No projects in Project Progress yet." else "No unfinished projects.",
                    color = Pal.c.mutedForeground, modifier = Modifier.padding(8.dp),
                )
                projects.forEach { p ->
                    Spacer(Modifier.height(6.dp))
                    PptNodeRows(p, 0, tree, q, open, ::matches, ::pick)
                }
                Spacer(Modifier.height(96.dp)) // room to scroll the last rows clear of the navigation bar
            }
        }
    }
}

@Composable
private fun PptNodeRows(
    n: Node, level: Int, tree: Tree, q: String, open: MutableMap<Long, Boolean>,
    matches: (Node) -> Boolean, onPick: (Node) -> Unit,
) {
    val kids = tree.kids(n.id).filter { tree.progress(it) < 1f && matches(it) }
    val color = Color(colorOf(tree.root(n)))
    val expanded = q.isNotEmpty() || open[n.id] == true
    Row(
        Modifier.fillMaxWidth().padding(start = (level * 16).dp).clip(RoundedCornerShape(12.dp))
            .background(if (level == 0) color.copy(alpha = .22f) else Pal.c.card.copy(alpha = .6f))
            .clickable { onPick(n) }.padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (kids.isNotEmpty()) Text(
            if (expanded) "▾" else "▸", color = color, fontSize = 18.sp,
            modifier = Modifier.clip(CircleShape).clickable { open[n.id] = open[n.id] != true }.padding(horizontal = 6.dp),
        ) else Spacer(Modifier.width(22.dp))
        Spacer(Modifier.size(width = 4.dp, height = 0.dp))
        Text(
            n.title, Modifier.weight(1f), color = Pal.c.foreground, fontSize = if (level == 0) 15.sp else 14.sp,
            fontWeight = if (level == 0) FontWeight.Bold else FontWeight.Normal, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Text(levelNames.getOrElse(level) { "Subtask" }.uppercase(), color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
    if (expanded) kids.forEach { PptNodeRows(it, level + 1, tree, q, open, matches, onPick) }
}

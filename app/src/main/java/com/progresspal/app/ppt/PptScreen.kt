package com.progresspal.app.ppt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay

/** True while the app is in dark (night) mode; read by charts and cards that pick their own colours. */
val LocalDark = staticCompositionLocalOf { true }

private val LightColors = lightColorScheme(
    primary = Color(0xFF6A3DE8),
    onPrimary = Color.White,
    background = Color(0xFFF3F5FB),
    onBackground = Color(0xFF161A2E),
    surface = Color.White,
    onSurface = Color(0xFF161A2E),
    surfaceVariant = Color(0xFFE5E9F6),
    onSurfaceVariant = Color(0xFF4F5776),
    secondaryContainer = Color(0xFFDCD5FF),
    onSecondaryContainer = Color(0xFF1F1147),
    surfaceContainerLow = Color.White,
    surfaceContainerHigh = Color(0xFFF7F8FD)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7C4DFF),
    onPrimary = Color.White,
    background = Color(0xFF090C18),
    onBackground = Color(0xFFECEFF8),
    surface = Color(0xFF141A2E),
    onSurface = Color(0xFFECEFF8),
    surfaceVariant = Color(0xFF1E2542),
    onSurfaceVariant = Color(0xFFA9B0CF),
    secondaryContainer = Color(0xFF3A3F72),
    onSecondaryContainer = Color.White
)

/** Project Progress Tracker inside Progress Pal. */
@Composable
fun PptScreen(onBack: () -> Unit, openId: Long = -1L) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("ppt_settings", android.content.Context.MODE_PRIVATE) }
    val systemDark = isSystemInDarkTheme()
    var dark by remember { mutableStateOf(if (prefs.contains("dark")) prefs.getBoolean("dark", true) else systemDark) }
    val colors = if (dark) DarkColors else LightColors
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = colors) {
            Box(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
                TrackerApp(
                    dark = dark,
                    onToggleTheme = { dark = !dark; prefs.edit().putBoolean("dark", dark).apply() },
                    onExit = onBack,
                    openId = openId,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackerApp(dark: Boolean, onToggleTheme: () -> Unit, vm: TrackerViewModel = viewModel(), onExit: () -> Unit = {}, openId: Long = -1L) {
    val nodes by vm.nodes.collectAsState()
    val path by vm.path.collectAsState()
    val tree = remember(nodes) { Tree(nodes) }
    // Opened from the widget: go straight into that project.
    var openedFromWidget by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openId, nodes) {
        if (!openedFromWidget && openId > 0 && tree.byId[openId] != null) {
            while (vm.path.value.isNotEmpty()) vm.back()
            vm.open(openId); openedFromWidget = true
        }
    }

    // Ticks every second so all time bars and countdowns stay live.
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000)
        }
    }

    val currentId = path.lastOrNull()
    val current = currentId?.let { tree.byId[it] }

    // If the node being viewed vanished (deleted), step back.
    LaunchedEffect(currentId, current) {
        if (currentId != null && current == null) vm.back()
    }

    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Node?>(null) }
    var pendingDelete by remember { mutableStateOf<Node?>(null) }
    var transfer by remember { mutableStateOf<Pair<Node, Boolean>?>(null) } // item, true = move
    var analyticsId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showTimeline by rememberSaveable { mutableStateOf(false) }

    // Registered first, so it loses to the ones below: at the dashboard, back leaves to Progress Pal.
    BackHandler { onExit() }
    BackHandler(enabled = path.isNotEmpty()) { vm.back() }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val importer = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val msg = runCatching { vm.importFile(uri) }.fold({ "Imported $it items" }, { "Couldn't import: ${it.message}" })
            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val exporter = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(vm.exportJson().toByteArray()) } }
            .onSuccess { android.widget.Toast.makeText(ctx, "Backup saved", android.widget.Toast.LENGTH_SHORT).show() }
    }
    // Registered later, so it wins: back from analytics returns to the item first.
    BackHandler(enabled = analyticsId != null) { analyticsId = null }
    BackHandler(enabled = showTimeline && analyticsId == null) { showTimeline = false }

    val analyticsNode = analyticsId?.let { tree.byId[it] }
    if (showTimeline && analyticsNode == null) {
        TimelineScreen(
            projects = tree.kids(null),
            tree = tree,
            now = now,
            onBack = { showTimeline = false },
            onOpen = { id ->
                showTimeline = false
                while (vm.path.value.isNotEmpty()) vm.back()
                vm.open(id)
            }
        )
    } else if (analyticsNode != null) {
        AnalyticsScreen(
            node = analyticsNode,
            tree = tree,
            now = now,
            onBack = { analyticsId = null },
            onOpen = { id ->
                // Open the tapped step from the analytics screen, keeping the path intact.
                val chain = generateSequence(id) { tree.byId[it]?.parentId }.toList().reversed()
                analyticsId = null
                while (vm.path.value.isNotEmpty()) vm.back()
                chain.forEach { vm.open(it) }
            }
        )
    } else {
        val newDepth = if (current == null) 0 else tree.depth(current.id) + 1
        val canAdd = newDepth <= MAX_DEPTH

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text(current?.title ?: "Project Progress", maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = { if (current != null) vm.back() else onExit() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = onToggleTheme) {
                            Text(if (dark) "☀️" else "🌙", fontSize = 20.sp)
                        }
                        if (current == null) Box {
                            IconButton(onClick = { menu = true }) { Text("⋮", fontSize = 22.sp) }
                            androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                                androidx.compose.material3.DropdownMenuItem(text = { Text("Import data (old app's tracker.db or a backup)") }, onClick = { menu = false; importer.launch(arrayOf("*/*")) })
                                androidx.compose.material3.DropdownMenuItem(text = { Text("Back up to a file") }, onClick = { menu = false; exporter.launch("project-progress-backup-${java.time.LocalDate.now()}.json") })
                            }
                        }
                        if (current != null) {
                            IconButton(onClick = { editing = current }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit")
                            }
                            IconButton(onClick = { transfer = current to false }) { Text("📋", fontSize = 18.sp) }
                            IconButton(onClick = { transfer = current to true }) { Text("➡️", fontSize = 18.sp) }
                            IconButton(onClick = { pendingDelete = current }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                        actionIconContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            floatingActionButton = {
                if (canAdd) {
                    ExtendedFloatingActionButton(
                        onClick = { showAdd = true },
                        icon = { Icon(Icons.Default.Add, contentDescription = null) },
                        text = { Text("Add ${levelNames[newDepth]}") },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White
                    )
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val children = tree.kids(currentId)
                // Finished items move down to a Completed section, at every level.
                val (doneKids, openKids) = children.partition { tree.completedAt(it) != null }

                if (current == null) {
                    item { DashboardHeader(tree) }
                    item {
                        TimelineEntryCard(
                            projects = children,
                            tree = tree,
                            now = now,
                            onOpen = { showTimeline = true }
                        )
                    }
                } else {
                    item {
                        DetailHeader(
                            current, tree, now,
                            onToggleDone = { vm.setDone(current.id, it) },
                            onAnalytics = { analyticsId = current.id },
                            onSetDoneAt = { vm.setDoneAt(current.id, it) }
                        )
                    }
                }

                if (children.isEmpty()) {
                    item {
                        Text(
                            if (current == null) "No projects yet. Tap \"Add Project\" to start."
                            else if (canAdd) "Nothing inside yet. Tap \"Add ${levelNames[newDepth]}\"."
                            else "This is the deepest level.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }

                if (openKids.isNotEmpty()) {
                    item {
                        SectionTitle(
                            if (current == null) "Ongoing projects (${openKids.size})"
                            else "${levelNames[newDepth.coerceAtMost(MAX_DEPTH)]}s (${openKids.size})"
                        )
                    }
                    items(openKids, key = { it.id }) { child ->
                        NodeCard(
                            node = child,
                            tree = tree,
                            now = now,
                            onOpen = { vm.open(child.id) },
                            onToggleDone = { vm.setDone(child.id, it) },
                            onEdit = { editing = child },
                            onDelete = { pendingDelete = child },
                            onAnalytics = { analyticsId = child.id },
                            onSetDoneAt = { vm.setDoneAt(child.id, it) },
                            onCopy = { transfer = child to false },
                            onMove = { transfer = child to true }
                        )
                    }
                }

                if (doneKids.isNotEmpty()) {
                    item {
                        SectionTitle(
                            if (current == null) "Completed projects (${doneKids.size})"
                            else "Completed ${levelNames[newDepth.coerceAtMost(MAX_DEPTH)].lowercase()}s (${doneKids.size})"
                        )
                    }
                    items(doneKids, key = { it.id }) { child ->
                        if (current == null) CompletedCard(
                            node = child,
                            completedAt = tree.completedAt(child) ?: child.endMs,
                            onOpen = { vm.open(child.id) },
                            onEdit = { editing = child },
                            onDelete = { pendingDelete = child },
                            onAnalytics = { analyticsId = child.id },
                            dateKnown = tree.dateKnown(child),
                            onCopy = { transfer = child to false },
                            onMove = { transfer = child to true },
                        ) else NodeCard(
                            node = child,
                            tree = tree,
                            now = now,
                            onOpen = { vm.open(child.id) },
                            onToggleDone = { vm.setDone(child.id, it) },
                            onEdit = { editing = child },
                            onDelete = { pendingDelete = child },
                            onAnalytics = { analyticsId = child.id },
                            onSetDoneAt = { vm.setDoneAt(child.id, it) },
                            onCopy = { transfer = child to false },
                            onMove = { transfer = child to true }
                        )
                    }
                }
            }
        }

        if (showAdd && canAdd) {
            AddSheet(
                depth = newDepth,
                onDismiss = { showAdd = false },
                defaultColor = projectPalette[tree.kids(currentId).size % projectPalette.size],
                onSave = { title, start, end, color ->
                    vm.add(currentId, title, start, end, color)
                    showAdd = false
                }
            )
        }
    }

    editing?.let { target ->
        AddSheet(
            depth = tree.depth(target.id),
            initial = target,
            onDismiss = { editing = null },
            onSave = { title, start, end, color ->
                vm.update(target.id, title, start, end, color)
                editing = null
            }
        )
    }

    transfer?.let { (item, move) ->
        TransferDialog(item, move, tree, onDismiss = { transfer = null }) { dest ->
            transfer = null
            if (move) vm.move(item.id, dest) else vm.copy(item.id, dest)
            android.widget.Toast.makeText(ctx, (if (move) "Moved to " else "Copied to ") + (dest?.let { tree.byId[it]?.title } ?: "Projects"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete ${levelNames[tree.depth(target.id)]}?") },
            text = { Text("\"${target.title}\" and everything inside it will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    vm.delete(target.id)
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun DashboardHeader(tree: Tree) {
    val projects = tree.kids(null)
    val completed = projects.count { tree.completedAt(it) != null }
    val ongoing = projects.size - completed
    val overall = tree.overall()
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF3A1C9E), Color(0xFF6A11CB), Color(0xFFB0127C))))
            .padding(20.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Ongoing projects", color = Color.White.copy(alpha = 0.80f), fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$ongoing", fontSize = 54.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        Text(
                            "  of ${projects.size} total",
                            color = Color.White.copy(alpha = 0.80f),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }
                }
                Column(
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("$completed", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF69F0AE))
                    Text("Completed", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Overall progress",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(percentText(overall), fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Color.White)
            }
            Spacer(Modifier.height(8.dp))
            GradientBar(overall, OverallColors, 22.dp, track = Color.Black.copy(alpha = 0.30f))
        }
    }
}

@Composable
private fun DetailHeader(
    node: Node,
    tree: Tree,
    now: Long,
    onToggleDone: (Boolean) -> Unit,
    onAnalytics: () -> Unit,
    onSetDoneAt: (Long) -> Unit = {},
) {
    val progress = tree.progress(node)
    val isLeaf = tree.kids(node.id).isEmpty()
    val accent = Color(colorOf(tree.root(node)))
    Column(
        Modifier
            .fillMaxWidth()
            .card3D(accent, 26.dp)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProjectAvatar(node.title, accent, 52.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    levelNames[tree.depth(node.id)].uppercase(),
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(node.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(16.dp))
        ProgressBlock(node, progress, tree.completedAt(node), now, big = true, accent = accent, dateKnown = tree.dateKnown(node),
            onSetCompleted = if (isLeaf && node.done) onSetDoneAt else null, tree = tree)
        Spacer(Modifier.height(14.dp))
        if (isLeaf) {
            if (node.done) {
                OutlinedButton(onClick = { onToggleDone(false) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Mark as not done")
                }
            } else {
                Button(
                    onClick = { onToggleDone(true) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                ) { Text("✓  Mark as complete", fontWeight = FontWeight.Bold) }
            }
        } else {
            Text(
                "Progress is the average of the items inside.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onAnalytics,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
            ) { Text("📊  View analytics (staircase)", fontWeight = FontWeight.Bold) }
        }
    }
}


/** Pick where to copy or move [item]: the top level (as a project) or any item it can go inside. */
@Composable
private fun TransferDialog(item: Node, move: Boolean, tree: Tree, onDismiss: () -> Unit, onPick: (Long?) -> Unit) {
    // Levels below the item (0 for a leaf) — the destination must leave room for them.
    fun height(n: Node): Int = tree.kids(n.id).maxOfOrNull { height(it) + 1 } ?: 0
    val h = height(item)
    val inside = HashSet<Long>().also { set -> fun mark(n: Node) { set.add(n.id); tree.kids(n.id).forEach { mark(it) } }; mark(item) }
    val rows = ArrayList<Pair<Node, Int>>()
    fun walk(parent: Long?, depth: Int) { tree.kids(parent).forEach { n -> rows += n to depth; walk(n.id, depth + 1) } }
    walk(null, 0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text((if (move) "Move" else "Copy") + " \"${item.title}\" to…") },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                item {
                    val ok = h <= MAX_DEPTH && !(move && item.parentId == null)
                    Text(
                        "🏠 Projects (top level)" + if (move && item.parentId == null) "  · here now" else "",
                        Modifier.fillMaxWidth().clickable(enabled = ok) { onPick(null) }.padding(vertical = 10.dp),
                        fontWeight = FontWeight.SemiBold,
                        color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(rows.size) { i ->
                    val (n, d) = rows[i]
                    val current = move && item.parentId == n.id
                    val ok = n.id !in inside && d + 1 + h <= MAX_DEPTH && !current
                    Text(
                        "    ".repeat(d) + (if (d == 0) "📁 " else "└ ") + n.title +
                            when { current -> "  · here now"; n.id in inside -> "  · (itself)"; !ok -> "  · too deep"; else -> "" },
                        Modifier.fillMaxWidth().clickable(enabled = ok) { onPick(n.id) }.padding(vertical = 8.dp),
                        color = if (ok) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

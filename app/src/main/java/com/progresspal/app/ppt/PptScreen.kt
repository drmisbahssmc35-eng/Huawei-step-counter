package com.progresspal.app.ppt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay

private val AppColors = darkColorScheme(
    primary = Color(0xFF7C4DFF),
    onPrimary = Color.White,
    background = Color(0xFF0F1220),
    onBackground = Color(0xFFECEFF8),
    surface = Color(0xFF1A1F36),
    onSurface = Color(0xFFECEFF8),
    surfaceVariant = Color(0xFF262C4A),
    onSurfaceVariant = Color(0xFFA9B0CF),
    secondaryContainer = Color(0xFF3A3F72),
    onSecondaryContainer = Color.White
)

/** Project Progress Tracker inside Progress Pal. */
@Composable
fun PptScreen(onBack: () -> Unit) {
    MaterialTheme(colorScheme = AppColors) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(AppColors.background).safeDrawingPadding()) {
            TrackerApp(onExit = onBack)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackerApp(vm: TrackerViewModel = viewModel(), onExit: () -> Unit = {}) {
    val nodes by vm.nodes.collectAsState()
    val path by vm.path.collectAsState()
    val tree = remember(nodes) { Tree(nodes) }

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

    BackHandler { if (path.isNotEmpty()) vm.back() else onExit() }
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

    var showAdd by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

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
                    if (current != null) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                    } else androidx.compose.foundation.layout.Box {
                        TextButton(onClick = { menu = true }) { Text("⋮", fontSize = 22.sp, color = MaterialTheme.colorScheme.onBackground) }
                        androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                            androidx.compose.material3.DropdownMenuItem(text = { Text("Import data (old app's tracker.db or a backup)") }, onClick = { menu = false; importer.launch(arrayOf("*/*")) })
                            androidx.compose.material3.DropdownMenuItem(text = { Text("Back up to a file") }, onClick = { menu = false; exporter.launch("project-progress-backup-${java.time.LocalDate.now()}.json") })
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
            if (current == null) {
                item { DashboardHeader(tree) }
            } else {
                item { DetailHeader(current, tree, now, onToggleDone = { vm.setDone(current.id, it) }) }
            }

            val children = tree.kids(currentId)
            if (children.isNotEmpty()) {
                item {
                    Text(
                        "${levelNames[newDepth.coerceAtMost(MAX_DEPTH)]}s (${children.size})",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            } else {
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

            items(children, key = { it.id }) { child ->
                NodeCard(
                    node = child,
                    tree = tree,
                    now = now,
                    onOpen = { vm.open(child.id) },
                    onToggleDone = { vm.setDone(child.id, it) }
                )
            }
        }
    }

    if (showAdd && canAdd) {
        AddSheet(
            depth = newDepth,
            onDismiss = { showAdd = false },
            onSave = { title, start, end ->
                vm.add(currentId, title, start, end)
                showAdd = false
            }
        )
    }

    if (confirmDelete && current != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${levelNames[tree.depth(current.id)]}?") },
            text = { Text("\"${current.title}\" and everything inside it will be removed.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(current.id)
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DashboardHeader(tree: Tree) {
    val projects = tree.kids(null)
    val ongoing = projects.count { tree.progress(it) < 1f }
    val overall = tree.overall()
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp)) {
            Text("Ongoing projects", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$ongoing", fontSize = 48.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "  of ${projects.size} total",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Overall progress",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(percentText(overall), fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
            Spacer(Modifier.height(6.dp))
            GradientBar(
                fraction = overall,
                colors = listOf(Color(0xFF00B0FF), androidx.compose.ui.graphics.lerp(Color(0xFFFFA726), Color(0xFF00E676), overall)),
                height = 20.dp
            )
        }
    }
}

@Composable
private fun DetailHeader(node: Node, tree: Tree, now: Long, onToggleDone: (Boolean) -> Unit) {
    val progress = tree.progress(node)
    val isLeaf = tree.kids(node.id).isEmpty()
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(levelNames[tree.depth(node.id)], color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Text(node.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            ProgressBlock(node, progress, now, big = true)
            if (isLeaf) {
                Spacer(Modifier.height(12.dp))
                if (node.done) {
                    OutlinedButton(onClick = { onToggleDone(false) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Mark as not done")
                    }
                } else {
                    Button(onClick = { onToggleDone(true) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Mark as complete")
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Progress is the average of the items inside.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

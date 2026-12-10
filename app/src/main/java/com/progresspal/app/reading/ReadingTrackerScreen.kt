package com.progresspal.app.reading

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.progresspal.app.reading.data.Book
import com.progresspal.app.reading.data.BookStatus
import com.progresspal.app.reading.ui.MainViewModel
import com.progresspal.app.reading.ui.ReaderViewModel
import com.progresspal.app.reading.ui.components.BookDetailsDialog
import com.progresspal.app.reading.ui.components.ConfirmDeleteDialog
import com.progresspal.app.reading.ui.screens.DashboardScreen
import com.progresspal.app.reading.ui.screens.LibraryScreen
import com.progresspal.app.reading.ui.screens.ReaderScreen
import com.progresspal.app.reading.ui.screens.StatsScreen
import com.progresspal.app.reading.ui.theme.ReadingTheme

import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import com.progresspal.app.data.SimpleTimeTracker
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.unit.dp

/** Reading Tracker: read PDF books, stamp the date & time, and track pages read. */
@Composable
fun ReadingTrackerScreen(onBack: () -> Unit) {
    ReadingTheme {
        val pending by ReadingGraph.incoming.collectAsStateWithLifecycle()
        App(ReadingGraph.reading, pending, { ReadingGraph.incoming.value = null }, onBack)
    }
}

/** Hadith Reading Tracker: the same tracker with its own library, goal and statistics for hadith books. */
@Composable
fun HadithTrackerScreen(onBack: () -> Unit) {
    ReadingTheme {
        App(ReadingGraph.hadith, null, {}, onBack)
    }
}

/** Islamic Book Reading Tracker: the same tracker with its own library, goal and statistics for Islamic books. */
@Composable
fun IslamicBookTrackerScreen(onBack: () -> Unit) {
    ReadingTheme {
        App(ReadingGraph.islamic, null, {}, onBack)
    }
}

/**
 * Which Simple Time Tracker activity each tracker records as (one for all its books), plus the one a
 * reader started, so it can still be stopped if the app was closed while reading.
 */
private object SpaceActivity {
    private fun prefs(ctx: android.content.Context, space: String) =
        ctx.getSharedPreferences(if (space == "reading") "reading_stt" else "${space}_stt", android.content.Context.MODE_PRIVATE)
    fun get(ctx: android.content.Context, space: String): String? = prefs(ctx, space).getString("activity", null)
    fun set(ctx: android.content.Context, space: String, name: String) = prefs(ctx, space).edit().putString("activity", name).apply()
    fun running(ctx: android.content.Context, space: String): String? = prefs(ctx, space).getString("running", null)
    fun setRunning(ctx: android.content.Context, space: String, name: String?) = prefs(ctx, space).edit().putString("running", name).apply()
}

/**
 * Default activity per tracker: Hadith → "Al Hadith" (any Hadith / Hadis / হাদিস activity);
 * Islamic books → an Islamic book / Deen activity; Reading Tracker → "Motivational books".
 */
private fun defaultActivity(space: String, acts: List<com.progresspal.app.data.SttActivity>): com.progresspal.app.data.SttActivity? {
    fun find(words: List<String>, not: List<String>) = words.firstNotNullOfOrNull { w ->
        acts.firstOrNull { a -> a.name.contains(w, true) && not.none { a.name.contains(it, true) } }
    }
    return when (space) {
        "hadith" -> find(listOf("al hadith", "al-hadith", "al hadis", "al-hadis", "hadith", "hadis", "হাদিস", "হাদীস"), listOf("lecture", "listen"))
        "islamic" -> find(
            listOf("islamic book", "reading islamic", "islamic reading", "islamic", "deen", "দ্বীন", "ইসলাম"),
            listOf("lecture", "listen", "quran", "hadith", "hadis"),
        )
        else -> find(
            listOf("motivational", "motivation", "reading book", "reading", "book", "pdf", "read"),
            listOf("islamic", "hadith", "hadis", "quran", "lecture"),
        )
    }
}

/** Stops a timer a reader started but couldn't stop (the app was closed while reading). */
@Composable
private fun StopLeftoverReading(space: String) {
    val ctx = LocalContext.current
    LaunchedEffect(space) {
        val name = SpaceActivity.running(ctx, space) ?: return@LaunchedEffect
        val a = SimpleTimeTracker.cache.value.activities.firstOrNull { it.name == name } ?: com.progresspal.app.data.SttActivity(-7L, name)
        runCatching { SimpleTimeTracker.stop(a) }
        SpaceActivity.setRunning(ctx, space, null)
    }
}

/**
 * While a book is open on screen, runs the tracker's Simple Time Tracker activity (Al Hadith, Islamic
 * books, Motivational books…) with the book title as comment. It stops when the book is closed or the
 * app goes to the background, and starts again on return. Progress Pal's task of the same name follows
 * it. A timer that was already running before is left alone.
 */
@Composable
private fun ReadingStt(space: String, bookId: Long, bookTitle: String?) {
    if (bookTitle == null) return
    val ctx = LocalContext.current
    val cache by SimpleTimeTracker.cache.collectAsStateWithLifecycle()
    val acts = cache.activities
    var chosen by remember { mutableStateOf(SpaceActivity.get(ctx, space)) }
    val act = chosen?.let { n -> acts.firstOrNull { it.name == n } ?: com.progresspal.app.data.SttActivity(-7L, n) }
        ?: defaultActivity(space, acts)
    var picking by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleStartEffect(act?.name, bookId) {
        var started: com.progresspal.app.data.SttActivity? = null
        val a = act
        if (a != null && com.progresspal.app.data.AutoTimers.on(space) && !SimpleTimeTracker.isRunning(a.id)) {
            SimpleTimeTracker.start(a, bookTitle)
            SpaceActivity.setRunning(ctx, space, a.name)
            started = a
        }
        onStopOrDispose {
            started?.let { s ->
                runCatching { SimpleTimeTracker.stop(s) }
                SpaceActivity.setRunning(ctx, space, null)
            }
        }
    }
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier.fillMaxSize().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars).padding(top = 66.dp),
        contentAlignment = androidx.compose.ui.Alignment.TopCenter,
    ) {
        androidx.compose.material3.Surface(
            onClick = { picking = true },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .92f),
        ) {
            Text(
                "⏱ " + (act?.name ?: "Record in STT: choose activity") + "  ▾",
                androidx.compose.ui.Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1,
            )
        }
    }
    if (picking) com.progresspal.app.ui.screens.ActivityPicker(
        acts, act?.id,
        onPick = { a -> SpaceActivity.set(ctx, space, a.name); chosen = a.name; picking = false },
        onDismiss = { picking = false },
        title = "Record reading in this tracker as",
    )
}

private enum class Tab(val route: String, val label: String, val icon: ImageVector, val title: String) {
    Dashboard("dashboard", "Dashboard", Icons.Rounded.Dashboard, "Reading Tracker"),
    Library("library", "Library", Icons.AutoMirrored.Rounded.LibraryBooks, "My Library"),
    Stats("stats", "Statistics", Icons.Rounded.BarChart, "Statistics"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(space: ReadingSpace, incoming: Uri?, consumeIncoming: () -> Unit, onExit: () -> Unit) {
    val ctxApp = LocalContext.current.applicationContext as android.app.Application
    val vm: MainViewModel = viewModel(key = "reading-main-${space.key}", factory = viewModelFactory { initializer { MainViewModel(ctxApp, space) } })
    val moveTargets = ReadingGraph.all.filter { it.key != space.key }
    StopLeftoverReading(space.key)
    val stats by vm.stats.collectAsStateWithLifecycle()
    val pendingImport by vm.pendingImport.collectAsStateWithLifecycle()
    val importing by vm.importing.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<Book?>(null) }
    var deleting by remember { mutableStateOf<Book?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.onPdfPicked(uri)
    }
    val addBook = { picker.launch(arrayOf("application/pdf")) }

    LaunchedEffect(incoming) {
        incoming?.let { vm.onPdfPicked(it); consumeIncoming() }
    }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val openBook: (Long) -> Unit = { id -> nav.navigate("reader/$id") }
    val currentTab = Tab.entries.firstOrNull { it.route == route }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (currentTab != null) {
                CenterAlignedTopAppBar(
                    title = { Text(if (currentTab == Tab.Dashboard) space.title else currentTab.title, style = MaterialTheme.typography.titleLarge, maxLines = 1) },
                    navigationIcon = { IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                    actions = {
                        if (currentTab != Tab.Library) {
                            IconButton(onClick = addBook) { Icon(Icons.Rounded.Add, "Add book") }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            }
        },
        bottomBar = {
            if (currentTab != null) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = t == currentTab,
                            onClick = {
                                nav.navigate(t.route) {
                                    popUpTo(Tab.Dashboard.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(t.icon, null) },
                            label = { Text(t.label) }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            AnimatedVisibility(currentTab == Tab.Library, enter = scaleIn(), exit = scaleOut()) {
                ExtendedFloatingActionButton(
                    onClick = addBook,
                    icon = { Icon(Icons.Rounded.Add, null) },
                    text = { Text("Add book") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Tab.Dashboard.route) {
            composable(Tab.Dashboard.route) {
                DashboardScreen(stats, padding, openBook, addBook)
            }
            composable(Tab.Library.route) {
                LibraryScreen(
                    stats, padding, openBook,
                    onStatus = { b, s -> vm.setStatus(b, s) },
                    onEdit = { editing = it },
                    onDelete = { deleting = it },
                    moveLabels = moveTargets.map { "Move to ${it.title}" },
                    onMove = { b, i -> vm.moveTo(b, moveTargets[i]) },
                )
            }
            composable(Tab.Stats.route) {
                StatsScreen(stats, padding, onGoal = vm::setDailyGoal, onOpenBook = openBook)
            }
            composable(
                "reader/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType })
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                val app = LocalContext.current.applicationContext as android.app.Application
                val readerVm: ReaderViewModel = viewModel(
                    key = "reader-${space.key}-$id",
                    factory = viewModelFactory { initializer { ReaderViewModel(app, id, space) } }
                )
                val readingBook by readerVm.book.collectAsStateWithLifecycle()
                androidx.compose.foundation.layout.Box {
                    ReaderScreen(
                        readerVm,
                        onBack = { nav.popBackStack() },
                        onMarkComplete = { readerVm.book.value?.let { vm.setStatus(it, BookStatus.COMPLETED) } },
                    )
                    ReadingStt(space.key, id, readingBook?.title)
                }
            }
        }
    }

    pendingImport?.let { p ->
        BookDetailsDialog(
            title = "Add new book",
            initialTitle = p.suggestedTitle,
            initialAuthor = "",
            initialStatus = BookStatus.READING,
            busy = importing,
            confirmLabel = "Add",
            onDismiss = vm::cancelImport,
            onConfirm = { t, a, s ->
                vm.confirmImport(t, a, s ?: BookStatus.READING) { id ->
                    if (s == BookStatus.READING) openBook(id)
                }
            },
        )
    }
    editing?.let { b ->
        BookDetailsDialog(
            title = "Edit book",
            initialTitle = b.title,
            initialAuthor = b.author,
            initialStatus = null,
            busy = false,
            confirmLabel = "Save",
            onDismiss = { editing = null },
            onConfirm = { t, a, _ -> vm.rename(b, t, a); editing = null },
        )
    }
    deleting?.let { b ->
        ConfirmDeleteDialog(b, onDismiss = { deleting = null }) { vm.delete(b); deleting = null }
    }
}

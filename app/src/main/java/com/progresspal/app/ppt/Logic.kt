package com.progresspal.app.ppt

import java.util.Calendar
import java.util.Locale

val levelNames = listOf(
    "Project", "Task", "Subtask", "Level 1 Subtask", "Level 2 Subtask", "Level 3 Subtask"
)
const val MAX_DEPTH = 5

class Tree(nodes: List<Node>) {
    private val children: Map<Long?, List<Node>> = nodes.groupBy { it.parentId }
    val byId: Map<Long, Node> = nodes.associateBy { it.id }
    private val cache = HashMap<Long, Float>()

    fun kids(id: Long?): List<Node> = children[id].orEmpty()

    /** 0 = project, 1 = task, 2 = subtask, 3..5 = level 1..3 subtask. */
    fun depth(id: Long): Int {
        var d = 0
        var p = byId[id]?.parentId
        while (p != null) {
            d++
            p = byId[p]?.parentId
        }
        return d
    }

    /** Leaf: done = 100%, not done = 0%. Parent: average of its children. */
    fun progress(n: Node): Float = cache.getOrPut(n.id) {
        val k = kids(n.id)
        if (k.isEmpty()) {
            if (n.done) 1f else 0f
        } else {
            k.map { progress(it) }.average().toFloat()
        }
    }

    private val doneCache = HashMap<Long, Long?>()

    /**
     * When the item reached 100%: a leaf's tick time; a parent's latest child completion.
     * Null while not complete. Leaves ticked before times were recorded fall back to their end time.
     */
    fun completedAt(n: Node): Long? = doneCache.getOrPut(n.id) {
        val k = kids(n.id)
        if (k.isEmpty()) {
            if (n.done) n.doneAt ?: n.endMs else null
        } else {
            val times = k.map { completedAt(it) }
            if (times.any { it == null }) null else times.maxOf { it!! }
        }
    }

    /** False when a completion time is a guess (ticked before tick times were recorded). */
    fun dateKnown(n: Node): Boolean {
        val k = kids(n.id)
        return if (k.isEmpty()) !n.done || n.doneAt != null else k.all { dateKnown(it) }
    }

    /** The project an item belongs to (the item itself for a project). */
    fun root(n: Node): Node {
        var c = n
        while (true) {
            c = c.parentId?.let { byId[it] } ?: return c
        }
    }

    fun overall(): Float {
        val projects = kids(null)
        return if (projects.isEmpty()) 0f else projects.map { progress(it) }.average().toFloat()
    }
}

// ---- Duration presets -------------------------------------------------------------------

data class Preset(val label: String, val field: Int, val amount: Int)

private val dayPresets = listOf(
    Preset("1 day", Calendar.DAY_OF_YEAR, 1),
    Preset("3 days", Calendar.DAY_OF_YEAR, 3),
    Preset("7 days", Calendar.DAY_OF_YEAR, 7),
    Preset("10 days", Calendar.DAY_OF_YEAR, 10),
    Preset("14 days", Calendar.DAY_OF_YEAR, 14),
    Preset("21 days", Calendar.DAY_OF_YEAR, 21),
    Preset("1 month", Calendar.MONTH, 1),
    Preset("3 months", Calendar.MONTH, 3)
)

private val shortPresets = listOf(
    Preset("5 min", Calendar.MINUTE, 5),
    Preset("15 min", Calendar.MINUTE, 15),
    Preset("30 min", Calendar.MINUTE, 30),
    Preset("1 hour", Calendar.HOUR_OF_DAY, 1),
    Preset("2 hours", Calendar.HOUR_OF_DAY, 2),
    Preset("3 hours", Calendar.HOUR_OF_DAY, 3)
)

/** Projects and tasks use day presets; every subtask level also gets minute/hour presets. */
fun presetsFor(depth: Int): List<Preset> = if (depth <= 1) dayPresets else shortPresets + dayPresets

val customUnits = listOf(
    "Minutes" to Calendar.MINUTE,
    "Hours" to Calendar.HOUR_OF_DAY,
    "Days" to Calendar.DAY_OF_YEAR
)

fun addTo(startMs: Long, field: Int, amount: Int): Long =
    Calendar.getInstance().apply {
        timeInMillis = startMs
        add(field, amount)
    }.timeInMillis

// ---- Formatting -------------------------------------------------------------------------

/** "3d 04h 25m 10s" — every number carries its unit. Locale.US keeps digits as 0-9 on every device. */
fun formatDhms(ms: Long): String {
    val t = maxOf(0L, ms) / 1000
    val d = t / 86400
    val h = (t % 86400) / 3600
    val m = (t % 3600) / 60
    val s = t % 60
    return if (d > 0) String.format(Locale.US, "%dd %02dh %02dm %02ds", d, h, m, s)
    else String.format(Locale.US, "%02dh %02dm %02ds", h, m, s)
}

fun percentText(p: Float): String = String.format(Locale.US, "%d%%", Math.round(p * 100f))

// ---- Project colours ---------------------------------------------------------------------

/** Colours offered when creating a project (ARGB). */
val projectPalette: List<Int> = listOf(
    0xFF7C4DFF, 0xFF2979FF, 0xFF00B0FF, 0xFF00E676, 0xFFFFC400,
    0xFFFF9100, 0xFFFF1744, 0xFFFF4081, 0xFFD500F9, 0xFF1DE9B6
).map { it.toInt() }

/** A project's colour: the chosen one, or an automatic pick from the palette. */
fun colorOf(n: Node): Int = n.color ?: projectPalette[(n.id % projectPalette.size).toInt()]

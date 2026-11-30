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

/** DD:HH:MM:SS (days:hours:minutes:seconds). Locale.US keeps digits as 0-9 on every device. */
fun formatDhms(ms: Long): String {
    val t = maxOf(0L, ms) / 1000
    val d = t / 86400
    val h = (t % 86400) / 3600
    val m = (t % 3600) / 60
    val s = t % 60
    return String.format(Locale.US, "%02d:%02d:%02d:%02d", d, h, m, s)
}

fun percentText(p: Float): String = String.format(Locale.US, "%d%%", Math.round(p * 100f))

package com.progresspal.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Hand-entered counts for a task (e.g. hadith read): [perDay] is counted on every day the task was
 * done; [manual] ("yyyy-MM-dd" → count) replaces that for a single day.
 */
@Serializable
data class TaskCount(val perDay: Int = 0, val unit: String = "", val manual: Map<String, Int> = emptyMap())

/**
 * One row of the weekly task box. [kind]:
 *  salat (key = Fajr…Isha) · builtin (key = the built-in row's name) · activity (key = STT activity id)
 *  · task (key = Progress Pal task id) · ppt (key = Project Progress node id) · project (key = slot 0…)
 */
@Serializable
data class GridRowSpec(val kind: String, val key: String, val label: String, val color: Long)

@Serializable
data class InsightData(
    val counts: Map<String, TaskCount> = emptyMap(),
    /** Null = the default 20 rows. */
    val gridRows: List<GridRowSpec>? = null,
)

/** Task-wise improvement counts and the weekly task box layout. Stored in insights.json. */
object TaskInsights {
    const val MAX_ROWS = 20

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var file: File
    private val _data = MutableStateFlow(InsightData())
    val data: StateFlow<InsightData> = _data

    fun init(c: Context) {
        if (::file.isInitialized) return
        file = File(c.applicationContext.filesDir, "insights.json")
        if (file.exists()) runCatching { _data.value = json.decodeFromString<InsightData>(file.readText()) }
    }

    @Synchronized
    private fun update(f: (InsightData) -> InsightData) {
        val next = f(_data.value); _data.value = next
        if (::file.isInitialized) runCatching { file.writeText(json.encodeToString(next)) }
    }

    fun setPerDay(key: String, perDay: Int, unit: String) = update { d ->
        val c = d.counts[key] ?: TaskCount()
        d.copy(counts = d.counts + (key to c.copy(perDay = perDay.coerceAtLeast(0), unit = unit.trim())))
    }

    /** Sets one day's count; null goes back to the per-day number. */
    fun setManual(key: String, date: String, count: Int?) = update { d ->
        val c = d.counts[key] ?: TaskCount()
        val m = if (count == null) c.manual - date else c.manual + (date to count.coerceAtLeast(0))
        d.copy(counts = d.counts + (key to c.copy(manual = m)))
    }

    fun setGridRows(rows: List<GridRowSpec>?) = update { it.copy(gridRows = rows?.take(MAX_ROWS)) }
}

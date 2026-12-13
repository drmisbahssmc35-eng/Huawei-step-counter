package com.progresspal.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** One bubble of an idea's mind map. The root (parentId = null) is the idea itself. */
@Serializable
data class MindNode(
    val id: String = UUID.randomUUID().toString(),
    val parentId: String? = null,
    val text: String,
    /** Position on the map (map units; the root starts at 0,0). */
    val x: Float = 0f,
    val y: Float = 0f,
    val color: Long = 0xFFFFA000,
)

@Serializable
data class Idea(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val color: Long = 0xFFFFA000,
    val status: String = "Idea",
    val pinned: Boolean = false,
    val nodes: List<MindNode> = emptyList(),
)

@Serializable
data class IdeaData(val ideas: List<Idea> = emptyList())

/** Idea Box: notes for future projects, each with its own mind map. Stored in ideas.json. */
object IdeaBox {
    val STATUSES = listOf("Idea", "Planning", "Started", "Done")
    val COLORS = listOf(0xFFFFA000, 0xFF2979FF, 0xFF00C853, 0xFFAA00FF, 0xFFFF3D00, 0xFF00B8D4, 0xFFC51162, 0xFF6D4C41)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var file: File
    private val _data = MutableStateFlow(IdeaData())
    val data: StateFlow<IdeaData> = _data

    fun init(c: Context) {
        if (::file.isInitialized) return
        file = File(c.applicationContext.filesDir, "ideas.json")
        if (file.exists()) runCatching { _data.value = json.decodeFromString<IdeaData>(file.readText()) }
    }

    @Synchronized
    private fun update(f: (IdeaData) -> IdeaData) {
        val next = f(_data.value); _data.value = next
        if (::file.isInitialized) runCatching { file.writeText(json.encodeToString(next)) }
    }

    fun get(id: String): Idea? = _data.value.ideas.firstOrNull { it.id == id }

    fun add(title: String, note: String, color: Long): String {
        val i = Idea(title = title.trim(), note = note.trim(), color = color)
        update { it.copy(ideas = listOf(i) + it.ideas) }
        return i.id
    }

    /** Saves changes to an idea (title, note, colour, status, pin); the map's centre bubble follows the title. */
    fun edit(i: Idea, touch: Boolean = true) = update { d ->
        d.copy(ideas = d.ideas.map { o ->
            if (o.id != i.id) o else i.copy(
                updatedAt = if (touch) System.currentTimeMillis() else i.updatedAt,
                nodes = i.nodes.map { n -> if (n.parentId == null) n.copy(text = i.title, color = i.color) else n },
            )
        })
    }

    fun delete(id: String) = update { d -> d.copy(ideas = d.ideas.filterNot { it.id == id }) }

    fun setNodes(id: String, nodes: List<MindNode>) = update { d ->
        d.copy(ideas = d.ideas.map { if (it.id == id) it.copy(nodes = nodes, updatedAt = System.currentTimeMillis()) else it })
    }

    /** The map, with the centre bubble (the idea's title) added if it has none yet. */
    fun nodesOf(i: Idea): List<MindNode> =
        if (i.nodes.any { it.parentId == null }) i.nodes else listOf(MindNode(text = i.title, color = i.color)) + i.nodes

    /** The idea as text: title, date, note and the mind map as an indented outline (for sharing). */
    fun asText(i: Idea, date: String): String = buildString {
        append("💡 ").append(i.title).append('\n').append(date).append(" · ").append(i.status).append('\n')
        if (i.note.isNotBlank()) append('\n').append(i.note).append('\n')
        val nodes = nodesOf(i)
        val kids = nodes.groupBy { it.parentId }
        val root = nodes.first { it.parentId == null }
        if (kids[root.id].orEmpty().isNotEmpty()) {
            append("\nMind map:\n")
            fun walk(id: String, depth: Int) {
                kids[id].orEmpty().forEach { n -> append("  ".repeat(depth)).append("• ").append(n.text).append('\n'); walk(n.id, depth + 1) }
            }
            walk(root.id, 0)
        }
    }
}

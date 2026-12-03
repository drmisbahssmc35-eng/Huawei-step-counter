package com.progresspal.app.ppt

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One row for every level: project, task, subtask, level 1/2/3 subtask. */
data class Node(
    val id: Long,
    val parentId: Long?,
    val title: String,
    val startMs: Long,
    val endMs: Long,
    val done: Boolean,
    /** When a leaf was ticked done (null if not done, or done before this was tracked). */
    val doneAt: Long? = null,
    /** Chosen bar colour (ARGB) for projects; null = automatic from the palette. */
    val color: Int? = null
)

private class Db(context: Context) : SQLiteOpenHelper(context, "ppt_tracker.db", null, 3) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE nodes(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "parent_id INTEGER," +
                "title TEXT NOT NULL," +
                "start_ms INTEGER NOT NULL," +
                "end_ms INTEGER NOT NULL," +
                "done INTEGER NOT NULL DEFAULT 0," +
                "done_at INTEGER," +
                "color INTEGER)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE nodes ADD COLUMN done_at INTEGER")
        if (oldVersion < 3) db.execSQL("ALTER TABLE nodes ADD COLUMN color INTEGER")
    }

    fun all(): List<Node> {
        val out = ArrayList<Node>()
        readableDatabase.query("nodes", null, null, null, null, null, "id ASC").use { c ->
            val iId = c.getColumnIndexOrThrow("id")
            val iParent = c.getColumnIndexOrThrow("parent_id")
            val iTitle = c.getColumnIndexOrThrow("title")
            val iStart = c.getColumnIndexOrThrow("start_ms")
            val iEnd = c.getColumnIndexOrThrow("end_ms")
            val iDone = c.getColumnIndexOrThrow("done")
            val iDoneAt = c.getColumnIndexOrThrow("done_at")
            val iColor = c.getColumnIndexOrThrow("color")
            while (c.moveToNext()) {
                out.add(
                    Node(
                        id = c.getLong(iId),
                        parentId = if (c.isNull(iParent)) null else c.getLong(iParent),
                        title = c.getString(iTitle),
                        startMs = c.getLong(iStart),
                        endMs = c.getLong(iEnd),
                        done = c.getInt(iDone) == 1,
                        doneAt = if (c.isNull(iDoneAt)) null else c.getLong(iDoneAt),
                        color = if (c.isNull(iColor)) null else c.getInt(iColor)
                    )
                )
            }
        }
        return out
    }

    /** Adds [list] (ids from elsewhere) keeping their tree: each gets a new id, parents follow. */
    fun insertTree(list: List<Node>, keepOuterParents: Boolean = false): Int {
        val db = writableDatabase
        val newId = HashMap<Long, Long>()
        val ids = list.map { it.id }.toSet()
        var added = 0
        db.beginTransaction()
        try {
            var left = list
            while (left.isNotEmpty()) {
                val ready = left.filter { it.parentId == null || it.parentId in newId || it.parentId !in ids }
                if (ready.isEmpty()) break
                ready.forEach { n ->
                    val v = ContentValues().apply {
                        val p = n.parentId?.let { newId[it] ?: if (keepOuterParents && it !in ids) it else null }
                        if (p == null) putNull("parent_id") else put("parent_id", p)
                        put("title", n.title); put("start_ms", n.startMs); put("end_ms", n.endMs); put("done", if (n.done) 1 else 0)
                        if (n.doneAt == null) putNull("done_at") else put("done_at", n.doneAt)
                        if (n.color == null) putNull("color") else put("color", n.color)
                    }
                    newId[n.id] = db.insert("nodes", null, v); added++
                }
                left = left - ready.toSet()
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return added
    }

    fun insert(parentId: Long?, title: String, startMs: Long, endMs: Long, color: Int?) {
        val v = ContentValues().apply {
            if (parentId == null) putNull("parent_id") else put("parent_id", parentId)
            put("title", title)
            put("start_ms", startMs)
            put("end_ms", endMs)
            put("done", 0)
            if (color == null) putNull("color") else put("color", color)
        }
        writableDatabase.insert("nodes", null, v)
    }

    fun setParent(id: Long, parentId: Long?) {
        writableDatabase.update("nodes", ContentValues().apply { if (parentId == null) putNull("parent_id") else put("parent_id", parentId) }, "id = ?", arrayOf(id.toString()))
    }

    fun setDoneAt(id: Long, at: Long) {
        writableDatabase.update("nodes", ContentValues().apply { put("done_at", at) }, "id = ?", arrayOf(id.toString()))
    }

    fun setDone(id: Long, done: Boolean) {
        val v = ContentValues().apply {
            put("done", if (done) 1 else 0)
            if (done) put("done_at", System.currentTimeMillis()) else putNull("done_at")
        }
        writableDatabase.update("nodes", v, "id = ?", arrayOf(id.toString()))
    }

    fun update(id: Long, title: String, startMs: Long, endMs: Long, color: Int?) {
        val v = ContentValues().apply {
            if (color != null) put("color", color)
            put("title", title)
            put("start_ms", startMs)
            put("end_ms", endMs)
        }
        writableDatabase.update("nodes", v, "id = ?", arrayOf(id.toString()))
    }

    fun deleteAll(ids: List<Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            ids.forEach { db.delete("nodes", "id = ?", arrayOf(it.toString())) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

/** All tracker items, read straight from the database (for the home-screen widget). */
fun loadPptNodes(context: Context): List<Node> = Db(context.applicationContext).let { db -> try { db.all() } finally { db.close() } }

class TrackerViewModel(app: Application) : AndroidViewModel(app) {
    private val db = Db(app)

    private val _nodes = MutableStateFlow<List<Node>>(emptyList())
    val nodes: StateFlow<List<Node>> = _nodes

    /** Navigation path of ids from a project down to the node being viewed. Empty = dashboard. */
    private val _path = MutableStateFlow<List<Long>>(emptyList())
    val path: StateFlow<List<Long>> = _path

    init {
        refresh()
    }

    private fun refresh() {
        _nodes.value = db.all()
        com.progresspal.app.PptWidget.refresh(getApplication())
    }

    fun open(id: Long) {
        _path.value = _path.value + id
    }

    fun back() {
        if (_path.value.isNotEmpty()) _path.value = _path.value.dropLast(1)
    }

    /**
     * Imports the old Project Progress Tracker's database file (tracker.db, any version) or a backup
     * made here. Everything in it is added to what is already here. Returns how many items were added.
     */
    fun importFile(uri: android.net.Uri): Int {
        val ctx = getApplication<Application>()
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Could not open the file")
        val list: List<Node> = if (bytes.size >= 16 && String(bytes, 0, 15) == "SQLite format 3") {
            val tmp = java.io.File(ctx.cacheDir, "ppt_import.db").apply { writeBytes(bytes) }
            try {
                SQLiteDatabase.openDatabase(tmp.path, null, SQLiteDatabase.OPEN_READONLY).use { odb ->
                    val cols = odb.rawQuery("PRAGMA table_info(nodes)", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(1)) } }
                    val doneAt = if ("done_at" in cols) "done_at" else "NULL"
                    val color = if ("color" in cols) "color" else "NULL"
                    val out = ArrayList<Node>()
                    odb.rawQuery("SELECT id, parent_id, title, start_ms, end_ms, done, $doneAt, $color FROM nodes ORDER BY id", null).use { c ->
                        while (c.moveToNext()) out += Node(
                            c.getLong(0), if (c.isNull(1)) null else c.getLong(1), c.getString(2), c.getLong(3), c.getLong(4), c.getInt(5) == 1,
                            if (c.isNull(6)) null else c.getLong(6), if (c.isNull(7)) null else c.getInt(7),
                        )
                    }
                    out
                }
            } finally { tmp.delete() }
        } else {
            val arr = org.json.JSONObject(String(bytes)).getJSONArray("nodes")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Node(
                    o.getLong("id"), if (o.isNull("parentId")) null else o.getLong("parentId"), o.getString("title"), o.getLong("startMs"), o.getLong("endMs"), o.optBoolean("done"),
                    if (!o.has("doneAt") || o.isNull("doneAt")) null else o.getLong("doneAt"), if (!o.has("color") || o.isNull("color")) null else o.getInt("color"),
                )
            }
        }
        val n = db.insertTree(list)
        refresh()
        return n
    }

    /** Backup of everything as JSON. */
    fun exportJson(): String {
        val arr = org.json.JSONArray()
        _nodes.value.forEach { n ->
            arr.put(org.json.JSONObject().apply {
                put("id", n.id); put("parentId", n.parentId ?: org.json.JSONObject.NULL); put("title", n.title)
                put("startMs", n.startMs); put("endMs", n.endMs); put("done", n.done)
                put("doneAt", n.doneAt ?: org.json.JSONObject.NULL); put("color", n.color ?: org.json.JSONObject.NULL)
            })
        }
        return org.json.JSONObject().put("app", "Project Progress Tracker").put("nodes", arr).toString(2)
    }

    fun add(parentId: Long?, title: String, startMs: Long, endMs: Long, color: Int?) {
        db.insert(parentId, title, startMs, endMs, color)
        refresh()
    }

    fun update(id: Long, title: String, startMs: Long, endMs: Long, color: Int?) {
        db.update(id, title, startMs, endMs, color)
        refresh()
    }

    fun setDone(id: Long, done: Boolean) {
        db.setDone(id, done)
        refresh()
    }

    /** Moves an item (with everything inside it) under [parentId]; null = top level, as a project. */
    fun move(id: Long, parentId: Long?) {
        db.setParent(id, parentId)
        refresh()
    }

    /** Copies an item with everything inside it under [parentId] (null = top level). */
    fun copy(id: Long, parentId: Long?) {
        val tree = Tree(_nodes.value)
        val root = tree.byId[id] ?: return
        val list = ArrayList<Node>()
        fun collect(n: Node) { list += n; tree.kids(n.id).forEach { collect(it) } }
        collect(root)
        val sameParent = root.parentId == parentId
        list[0] = root.copy(parentId = parentId, title = if (sameParent) root.title + " (copy)" else root.title)
        db.insertTree(list, keepOuterParents = true)
        refresh()
    }

    /** Corrects when a ticked item was completed. */
    fun setDoneAt(id: Long, at: Long) {
        db.setDoneAt(id, at)
        refresh()
    }

    /** Deletes a node together with everything below it. */
    fun delete(id: Long) {
        val tree = Tree(_nodes.value)
        val ids = ArrayList<Long>()
        fun collect(n: Long) {
            ids.add(n)
            tree.kids(n).forEach { collect(it.id) }
        }
        collect(id)
        db.deleteAll(ids)
        refresh()
    }
}

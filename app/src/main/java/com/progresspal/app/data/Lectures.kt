package com.progresspal.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** A topic playlist made by the user (optionally filled from a YouTube playlist). */
@Serializable
data class LPlaylist(
    val id: Long,
    val name: String,
    val color: Long = 0xFF10B981,
    /** YouTube playlist it was imported from, to fetch new videos later. */
    val ytListId: String? = null,
)

@Serializable
data class LVideo(
    val ytId: String,
    val title: String,
    val playlistId: Long,
    val durationS: Int = 0,
    val positionS: Int = 0,
    val completed: Boolean = false,
    val addedAt: Long = 0,
    val order: Int = 0,
    val lastPlayedAt: Long = 0,
)

/** Seconds watched in one clock hour ("2026-12-04T09") for one playlist. */
@Serializable
data class LBucket(val hour: String, val playlistId: Long, val seconds: Int)

@Serializable
data class LectureData(
    val playlists: List<LPlaylist> = emptyList(),
    val videos: List<LVideo> = emptyList(),
    val buckets: List<LBucket> = emptyList(),
    val dailyTargetS: Int = 3600,
    val lastId: String? = null,
    val timerName: String? = null,
)

/**
 * Islamic lectures: the user's own topic playlists of YouTube videos, played inside the app. The saved
 * place is kept per video, and every second really watched is added to an hourly bucket, so the
 * analytics can show hours, days, weeks, months, years and lifetime.
 */
object Lectures {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var file: File
    private val _data = MutableStateFlow(LectureData())
    val data: StateFlow<LectureData> = _data

    /** Text shared from the YouTube app ("Share → Progress Pal"), waiting to be added. */
    val pendingShare = MutableStateFlow<String?>(null)

    private val HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH")

    val COLORS = listOf(0xFF10B981, 0xFF3B82F6, 0xFFF59E0B, 0xFFEF4444, 0xFF8B5CF6, 0xFFEC4899, 0xFF14B8A6, 0xFF84CC16)

    fun init(context: Context) {
        if (::file.isInitialized) return
        file = File(context.applicationContext.filesDir, "lectures.json")
        if (file.exists()) runCatching { _data.value = json.decodeFromString<LectureData>(file.readText()) }
        if (_data.value.playlists.isEmpty()) _data.value = _data.value.copy(playlists = listOf(LPlaylist(1, "General")))
    }

    @Synchronized
    private fun update(f: (LectureData) -> LectureData) {
        val next = f(_data.value); _data.value = next
        if (::file.isInitialized) runCatching { file.writeText(json.encodeToString(next)) }
    }

    // ───── playlists ─────
    fun addPlaylist(name: String, ytListId: String? = null): Long {
        var id = 0L
        update { d ->
            id = (d.playlists.maxOfOrNull { it.id } ?: 0) + 1
            d.copy(playlists = d.playlists + LPlaylist(id, name.trim().ifBlank { "Playlist $id" }, COLORS[(id % COLORS.size).toInt()], ytListId))
        }
        return id
    }
    fun renamePlaylist(id: Long, name: String) = update { d -> d.copy(playlists = d.playlists.map { if (it.id == id) it.copy(name = name.trim().ifBlank { it.name }) else it }) }
    fun setColor(id: Long, c: Long) = update { d -> d.copy(playlists = d.playlists.map { if (it.id == id) it.copy(color = c) else it }) }
    /** Deletes a playlist; its videos move to the first other playlist (watch time is kept). */
    fun deletePlaylist(id: Long) = update { d ->
        val rest = d.playlists.filter { it.id != id }.ifEmpty { listOf(LPlaylist(1, "General")) }
        val to = rest.first().id
        d.copy(playlists = rest, videos = d.videos.map { if (it.playlistId == id) it.copy(playlistId = to) else it })
    }

    // ───── videos ─────
    fun ids(text: String): List<String> =
        Regex("""(?:youtu\.be/|youtube\.com/(?:watch\?(?:[^ \n]*&)?v=|embed/|v/|shorts/|live/))([a-zA-Z0-9_-]{11})""").findAll(text).map { it.groupValues[1] }.distinct().toList()

    fun listId(text: String): String? = Regex("""[?&]list=([a-zA-Z0-9_-]{10,})""").find(text)?.groupValues?.get(1)

    /** Adds videos to [playlistId]; ones already in the library are moved there. Returns how many are new. */
    fun addVideos(playlistId: Long, items: List<YtItem>): Int {
        var added = 0
        update { d ->
            val have = d.videos.associateBy { it.ytId }
            var order = (d.videos.filter { it.playlistId == playlistId }.maxOfOrNull { it.order } ?: -1) + 1
            val now = System.currentTimeMillis()
            val fresh = items.distinctBy { it.id }.filter { it.id !in have }.map { added++; LVideo(it.id, it.title.ifBlank { "Lecture" }, playlistId, it.len, addedAt = now, order = order++) }
            val ids = items.map { it.id }.toSet()
            d.copy(videos = d.videos.map { v ->
                val i = items.firstOrNull { it.id == v.ytId }
                if (v.ytId in ids) v.copy(playlistId = playlistId, title = i?.title?.ifBlank { null } ?: v.title, durationS = if ((i?.len ?: 0) > 0) i!!.len else v.durationS) else v
            } + fresh)
        }
        return added
    }

    fun setTitle(ytId: String, t: String) = update { d -> d.copy(videos = d.videos.map { if (it.ytId == ytId) it.copy(title = t) else it }) }
    fun move(ytId: String, playlistId: Long) = update { d -> d.copy(videos = d.videos.map { if (it.ytId == ytId) it.copy(playlistId = playlistId) else it }) }
    fun remove(ytId: String) = update { d -> d.copy(videos = d.videos.filter { it.ytId != ytId }) }
    fun restart(ytId: String) = update { d -> d.copy(videos = d.videos.map { if (it.ytId == ytId) it.copy(completed = false, positionS = 0) else it }) }
    fun markDone(ytId: String) = update { d -> d.copy(videos = d.videos.map { if (it.ytId == ytId) it.copy(completed = true, positionS = 0) else it }) }
    fun complete(ytId: String) = markDone(ytId)
    fun setTarget(s: Int) = update { it.copy(dailyTargetS = s.coerceAtLeast(60)) }

    fun playlistVideos(d: LectureData, playlistId: Long?) =
        d.videos.filter { playlistId == null || it.playlistId == playlistId }.sortedWith(compareBy({ it.playlistId }, { it.order }))

    fun continueVideo(d: LectureData = _data.value): LVideo? =
        d.videos.firstOrNull { it.ytId == d.lastId && !it.completed }
            ?: d.videos.filter { !it.completed && it.positionS > 0 }.maxByOrNull { it.lastPlayedAt }

    /** The next unfinished video in the same playlist. */
    fun next(ytId: String): LVideo? {
        val d = _data.value
        val v = d.videos.firstOrNull { it.ytId == ytId } ?: return null
        val list = playlistVideos(d, v.playlistId)
        return list.dropWhile { it.ytId != ytId }.drop(1).firstOrNull { !it.completed }
    }

    /** Player report: position [pos] of [ytId]; [watchedS] seconds were really played since the last report. */
    fun progress(ytId: String, pos: Int, durationS: Int, watchedS: Int) = update { d ->
        val v = d.videos.firstOrNull { it.ytId == ytId } ?: return@update d
        val buckets = if (watchedS > 0) {
            val h = LocalDateTime.now().format(HOUR)
            if (d.buckets.any { it.hour == h && it.playlistId == v.playlistId })
                d.buckets.map { if (it.hour == h && it.playlistId == v.playlistId) it.copy(seconds = it.seconds + watchedS) else it }
            else d.buckets + LBucket(h, v.playlistId, watchedS)
        } else d.buckets
        d.copy(
            videos = d.videos.map {
                if (it.ytId == ytId) it.copy(positionS = pos.coerceAtLeast(0), durationS = if (durationS > 0) durationS else it.durationS, lastPlayedAt = System.currentTimeMillis()) else it
            },
            buckets = buckets, lastId = ytId,
        )
    }

    // ───── manual time ─────
    /** Seconds on [date] for [playlistId]. */
    fun daySeconds(d: LectureData, date: LocalDate, playlistId: Long) =
        d.buckets.filter { it.playlistId == playlistId && it.hour.startsWith(date.toString()) }.sumOf { it.seconds }

    /**
     * Sets the watch time of [playlistId] on [date] to [seconds]. Extra time goes into hour [hour];
     * less time is taken from the latest hours first.
     */
    fun setDay(date: LocalDate, playlistId: Long, seconds: Int, hour: Int) = update { d ->
        val day = date.toString()
        val mine = d.buckets.filter { it.playlistId == playlistId && it.hour.startsWith(day) }.sortedBy { it.hour }
        val others = d.buckets - mine.toSet()
        val now = mine.sumOf { it.seconds }
        val want = seconds.coerceAtLeast(0)
        val result = if (want >= now) {
            val key = day + "T%02d".format(hour.coerceIn(0, 23))
            val extra = want - now
            if (extra == 0) mine
            else if (mine.any { it.hour == key }) mine.map { if (it.hour == key) it.copy(seconds = it.seconds + extra) else it }
            else mine + LBucket(key, playlistId, extra)
        } else {
            var cut = now - want
            mine.reversed().map { b -> val c = minOf(cut, b.seconds); cut -= c; b.copy(seconds = b.seconds - c) }.filter { it.seconds > 0 }.reversed()
        }
        d.copy(buckets = others + result)
    }

    // ───── timer (Simple Time Tracker) ─────
    fun timerStarted(name: String) = update { it.copy(timerName = name) }
    fun timerStopped() { if (_data.value.timerName != null) update { it.copy(timerName = null) } }
    fun stopLeftoverTimer() {
        if (!::file.isInitialized) return
        val name = _data.value.timerName ?: return
        val a = SimpleTimeTracker.cache.value.activities.firstOrNull { it.name == name } ?: SttActivity(-8L, name)
        runCatching { SimpleTimeTracker.stop(a) }
        timerStopped()
    }

    // ───── analytics helpers ─────
    fun hourOf(b: LBucket): LocalDateTime? = runCatching { LocalDateTime.parse(b.hour + ":00") }.getOrNull()
    fun dayOf(b: LBucket): LocalDate? = runCatching { LocalDate.parse(b.hour.take(10)) }.getOrNull()
    fun today(d: LectureData = _data.value): Int { val t = LocalDate.now().toString(); return d.buckets.filter { it.hour.startsWith(t) }.sumOf { it.seconds } }
    fun streak(d: LectureData = _data.value): Int {
        val set = d.buckets.filter { it.seconds > 0 }.map { it.hour.take(10) }.toSet()
        var day = LocalDate.now()
        if (day.toString() !in set) day = day.minusDays(1)
        var n = 0
        while (day.toString() in set) { n++; day = day.minusDays(1) }
        return n
    }
    fun longestStreak(d: LectureData = _data.value): Int {
        val days = d.buckets.filter { it.seconds > 0 }.mapNotNull { dayOf(it) }.toSortedSet()
        var best = 0; var cur = 0; var prev: LocalDate? = null
        for (x in days) { cur = if (prev != null && prev.plusDays(1) == x) cur + 1 else 1; best = maxOf(best, cur); prev = x }
        return best
    }
}

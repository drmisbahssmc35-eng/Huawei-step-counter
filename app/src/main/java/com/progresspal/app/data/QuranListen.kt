package com.progresspal.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.LocalDate

/** One video of the Quran playlist, with where listening stopped. */
@Serializable
data class QVideo(
    val ytId: String,
    val title: String,
    val durationS: Int = 0,
    /** Saved place: playback continues from here. */
    val positionS: Int = 0,
    val completed: Boolean = false,
    val order: Int = 0,
)

/** Listening time on a day (seconds actually played). */
@Serializable
data class QDay(val date: String, val seconds: Int)

@Serializable
data class QuranData(
    val videos: List<QVideo> = emptyList(),
    val days: List<QDay> = emptyList(),
    val lastId: String? = null,
    val syncedAt: Long = 0,
    val dailyTargetS: Int = 1800,
)

/**
 * Listening Quran: the videos of a YouTube playlist, played inside the app. Every few seconds the
 * play position is saved (so it always continues where it stopped) and the time actually listened is
 * added to today's total.
 */
object QuranListen {
    const val PLAYLIST_ID = "PLHvd45IdmT50wjWBy0cSNq-HCKpHlFeiq"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var file: File
    private val _data = MutableStateFlow(QuranData())
    val data: StateFlow<QuranData> = _data

    fun init(context: Context) {
        if (::file.isInitialized) return
        file = File(context.applicationContext.filesDir, "quran_listen.json")
        if (file.exists()) runCatching { _data.value = json.decodeFromString<QuranData>(file.readText()) }
    }

    @Synchronized
    private fun update(f: (QuranData) -> QuranData) {
        val next = f(_data.value); _data.value = next
        runCatching { file.writeText(json.encodeToString(next)) }
    }

    fun today(d: QuranData = _data.value) = d.days.firstOrNull { it.date == LocalDate.now().toString() }?.seconds ?: 0
    fun total(d: QuranData = _data.value) = d.days.sumOf { it.seconds }
    fun setTarget(s: Int) = update { it.copy(dailyTargetS = s.coerceAtLeast(60)) }

    /** The video to continue with: the last one played (if not finished), else the next unfinished one. */
    fun continueVideo(d: QuranData = _data.value): QVideo? {
        val list = d.videos.sortedBy { it.order }
        val last = list.firstOrNull { it.ytId == d.lastId }
        if (last != null && !last.completed) return last
        val after = if (last != null) list.dropWhile { it.ytId != last.ytId }.drop(1) else list
        return after.firstOrNull { !it.completed } ?: list.firstOrNull { !it.completed } ?: list.firstOrNull()
    }

    fun next(ytId: String): QVideo? {
        val list = _data.value.videos.sortedBy { it.order }
        return list.dropWhile { it.ytId != ytId }.drop(1).firstOrNull()
    }

    /** Player reports position [pos] of [ytId]; [listenedS] seconds were really played since the last report. */
    fun progress(ytId: String, pos: Int, durationS: Int, listenedS: Int) = update { d ->
        val today = LocalDate.now().toString()
        val days = if (listenedS > 0) {
            if (d.days.any { it.date == today }) d.days.map { if (it.date == today) it.copy(seconds = it.seconds + listenedS) else it }
            else d.days + QDay(today, listenedS)
        } else d.days
        d.copy(
            videos = d.videos.map {
                if (it.ytId == ytId) it.copy(positionS = pos.coerceAtLeast(0), durationS = if (durationS > 0) durationS else it.durationS) else it
            },
            days = days, lastId = ytId,
        )
    }

    fun complete(ytId: String) = update { d ->
        d.copy(videos = d.videos.map { if (it.ytId == ytId) it.copy(completed = true, positionS = 0) else it }, lastId = ytId)
    }

    fun restart(ytId: String) = update { d -> d.copy(videos = d.videos.map { if (it.ytId == ytId) it.copy(completed = false, positionS = 0) else it }) }
    fun markDone(ytId: String) = update { d -> d.copy(videos = d.videos.map { if (it.ytId == ytId) it.copy(completed = true, positionS = 0) else it }) }

    /** Days in a row with listening, ending today (or yesterday). */
    fun streak(d: QuranData = _data.value): Int {
        val set = d.days.filter { it.seconds > 0 }.map { it.date }.toSet()
        var day = LocalDate.now()
        if (day.toString() !in set) day = day.minusDays(1)
        var n = 0
        while (day.toString() in set) { n++; day = day.minusDays(1) }
        return n
    }

    // ───── Playlist sync (no API key: the playlist page, then YouTube's own "load more" requests) ─────

    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    private fun http(url: String, body: String? = null): String {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            c.connectTimeout = 15_000; c.readTimeout = 25_000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            c.setRequestProperty("Cookie", "CONSENT=YES+1")
            if (body != null) {
                c.requestMethod = "POST"; c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            if (c.responseCode !in 200..299) throw java.io.IOException("YouTube returned ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    private fun text(e: JsonElement?): String {
        val o = e as? JsonObject ?: return ""
        o["simpleText"]?.jsonPrimitive?.contentOrNull?.let { return it }
        (o["content"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.let { return it }
        return (o["runs"] as? JsonArray)?.joinToString("") { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty() }.orEmpty()
    }

    private data class Item(val id: String, val title: String, val len: Int)

    private fun collect(root: JsonElement, items: MutableList<Item>, tokens: MutableList<String>) {
        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject -> {
                    val v = e["playlistVideoRenderer"] as? JsonObject
                    val cont = (e["continuationItemRenderer"] as? JsonObject)
                    if (v != null) {
                        val id = v["videoId"]?.jsonPrimitive?.contentOrNull
                        val len = v["lengthSeconds"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                            ?: WatchTracker.parseClock(text(v["lengthText"]))
                        if (id != null && items.none { it.id == id }) items += Item(id, text(v["title"]), len)
                    } else if (cont != null) {
                        Regex("\"token\":\"([^\"]+)\"").find(cont.toString())?.groupValues?.get(1)?.let { tokens += it }
                    } else e.values.forEach { walk(it) }
                }
                is JsonArray -> e.forEach { walk(it) }
                else -> {}
            }
        }
        walk(root)
    }

    /** Reads the playlist and adds new videos (keeps saved places). Returns how many videos it has. */
    suspend fun sync(): Int = withContext(Dispatchers.IO) {
        val page = http("https://www.youtube.com/playlist?list=$PLAYLIST_ID&hl=en")
        val start = page.indexOf("ytInitialData = ").takeIf { it >= 0 }?.plus(16)
            ?: page.indexOf("ytInitialData\"] = ").takeIf { it >= 0 }?.plus(18)
            ?: throw java.io.IOException("Couldn't read the playlist")
        val end = page.indexOf(";</script>", start)
        val items = mutableListOf<Item>(); val tokens = mutableListOf<String>()
        collect(json.parseToJsonElement(page.substring(start, end)), items, tokens)
        val ver = Regex("\"INNERTUBE_CLIENT_VERSION\":\"([^\"]+)\"").find(page)?.groupValues?.get(1) ?: "2.20241201.00.00"
        val key = Regex("\"INNERTUBE_API_KEY\":\"([^\"]+)\"").find(page)?.groupValues?.get(1)
        var guard = 0
        while (tokens.isNotEmpty() && guard++ < 30) {
            val tok = tokens.removeAt(0)
            val body = """{"context":{"client":{"clientName":"WEB","clientVersion":"$ver","hl":"en"}},"continuation":"$tok"}"""
            val res = runCatching { http("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false" + (key?.let { "&key=$it" } ?: ""), body) }.getOrNull() ?: break
            collect(json.parseToJsonElement(res), items, tokens)
        }
        if (items.isEmpty()) throw java.io.IOException("The playlist looks empty")
        update { d ->
            val old = d.videos.associateBy { it.ytId }
            val merged = items.mapIndexed { i, it ->
                old[it.id]?.copy(title = it.title.ifBlank { old[it.id]!!.title }, durationS = if (it.len > 0) it.len else old[it.id]!!.durationS, order = i)
                    ?: QVideo(it.id, it.title, it.len, order = i)
            }
            // Keep videos removed from the playlist only if they were listened to.
            val gone = d.videos.filter { v -> items.none { it.id == v.ytId } && (v.positionS > 0 || v.completed) }
                .mapIndexed { i, v -> v.copy(order = items.size + i) }
            d.copy(videos = merged + gone, syncedAt = System.currentTimeMillis())
        }
        items.size
    }
}

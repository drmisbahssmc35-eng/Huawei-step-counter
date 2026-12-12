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

/** A video found in a YouTube playlist: id, title, length in seconds (0 if unknown). */
data class YtItem(val id: String, val title: String, val len: Int)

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
    /** Simple Time Tracker activity the player started and has not stopped yet. */
    val timerName: String? = null,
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

    /**
     * The Simple Time Tracker activity for listening to the Quran ("Al Quran Listening"). Never the
     * recitation one ("Quran Tilwat"): an activity is only taken when its name says listening, or,
     * failing that, a Quran activity that is not about reciting or reading.
     */
    fun listeningActivity(acts: List<SttActivity> = SimpleTimeTracker.cache.value.activities): SttActivity {
        fun has(n: String, words: List<String>) = words.any { n.contains(it, ignoreCase = true) }
        val quran = listOf("quran", "qur'an", "koran", "কুরআন", "কোরআন", "কোরান", "কুরান")
        val listen = listOf("listen", "শোন", "শুন", "শ্রবণ", "audio", "অডিও")
        val recite = listOf("tilaw", "tilw", "telaw", "তিলাওয়াত", "তেলাওয়াত", "recit", "read", "পড়া", "পাঠ", "hifz", "হিফজ")
        return acts.firstOrNull { has(it.name, quran) && has(it.name, listen) }
            ?: acts.firstOrNull { has(it.name, quran) && !has(it.name, recite) }
            ?: SttActivity(-7L, "Al Quran Listening")
    }

    fun timerStarted(name: String) = update { it.copy(timerName = name) }
    fun timerStopped() { if (_data.value.timerName != null) update { it.copy(timerName = null) } }

    /** Stops the Simple Time Tracker activity if a player started it and was closed without stopping it. */
    fun stopLeftoverTimer() {
        if (!::file.isInitialized) return
        val name = _data.value.timerName ?: return
        val a = SimpleTimeTracker.cache.value.activities.firstOrNull { it.name == name } ?: SttActivity(-7L, name)
        runCatching { SimpleTimeTracker.stop(a) }
        timerStopped()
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

    private fun http(url: String, body: String? = null, headers: Map<String, String> = emptyMap()): String {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            c.connectTimeout = 15_000; c.readTimeout = 25_000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            c.setRequestProperty("Cookie", "CONSENT=YES+1")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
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


    private val clockRx = Regex("\"(?:text|content|simpleText)\":\"(\\d{1,2}(?::\\d{2}){1,2})\"")

    /** Finds the playlist's videos in YouTube's page data: the classic list items and the newer "lockup" items. */
    private fun collect(root: JsonElement, items: MutableList<YtItem>, tokens: MutableList<String>, panelOnly: Boolean = false) {
        fun add(id: String?, title: String, len: Int) {
            if (id == null || id.length != 11) return
            val i = items.indexOfFirst { it.id == id }
            if (i < 0) items += YtItem(id, title, len)
            else if (items[i].title.isBlank() && title.isNotBlank()) items[i] = YtItem(id, title, if (len > 0) len else items[i].len)
        }
        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject -> {
                    val v = (if (panelOnly) e["playlistPanelVideoRenderer"] else e["playlistVideoRenderer"] ?: e["playlistPanelVideoRenderer"]) as? JsonObject
                    val lock = if (panelOnly) null else e["lockupViewModel"] as? JsonObject
                    val cont = if (panelOnly) null else e["continuationItemRenderer"] as? JsonObject
                    when {
                        v != null -> {
                            val len = v["lengthSeconds"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                                ?: WatchTracker.parseClock(text(v["lengthText"]))
                            add(v["videoId"]?.jsonPrimitive?.contentOrNull, text(v["title"]), len)
                        }
                        lock != null -> {
                            val type = lock["contentType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            if (type.isEmpty() || type.contains("VIDEO")) {
                                val meta = ((lock["metadata"] as? JsonObject)?.get("lockupMetadataViewModel") as? JsonObject)
                                val raw = lock.toString()
                                val len = clockRx.find(raw)?.groupValues?.get(1)?.let { WatchTracker.parseClock(it) } ?: 0
                                add(lock["contentId"]?.jsonPrimitive?.contentOrNull, text(meta?.get("title")), len)
                            }
                        }
                        cont != null -> {
                            val raw = cont.toString()
                            (Regex("\"continuationCommand\":\\{\"token\":\"([^\"]+)\"").find(raw) ?: Regex("\"token\":\"([^\"]+)\"").find(raw))
                                ?.groupValues?.get(1)?.let { if (it !in tokens) tokens += it }
                        }
                        else -> e.values.forEach { walk(it) }
                    }
                }
                is JsonArray -> e.forEach { walk(it) }
                else -> {}
            }
        }
        walk(root)
    }

    /** Last resort: the playlist's RSS feed (newest 15 videos, but with titles). */
    private fun rss(listId: String): List<YtItem> = runCatching {
        val x = http("https://www.youtube.com/feeds/videos.xml?playlist_id=$listId")
        Regex("<entry>.*?<yt:videoId>([^<]+)</yt:videoId>.*?<title>([^<]*)</title>", RegexOption.DOT_MATCHES_ALL)
            .findAll(x).map { YtItem(it.groupValues[1], unescape(it.groupValues[2]), 0) }.toList()
    }.getOrDefault(emptyList())

    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")

    /** Reads all videos of the public YouTube playlist [listId] (no API key needed). */
    suspend fun fetchPlaylist(listId: String): List<YtItem> = withContext(Dispatchers.IO) {
        val page = http("https://www.youtube.com/playlist?list=$listId&hl=en")
        val start = page.indexOf("ytInitialData = ").takeIf { it >= 0 }?.plus(16)
            ?: page.indexOf("ytInitialData\"] = ").takeIf { it >= 0 }?.plus(18)
            ?: throw java.io.IOException("Couldn't read the playlist")
        val end = page.indexOf(";</script>", start)
        val items = mutableListOf<YtItem>(); val tokens = mutableListOf<String>()
        collect(json.parseToJsonElement(page.substring(start, end)), items, tokens)
        val ver = Regex("\"INNERTUBE_CLIENT_VERSION\":\"([^\"]+)\"").find(page)?.groupValues?.get(1) ?: "2.20241201.00.00"
        val key = Regex("\"INNERTUBE_API_KEY\":\"([^\"]+)\"").find(page)?.groupValues?.get(1)
        val visitor = Regex("\"VISITOR_DATA\":\"([^\"]+)\"").find(page)?.groupValues?.get(1)
        val heads = buildMap {
            put("X-YouTube-Client-Name", "1"); put("X-YouTube-Client-Version", ver)
            put("Origin", "https://www.youtube.com"); put("Referer", "https://www.youtube.com/playlist?list=$listId")
            visitor?.let { put("X-Goog-Visitor-Id", it) }
        }
        // "Load more": YouTube gives 100 videos per page.
        var guard = 0
        while (tokens.isNotEmpty() && guard++ < 30) {
            val tok = tokens.removeAt(0)
            val client = """{"clientName":"WEB","clientVersion":"$ver","hl":"en"""" + (visitor?.let { ""","visitorData":"$it"""" } ?: "") + "}"
            val body = """{"context":{"client":$client},"continuation":"$tok"}"""
            val res = runCatching { http("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false" + (key?.let { "&key=$it" } ?: ""), body, heads) }.getOrNull()
                ?: runCatching { http("https://www.youtube.com/youtubei/v1/browse?prettyPrint=false", body, heads) }.getOrNull()
                ?: continue
            runCatching { collect(json.parseToJsonElement(res), items, tokens) }
        }
        // Still short (or "load more" refused): the watch page of the last video shows the playlist around it.
        var rounds = 0
        while (items.isNotEmpty() && rounds++ < 6) {
            val before = items.size
            val last = items.last().id
            val w = runCatching { http("https://www.youtube.com/watch?v=$last&list=$listId&hl=en") }.getOrNull() ?: break
            val st = w.indexOf("ytInitialData = ").takeIf { it >= 0 }?.plus(16) ?: break
            val en = w.indexOf(";</script>", st).takeIf { it > st } ?: break
            runCatching { collect(json.parseToJsonElement(w.substring(st, en)), items, mutableListOf(), panelOnly = true) }
            if (items.size == before) break
        }
        if (items.isEmpty()) {
            // Page in an unknown layout: take the video ids in page order, titles from the RSS feed.
            val feed = rss(listId).associate { it.id to it.title }
            Regex("\"(?:videoId|contentId)\":\"([\\w-]{11})\"").findAll(page).map { it.groupValues[1] }.distinct()
                .forEach { id -> items += YtItem(id, feed[id].orEmpty(), 0) }
            if (items.isEmpty()) rss(listId).reversed().forEach { items += it }
            items.forEachIndexed { i, it -> if (it.title.isBlank()) items[i] = it.copy(title = "Video ${i + 1}") }
        }
        if (items.isEmpty()) throw java.io.IOException("The playlist looks empty (${page.length / 1024} KB page)")
        items.toList()
    }

    /** Title of one YouTube video (YouTube's oEmbed, no key). */
    suspend fun videoTitle(id: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val r = http("https://www.youtube.com/oembed?url=https%3A%2F%2Fwww.youtube.com%2Fwatch%3Fv%3D$id&format=json")
            (json.parseToJsonElement(r) as JsonObject)["title"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()
    }

    /** Reads the playlist and adds new videos (keeps saved places). Returns how many videos it has. */
    suspend fun sync(): Int = withContext(Dispatchers.IO) {
        val items = fetchPlaylist(PLAYLIST_ID)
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

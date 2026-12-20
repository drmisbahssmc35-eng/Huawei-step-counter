package com.progresspal.app.data

import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** One day of phone use: seconds and opens per app, seconds per hour (24), and unlocks. */
@Serializable
data class ScreenDay(
    val date: String,
    val apps: Map<String, Int> = emptyMap(),
    val opens: Map<String, Int> = emptyMap(),
    val hours: List<Int> = List(24) { 0 },
    val unlocks: Int = 0,
    /** Seconds per hour (24) spent in distracting apps (social media, video, games). Empty on days saved before this. */
    val distract: List<Int> = emptyList(),
) {
    val total: Int get() = apps.values.sum()
}

@Serializable
data class ScreenData(
    val days: Map<String, ScreenDay> = emptyMap(),
    /** Daily limit in minutes per app package. */
    val limits: Map<String, Int> = emptyMap(),
    /** Category per app package: 1 productive, -1 distracting, 0 neutral (missing = automatic guess). */
    val cats: Map<String, Int> = emptyMap(),
    /** App names seen so far (kept after an app is uninstalled). */
    val labels: Map<String, String> = emptyMap(),
    /** package → date a limit warning was last shown. */
    val warned: Map<String, String> = emptyMap(),
    /** No Facebook challenge: when the current streak began (null = not started). */
    val fbStart: Long? = null,
    /** Events up to this time have already been checked for Facebook use. */
    val fbChecked: Long = 0,
    /** Highest rank already announced in the current streak. */
    val fbRank: Int = -1,
    /** Earlier streaks, ended by opening Facebook. */
    val fbHistory: List<FbAttempt> = emptyList(),
)

@Serializable
data class FbAttempt(val start: Long, val end: Long)

/** A rank in the No Facebook challenge, reached after [hours] without Facebook. */
data class FbRank(val title: String, val hours: Double, val emoji: String)

/** An addiction level (YourHour style), by average daily non-productive phone time. */
data class AddictionLevel(val name: String, val range: String, val stars: Int, val text: String, val maxHours: Double)

/**
 * Screen Time, like YourHour: reads Android's own usage records (needs "Usage access") and keeps one
 * saved summary per day, so history keeps growing past the ~7–10 days Android itself keeps.
 */
object ScreenTime {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var app: Context
    private lateinit var file: File
    private val _data = MutableStateFlow(ScreenData())
    val data: StateFlow<ScreenData> = _data

    fun init(c: Context) {
        if (::app.isInitialized) return
        app = c.applicationContext
        file = File(app.filesDir, "screen_time.json")
        _data.value = runCatching { json.decodeFromString<ScreenData>(file.readText()) }.getOrDefault(ScreenData())
        schedule()
        Thread { runCatching { sync() } }.start()
    }

    private fun save(d: ScreenData) {
        _data.value = d
        runCatching { file.writeText(json.encodeToString(d)) }
    }

    fun hasAccess(c: Context = app): Boolean {
        val ops = c.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    // ---- reading Android's records ----

    private const val RESUMED = 1          // ACTIVITY_RESUMED / MOVE_TO_FOREGROUND
    private const val PAUSED = 2           // ACTIVITY_PAUSED / MOVE_TO_BACKGROUND
    private const val SCREEN_ON = 15
    private const val SCREEN_OFF = 16
    private const val KEYGUARD_SHOWN = 17
    private const val KEYGUARD_HIDDEN = 18
    private const val STOPPED = 23
    private const val MAX_SESSION_MS = 3 * 3600_000L // guards against a missing "paused" record

    /** Home-screen apps and the system UI don't count as "using an app". */
    private fun ignored(): Set<String> {
        val pm = app.packageManager
        val home = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }
        }.getOrDefault(emptyList())
        return (home + listOf("com.android.systemui", "android", "com.android.settings.intelligence")).toSet()
    }

    private fun compute(date: LocalDate, skip: Set<String>): ScreenDay {
        val zone = ZoneId.systemDefault()
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = minOf(date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), System.currentTimeMillis())
        val usm = app.getSystemService(UsageStatsManager::class.java)
        val apps = HashMap<String, Long>()
        val opens = HashMap<String, Int>()
        val hours = LongArray(24)
        val distract = LongArray(24)
        val bad = HashMap<String, Boolean>()
        var unlocks = 0

        fun add(pkg: String, a: Long, b: Long) {
            val from = maxOf(a, start); val to = minOf(b, end, a + MAX_SESSION_MS)
            if (to <= from || pkg in skip) return
            apps[pkg] = (apps[pkg] ?: 0L) + (to - from)
            var t = from
            while (t < to) {
                val h = ((t - start) / 3600_000L).toInt().coerceIn(0, 23)
                val hourEnd = minOf(start + (h + 1) * 3600_000L, to)
                // Days with a clock change are 23/25 hours long: anything past the 24th hour goes into hour 23.
                val stop = if (h == 23) to else hourEnd
                hours[h] += stop - t
                if (bad.getOrPut(pkg) { runCatching { category(pkg) == -1 }.getOrDefault(false) }) distract[h] += stop - t
                t = stop
            }
        }

        // Start a few hours early so an app already open at midnight is counted from 00:00.
        val ev = usm.queryEvents(start - 4 * 3600_000L, end)
        val e = UsageEvents.Event()
        var cur: String? = null
        var since = 0L
        var last: String? = null
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            val t = e.timeStamp
            val pkg = e.packageName ?: continue
            when (e.eventType) {
                RESUMED -> {
                    if (cur != null && cur != pkg) add(cur!!, since, t)
                    if (cur != pkg) since = t
                    cur = pkg
                    if (pkg != last && t >= start && pkg !in skip) opens[pkg] = (opens[pkg] ?: 0) + 1
                    if (pkg !in skip) last = pkg
                }
                PAUSED, STOPPED -> if (cur == pkg) { add(pkg, since, t); cur = null }
                SCREEN_OFF, KEYGUARD_SHOWN -> { cur?.let { add(it, since, t) }; cur = null; last = null }
                KEYGUARD_HIDDEN -> if (t >= start) unlocks++
                SCREEN_ON -> if (Build.VERSION.SDK_INT < 28 && t >= start) unlocks++
            }
        }
        cur?.let { add(it, since, end) }
        return ScreenDay(
            date.toString(),
            apps.mapValues { (it.value / 1000).toInt() }.filterValues { it > 0 },
            opens,
            hours.map { (it / 1000).toInt() },
            unlocks,
            distract.map { (it / 1000).toInt() },
        )
    }

    /** Reads the last 8 days from Android and saves them; older saved days are kept as they are. */
    @Synchronized
    fun sync() {
        if (!::app.isInitialized || !hasAccess()) return
        val skip = ignored()
        val today = LocalDate.now()
        var d = _data.value
        val days = d.days.toMutableMap()
        val labels = d.labels.toMutableMap()
        for (i in 0..7) {
            val date = today.minusDays(i.toLong())
            val day = runCatching { compute(date, skip) }.getOrNull() ?: continue
            val old = days[date.toString()]
            // Android drops old records: keep what was saved if the fresh read is smaller.
            if (i == 0 || old == null || day.total >= old.total) if (day.total > 0 || old == null) days[date.toString()] = day
            day.apps.keys.forEach { p -> if (p !in labels) labels[p] = labelOf(p) }
        }
        d = _data.value.copy(days = days, labels = labels)
        save(d)
        runCatching { checkFacebook() }
    }

    // ---- apps ----

    private fun labelOf(pkg: String): String = runCatching {
        val pm = app.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrElse { pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() } }

    fun label(pkg: String): String = _data.value.labels[pkg] ?: labelOf(pkg)

    private val distractingPkgs = listOf(
        "com.facebook.katana", "com.facebook.lite", "com.facebook.orca", "com.facebook.mlite", "com.instagram.android",
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.google.android.youtube", "com.twitter.android",
        "com.snapchat.android", "com.reddit.frontpage", "com.netflix.mediaclient", "com.likee.video", "video.like",
        "com.imo.android.imoim", "com.pinterest", "com.instagram.barcelona",
    )

    /** 1 productive, 0 neutral, -1 distracting: your choice, or a guess from the app's type. */
    fun category(pkg: String): Int {
        _data.value.cats[pkg]?.let { return it }
        if (pkg == app.packageName) return 1
        if (pkg in distractingPkgs) return -1
        val cat = runCatching { app.packageManager.getApplicationInfo(pkg, 0) }.getOrNull()?.let {
            if (Build.VERSION.SDK_INT >= 26) it.category else ApplicationInfo.CATEGORY_UNDEFINED
        } ?: ApplicationInfo.CATEGORY_UNDEFINED
        return when (cat) {
            ApplicationInfo.CATEGORY_GAME, ApplicationInfo.CATEGORY_SOCIAL, ApplicationInfo.CATEGORY_VIDEO -> -1
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> 1
            else -> 0
        }
    }

    fun setCategory(pkg: String, c: Int) = save(_data.value.let { it.copy(cats = it.cats + (pkg to c)) })

    fun setLimit(pkg: String, minutes: Int?) = save(_data.value.let {
        it.copy(limits = if (minutes == null || minutes <= 0) it.limits - pkg else it.limits + (pkg to minutes), warned = it.warned - pkg)
    })

    fun day(date: LocalDate): ScreenDay? = _data.value.days[date.toString()]

    /** Short line for the Home card. */
    fun summary(): String? {
        if (!::app.isInitialized || !hasAccess()) return null
        val d = day(LocalDate.now()) ?: return null
        val fb = _data.value.fbStart?.let { " · 🚫FB ${durMs(fbStreakMs())}" } ?: ""
        return "Today ${dur(d.total)} · ${d.unlocks} unlocks$fb"
    }

    // ---- addiction level ----

    val LEVELS = listOf(
        AddictionLevel("Addicted", "more than 5.5 hr", 0, "You seem to be mentally and physically devoted to your phone, in a way that you grow anxious when it is not within sight!", Double.MAX_VALUE),
        AddictionLevel("Obsessed", "4.5 hr – 5.5 hr", 1, "Although you are a step below, your phone still seems to be on your mind at most times. You talk and worry about it as if it's a person!", 5.5),
        AddictionLevel("Dependent", "3.5 hr – 4.5 hr", 2, "You've grown pretty dependent on your phone for small tasks. It is still your support in most ways!", 4.5),
        AddictionLevel("Habitual", "2.5 hr – 3.5 hr", 3, "Your phone is your daily companion and has become your habit. You still cannot do without it for a single day!", 3.5),
        AddictionLevel("Achiever", "1 hr – 2.5 hr", 4, "You have control over your phone use, but you still eagerly want to use it. Your achieving is still higher!", 2.5),
        AddictionLevel("Champion", "less than 1 hr", 5, "You've overcome your addiction. You are a smart user of your smartphone, but be careful: the addiction may come back!", 1.0),
    )

    /**
     * Average daily phone time over the last 7 days (not counting today, unless there is nothing else),
     * leaving out apps marked Productive. Returns the level index in [LEVELS], the average in seconds
     * and how many days were used; null when there is no data.
     */
    fun addiction(d: ScreenData = _data.value): Triple<Int, Int, Int>? {
        val today = LocalDate.now()
        var days = (1..7).mapNotNull { d.days[today.minusDays(it.toLong()).toString()] }.filter { it.total > 0 }
        if (days.isEmpty()) days = listOfNotNull(d.days[today.toString()]).filter { it.total > 0 }
        if (days.isEmpty()) return null
        val avg = days.sumOf { day -> day.apps.entries.filter { category(it.key) != 1 }.sumOf { it.value } } / days.size
        val h = avg / 3600.0
        val idx = LEVELS.indices.last { i -> i == 0 || h < LEVELS[i].maxHours }
        return Triple(idx, avg, days.size)
    }

    // ---- No Facebook challenge ----

    val FB_PKGS = setOf("com.facebook.katana", "com.facebook.lite")

    val FB_RANKS = listOf(
        FbRank("Medical Admission Candidate", 0.5, "📝"),
        FbRank("Medical 1st Year Student", 1.0, "📘"),
        FbRank("Medical 2nd Year Student", 3.0, "🫀"),
        FbRank("Medical 3rd Year Student", 7.0, "🧪"),
        FbRank("Medical 4th Year Student", 14.0, "🩻"),
        FbRank("Medical 5th Year Student", 24.0, "📚"),
        FbRank("Intern Doctor", 3 * 24.0, "🩺"),
        FbRank("MBBS Doctor", 7 * 24.0, "👨‍⚕️"),
        FbRank("PG Trainee", 10 * 24.0, "🏥"),
        FbRank("MS Resident Phase A", 14 * 24.0, "🦴"),
        FbRank("MS Resident Phase B", 21 * 24.0, "🦿"),
        FbRank("MS Final Candidate", 28 * 24.0, "📜"),
        FbRank("MS in Orthopaedics", 30 * 24.0, "🎓"),
        FbRank("Assistant Registrar", 44 * 24.0, "🔬"),
        FbRank("Registrar", 60 * 24.0, "🩹"),
        FbRank("Assistant Professor", 74 * 24.0, "👔"),
        FbRank("Associate Professor", 90 * 24.0, "🏅"),
        FbRank("Professor", 180 * 24.0, "👑"),
    )

    /** Index in [FB_RANKS] reached after [ms] without Facebook; -1 before the first rank. */
    fun fbRankIndex(ms: Long): Int = FB_RANKS.indexOfLast { ms >= it.hours * 3600_000L }

    fun fbStreakMs(d: ScreenData = _data.value): Long = d.fbStart?.let { maxOf(0L, System.currentTimeMillis() - it) } ?: 0L

    fun fbBestMs(d: ScreenData = _data.value): Long = maxOf(fbStreakMs(d), d.fbHistory.maxOfOrNull { it.end - it.start } ?: 0L)

    fun startFbChallenge() {
        val now = System.currentTimeMillis()
        save(_data.value.copy(fbStart = now, fbChecked = now, fbRank = -1))
    }

    fun quitFbChallenge() {
        val d = _data.value
        val s = d.fbStart ?: return
        save(d.copy(fbStart = null, fbRank = -1, fbHistory = d.fbHistory + FbAttempt(s, System.currentTimeMillis())))
    }

    /**
     * Looks for Facebook use since the last check. Opening Facebook ends the streak (it goes into the
     * history) and a new one starts from the moment Facebook was last left.
     */
    private fun checkFacebook() {
        val d = _data.value
        val start = d.fbStart ?: return
        val now = System.currentTimeMillis()
        val from = maxOf(start, d.fbChecked - 3600_000L)
        val ev = app.getSystemService(UsageStatsManager::class.java).queryEvents(from, now)
        val e = UsageEvents.Event()
        var firstUse: Long? = null
        var lastSeen = 0L
        var open = false
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            if (e.packageName !in FB_PKGS || e.timeStamp <= start) continue
            when (e.eventType) {
                RESUMED -> { if (firstUse == null) firstUse = e.timeStamp; lastSeen = e.timeStamp; open = true }
                PAUSED, STOPPED -> { lastSeen = e.timeStamp; open = false }
            }
        }
        val used = firstUse
        if (used == null) { save(d.copy(fbChecked = now)); return }
        val restart = if (open) now else lastSeen
        save(d.copy(fbStart = restart, fbChecked = now, fbRank = -1, fbHistory = d.fbHistory + FbAttempt(start, used)))
        notify(7990, "📵 Facebook opened: streak reset", "Your No Facebook streak was ${durMs(used - start)}. A new one has started. You can do it!")
    }

    /** Congratulates once for each new rank. */
    fun checkFbPromotion() {
        val d = _data.value
        if (d.fbStart == null) return
        val r = fbRankIndex(fbStreakMs(d))
        if (r <= d.fbRank) return
        save(d.copy(fbRank = r))
        if (r >= 0) notify(7991, "${FB_RANKS[r].emoji} Promoted: ${FB_RANKS[r].title}!", "${durMs(fbStreakMs(d))} without Facebook. " +
            (FB_RANKS.getOrNull(r + 1)?.let { "Next: ${it.title}." } ?: "You've reached the top!"))
    }

    fun durMs(ms: Long): String {
        val m = ms / 60_000; val h = m / 60; val dd = h / 24
        return when { dd > 0 -> "${dd}d ${h % 24}h"; h > 0 -> "${h}h ${m % 60}m"; else -> "${m}m" }
    }

    private fun notify(id: Int, title: String, text: String) {
        val nm = app.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("nofb", "No Facebook challenge", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            app, 94, Intent(app, com.progresspal.app.MainActivity::class.java).putExtra(com.progresspal.app.MainActivity.EXTRA_OPEN, "screentime")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(app, "nofb").setSmallIcon(android.R.drawable.star_on)
            .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { nm.notify(id, n) }
    }

    fun dur(s: Int): String {
        val h = s / 3600; val m = s % 3600 / 60
        return when { h > 0 -> "${h}h ${m}m"; m > 0 -> "${m}m"; else -> "${s}s" }
    }

    // ---- limits ----

    /** Warns once a day per app when its daily limit is reached. */
    fun checkLimits() {
        val d = _data.value
        if (d.limits.isEmpty()) return
        val today = LocalDate.now().toString()
        val used = d.days[today]?.apps ?: return
        val over = d.limits.filter { (p, min) -> (used[p] ?: 0) >= min * 60 && d.warned[p] != today }
        if (over.isEmpty()) return
        val nm = app.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("screentime", "Screen time limits", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            app, 93, Intent(app, com.progresspal.app.MainActivity::class.java).putExtra(com.progresspal.app.MainActivity.EXTRA_OPEN, "screentime")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        over.forEach { (p, min) ->
            val n = NotificationCompat.Builder(app, "screentime")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("⏳ ${label(p)}: daily limit reached")
                .setContentText("You've used it for ${dur(used[p] ?: 0)} today (limit ${dur(min * 60)}). Time to put it down.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(open).setAutoCancel(true).build()
            runCatching { nm.notify(7950 + (p.hashCode() and 0x3ff), n) }
        }
        save(_data.value.let { it.copy(warned = it.warned + over.keys.associateWith { today }) })
    }

    private fun schedule() {
        val req = androidx.work.PeriodicWorkRequestBuilder<ScreenTimeWorker>(15, java.util.concurrent.TimeUnit.MINUTES).build()
        runCatching {
            androidx.work.WorkManager.getInstance(app).enqueueUniquePeriodicWork("screen-time", androidx.work.ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

/** Every 15 minutes: saves today's usage and warns about daily limits. */
class ScreenTimeWorker(ctx: Context, params: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        ScreenTime.init(applicationContext)
        if (!ScreenTime.hasAccess(applicationContext)) return Result.success()
        ScreenTime.sync()
        ScreenTime.checkLimits()
        ScreenTime.checkFbPromotion()
        return Result.success()
    }
}

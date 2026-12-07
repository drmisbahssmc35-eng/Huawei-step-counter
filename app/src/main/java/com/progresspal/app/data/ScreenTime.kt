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
)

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
        d = d.copy(days = days, labels = labels)
        save(d)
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
        return "Today ${dur(d.total)} · ${d.unlocks} unlocks"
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
        return Result.success()
    }
}

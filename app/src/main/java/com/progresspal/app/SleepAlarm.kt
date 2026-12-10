package com.progresspal.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.progresspal.app.data.Planner
import com.progresspal.app.data.PlanItem
import com.progresspal.app.data.SimpleTimeTracker
import com.progresspal.app.data.occurrencesOn
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Wake-up alarm: when a planned Sleep block ends (a Planner item named / linked to "Sleep"), plays
 * res/raw/sleep_alarm.mp3 on repeat until "I'm awake" (also stops the Sleep activity in Simple Time
 * Tracker), Snooze (5 min) or Stop — or by itself once Sleep is stopped in Simple Time Tracker.
 */
object SleepAlarm {
    private const val PREFS = "sleep_alarm"
    const val SNOOZE_MIN = 5

    fun enabled(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", true)
    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
        schedule(context)
    }

    private val WORDS = listOf("sleep", "ঘুম", "nap", "ঘুমা")
    fun isSleep(name: String?) = name != null && WORDS.any { name.contains(it, ignoreCase = true) }
    private fun isSleep(p: PlanItem) = isSleep(p.title) || isSleep(p.activityName)

    /** End of the next planned Sleep (overnight sleep from yesterday included). */
    fun nextWake(now: LocalDateTime = LocalDateTime.now()): LocalDateTime? {
        val zone = ZoneId.systemDefault()
        val nowMs = now.atZone(zone).toInstant().toEpochMilli()
        val d = now.toLocalDate()
        return (-1..2).flatMap { occurrencesOn(Planner.data.value, d.plusDays(it.toLong())) }
            .filter { isSleep(it) && it.end > nowMs }
            .minOfOrNull { it.end }
            ?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDateTime() }
    }

    private fun fireIntent(context: Context) = PendingIntent.getBroadcast(
        context, 80, Intent(context, SleepAlarmReceiver::class.java).setAction(SleepAlarmReceiver.ACTION_FIRE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** (Re)sets the alarm for the next Sleep end (or a pending snooze). Safe to call often. */
    fun schedule(context: Context) {
        runCatching {
            val app = context.applicationContext
            Planner.init(app); SimpleTimeTracker.init(app)
            val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!enabled(app)) { am.cancel(fireIntent(app)); return }
            val zone = ZoneId.systemDefault()
            val snooze = prefs(app).getLong("snooze", 0).takeIf { it > System.currentTimeMillis() }
            val wake = nextWake()?.atZone(zone)?.toInstant()?.toEpochMilli()
                // Don't ring again for a Sleep end that was already handled.
                ?.takeIf { it != prefs(app).getLong("handled", 0) }
            val at = listOfNotNull(snooze, wake).minOrNull() ?: run { am.cancel(fireIntent(app)); return }
            val show = PendingIntent.getActivity(
                app, 81, Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "timetracker"),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            prefs(app).edit().putLong("armed", at).apply()
            val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (canExact) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), fireIntent(app))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fireIntent(app))
        }
    }

    internal fun markHandled(c: Context) {
        val armed = prefs(c).getLong("armed", 0)
        prefs(c).edit().putLong("handled", armed).remove("snooze").apply()
    }

    internal fun snooze(c: Context) {
        prefs(c).edit().putLong("snooze", System.currentTimeMillis() + SNOOZE_MIN * 60_000L).apply()
        schedule(c)
    }

    /** Stops the Sleep activity in Simple Time Tracker, if it is running. */
    internal fun stopSleepActivity(c: Context) {
        com.progresspal.app.data.AutoTimers.init(c)
        if (!com.progresspal.app.data.AutoTimers.on("sleep")) return
        SimpleTimeTracker.init(c.applicationContext)
        val stt = SimpleTimeTracker.cache.value
        stt.running.mapNotNull { r -> stt.activities.firstOrNull { it.id == r.id } }.filter { isSleep(it.name) }
            .forEach { SimpleTimeTracker.toggle(it) }
    }
}

class SleepAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_FIRE -> {
                if (SleepAlarm.enabled(context)) {
                    SleepAlarm.markHandled(context)
                    val svc = Intent(context, SleepAlarmService::class.java)
                    if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(svc) else context.startService(svc)
                }
                SleepAlarm.schedule(context) // the next one
            }
            ACTION_STOP -> context.stopService(Intent(context, SleepAlarmService::class.java))
            ACTION_AWAKE -> {
                context.stopService(Intent(context, SleepAlarmService::class.java))
                SleepAlarm.stopSleepActivity(context)
            }
            ACTION_SNOOZE -> {
                context.stopService(Intent(context, SleepAlarmService::class.java))
                SleepAlarm.snooze(context)
            }
            else -> SleepAlarm.schedule(context)
        }
    }

    companion object {
        const val ACTION_FIRE = "com.progresspal.app.SLEEP_ALARM_FIRE"
        const val ACTION_STOP = "com.progresspal.app.SLEEP_ALARM_STOP"
        const val ACTION_AWAKE = "com.progresspal.app.SLEEP_ALARM_AWAKE"
        const val ACTION_SNOOZE = "com.progresspal.app.SLEEP_ALARM_SNOOZE"
    }
}

/** Plays the wake-up tone on repeat (max 10 minutes) in the foreground. */
class SleepAlarmService : Service() {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var sleepWasRunning = false
    private var savedVolume: Int? = null
    private val started = System.currentTimeMillis()
    private val check = object : Runnable {
        override fun run() {
            val running = sleepRunning()
            // Woke up and stopped Sleep in Simple Time Tracker → quiet.
            if ((sleepWasRunning && !running) || System.currentTimeMillis() - started > 10 * 60_000L) { stopSelf(); return }
            SimpleTimeTracker.syncSoon(1)
            handler.postDelayed(this, 5_000)
        }
    }

    private fun sleepRunning(): Boolean {
        val stt = SimpleTimeTracker.cache.value
        return stt.running.any { r -> SleepAlarm.isSleep(stt.activities.firstOrNull { it.id == r.id }?.name) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = applicationContext
        Planner.init(app); SimpleTimeTracker.init(app)
        startInForeground()
        if (player == null) {
            sleepWasRunning = sleepRunning()
            // Full volume on the alarm stream (it rings even when the phone is on silent / vibrate).
            runCatching {
                val am = getSystemService(android.media.AudioManager::class.java)
                savedVolume = am.getStreamVolume(android.media.AudioManager.STREAM_ALARM)
                am.setStreamVolume(android.media.AudioManager.STREAM_ALARM, am.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM), 0)
            }
            player = runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    val afd = resources.openRawResourceFd(R.raw.sleep_alarm)
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    afd.close()
                    isLooping = true
                    setVolume(1f, 1f)
                    prepare()
                    start()
                }
            }.getOrNull()
            if (player == null) { stopSelf(); return START_NOT_STICKY }
            ringing = true
            handler.postDelayed(check, 5_000)
            runCatching { startActivity(AlarmActivity.intent(this, AlarmActivity.KIND_SLEEP)) }
        }
        return START_NOT_STICKY
    }

    private fun action(code: Int, act: String, label: String) = Notification.Action.Builder(
        null, label,
        PendingIntent.getBroadcast(this, code, Intent(this, SleepAlarmReceiver::class.java).setAction(act), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
    ).build()

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Wake-up alarm", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        }
        // Tapping the notification (or the lock screen) opens the big STOP screen.
        val open = PendingIntent.getActivity(
            this, 84, AlarmActivity.intent(this, AlarmActivity.KIND_SLEEP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this)
        val n = builder
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("⏰ Sleep time is over")
            .setContentText("Tap here and solve the sum to stop the alarm")
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_ALARM)
            // Stopping needs the maths question on the alarm screen; only Snooze is offered here.
            .addAction(action(86, SleepAlarmReceiver.ACTION_SNOOZE, "Snooze ${SleepAlarm.SNOOZE_MIN} min"))
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(NOTIF_ID, n)
    }

    override fun onDestroy() {
        ringing = false
        savedVolume?.let { v -> runCatching { getSystemService(android.media.AudioManager::class.java).setStreamVolume(android.media.AudioManager.STREAM_ALARM, v, 0) } }
        handler.removeCallbacks(check)
        runCatching { player?.stop() }
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        @Volatile var ringing = false
        private const val CHANNEL = "sleep_alarm"
        private const val NOTIF_ID = 7800
    }
}

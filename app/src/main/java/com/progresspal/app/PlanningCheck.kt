package com.progresspal.app

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.progresspal.app.data.Planner
import com.progresspal.app.data.PlannerData
import com.progresspal.app.data.occurrencesOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 6-hourly planning: at 6:00 am, 12:00 pm, 6:00 pm and 11:30 pm an alarm asks "Plan for next 6 hours".
 * A checkpoint is ticked by itself once the block until the next checkpoint is planned on the timeline
 * (at least [COVER_SHARE] of it), when the planning is done from [EARLY_MIN] minutes before the checkpoint
 * until the block ends. Score: 4 a day.
 */
object PlanningCheck {
    /** Minutes after midnight. The last block runs to 6:00 am the next day. */
    val CHECKPOINTS = listOf(6 * 60, 12 * 60, 18 * 60, 23 * 60 + 30)
    val LABELS = listOf("6:00 am", "12:00 pm", "6:00 pm", "11:30 pm")
    const val COVER_SHARE = 0.8
    private const val EARLY_MIN = 60L
    private const val PREFS = "planning_check"

    private val _done = MutableStateFlow<Set<String>>(emptySet())
    /** "yyyy-MM-dd#i" for each ticked checkpoint (i = 0..3). */
    val done: StateFlow<Set<String>> = _done
    private var app: Context? = null

    fun init(context: Context) {
        if (app != null) return
        val c = context.applicationContext
        app = c
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _done.value = p.getStringSet("done", emptySet())!!.toSet()
        if (!p.contains("first")) p.edit().putString("first", LocalDate.now().toString()).apply()
        evaluate()
    }

    fun firstDay(context: Context): LocalDate =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("first", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()

    fun alarmOn(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("alarm", true)
    fun setAlarmOn(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("alarm", on).apply()
        schedule(context)
    }

    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun blockStart(d: LocalDate, i: Int): LocalDateTime = d.atStartOfDay().plusMinutes(CHECKPOINTS[i].toLong())
    fun blockEnd(d: LocalDate, i: Int): LocalDateTime =
        if (i < CHECKPOINTS.size - 1) blockStart(d, i + 1) else d.plusDays(1).atTime(6, 0)

    /** Share of the block [i] on [d] that is planned (0..1). */
    fun coverage(planner: PlannerData, d: LocalDate, i: Int): Double {
        val a = ms(blockStart(d, i)); val b = ms(blockEnd(d, i))
        val spans = (occurrencesOn(planner, d) + occurrencesOn(planner, d.plusDays(1)))
            .map { maxOf(it.start, a) to minOf(it.end, b) }.filter { it.second > it.first }.sortedBy { it.first }
        var covered = 0L; var cs = Long.MIN_VALUE; var ce = Long.MIN_VALUE
        spans.forEach { (s, e) -> if (s > ce) { if (ce > cs) covered += ce - cs; cs = s; ce = e } else ce = maxOf(ce, e) }
        if (ce > cs) covered += ce - cs
        return covered.toDouble() / (b - a)
    }

    /** Index of the block open for planning now (from an hour before it starts until it ends), with its day. */
    private fun openBlocks(now: LocalDateTime): List<Pair<LocalDate, Int>> {
        val today = now.toLocalDate()
        return listOf(today.minusDays(1), today).flatMap { d -> CHECKPOINTS.indices.map { d to it } }
            .filter { (d, i) -> !now.isBefore(blockStart(d, i).minusMinutes(EARLY_MIN)) && now.isBefore(blockEnd(d, i)) }
    }

    /** Ticks the open checkpoints whose block is planned. Called whenever plans change. */
    fun evaluate() {
        val c = app ?: return
        val planner = Planner.data.value
        val add = openBlocks(LocalDateTime.now()).filter { (d, i) -> coverage(planner, d, i) >= COVER_SHARE }.map { (d, i) -> "$d#$i" }
        if (add.isEmpty() || _done.value.containsAll(add)) return
        val next = _done.value + add
        _done.value = next
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet("done", next).apply()
        runCatching { (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIF_ID) }
    }

    /** Done / due on [d] (due = checkpoints already reached). */
    fun dayScore(d: LocalDate, now: LocalDateTime = LocalDateTime.now()): Pair<Int, Int> {
        val due = CHECKPOINTS.indices.count { !now.isBefore(blockStart(d, it)) }
        val ok = CHECKPOINTS.indices.count { "$d#$it" in _done.value }
        return ok to maxOf(due, ok)
    }

    private fun alarmIntent(c: Context) = PendingIntent.getBroadcast(
        c, 90, Intent(c, PlanningCheckReceiver::class.java).setAction(PlanningCheckReceiver.ACTION_FIRE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(context: Context) {
        runCatching {
            val c = context.applicationContext
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!alarmOn(c)) { am.cancel(alarmIntent(c)); return }
            val now = LocalDateTime.now()
            val next = listOf(now.toLocalDate(), now.toLocalDate().plusDays(1))
                .flatMap { d -> CHECKPOINTS.indices.map { blockStart(d, it) } }.first { it.isAfter(now) }
            val at = ms(next)
            val show = PendingIntent.getActivity(
                c, 91, Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "timetracker"),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val canExact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (canExact) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), alarmIntent(c))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(c))
        }
    }

    const val NOTIF_ID = 9090
    private const val CHANNEL = "planning_check"

    /** The current checkpoint (fired just now): its day and index. */
    fun current(now: LocalDateTime = LocalDateTime.now()): Pair<LocalDate, Int> =
        listOf(now.toLocalDate().minusDays(1), now.toLocalDate()).flatMap { d -> CHECKPOINTS.indices.map { d to it } }
            .last { (d, i) -> !now.plusMinutes(2).isBefore(blockStart(d, i)) }

    fun fire(context: Context) {
        val c = context.applicationContext
        init(c); Planner.init(c)
        evaluate()
        val (d, i) = current()
        if ("$d#$i" in _done.value) return // already planned
        val nm = c.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "6-hourly planning", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        }
        val popup = PendingIntent.getActivity(
            c, 92, Intent(c, PlanPromptActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(c)
        val hours = if (i == 2) "5.5" else if (i == 3) "6.5" else "6"
        val n = builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("📋 Plan for next $hours hours")
            .setContentText("${LABELS[i]} – ${if (i == 3) "6:00 am" else LABELS[i + 1]} · tap to plan on the timeline")
            .setContentIntent(popup).setFullScreenIntent(popup, true)
            .setCategory(Notification.CATEGORY_ALARM).setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIF_ID, n) }
    }
}

class PlanningCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_FIRE && PlanningCheck.alarmOn(context)) PlanningCheck.fire(context)
        PlanningCheck.schedule(context) // the next one (also after reboot / update / time change)
    }
    companion object { const val ACTION_FIRE = "com.progresspal.app.PLAN_CHECK_FIRE" }
}

/** Pop-up over the lock screen: "Plan for next 6 hours". Rings until tapped (max 1 minute). */
class PlanPromptActivity : ComponentActivity() {
    private var tone: Ringtone? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true); setTurnScreenOn(true)
            (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        tone = runCatching {
            RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.apply {
                audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                play()
            }
        }.getOrNull()
        handler.postDelayed({ silence() }, 60_000)
        val (_, i) = PlanningCheck.current()
        val hours = if (i == 2) "5.5" else if (i == 3) "6.5" else "6"
        val range = "${PlanningCheck.LABELS[i]} – ${if (i == 3) "6:00 am" else PlanningCheck.LABELS[i + 1]}"
        setContent {
            Box(
                Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0D1B4C), Color(0xFF00B8D4)))),
                contentAlignment = Alignment.Center,
            ) {
                Column(Modifier.padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("📋", fontSize = 64.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("Plan for Next $hours hours", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(range, color = Color.White.copy(alpha = .85f), fontSize = 18.sp)
                    Spacer(Modifier.height(36.dp))
                    Text(
                        "Plan now →",
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)
                            .clickable { openTimeline() }.padding(vertical = 18.dp),
                        color = Color(0xFF0D1B4C), fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Later", Modifier.clip(RoundedCornerShape(12.dp)).clickable { silence(); finish() }.padding(horizontal = 24.dp, vertical = 10.dp),
                        color = Color.White.copy(alpha = .8f), fontSize = 15.sp,
                    )
                }
            }
        }
    }

    private fun silence() { runCatching { tone?.stop() }; tone = null }

    private fun openTimeline() {
        silence()
        runCatching { (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(PlanningCheck.NOTIF_ID) }
        startActivity(
            Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "timetracker")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
        finish()
    }

    override fun onDestroy() { silence(); handler.removeCallbacksAndMessages(null); super.onDestroy() }
}

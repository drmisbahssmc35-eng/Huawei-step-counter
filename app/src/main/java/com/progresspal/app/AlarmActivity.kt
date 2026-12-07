package com.progresspal.app

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Full-screen alarm (over the lock screen) for the wake-up alarm and the Fajr Azan. It stops only when a
 * small sum (addition or subtraction) is solved; the volume keys and Back can't stop it. Closes by
 * itself when the sound ends another way.
 */
class AlarmActivity : ComponentActivity() {
    private val azan get() = intent?.getStringExtra(EXTRA_KIND) == KIND_AZAN

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true); setTurnScreenOn(true)
            (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { Screen() }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); setContent { Screen() } }

    private fun ringing() = if (azan) AzanService.ringing else SleepAlarmService.ringing

    private fun stop() {
        if (azan) stopService(Intent(this, AzanService::class.java))
        else stopService(Intent(this, SleepAlarmService::class.java))
        finish()
    }
    private fun awake() { stopService(Intent(this, SleepAlarmService::class.java)); SleepAlarm.stopSleepActivity(this); finish() }
    private fun snooze() { stopService(Intent(this, SleepAlarmService::class.java)); SleepAlarm.snooze(this); finish() }

    // Volume keys do nothing while the alarm rings (they can't stop it or turn it down).
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) return true
        return super.onKeyDown(keyCode, event)
    }
    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) return true
        return super.onKeyUp(keyCode, event)
    }

    @Deprecated("Back can't dismiss the alarm")
    @Suppress("DEPRECATION")
    override fun onBackPressed() { /* solve the sum to stop */ }

    /** A sum to solve: two-digit addition or subtraction (never negative). */
    private fun newProblem(): Pair<String, Int> {
        val r = java.util.Random()
        return if (r.nextBoolean()) {
            val a = 12 + r.nextInt(78); val b = 11 + r.nextInt(78)
            "$a + $b" to a + b
        } else {
            val a = 40 + r.nextInt(59); val b = 11 + r.nextInt(a - 15)
            "$a − $b" to a - b
        }
    }

    @androidx.compose.runtime.Composable
    private fun Screen() {
        val az = azan
        LaunchedEffect(az) {
            delay(1500)
            while (ringing()) delay(700)
            finish() // stopped elsewhere (Snooze in the notification, Simple Time Tracker, time limit)
        }
        var problem by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(newProblem()) }
        var answer by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
        var wrong by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        // What to do once the sum is right: stop, or (wake-up alarm) also stop Sleep.
        var then by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(if (az) "stop" else "awake") }

        fun check() {
            if (answer.toIntOrNull() == problem.second) { if (then == "awake") awake() else stop() }
            else { wrong = true; answer = ""; problem = newProblem() }
        }

        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0D1B3A), Color(0xFF000000)))).safeDrawingPadding().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm")), color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.Light)
            Text(if (az) "🕌 Fajr — Azan" else "⏰ Sleep time is over", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Solve the sum to stop the alarm", color = Color.White.copy(alpha = .7f), fontSize = 14.sp)
            Spacer(Modifier.height(18.dp))
            Text("${problem.first} = ?", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Black)
            Box(
                Modifier.padding(top = 8.dp).fillMaxWidth(.6f).height(64.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (wrong && answer.isEmpty()) Color(0x55E53935) else Color.White.copy(alpha = .1f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(answer.ifEmpty { if (wrong) "Wrong — try this one" else "" }, color = Color.White,
                    fontSize = if (answer.isEmpty()) 15.sp else 34.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            // Number pad
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "OK")).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { k ->
                        Box(
                            Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(16.dp))
                                .background(when (k) { "OK" -> Color(0xFFE53935); "⌫" -> Color(0xFF37474F); else -> Color.White.copy(alpha = .12f) })
                                .clickable {
                                    when (k) {
                                        "⌫" -> answer = answer.dropLast(1)
                                        "OK" -> if (answer.isNotEmpty()) check()
                                        else -> if (answer.length < 4) { answer += k; wrong = false }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) { Text(if (k == "OK") "STOP" else k, color = Color.White, fontSize = if (k == "OK") 20.sp else 26.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (!az) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .08f)).clickable { then = if (then == "awake") "stop" else "awake" }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (then == "awake") "☑" else "☐", color = Color.White, fontSize = 20.sp)
                        Spacer(Modifier.width(8.dp))
                        Text("Also stop Sleep in Simple Time Tracker", color = Color.White.copy(alpha = .85f), fontSize = 12.sp)
                    }
                    Big("😴 Snooze ${SleepAlarm.SNOOZE_MIN}m", Color(0xFF37474F), Modifier.width(120.dp)) { snooze() }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    @androidx.compose.runtime.Composable
    private fun Big(text: String, c: Color, modifier: Modifier, onClick: () -> Unit) {
        Box(modifier.height(64.dp).clip(RoundedCornerShape(18.dp)).background(c).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Text(text, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }

    companion object {
        const val EXTRA_KIND = "kind"
        const val KIND_SLEEP = "sleep"
        const val KIND_AZAN = "azan"
        fun intent(c: Context, kind: String) = Intent(c, AlarmActivity::class.java).putExtra(EXTRA_KIND, kind)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}

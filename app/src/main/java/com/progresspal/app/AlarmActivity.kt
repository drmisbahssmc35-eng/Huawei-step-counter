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
 * Full-screen alarm (over the lock screen) for the wake-up alarm and the Fajr Azan: one huge STOP
 * button; the volume keys stop it too. Closes by itself when the sound ends.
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

    // Volume up / down stop the alarm at once.
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) { stop(); return true }
        return super.onKeyDown(keyCode, event)
    }

    @androidx.compose.runtime.Composable
    private fun Screen() {
        val az = azan
        LaunchedEffect(az) {
            delay(1500)
            while (ringing()) delay(700)
            finish() // stopped elsewhere (notification, Simple Time Tracker, time limit)
        }
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0D1B3A), Color(0xFF000000)))).safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(40.dp))
            Text(LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm")), color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.Light)
            Text(if (az) "🕌 Fajr — Azan" else "⏰ Sleep time is over", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(
                if (az) "Tap STOP, or press a volume key" else "Tap STOP, or press a volume key",
                color = Color.White.copy(alpha = .7f), fontSize = 14.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(220.dp).clip(CircleShape).background(Color(0xFFE53935)).clickable { stop() },
                contentAlignment = Alignment.Center,
            ) { Text("STOP", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Black) }
            Spacer(Modifier.weight(1f))
            if (!az) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Big("☀ I'm awake", Color(0xFF2E7D32), Modifier.weight(1f)) { awake() }
                    Big("😴 Snooze ${SleepAlarm.SNOOZE_MIN} min", Color(0xFF37474F), Modifier.weight(1f)) { snooze() }
                }
                Text("I'm awake also stops Sleep in Simple Time Tracker", color = Color.White.copy(alpha = .55f), fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
            Spacer(Modifier.height(16.dp))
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

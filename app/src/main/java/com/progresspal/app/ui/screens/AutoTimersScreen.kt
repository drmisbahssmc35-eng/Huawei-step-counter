package com.progresspal.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.AutoTimers
import com.progresspal.app.ui.theme.Pal

/** Turns each feature's automatic Simple Time Tracker / Progress Pal timer on or off. */
@Composable
fun AutoTimersScreen(onBack: () -> Unit) {
    val state by AutoTimers.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(Pal.c.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground) }
            Column(Modifier.weight(1f)) {
                Text("Automatic timers", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Pal.c.foreground)
                Text("Start & stop tasks in Simple Time Tracker / Progress Pal", fontSize = 12.sp, color = Pal.c.mutedForeground)
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "When a switch is on, using that feature starts its task in Simple Time Tracker (and Progress Pal's task of " +
                    "the same name), and stopping or leaving it stops the task. Turn a switch off to track that feature by hand.",
                color = Pal.c.mutedForeground, fontSize = 13.sp,
            )
            // Floating stopwatch over every screen while a task runs.
            val fctx = androidx.compose.ui.platform.LocalContext.current
            val floatOn by com.progresspal.app.FloatingStopwatch.on.collectAsStateWithLifecycle()
            var allowed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.progresspal.app.FloatingStopwatch.permitted(fctx)) }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                com.progresspal.app.FloatingStopwatch.enabled(fctx)
                while (true) { allowed = com.progresspal.app.FloatingStopwatch.permitted(fctx); kotlinx.coroutines.delay(1500) }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Pal.c.card).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("⏱", fontSize = 24.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Floating stopwatch", color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text("Starts by itself with any task and floats over every screen · drag to move · tap to open", color = Pal.c.mutedForeground, fontSize = 12.sp)
                    }
                    Switch(checked = floatOn, onCheckedChange = {
                        com.progresspal.app.FloatingStopwatch.setEnabled(fctx, it)
                        if (it && !allowed) runCatching { fctx.startActivity(com.progresspal.app.FloatingStopwatch.permissionIntent(fctx)) }
                    })
                }
                if (floatOn && !allowed) TextButton(onClick = { runCatching { fctx.startActivity(com.progresspal.app.FloatingStopwatch.permissionIntent(fctx)) } }) {
                    Text("Allow \"Display over other apps\" for Progress Pal →", color = Pal.c.primary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { AutoTimers.setAll(true) }) { Text("Turn all on", color = Pal.c.primary) }
                TextButton(onClick = { AutoTimers.setAll(false) }) { Text("Turn all off", color = Pal.c.primary) }
            }
            AutoTimers.FEATURES.forEach { f ->
                val on = state[f.key] ?: true
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Pal.c.card)
                        .clickable { AutoTimers.set(f.key, !on) }.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(f.emoji, fontSize = 24.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.title, color = Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            if (on) "Auto: ${f.activity}" else "Off: no automatic timer",
                            color = if (on) Pal.c.mutedForeground else Pal.c.destructive, fontSize = 12.sp,
                        )
                    }
                    Switch(checked = on, onCheckedChange = { AutoTimers.set(f.key, it) })
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

package com.progresspal.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.AppUpdate
import com.progresspal.app.ui.components.LinkCard
import com.progresspal.app.ui.theme.Brand
import com.progresspal.app.ui.theme.Pal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun whenText(ms: Long) =
    if (ms <= 0) "—" else Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, h:mm a"))

/** Home card: shows whether a newer build is on GitHub, and updates the app from inside. */
@Composable
fun AppUpdateCard() {
    val ctx = LocalContext.current
    val st by AppUpdate.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { AppUpdate.check() } }
    val newer = st.latestAt > 0 && AppUpdate.newer(ctx)
    LinkCard(
        Icons.Filled.SystemUpdate, if (newer) Brand.coral else Brand.blue,
        if (newer) "🆕 Update Progress Pal" else "App update",
        if (newer) "A newer version is ready · tap to install" else "Installed ${whenText(AppUpdate.installedAt(ctx))} · up to date",
    ) { open = true }

    if (open) AlertDialog(
        onDismissRequest = { if (!st.busy) open = false },
        title = { Text("Update Progress Pal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Installed: ${whenText(AppUpdate.installedAt(ctx))}", fontSize = 14.sp)
                Text("Latest on GitHub: ${whenText(st.latestAt)}" + if (st.latestSize > 0) " · ${"%.1f".format(st.latestSize / 1_048_576f)} MB" else "", fontSize = 14.sp)
                Text(
                    "Progress Pal downloads the update itself, checks the whole file arrived, then Android asks you to tap Update. " +
                        "Your data stays.", fontSize = 12.sp, color = Pal.c.mutedForeground,
                )
                if (st.busy) LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth())
                st.message?.let { Text(it, color = if (st.error) Pal.c.destructive else Pal.c.foreground, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            TextButton(enabled = !st.busy, onClick = {
                if (AppUpdate.allowed(ctx)) scope.launch(Dispatchers.IO) { AppUpdate.downloadAndInstall(ctx) }
            }) { Text(if (newer) "Download & install" else "Install latest anyway", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !st.busy, onClick = { open = false }) { Text("Close") } },
    )
}

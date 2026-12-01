package com.progresspal.app.money

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.progresspal.app.money.ui.App
import com.progresspal.app.money.ui.AppTheme
import com.progresspal.app.money.ui.MainViewModel

/**
 * Money Management inside Progress Pal, with a Money Lover sync bar: link Money Lover's CSV export
 * once; whenever that file changes (export again in Money Lover), the new transactions come in.
 */
@Composable
fun MoneyScreen(onBack: () -> Unit, startAdd: Boolean = false) {
    val vm: MainViewModel = viewModel()
    var help by remember { mutableStateOf(false) }
    var cards by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val link = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.linkMoneyLover(uri) }

    // Check the linked export on opening and whenever Progress Pal comes back to the front.
    LaunchedEffect(Unit) { vm.syncMoneyLover() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.syncMoneyLover() }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    AppTheme {
        if (cards) {
            Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) { com.progresspal.app.money.cards.CreditCardScreen { cards = false } }
            return@AppTheme
        }
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().background(Color(0xFF1C1C1E)).padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text("🔄 Money Lover", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(
                        if (vm.moneyLoverLinked) vm.moneyLoverStatus ?: "Linked — checking…" else "Not linked — tap Link to sync your Money Lover data",
                        color = Color(0xFFBDBDBD), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = { cards = true }) { Text("💳 Card", fontSize = 13.sp) }
                if (vm.moneyLoverLinked) TextButton(onClick = { vm.syncMoneyLover(force = true) }) { Text("Sync", fontSize = 13.sp) }
                TextButton(onClick = { help = true }) { Text(if (vm.moneyLoverLinked) "⋯" else "Link", fontSize = 13.sp) }
            }
            Box(Modifier.weight(1f)) { App(startAdd = startAdd, onAddDone = onBack) }
        }
        if (help) AlertDialog(
            onDismissRequest = { help = false },
            title = { Text("Sync with Money Lover") },
            text = {
                Text(
                    "Money Lover keeps its data private, so the sync goes through its CSV export:\n\n" +
                        "1. In Money Lover: Settings → Export to CSV (choose all wallets and the whole period) and save the file.\n" +
                        "2. Here: Link that file once.\n\n" +
                        "Each time you export again (same file name and place), Progress Pal reads it when you open Money and adds only the transactions it doesn't have yet — nothing is duplicated.",
                )
            },
            confirmButton = { TextButton(onClick = { help = false; link.launch(arrayOf("text/*", "text/csv", "application/csv", "application/vnd.ms-excel", "*/*")) }) { Text(if (vm.moneyLoverLinked) "Link another file" else "Link export file") } },
            dismissButton = {
                Row {
                    if (vm.moneyLoverLinked) TextButton(onClick = { help = false; vm.unlinkMoneyLover() }) { Text("Unlink") }
                    TextButton(onClick = { help = false }) { Text("Close") }
                }
            },
        )
    }
}

package com.progresspal.app.money.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.progresspal.app.money.cards.CreditCards
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Cards tab (beside Budgets): the Money Lover link and the credit card. */
@Composable
fun LinksScreen(vm: MainViewModel, nav: NavController) {
    var help by remember { mutableStateOf(false) }
    val link = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.linkMoneyLover(uri) }
    val card by CreditCards.data.collectAsStateWithLifecycle()
    val ctxLinks = androidx.compose.ui.platform.LocalContext.current

    Column(Modifier.fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Cards & links", fontSize = 22.sp, fontWeight = FontWeight.Bold)

        // Business profit & loss
        androidx.compose.runtime.LaunchedEffect(Unit) { com.progresspal.app.money.business.Business.init(ctxLinks) }
        val biz by com.progresspal.app.money.business.Business.data.collectAsStateWithLifecycle()
        val bizNow = java.time.YearMonth.now()
        val pl = com.progresspal.app.money.business.Business.pnl(card, biz, bizNow.atDay(1), bizNow.atEndOfMonth())
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFF0D1B3A), Color(0xFF1A1B1F))))
                .clickable { nav.navigate("business") }.padding(16.dp),
        ) {
            Text("📈 Business profit & loss", fontWeight = FontWeight.SemiBold)
            Text("This month", color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
            Text(
                (if (pl.net >= 0) "Profit ৳" else "Loss ৳") + Fmt.money(kotlin.math.abs(pl.net)),
                fontSize = 26.sp, fontWeight = FontWeight.Black, color = if (pl.net >= 0) Color(0xFF2F80ED) else Color(0xFFE53935),
            )
            Text("Income ৳${Fmt.money(pl.income)} · Facebook ads ৳${Fmt.money(pl.ads)} · tap for the dashboard", color = Color.White.copy(alpha = .6f), fontSize = 11.sp)
        }

        // Credit card
        val st = CreditCards.latestStatement(card)
        val used = CreditCards.usedLimit(card)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFF263238), Color(0xFF0D47A1))))
                .clickable { nav.navigate("card") }.padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("💳 ${card.bankName} Credit Card", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                if (card.last4.isNotBlank()) Text("•••• ${card.last4}", color = Color.White.copy(alpha = .8f))
            }
            Spacer(Modifier.height(8.dp))
            Text("Current loan (limit in use, incl. EMI)", color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
            Text(used?.let { "৳" + Fmt.money(it) } ?: "—", fontSize = 26.sp, fontWeight = FontWeight.Black)
            if (st != null) {
                val due = LocalDate.parse(st.dueDate)
                val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), due)
                Text("Payment due ${due.format(DateTimeFormatter.ofPattern("d MMM yyyy"))} · " +
                    when { days < 0 -> "${-days} days overdue"; days == 0L -> "today"; else -> "$days days left" } +
                    " · min ৳${Fmt.money(st.minDue)}", color = if (days <= 3) Color(0xFFFFB300) else Color.White, fontSize = 13.sp)
            }
            Text(
                if (CreditCards.connected()) "Gmail sync on · tap for transactions, daily balance and statements"
                else "Tap to connect Gmail or upload statements",
                color = Color.White.copy(alpha = .6f), fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp),
            )
        }

        // Cloud backup to the Progress Pal Google account
        var confirmRestore by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg).padding(16.dp)) {
            Text("☁ Cloud backup", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(
                if (com.progresspal.app.data.Cloud.signedIn) (vm.cloudStatus ?: "On — saves a minute after every change") + "\nWallets, transactions, categories, budgets and the credit card are saved to your Progress Pal Google account."
                else "Off — sign in to Progress Pal with Google (on its first screen / account page) and your Money data backs up automatically.",
                color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp),
            )
            if (com.progresspal.app.data.Cloud.signedIn) Row {
                TextButton(onClick = { vm.backupToCloud() }) { Text("Back up now") }
                TextButton(onClick = { confirmRestore = true }) { Text("Restore from cloud") }
            }
        }
        if (confirmRestore) AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Restore from the cloud?") },
            text = { Text("Everything in Money Management here is replaced by the last cloud backup.") },
            confirmButton = { TextButton(onClick = { confirmRestore = false; vm.restoreFromCloud() }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } },
        )

        // Money Lover
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg).padding(16.dp)) {
            Text("🔄 Money Lover", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(
                if (vm.moneyLoverLinked) vm.moneyLoverStatus ?: "Linked — checking…" else "Not linked",
                color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp),
            )
            Row {
                if (vm.moneyLoverLinked) TextButton(onClick = { vm.syncMoneyLover(force = true) }) { Text("Sync now") }
                TextButton(onClick = { link.launch(arrayOf("text/*", "text/csv", "application/csv", "application/vnd.ms-excel", "*/*")) }) {
                    Text(if (vm.moneyLoverLinked) "Link another file" else "Link export file")
                }
                if (vm.moneyLoverLinked) TextButton(onClick = { vm.unlinkMoneyLover() }) { Text("Unlink", color = ExpenseRed) }
            }
            TextButton(onClick = { help = !help }) { Text(if (help) "Hide how it works" else "How it works") }
            if (help) Text(
                "Money Lover keeps its data private, so the sync goes through its CSV export:\n" +
                    "1. In Money Lover: Settings → Export to CSV (all wallets, whole period) and save the file.\n" +
                    "2. Here: Link that file once.\n" +
                    "Each time you export again (same name and place), opening Money adds only the transactions it doesn't have yet.",
                color = Muted, fontSize = 13.sp,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

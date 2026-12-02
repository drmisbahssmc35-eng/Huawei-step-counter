@file:OptIn(ExperimentalMaterial3Api::class)

package com.progresspal.app.money.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.progresspal.app.money.data.Ledger
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** The wallet's ⋮ menu (like Money Lover's): time range, by category, adjust balance, delete, transfer, sync, edit, share. */
@Composable
fun WalletMenu(vm: MainViewModel, nav: NavController, ledger: Ledger, onDeleteMode: () -> Unit) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var range by remember { mutableStateOf(false) }
    var adjust by remember { mutableStateOf(false) }
    var pickFor by remember { mutableStateOf<String?>(null) }   // action waiting for a wallet choice
    val sel = vm.selectedWallet
    fun needWallet(action: String, go: (Long) -> Unit) { if (sel != null) go(sel) else pickFor = action }
    fun run(action: String, w: Long) {
        when (action) {
            "adjust" -> { vm.selectedWallet = w; adjust = true }
            "transfer" -> nav.navigate("transfer/$w")
            "edit" -> nav.navigate("wallet/$w")
            "share" -> shareWallet(ctx, vm, ledger, w)
        }
    }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, "Wallet menu") }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text("Select time range") }, onClick = { open = false; range = true })
            DropdownMenuItem(text = { Text(if (vm.byCategory) "View by transaction" else "View by category") }, onClick = { open = false; vm.byCategory = !vm.byCategory })
            DropdownMenuItem(text = { Text("Adjust Balance") }, onClick = { open = false; needWallet("adjust") { run("adjust", it) } })
            DropdownMenuItem(text = { Text("Delete transactions") }, onClick = { open = false; onDeleteMode() })
            DropdownMenuItem(text = { Text("Transfer money") }, onClick = { open = false; needWallet("transfer") { run("transfer", it) } })
            DropdownMenuItem(text = { Text("Synchronize") }, onClick = {
                open = false
                if (vm.moneyLoverLinked) vm.syncMoneyLover(force = true) else vm.toast("Link your Money Lover export in the Cards tab to synchronize")
            })
            DropdownMenuItem(text = { Text("Edit wallet") }, onClick = { open = false; needWallet("edit") { run("edit", it) } })
            DropdownMenuItem(text = { Text("Share wallet") }, onClick = { open = false; needWallet("share") { run("share", it) } })
        }
    }
    if (range) TimeRangeDialog(vm) { range = false }
    if (adjust) vm.selectedWallet?.let { w -> ledger.walletMap[w]?.let { AdjustBalanceDialog(vm, ledger, it) { adjust = false } } }
    pickFor?.let { action ->
        WalletPickerDialog(ledger, false, title = "Choose a wallet", onPick = { w -> pickFor = null; if (w != null) run(action, w) }) { pickFor = null }
    }
}

/** Select time range: this / last month, this year, all time, or any from–to dates. */
@Composable
private fun TimeRangeDialog(vm: MainViewModel, onDone: () -> Unit) {
    val today = LocalDate.now()
    var custom by remember { mutableStateOf(false) }
    var from by remember { mutableStateOf((vm.range?.first ?: today.withDayOfMonth(1)).toString()) }
    var to by remember { mutableStateOf((vm.range?.second ?: today).toString()) }
    fun set(r: Pair<LocalDate, LocalDate>?) { vm.range = r; onDone() }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Select time range") },
        text = {
            Column {
                listOf(
                    "By month (tabs)" to null,
                    "This week" to (today.minusDays(((today.dayOfWeek.value + 1) % 7).toLong()) to today),
                    "Last 30 days" to (today.minusDays(29) to today),
                    "Last 3 months" to (today.minusMonths(3).plusDays(1) to today),
                    "This year" to (today.withDayOfYear(1) to today),
                    "Last year" to (today.minusYears(1).withDayOfYear(1) to today.withDayOfYear(1).minusDays(1)),
                    "All time" to (LocalDate.of(2000, 1, 1) to today.plusYears(5)),
                ).forEach { (label, r) ->
                    Text(label, Modifier.fillMaxWidth().clickable { set(r) }.padding(vertical = 10.dp))
                }
                Text("Custom range…", Modifier.fillMaxWidth().clickable { custom = true }.padding(vertical = 10.dp), color = Green)
                if (custom) {
                    OutlinedTextField(from, { from = it }, label = { Text("From (yyyy-mm-dd)") }, singleLine = true)
                    OutlinedTextField(to, { to = it }, label = { Text("To (yyyy-mm-dd)") }, singleLine = true)
                }
            }
        },
        confirmButton = {
            if (custom) TextButton(onClick = {
                val a = runCatching { LocalDate.parse(from.trim()) }.getOrNull(); val b = runCatching { LocalDate.parse(to.trim()) }.getOrNull()
                if (a != null && b != null) set(minOf(a, b) to maxOf(a, b)) else vm.toast("Dates as yyyy-mm-dd, e.g. 2026-11-01")
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

@Composable
private fun AdjustBalanceDialog(vm: MainViewModel, ledger: Ledger, w: com.progresspal.app.money.data.Wallet, onDone: () -> Unit) {
    val current = ledger.balance(w)
    var v by remember { mutableStateOf(Fmt.money(current).replace(",", "")) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Adjust Balance · ${w.name}") },
        text = {
            Column {
                Text("Current balance in the app: ${w.currency} ${Fmt.money(current)}", color = Muted, fontSize = 13.sp)
                OutlinedTextField(v, { v = it }, label = { Text("Actual balance now") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Text("The difference is added as an \"Adjust Balance\" transaction today (left out of reports).", color = Muted, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val target = v.replace(",", "").toDoubleOrNull()
                if (target != null) vm.launch { vm.repo.adjustBalance(w.id, current, target); vm.toast("Balance adjusted") }
                onDone()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

/** Share wallet: its balance and this period's transactions as text. */
private fun shareWallet(ctx: android.content.Context, vm: MainViewModel, L: Ledger, walletId: Long) {
    val w = L.walletMap[walletId] ?: return
    val r = vm.range
    val list = if (r != null) L.txns.filter { it.walletId == walletId && it.date in r.first.toEpochDay()..r.second.toEpochDay() }
    else L.inPeriod(walletId, vm.selectedMonth)
    val period = r?.let { "${it.first} – ${it.second}" } ?: vm.selectedMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    val text = buildString {
        appendLine("${w.icon} ${w.name}")
        appendLine("Balance: ${w.currency} ${Fmt.money(L.balance(w))}")
        appendLine("Transactions · $period")
        list.sortedBy { it.date }.forEach { t ->
            val c = L.catMap[t.categoryId]?.name ?: ""
            appendLine("${LocalDate.ofEpochDay(t.date)}  ${if (t.type == com.progresspal.app.money.data.TxType.INCOME) "+" else "−"}${Fmt.money(t.amount)}  $c${if (t.note.isNotBlank()) " · " + t.note else ""}")
        }
    }
    runCatching {
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, w.name).putExtra(Intent.EXTRA_TEXT, text), "Share wallet")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Transfer money (like Money Lover): From amount / wallet / note, To wallet, date, exclude from report, transfer fee. */
@Composable
fun TransferScreen(vm: MainViewModel, nav: NavController, fromId: Long) {
    val L = rememberLedger(vm)
    var amount by remember { mutableStateOf("") }
    var from by remember { mutableStateOf(fromId.takeIf { it > 0 } ?: vm.selectedWallet) }
    var to by remember { mutableStateOf<Long?>(null) }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var exclude by remember { mutableStateOf(true) }
    var feeOn by remember { mutableStateOf(false) }
    var fee by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf<String?>(null) }
    var dateText by remember { mutableStateOf<String?>(null) }
    val amt = amount.replace(",", "").toDoubleOrNull()
    val ok = amt != null && amt > 0 && from != null && to != null && from != to
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.Close, "Close") }
            Text("Transfer money", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TextButton(enabled = ok, onClick = {
                val f = if (feeOn) fee.replace(",", "").toDoubleOrNull() ?: 0.0 else 0.0
                vm.launch {
                    vm.repo.transferMoney(from!!, to!!, amt!!, date.toEpochDay(), note.trim(), exclude, f)
                    vm.toast("Transferred ${Fmt.money(amt)}")
                }
                nav.popBackStack()
            }) { Text("SAVE", fontWeight = FontWeight.Bold) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text("From", Modifier.padding(16.dp, 12.dp), color = Muted)
            Column(Modifier.fillMaxWidth().background(CardBg).padding(horizontal = 16.dp, vertical = 8.dp)) {
                OutlinedTextField(amount, { amount = it }, label = { Text("Amount") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), textStyle = LocalTextStyle.current.copy(fontSize = 24.sp))
                WalletLine(L, from, "Select wallet") { picking = "from" }
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("⬆️", fontSize = 20.sp, modifier = Modifier.width(44.dp)); Text("Outgoing transfer")
                }
                OutlinedTextField(note, { note = it }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth())
            }
            Text("To", Modifier.padding(16.dp, 12.dp), color = Muted)
            Column(Modifier.fillMaxWidth().background(CardBg).padding(horizontal = 16.dp, vertical = 4.dp)) {
                WalletLine(L, to, "Select Wallet") { picking = "to" }
            }
            Text("Options", Modifier.padding(16.dp, 12.dp), color = Muted)
            Column(Modifier.fillMaxWidth().background(CardBg)) {
                Row(Modifier.fillMaxWidth().clickable { dateText = date.toString() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("📅", fontSize = 20.sp, modifier = Modifier.width(44.dp))
                    Text(if (date == LocalDate.now()) "Today" else date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")))
                }
                HorizontalDivider(color = Divider)
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Exclude from report", fontSize = 16.sp)
                        Text("These transactions will be excluded from report in both wallets", color = Muted, fontSize = 13.sp)
                    }
                    Switch(exclude, { exclude = it })
                }
                HorizontalDivider(color = Divider)
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Add transfer fee", Modifier.weight(1f), fontSize = 16.sp)
                    Switch(feeOn, { feeOn = it })
                }
                if (feeOn) OutlinedTextField(fee, { fee = it }, label = { Text("Transfer fee (charged to the sending wallet)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            if (from != null && from == to) Text("Choose two different wallets.", Modifier.padding(16.dp), color = ExpenseRed)
            Spacer(Modifier.height(40.dp))
        }
    }
    picking?.let { which ->
        WalletPickerDialog(L, false, title = if (which == "from") "From wallet" else "To wallet", onPick = { w -> if (which == "from") from = w else to = w; picking = null }) { picking = null }
    }
    dateText?.let { t ->
        AlertDialog(
            onDismissRequest = { dateText = null },
            title = { Text("Date") },
            text = { OutlinedTextField(t, { dateText = it }, label = { Text("yyyy-mm-dd") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { runCatching { LocalDate.parse(t.trim()) }.getOrNull()?.let { date = it }; dateText = null }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { date = LocalDate.now(); dateText = null }) { Text("Today") } },
        )
    }
}

@Composable
private fun WalletLine(L: Ledger, id: Long?, empty: String, onClick: () -> Unit) {
    val w = id?.let { L.walletMap[it] }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(if (w == null) Color(0xFFDDDDDD) else Color(0xFF2E2E33)), contentAlignment = Alignment.Center) {
            if (w != null) Text(w.icon, fontSize = 18.sp)
        }
        Spacer(Modifier.width(10.dp))
        Text(w?.name ?: empty, fontSize = 16.sp, color = if (w == null) Muted else Color.White)
    }
}

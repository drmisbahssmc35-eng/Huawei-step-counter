@file:OptIn(ExperimentalMaterial3Api::class)

package com.progresspal.app.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun TransactionsScreen(vm: MainViewModel, nav: NavController) {
    val L = rememberLedger(vm)
    var pickWallet by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val sel = vm.selectedWallet
    val cur = sel?.let { L.walletMap[it]?.currency } ?: vm.baseCurrency
    val months = remember(L) { L.months() }
    var deleting by remember { mutableStateOf(false) }
    val chosen = remember { mutableStateListOf<Long>() }
    var confirmDelete by remember { mutableStateOf(false) }
    val range = vm.range

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(48.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                WalletChip(L, sel) { pickWallet = true }
            }
            IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                Icon(if (searching) Icons.Default.Close else Icons.Default.Search, "Search")
            }
            WalletMenu(vm, nav, L) { deleting = true; chosen.clear() }
        }
        if (searching) {
            OutlinedTextField(query, { query = it }, placeholder = { Text("Search note, category, amount (all months)") },
                singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Balance", color = Muted)
            Text("${if (sel == null) "≈ " else ""}$cur ${if (vm.hideBalance) "••••••" else Fmt.money(L.total(sel))}",
                fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        val ids = L.scope(sel)
        val list = if (searching && query.isNotBlank()) {
            val q = query.trim()
            L.txns.filter { t ->
                t.walletId in ids && (t.note.contains(q, true) ||
                    (L.catMap[t.categoryId]?.name?.contains(q, true) == true) ||
                    Fmt.money(t.amount).replace(",", "").contains(q.replace(",", "")))
            }
        } else if (range != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("📅 ${range.first.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))} – ${range.second.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))}",
                    Modifier.weight(1f), color = Green, fontSize = 13.sp)
                TextButton(onClick = { vm.range = null }) { Text("✕ Months") }
            }
            L.txns.filter { it.walletId in ids && it.date in range.first.toEpochDay()..range.second.toEpochDay() }
        } else {
            MonthTabs(months, vm.selectedMonth) { vm.selectedMonth = it }
            L.inPeriod(sel, vm.selectedMonth)
        }
        if (deleting) {
            Row(Modifier.fillMaxWidth().background(Color(0xFF3A1F1F)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${chosen.size} selected", Modifier.weight(1f).padding(start = 8.dp))
                TextButton(onClick = { chosen.clear(); chosen.addAll(list.map { it.id }) }) { Text("All (${list.size})") }
                TextButton(enabled = chosen.isNotEmpty(), onClick = { confirmDelete = true }) { Text("Delete", color = ExpenseRed) }
                TextButton(onClick = { deleting = false; chosen.clear() }) { Text("Cancel") }
            }
        }

        LazyColumn(Modifier.fillMaxSize()) {
            if ((!searching || query.isBlank()) && range != null) item {
                val f = { t: com.progresspal.app.money.data.Txn -> L.signed(t) * L.factor(t.walletId, sel) }
                val inflow = list.map(f).filter { it > 0 }.sum(); val outflow = -list.map(f).filter { it < 0 }.sum()
                Column(Modifier.fillMaxWidth().background(CardBg).padding(16.dp)) {
                    LabeledValue("Inflow", Fmt.money(inflow), IncomeBlue)
                    LabeledValue("Outflow", Fmt.money(outflow), ExpenseRed)
                    HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Divider)
                    LabeledValue("", Fmt.money(inflow - outflow))
                }
                Spacer(Modifier.height(10.dp))
            }
            if ((!searching || query.isBlank()) && range == null) item {
                val s = L.summary(sel, vm.selectedMonth)
                Column(Modifier.fillMaxWidth().background(CardBg).padding(16.dp)) {
                    LabeledValue("Inflow", Fmt.money(s.inflow), IncomeBlue)
                    LabeledValue("Outflow", Fmt.money(s.outflow), ExpenseRed)
                    HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Divider)
                    LabeledValue("", Fmt.money(s.inflow - s.outflow))
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        FilledTonalButton(onClick = { nav.navigate("report") }, shape = RoundedCornerShape(24.dp), colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF1E3322))) {
                            Text("View report for this period", color = Green)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            if (list.isEmpty()) item {
                Text("No transactions", color = Muted, modifier = Modifier.fillMaxWidth().padding(32.dp))
            }
            // View by category: one block per category with its total.
            if (vm.byCategory) list.groupBy { it.categoryId }.toList().sortedByDescending { (_, ts) -> ts.sumOf { kotlin.math.abs(L.signed(it)) } }.forEach { (catId, ts) ->
                item(key = "c$catId") {
                    val c = L.catMap[catId]
                    val net = ts.sumOf { L.signed(it) * L.factor(it.walletId, sel) }
                    Row(Modifier.fillMaxWidth().background(CardBg).padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(c?.icon ?: "❔", fontSize = 26.sp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c?.name ?: "Unknown", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Text("${ts.size} transaction${if (ts.size == 1) "" else "s"}", color = Muted, fontSize = 13.sp)
                        }
                        Text(Fmt.money(net), fontSize = 17.sp, color = if (net >= 0) IncomeBlue else ExpenseRed)
                    }
                    HorizontalDivider(color = Divider)
                }
                items(ts.sortedByDescending { it.date }, key = { "ct" + it.id }) { t ->
                    Row(Modifier.background(CardBg), verticalAlignment = Alignment.CenterVertically) {
                        if (deleting) Checkbox(t.id in chosen, { on -> if (on) chosen.add(t.id) else chosen.remove(t.id) })
                        Box(Modifier.weight(1f)) { TxnRow(L, t, showDate = true) { if (deleting) { if (t.id in chosen) chosen.remove(t.id) else chosen.add(t.id) } else nav.navigate("txn/${t.id}") } }
                    }
                }
                item(key = "cs$catId") { Spacer(Modifier.height(10.dp)) }
            }
            if (!vm.byCategory) list.groupBy { it.date }.forEach { (day, dayTxns) ->
                item(key = "d$day") {
                    val d = LocalDate.ofEpochDay(day)
                    val net = dayTxns.sumOf { L.signed(it) * L.factor(it.walletId, sel) }
                    Column(Modifier.fillMaxWidth().background(CardBg)) {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("%02d".format(d.dayOfMonth), fontSize = 34.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                val label = when (d) {
                                    LocalDate.now() -> "Today"
                                    LocalDate.now().minusDays(1) -> "Yesterday"
                                    else -> d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                                }
                                Text(label, fontSize = 14.sp)
                                Text(d.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + d.year, color = Muted, fontSize = 13.sp)
                            }
                            Text(Fmt.money(net), fontSize = 17.sp)
                        }
                        HorizontalDivider(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), color = Divider)
                    }
                }
                items(dayTxns, key = { it.id }) { t ->
                    Row(Modifier.background(CardBg), verticalAlignment = Alignment.CenterVertically) {
                        if (deleting) Checkbox(t.id in chosen, { on -> if (on) chosen.add(t.id) else chosen.remove(t.id) })
                        Box(Modifier.weight(1f)) { TxnRow(L, t) { if (deleting) { if (t.id in chosen) chosen.remove(t.id) else chosen.add(t.id) } else nav.navigate("txn/${t.id}") } }
                    }
                }
                item(key = "s$day") { Spacer(Modifier.height(10.dp)) }
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${chosen.size} transaction${if (chosen.size == 1) "" else "s"}?") },
        text = { Text("Both sides of any transfer are deleted too. This can't be undone.") },
        confirmButton = { TextButton(onClick = {
            val del = L.txns.filter { it.id in chosen }
            vm.launch { vm.repo.deleteTxns(del); vm.toast("Deleted ${del.size}") }
            confirmDelete = false; deleting = false; chosen.clear()
        }) { Text("Delete", color = ExpenseRed) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
    if (pickWallet) WalletPickerDialog(L, true, onPick = { vm.selectedWallet = it; pickWallet = false }) { pickWallet = false }
}

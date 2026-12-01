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

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(48.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                WalletChip(L, sel) { pickWallet = true }
            }
            IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                Icon(if (searching) Icons.Default.Close else Icons.Default.Search, "Search")
            }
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
        } else {
            MonthTabs(months, vm.selectedMonth) { vm.selectedMonth = it }
            L.inPeriod(sel, vm.selectedMonth)
        }

        LazyColumn(Modifier.fillMaxSize()) {
            if (!searching || query.isBlank()) item {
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
            list.groupBy { it.date }.forEach { (day, dayTxns) ->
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
                    Box(Modifier.background(CardBg)) { TxnRow(L, t) { nav.navigate("txn/${t.id}") } }
                }
                item(key = "s$day") { Spacer(Modifier.height(10.dp)) }
            }
        }
    }
    if (pickWallet) WalletPickerDialog(L, true, onPick = { vm.selectedWallet = it; pickWallet = false }) { pickWallet = false }
}

package com.progresspal.app.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.progresspal.app.money.data.TxType
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HomeScreen(vm: MainViewModel, nav: NavController) {
    val L = rememberLedger(vm)
    val now = YearMonth.now()
    var tab by remember { mutableIntStateOf(0) }
    val hidden = vm.hideBalance
    val total = L.total(null)

    LazyColumn(Modifier.fillMaxSize().background(Color.Black), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "≈ ${vm.baseCurrency} " + if (hidden) "••••••" else Fmt.money(total),
                        fontSize = 32.sp, fontWeight = FontWeight.Bold
                    )
                    Text("Total balance", color = Muted)
                }
                IconButton(onClick = { vm.toggleHide() }) {
                    Icon(if (hidden) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Hide balance")
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("My Wallets", fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    Text("See all", color = Green, modifier = Modifier.clickable { nav.navigate("wallets") })
                }
                HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Divider)
                L.wallets.filter { !it.archived && !it.excludeFromTotal }.take(4).forEach { w ->
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.selectedWallet = w.id; nav.navigate("transactions") }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EmojiIcon(w.icon)
                        Spacer(Modifier.width(14.dp))
                        Text(w.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${w.currency} " + if (hidden) "•••" else Fmt.money(L.balance(w)))
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Report this month", color = Muted, fontSize = 17.sp, modifier = Modifier.weight(1f))
                Text("See reports", color = Green, modifier = Modifier.clickable {
                    vm.selectedWallet = null; vm.selectedMonth = now; nav.navigate("report")
                })
            }
            Spacer(Modifier.height(10.dp))
        }
        item {
            val spent = L.reportSum(null, now, TxType.EXPENSE)
            val income = L.reportSum(null, now, TxType.INCOME)
            val type = if (tab == 0) TxType.EXPENSE else TxType.INCOME
            val color = if (tab == 0) ExpenseRed else IncomeBlue
            SectionCard {
                Row {
                    listOf("Total spent" to spent, "Total income" to income).forEachIndexed { i, (label, v) ->
                        Column(
                            Modifier.weight(1f).clickable { tab = i }.padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(label, color = Muted)
                            Text(Fmt.money(v), color = if (i == 0) ExpenseRed else IncomeBlue, fontSize = 22.sp)
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.fillMaxWidth().height(2.dp).background(if (tab == i) (if (i == 0) ExpenseRed else IncomeBlue) else Divider))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                val today = LocalDate.now().dayOfMonth
                val cur = L.cumulative(null, now, type).copyOf(today)
                val avg = L.avgCumulative(null, now, type)
                Text(
                    "Today: ${Fmt.money(cur.lastOrNull() ?: 0.0)}   ·   Prev 3-month avg: ${Fmt.money(avg.lastOrNull() ?: 0.0)}",
                    color = Muted, fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                CumulativeChart(cur, avg, now.lengthOfMonth(), color, "01/%02d".format(now.monthValue),
                    "%02d/%02d".format(now.lengthOfMonth(), now.monthValue))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(color)); Text("  This month", fontSize = 13.sp)
                    Spacer(Modifier.width(16.dp))
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF8A8A8A))); Text("  Previous 3-month average", fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Recent transactions", color = Muted, fontSize = 17.sp, modifier = Modifier.weight(1f))
                Text("See all", color = Green, modifier = Modifier.clickable { nav.navigate("transactions") })
            }
            Spacer(Modifier.height(8.dp))
        }
        val ids = L.scope(null)
        items(L.txns.filter { it.walletId in ids }.take(6), key = { it.id }) { t ->
            TxnRow(L, t, showDate = true) { nav.navigate("txn/${t.id}") }
        }
    }
}

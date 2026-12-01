@file:OptIn(ExperimentalMaterial3Api::class)

package com.progresspal.app.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import com.progresspal.app.money.data.*

@Composable
private fun WalletHeader(vm: MainViewModel, L: Ledger) {
    var pick by remember { mutableStateOf(false) }
    val sel = vm.selectedWallet
    val cur = sel?.let { L.walletMap[it]?.currency } ?: vm.baseCurrency
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        WalletChip(L, sel) { pick = true }
        Spacer(Modifier.height(8.dp))
        Text("Balance", color = Muted)
        Text("${if (sel == null) "≈ " else ""}$cur ${Fmt.money(L.total(sel))}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
    }
    if (pick) WalletPickerDialog(L, true, onPick = { vm.selectedWallet = it; pick = false }) { pick = false }
}

@Composable
private fun Bar(fraction: Float, color: Color, label: String) {
    Box(Modifier.fillMaxWidth().height(30.dp)) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0.005f, 1f)).fillMaxHeight()
                .clip(RoundedCornerShape(6.dp)).background(color)
        )
        Text(label, Modifier.align(Alignment.CenterStart).padding(start = 10.dp))
    }
}

@Composable
fun ReportScreen(vm: MainViewModel, nav: NavController) {
    val L = rememberLedger(vm)
    val sel = vm.selectedWallet
    val ym = vm.selectedMonth
    val months = remember(L) { L.months() }
    Scaffold(containerColor = Color.Black, topBar = { BackTopBar("Report", nav) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item { WalletHeader(vm, L) }
            item { MonthTabs(months, ym) { vm.selectedMonth = it } }
            item {
                val s = L.summary(sel, ym)
                Column(Modifier.padding(16.dp)) {
                    LabeledValue("Opening balance", "≈ " + Fmt.money(s.opening))
                    LabeledValue("Ending balance", "≈ " + Fmt.money(s.ending))
                    Spacer(Modifier.height(16.dp))
                    SectionCard(Modifier.clickable { nav.navigate("overview") }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Net Income", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text("See details", color = Green)
                        }
                        val net = s.income - s.expense
                        Text((if (net >= 0) "+ " else "") + Fmt.money(net), color = if (net >= 0) Green else ExpenseRed, fontSize = 20.sp)
                        Spacer(Modifier.height(12.dp))
                        val mx = maxOf(s.income, s.expense, 1.0)
                        Column(Modifier.fillMaxWidth().clickable { nav.navigate("details/${TxType.INCOME}") }) {
                            Text(Fmt.money(s.income), color = IncomeBlue, fontSize = 18.sp)
                            Bar((s.income / mx).toFloat(), IncomeBlue, "Income")
                        }
                        Spacer(Modifier.height(10.dp))
                        Column(Modifier.fillMaxWidth().clickable { nav.navigate("details/${TxType.EXPENSE}") }) {
                            Text(Fmt.money(s.expense), color = ExpenseRed, fontSize = 18.sp)
                            Bar((s.expense / mx).toFloat(), ExpenseRed, "Expense")
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    SectionCard {
                        Text("Category report", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            listOf(TxType.INCOME to s.income, TxType.EXPENSE to s.expense).forEach { (type, v) ->
                                Column(
                                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF2A2A2E))
                                        .clickable { nav.navigate("details/$type") }.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(if (type == TxType.INCOME) "Income ›" else "Expense ›", color = Muted)
                                    Text(Fmt.money(v), color = if (type == TxType.INCOME) IncomeBlue else ExpenseRed, fontSize = 18.sp)
                                    Spacer(Modifier.height(10.dp))
                                    DonutChart(L.categoryTotals(sel, ym, type).map { it.second }, size = 110.dp, thickness = 20.dp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    SectionCard {
                        LabeledValue("Debt (borrowed / collected)", Fmt.money(s.debt))
                        LabeledValue("Loan (lent / repaid)", Fmt.money(s.loan))
                        LabeledValue("Transfers in / out", Fmt.money(s.inflow - s.income - s.debt) + " / " + Fmt.money(s.outflow - s.expense - s.loan))
                    }
                }
            }
        }
    }
}

@Composable
fun DetailsScreen(vm: MainViewModel, nav: NavController, type: Int) {
    val L = rememberLedger(vm)
    val sel = vm.selectedWallet
    val ym = vm.selectedMonth
    val months = remember(L) { L.months() }
    var trend by remember { mutableStateOf(false) }
    var showAvg by remember { mutableStateOf(true) }
    val color = if (type == TxType.INCOME) IncomeBlue else ExpenseRed
    Scaffold(containerColor = Color.Black, topBar = {
        BackTopBar(if (type == TxType.INCOME) "Income details" else "Expense details", nav)
    }) { pad ->
        val totals = L.categoryTotals(sel, ym, type)
        val total = totals.sumOf { it.second }
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item { MonthTabs(months, ym) { vm.selectedMonth = it } }
            item {
                Column(Modifier.padding(16.dp)) {
                    Text("Total", color = Muted)
                    Text(Fmt.money(total), color = color, fontSize = 26.sp)
                    Spacer(Modifier.height(10.dp))
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Compared to 3-month avg", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(if (showAvg) "Hide" else "Show", color = Green, modifier = Modifier.clickable { showAvg = !showAvg })
                        }
                        Text("≈ " + Fmt.money(L.avgPrev3(sel, ym, type)), color = Muted, fontSize = 18.sp)
                        Spacer(Modifier.height(8.dp))
                        if (showAvg) CumulativeChart(
                            L.cumulative(sel, ym, type).let { if (ym == java.time.YearMonth.now()) it.copyOf(java.time.LocalDate.now().dayOfMonth) else it },
                            L.avgCumulative(sel, ym, type), ym.lengthOfMonth(), color,
                            "01/%02d".format(ym.monthValue), "%02d/%02d".format(ym.lengthOfMonth(), ym.monthValue)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(!trend, { trend = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Breakdown") }
                        SegmentedButton(trend, { trend = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Trend") }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (trend) {
                        val weeks = L.weeks(ym)
                        BarChart(weekSums(L, sel, ym, type), weeks.map { it.first.substring(0, 5) }, color)
                    } else {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            DonutChart(totals.map { it.second }, size = 190.dp, thickness = 34.dp)
                        }
                    }
                }
            }
            if (trend) {
                val weeks = L.weeks(ym)
                val sums = weekSums(L, sel, ym, type)
                itemsIndexed(weeks) { i, w ->
                    WeekRow(w.first, listOf(sums[i] to color)) { nav.navigate("weektx/$type/${w.second}/${w.third}/0") }
                }
            } else itemsIndexed(totals) { i, (c, v) ->
                Row(
                    Modifier.fillMaxWidth().clickable { nav.navigate("catreport/${c.id}") }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(ChartColors[i % ChartColors.size]))
                    Spacer(Modifier.width(8.dp))
                    EmojiIcon(c.icon)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("%.0f%%".format(if (total > 0) v / total * 100 else 0.0), color = Muted, fontSize = 12.sp)
                    }
                    Text(Fmt.money(v), color = color)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Muted)
                }
            }
        }
    }
}

@Composable
fun CategoryReportScreen(vm: MainViewModel, nav: NavController, initialId: Long) {
    val L = rememberLedger(vm)
    var catId by remember { mutableLongStateOf(initialId) }
    var pick by remember { mutableStateOf(false) }
    val sel = vm.selectedWallet
    val ym = vm.selectedMonth
    val months = remember(L) { L.months() }
    val cat = L.catMap[catId]
    Scaffold(containerColor = Color.Black, topBar = { BackTopBar("Category report", nav) }) { pad ->
        if (cat == null) return@Scaffold
        val color = if (cat.type == TxType.INCOME) IncomeBlue else ExpenseRed
        val fam = L.family(cat.id)
        val ids = L.scope(sel)
        val txs = L.inPeriod(sel, ym).filter { it.categoryId in fam }
        val weeks = L.weeks(ym)
        val weekVals = weeks.map { (_, s, e) -> txs.filter { it.date in s..e }.sumOf { it.amount * L.factor(it.walletId, sel) } }
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.clip(RoundedCornerShape(24.dp)).background(CardBg).clickable { pick = true }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) { Text(cat.icon + "  " + cat.name + "  ▾", fontWeight = FontWeight.SemiBold) }
                }
            }
            item { MonthTabs(months, ym) { vm.selectedMonth = it } }
            item {
                Column(Modifier.padding(16.dp)) {
                    Text("Total", color = Muted)
                    Text(Fmt.money(txs.sumOf { it.amount * L.factor(it.walletId, sel) }), color = color, fontSize = 26.sp)
                    Spacer(Modifier.height(10.dp))
                    SectionCard {
                        Text("Compared to 3-month average", fontWeight = FontWeight.SemiBold)
                        Text(Fmt.money(L.avgPrev3(sel, ym, cat.type, fam)), color = Muted, fontSize = 18.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    BarChart(weekVals, weeks.map { it.first.substring(0, 5) }, color)
                }
            }
            items(weeks.indices.toList()) { i ->
                WeekRow(weeks[i].first, listOf(weekVals[i] to color)) {
                    nav.navigate("weektx/${cat.type}/${weeks[i].second}/${weeks[i].third}/${cat.id}")
                }
            }
            item {
                Text("Transactions", color = Green, fontWeight = FontWeight.SemiBold, fontSize = 18.sp,
                    modifier = Modifier.padding(16.dp))
            }
            items(txs, key = { it.id }) { t ->
                if (t.walletId in ids) TxnRow(L, t, showDate = true) { nav.navigate("txn/${t.id}") }
            }
        }
    }
    if (pick && cat != null) CategoryPickerDialog(vm, L, cat.type, onPick = { catId = it.id; pick = false }) { pick = false }
}


/** Reportable income or expense per week of the month. */
fun weekSums(L: Ledger, sel: Long?, ym: java.time.YearMonth, type: Int): List<Double> {
    val txs = L.inPeriod(sel, ym).filter { it.type == type && L.isReport(it) }
    return L.weeks(ym).map { (_, s, e) -> txs.filter { it.date in s..e }.sumOf { it.amount * L.factor(it.walletId, sel) } }
}

@Composable
fun WeekRow(label: String, values: List<Pair<Double, Color>>, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(CardBg).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), fontSize = 17.sp)
        Column(horizontalAlignment = Alignment.End) {
            values.forEach { (v, c) -> Text(Fmt.money(v), color = c, fontSize = 17.sp) }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Muted)
    }
    HorizontalDivider(color = Color.Black)
}

@Composable
fun OverviewScreen(vm: MainViewModel, nav: NavController) {
    val L = rememberLedger(vm)
    val sel = vm.selectedWallet
    val ym = vm.selectedMonth
    val months = remember(L) { L.months() }
    Scaffold(containerColor = Color.Black, topBar = { BackTopBar("Overview", nav) }) { pad ->
        val weeks = L.weeks(ym)
        val inc = weekSums(L, sel, ym, TxType.INCOME)
        val exp = weekSums(L, sel, ym, TxType.EXPENSE)
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item { MonthTabs(months, ym) { vm.selectedMonth = it } }
            item {
                Column(Modifier.padding(16.dp)) {
                    Text("Net Income", color = Muted, fontSize = 18.sp)
                    val net = inc.sum() - exp.sum()
                    Text(Fmt.money(net), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = if (net >= 0) Color.White else ExpenseRed)
                    Spacer(Modifier.height(16.dp))
                    DivergingBarChart(inc, exp, weeks.map { it.first.substring(0, 5) })
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(IncomeBlue)); Text("  Income", fontSize = 13.sp)
                        Spacer(Modifier.width(16.dp))
                        Box(Modifier.size(10.dp).clip(CircleShape).background(ExpenseRed)); Text("  Expense", fontSize = 13.sp)
                    }
                }
            }
            itemsIndexed(weeks) { i, w ->
                WeekRow(w.first, listOf(inc[i] to IncomeBlue, exp[i] to ExpenseRed, (inc[i] - exp[i]) to Color.White)) {
                    nav.navigate("weektx/-1/${w.second}/${w.third}/0")
                }
            }
        }
    }
}

/** Transactions between two days; type -1 = income and expense; cat 0 = any category. */
@Composable
fun WeekTxScreen(vm: MainViewModel, nav: NavController, type: Int, start: Long, end: Long, cat: Long) {
    val L = rememberLedger(vm)
    val sel = vm.selectedWallet
    val ids = L.scope(sel)
    val fam = if (cat != 0L) L.family(cat) else null
    val txs = L.txns.filter {
        it.walletId in ids && it.date in start..end && L.isReport(it) &&
            (type < 0 || it.type == type) && (fam == null || it.categoryId in fam)
    }
    val title = Fmt.day(start).substring(0, 5) + " - " + Fmt.day(end).substring(0, 5)
    Scaffold(containerColor = Color.Black, topBar = { BackTopBar(title, nav) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                val income = txs.filter { it.type == TxType.INCOME }.sumOf { it.amount * L.factor(it.walletId, sel) }
                val expense = txs.filter { it.type == TxType.EXPENSE }.sumOf { it.amount * L.factor(it.walletId, sel) }
                Column(Modifier.fillMaxWidth().background(CardBg).padding(16.dp)) {
                    if (type != TxType.EXPENSE) LabeledValue("Income", Fmt.money(income), IncomeBlue)
                    if (type != TxType.INCOME) LabeledValue("Expense", Fmt.money(expense), ExpenseRed)
                    if (type < 0) LabeledValue("Net", Fmt.money(income - expense))
                    LabeledValue("Transactions", txs.size.toString())
                }
                Spacer(Modifier.height(8.dp))
            }
            if (txs.isEmpty()) item { Text("No transactions", color = Muted, modifier = Modifier.padding(24.dp)) }
            items(txs, key = { it.id }) { t -> TxnRow(L, t, showDate = true) { nav.navigate("txn/${t.id}") } }
        }
    }
}

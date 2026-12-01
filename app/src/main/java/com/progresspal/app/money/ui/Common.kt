@file:OptIn(ExperimentalMaterial3Api::class)

package com.progresspal.app.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.progresspal.app.money.data.*
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object Fmt {
    private val sym = DecimalFormatSymbols(Locale.US)
    private val money = DecimalFormat("#,##0.##", sym)
    private val one = DecimalFormat("#,##0.#", sym)
    fun money(v: Double): String = money.format(if (abs(v) < 0.005) 0.0 else v)
    fun compact(v: Double): String = when {
        abs(v) >= 1_000_000 -> one.format(v / 1_000_000) + " M"
        abs(v) >= 1_000 -> one.format(v / 1_000) + " K"
        else -> money.format(v)
    }
    fun monthLabel(ym: YearMonth): String {
        val now = YearMonth.now()
        return when (ym) {
            now -> "THIS MONTH"
            now.minusMonths(1) -> "LAST MONTH"
            now.plusMonths(1) -> "NEXT MONTH"
            else -> "%02d/%d".format(ym.monthValue, ym.year)
        }
    }
    val dayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    fun day(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(dayFmt)
}

@Composable
fun rememberLedger(vm: MainViewModel): Ledger {
    val w by vm.wallets.collectAsState()
    val c by vm.categories.collectAsState()
    val t by vm.txns.collectAsState()
    return remember(w, c, t) { Ledger(w, c, t) }
}

private val iconBgs = listOf(
    Color(0xFF2F4B63), Color(0xFF3E7D6A), Color(0xFF7A5A2A), Color(0xFF6A3B3B),
    Color(0xFF4B3F72), Color(0xFF2E5E7E), Color(0xFF5B6B2F), Color(0xFF6B4A5E),
)

@Composable
fun EmojiIcon(icon: String, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(iconBgs[abs(icon.hashCode()) % iconBgs.size]),
        contentAlignment = Alignment.Center
    ) { Text(icon, fontSize = (size.value * 0.5f).sp) }
}

@Composable
fun AmountText(v: Double, type: Int, modifier: Modifier = Modifier, size: Int = 16, bold: Boolean = false) {
    Text(
        Fmt.money(v), modifier = modifier,
        color = if (type == TxType.INCOME) IncomeBlue else ExpenseRed,
        fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
    )
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardBg).padding(16.dp),
        content = content
    )
}

@Composable
fun BackTopBar(title: String, nav: NavController, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black)
    )
}

@Composable
fun MonthTabs(months: List<YearMonth>, selected: YearMonth, onSelect: (YearMonth) -> Unit) {
    val idx = months.indexOf(selected).let { if (it < 0) months.lastIndex.coerceAtLeast(0) else it }
    if (months.isEmpty()) return
    ScrollableTabRow(
        selectedTabIndex = idx, edgePadding = 8.dp, containerColor = Color.Black,
        contentColor = Color.White,
    ) {
        months.forEachIndexed { i, m ->
            Tab(
                selected = i == idx, onClick = { onSelect(m) },
                text = { Text(Fmt.monthLabel(m), fontWeight = if (i == idx) FontWeight.Bold else FontWeight.Normal) },
                unselectedContentColor = Muted
            )
        }
    }
}

@Composable
fun WalletChip(ledger: Ledger, selected: Long?, onClick: () -> Unit) {
    val w = selected?.let { ledger.walletMap[it] }
    Row(
        Modifier.clip(RoundedCornerShape(24.dp)).background(CardBg).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(w?.icon ?: "🌐", fontSize = 18.sp)
        Spacer(Modifier.width(8.dp))
        Text(w?.name ?: "Total", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp))
        Icon(Icons.Default.UnfoldMore, null, tint = Muted)
    }
}

@Composable
fun WalletPickerDialog(
    ledger: Ledger, includeTotal: Boolean, title: String = "Select wallet",
    onPick: (Long?) -> Unit, onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text(title) },
        text = {
            LazyColumn {
                if (includeTotal) item {
                    PickRow("🌐", "Total", "≈ " + Fmt.money(ledger.total(null))) { onPick(null) }
                }
                val inc = ledger.wallets.filter { !it.excludeFromTotal && (includeTotal || !it.archived) }
                val exc = ledger.wallets.filter { it.excludeFromTotal && (includeTotal || !it.archived) }
                if (exc.isNotEmpty()) item { Text("Included in Total", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
                items(inc) { w ->
                    PickRow(w.icon, w.name, "${w.currency} ${Fmt.money(ledger.balance(w))}") { onPick(w.id) }
                }
                if (exc.isNotEmpty()) item { Text("Excluded from Total", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp)) }
                items(exc) { w ->
                    PickRow(w.icon, w.name, "${w.currency} ${Fmt.money(ledger.balance(w))}") { onPick(w.id) }
                }
            }
        }
    )
}

@Composable
fun PickRow(icon: String, name: String, trailing: String = "", indent: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp)
            .padding(start = if (indent) 28.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EmojiIcon(icon, 34.dp)
        Spacer(Modifier.width(12.dp))
        Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing.isNotEmpty()) Text(trailing, color = Muted, fontSize = 13.sp)
    }
}

/** Orders categories as parent followed by its children. */
fun treeOrder(cats: List<Category>, usage: Map<Long, Int>? = null): List<Pair<Category, Boolean>> {
    val ids = cats.map { it.id }.toSet()
    // with usage: most used first (a parent counts its sub-categories' use); otherwise A–Z
    fun used(c: Category) = (usage?.get(c.id) ?: 0) + cats.filter { it.parentId == c.id }.sumOf { usage?.get(it.id) ?: 0 }
    val order: Comparator<Category> =
        if (usage == null) compareBy { it.name.lowercase() }
        else compareByDescending<Category> { used(it) }.thenBy { it.name.lowercase() }
    val roots = cats.filter { it.parentId == 0L || it.parentId !in ids }.sortedWith(order)
    val out = ArrayList<Pair<Category, Boolean>>()
    for (r in roots) {
        out += r to false
        cats.filter { it.parentId == r.id }.sortedWith(order).forEach { out += it to true }
    }
    return out
}

/** Transactions per category. */
fun categoryUsage(ledger: Ledger): Map<Long, Int> = ledger.txns.groupingBy { it.categoryId }.eachCount()

/** A category is unused when neither it nor any of its sub-categories has a transaction. */
fun isUnused(c: Category, all: List<Category>, usage: Map<Long, Int>): Boolean =
    (usage[c.id] ?: 0) == 0 && all.none { it.parentId == c.id && (usage[it.id] ?: 0) > 0 }

@Composable
fun CategoryPickerDialog(
    vm: MainViewModel, ledger: Ledger, type: Int, allowDebtLoan: Boolean = true,
    extraTop: Pair<String, () -> Unit>? = null,
    onPick: (Category) -> Unit, onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf("") }
    val usage = remember(ledger) { categoryUsage(ledger) }
    val searching = query.isNotBlank()
    val cats = ledger.categories.filter {
        it.type == type && it.groupKind != CatGroup.TRANSFER && (allowDebtLoan || it.groupKind == CatGroup.NORMAL) &&
            (!searching || it.name.contains(query.trim(), ignoreCase = true)) &&
            // unused categories stay findable by search
            (searching || !vm.hideUnusedCategories || it.groupKind != CatGroup.NORMAL || !isUnused(it, ledger.categories, usage))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text(if (type == TxType.INCOME) "Income category" else "Expense category") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, placeholder = { Text("Search") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    if (extraTop != null) item { PickRow("🌐", extraTop.first) { extraTop.second() } }
                    val normal = cats.filter { it.groupKind == CatGroup.NORMAL }
                    items(treeOrder(normal, usage)) { (c, child) -> PickRow(c.icon, c.name, indent = child) { onPick(c) } }
                    val dl = cats.filter { it.groupKind == CatGroup.DEBT_LOAN }
                    if (dl.isNotEmpty()) {
                        item { Text("Debt / Loan", color = Muted, modifier = Modifier.padding(top = 12.dp)) }
                        items(dl.sortedByDescending { usage[it.id] ?: 0 }) { c -> PickRow(c.icon, c.name) { onPick(c) } }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(newName, { newName = it }, placeholder = { Text("New category") },
                        singleLine = true, modifier = Modifier.weight(1f))
                    TextButton(enabled = newName.isNotBlank(), onClick = {
                        val name = newName.trim()
                        vm.launch {
                            val c = Category(name = name, icon = Defaults.guessIcon(name, type), type = type)
                            val id = vm.repo.saveCategory(c, null)
                            onPick(c.copy(id = id))
                        }
                    }) { Text("Add") }
                }
            }
        }
    )
}

@Composable
fun TxnRow(ledger: Ledger, t: Txn, showDate: Boolean = false, onClick: () -> Unit) {
    val c = ledger.catMap[t.categoryId]
    val w = ledger.walletMap[t.walletId]
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            EmojiIcon(c?.icon ?: "❔", 42.dp)
            if (w != null) Text(w.icon, fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomEnd))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(c?.name ?: "Unknown", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
            val sub = listOfNotNull(
                if (showDate) Fmt.day(t.date) else null,
                t.note.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        AmountText(t.amount, t.type)
    }
}

@Composable
fun LabeledValue(label: String, value: String, color: Color = Color.White) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = Muted, modifier = Modifier.weight(1f))
        Text(value, color = color, fontWeight = FontWeight.Medium)
    }
}

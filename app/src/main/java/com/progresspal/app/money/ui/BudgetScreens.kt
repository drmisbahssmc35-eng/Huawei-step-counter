@file:OptIn(ExperimentalMaterial3Api::class)

package com.progresspal.app.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.progresspal.app.money.data.*
import java.time.LocalDate
import java.time.YearMonth

private fun budgetSpent(L: Ledger, b: Budget, ym: YearMonth): Double {
    val sel = if (b.walletId == 0L) null else b.walletId
    val ids = if (b.categoryId == 0L) null else L.family(b.categoryId)
    return L.reportSum(sel, ym, TxType.EXPENSE, ids)
}

@Composable
fun BudgetsScreen(vm: MainViewModel, nav: NavController) {
    val L = rememberLedger(vm)
    val budgets by vm.budgets.collectAsState()
    val now = YearMonth.now()
    val totalBudget = budgets.sumOf { it.amount }
    val spent = budgets.sumOf { budgetSpent(L, it, now) }
    val daysLeft = now.lengthOfMonth() - LocalDate.now().dayOfMonth
    LazyColumn(Modifier.fillMaxSize().background(Color.Black), contentPadding = PaddingValues(16.dp)) {
        item {
            Text("Running Budgets", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("This month", color = Muted)
            Spacer(Modifier.height(16.dp))
            SectionCard {
                Box(contentAlignment = Alignment.Center) {
                    Gauge(if (totalBudget > 0) (spent / totalBudget).toFloat() else 0f, if (spent > totalBudget) ExpenseRed else Green)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 30.dp)) {
                        Text("Amount you can spend", color = Muted)
                        Text(Fmt.money(totalBudget - spent), fontSize = 34.sp, fontWeight = FontWeight.Bold,
                            color = if (spent > totalBudget) ExpenseRed else Green)
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    listOf(Fmt.compact(totalBudget) to "Total budgets", Fmt.compact(spent) to "Total spent", "$daysLeft days" to "End of period")
                        .forEach { (v, l) ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(v, fontSize = 18.sp); Text(l, color = Muted, fontSize = 13.sp)
                            }
                        }
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = { nav.navigate("budget/0") }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Create Budget")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (budgets.isEmpty()) item {
            Text("No budgets yet. Create one for rent, bills, food…", color = Muted, modifier = Modifier.padding(16.dp))
        }
        items(budgets, key = { it.id }) { b ->
            val c = L.catMap[b.categoryId]
            val s = budgetSpent(L, b, now)
            val left = b.amount - s
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).background(CardBg, MaterialTheme.shapes.large)
                .clickable { nav.navigate("budget/${b.id}") }.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EmojiIcon(c?.icon ?: "🌐")
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c?.name ?: "All expenses", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (b.walletId == 0L) "Total" else L.walletMap[b.walletId]?.name ?: "", color = Muted, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Fmt.money(b.amount), fontWeight = FontWeight.Bold)
                        Text((if (left < 0) "Overspent " else "Left ") + Fmt.money(kotlin.math.abs(left)),
                            color = if (left < 0) ExpenseRed else Muted, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { if (b.amount > 0) (s / b.amount).toFloat().coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = if (left < 0) ExpenseRed else Green, trackColor = Color(0xFF2E2E33),
                )
                Text("Spent ${Fmt.money(s)}", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
fun BudgetEditScreen(vm: MainViewModel, nav: NavController, id: Long) {
    val L = rememberLedger(vm)
    val budgets by vm.budgets.collectAsState()
    val existing = budgets.firstOrNull { it.id == id }
    var catId by remember(existing) { mutableLongStateOf(existing?.categoryId ?: 0L) }
    var walletId by remember(existing) { mutableLongStateOf(existing?.walletId ?: 0L) }
    var amount by remember(existing) { mutableStateOf(existing?.amount?.let { Fmt.money(it).replace(",", "") } ?: "") }
    var dialog by remember { mutableStateOf("") }
    Scaffold(containerColor = Color.Black, topBar = {
        BackTopBar(if (id == 0L) "Create budget" else "Edit budget", nav) {
            if (existing != null) IconButton(onClick = { vm.launch { vm.repo.deleteBudget(existing.id); nav.popBackStack() } }) {
                Icon(Icons.Default.Delete, "Delete")
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp)) {
            val c = L.catMap[catId]
            FieldRow(c?.icon ?: "🌐", "Category", c?.name ?: "All expenses") { dialog = "cat" }
            val w = L.walletMap[walletId]
            FieldRow(w?.icon ?: "🌐", "Wallet", w?.name ?: "Total") { dialog = "wallet" }
            OutlinedTextField(amount, { amount = it.filter { ch -> ch.isDigit() || ch == '.' } }, label = { Text("Monthly amount") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            Text("Budgets repeat every month.", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(20.dp))
            Button(modifier = Modifier.fillMaxWidth().height(50.dp), onClick = {
                val a = amount.toDoubleOrNull()
                if (a == null || a <= 0) vm.toast("Enter an amount")
                else vm.launch { vm.repo.saveBudget(Budget(id = existing?.id ?: 0L, categoryId = catId, walletId = walletId, amount = a)); nav.popBackStack() }
            }) { Text("Save") }
        }
    }
    when (dialog) {
        "cat" -> CategoryPickerDialog(vm, L, TxType.EXPENSE, allowDebtLoan = false,
            extraTop = "All expenses" to { catId = 0L; dialog = "" },
            onPick = { catId = it.id; dialog = "" }) { dialog = "" }
        "wallet" -> WalletPickerDialog(L, true, onPick = { walletId = it ?: 0L; dialog = "" }) { dialog = "" }
    }
}

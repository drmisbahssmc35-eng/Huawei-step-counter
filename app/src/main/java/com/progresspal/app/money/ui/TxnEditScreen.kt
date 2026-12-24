@file:OptIn(ExperimentalMaterial3Api::class)

package com.progresspal.app.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.progresspal.app.money.data.*
import java.time.LocalDate

private const val MODE_TRANSFER = 2

@Composable
fun TxnEditScreen(vm: MainViewModel, nav: NavController, id: Long) {
    val L = rememberLedger(vm)
    var loaded by remember { mutableStateOf(id == 0L) }
    var original by remember { mutableStateOf<Txn?>(null) }
    var mode by remember { mutableIntStateOf(TxType.EXPENSE) }
    var amount by remember { mutableStateOf("") }
    var received by remember { mutableStateOf("") }
    var categoryId by remember { mutableLongStateOf(0L) }
    var walletId by remember { mutableLongStateOf(vm.selectedWallet ?: 0L) }
    var toWalletId by remember { mutableLongStateOf(0L) }
    var date by remember { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var note by remember { mutableStateOf("") }
    var exclude by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf("") }
    // Calculator keypad: opens by itself for a new transaction, and whenever the amount is tapped.
    var pad by remember { mutableStateOf(id == 0L) }

    LaunchedEffect(id) {
        if (id != 0L) {
            val t = vm.repo.txn(id)
            if (t != null) {
                original = t
                val g = t.transferGroup
                if (g != null) {
                    val grp = vm.repo.group(g)
                    val out = grp.firstOrNull { it.type == TxType.EXPENSE } ?: t
                    val inn = grp.firstOrNull { it.type == TxType.INCOME }
                    mode = MODE_TRANSFER
                    amount = Fmt.money(out.amount).replace(",", "")
                    received = Fmt.money(inn?.amount ?: out.amount).replace(",", "")
                    walletId = out.walletId
                    toWalletId = inn?.walletId ?: 0L
                } else {
                    mode = t.type
                    amount = Fmt.money(t.amount).replace(",", "")
                    categoryId = t.categoryId
                    walletId = t.walletId
                }
                date = t.date; note = t.note; exclude = t.excludeFromReport
            }
            loaded = true
        }
    }
    // Default wallet for a new transaction: "Money bag"; else the selected wallet, else the first one.
    val moneyBag = L.wallets.firstOrNull { w -> !w.archived && w.name.lowercase().replace(" ", "").let { it.contains("moneybag") || it.contains("মানিব্যাগ") } }?.id
    var bagApplied by remember { mutableStateOf(false) }
    LaunchedEffect(L.wallets) {
        if (id == 0L && !bagApplied && moneyBag != null) { walletId = moneyBag; bagApplied = true }
        if (walletId == 0L || L.walletMap[walletId] == null) walletId = moneyBag ?: L.wallets.firstOrNull { !it.archived }?.id ?: 0L
    }

    val fromW = L.walletMap[walletId]
    val toW = L.walletMap[toWalletId]
    val differentCurrency = mode == MODE_TRANSFER && fromW != null && toW != null && fromW.currency != toW.currency

    val amountColor = when (mode) { TxType.INCOME -> IncomeBlue; TxType.EXPENSE -> ExpenseRed; else -> Color.White }
    val quick = remember(L.txns, mode) {
        L.txns.asSequence().filter { it.type == mode || mode == MODE_TRANSFER }.take(300)
            .map { Math.round(it.amount) }.filter { it > 0 }.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.take(4).map { it.key }
            .ifEmpty { listOf(100L, 50L, 500L, 1000L) }
    }
    androidx.activity.compose.BackHandler(enabled = pad) { pad = false }
    Scaffold(
        containerColor = Color.Black,
        bottomBar = {
            if (pad) CalcPad(amount, amountColor, quick, onChange = { amount = it }) {
                amount = Calc.eval(amount)?.let { Calc.clean(it) } ?: amount
                pad = false
            }
        },
        topBar = {
            BackTopBar(if (id == 0L) "Add transaction" else "Edit transaction", nav) {
                if (original != null) IconButton(onClick = { dialog = "delete" }) { Icon(Icons.Default.Delete, "Delete") }
            }
        }
    ) { pv ->
        if (!loaded) return@Scaffold
        Column(Modifier.padding(pv).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(TxType.EXPENSE to "Expense", TxType.INCOME to "Income", MODE_TRANSFER to "Transfer").forEachIndexed { i, (m, label) ->
                    SegmentedButton(
                        selected = mode == m,
                        onClick = {
                            if (mode != m) { mode = m; if (m != MODE_TRANSFER && L.catMap[categoryId]?.type != m) categoryId = 0L }
                        },
                        shape = SegmentedButtonDefaults.itemShape(i, 3)
                    ) { Text(label) }
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.fillMaxWidth().background(CardBg, MaterialTheme.shapes.medium)
                    .clickable { pad = true }.padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text("Amount" + (fromW?.let { " (${it.currency})" } ?: ""), color = if (pad) Color(0xFF4CAF50) else Muted, fontSize = 12.sp)
                Text(
                    if (amount.isEmpty()) "0" else Calc.pretty(amount),
                    fontSize = 30.sp, fontWeight = FontWeight.Bold,
                    color = if (amount.isEmpty()) Muted else amountColor, maxLines = 1
                )
                if (Calc.hasOp(amount)) Calc.eval(amount)?.let { Text("= " + Calc.pretty(Calc.clean(it)), color = Muted, fontSize = 14.sp) }
                if (pad) HorizontalDivider(Modifier.padding(top = 6.dp), thickness = 2.dp, color = Color(0xFF4CAF50))
            }
            Spacer(Modifier.height(12.dp))
            if (mode == MODE_TRANSFER) {
                FieldRow(fromW?.icon ?: "👛", "From wallet", fromW?.name ?: "Select") { pad = false; dialog = "from" }
                FieldRow(toW?.icon ?: "👛", "To wallet", toW?.name ?: "Select") { pad = false; dialog = "to" }
                if (differentCurrency) {
                    OutlinedTextField(
                        received, { received = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Amount received (${toW?.currency})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                val c = L.catMap[categoryId]
                FieldRow(c?.icon ?: "❔", "Category", c?.name ?: "Select category") { pad = false; dialog = "cat" }
                FieldRow(fromW?.icon ?: "👛", "Wallet", fromW?.name ?: "Select") { pad = false; dialog = "from" }
            }
            FieldRow("📅", "Date", Fmt.day(date)) { pad = false; dialog = "date" }
            OutlinedTextField(note, { note = it }, label = { Text("Note") },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    .onFocusChanged { if (it.isFocused) pad = false })
            if (mode != MODE_TRANSFER) Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(exclude, { exclude = it })
                Text("Exclude from reports")
            }
            Spacer(Modifier.height(20.dp))
            Button(
                modifier = Modifier.fillMaxWidth().height(52.dp),
                onClick = {
                    val a = Calc.eval(amount)
                    when {
                        a == null || a <= 0 -> vm.toast("Enter an amount")
                        walletId == 0L -> vm.toast("Choose a wallet")
                        mode == MODE_TRANSFER && (toWalletId == 0L || toWalletId == walletId) -> vm.toast("Choose a different destination wallet")
                        mode != MODE_TRANSFER && categoryId == 0L -> vm.toast("Choose a category")
                        else -> vm.launch {
                            val orig = original
                            if (mode == MODE_TRANSFER) {
                                val rec = if (differentCurrency) (received.toDoubleOrNull() ?: (a * (fromW?.rateToBase ?: 1.0) / (toW?.rateToBase ?: 1.0))) else a
                                if (orig != null && orig.transferGroup == null) vm.repo.deleteTxn(orig)
                                vm.repo.saveTransfer(walletId, toWalletId, a, rec, date, note.trim(), orig?.transferGroup)
                            } else {
                                if (orig?.transferGroup != null) vm.repo.deleteTxn(orig)
                                vm.repo.saveTxn(Txn(
                                    id = if (orig?.transferGroup == null) orig?.id ?: 0L else 0L,
                                    amount = a, type = mode, categoryId = categoryId, walletId = walletId,
                                    date = date, note = note.trim(), excludeFromReport = exclude
                                ))
                            }
                            nav.popBackStack()
                        }
                    }
                }
            ) { Text("Save", fontSize = 17.sp) }
        }
    }

    when (dialog) {
        "cat" -> CategoryPickerDialog(vm, L, mode, onPick = { categoryId = it.id; dialog = "" }) { dialog = "" }
        "from" -> WalletPickerDialog(L, false, onPick = { if (it != null) walletId = it; dialog = "" }) { dialog = "" }
        "to" -> WalletPickerDialog(L, false, onPick = { if (it != null) toWalletId = it; dialog = "" }) { dialog = "" }
        "date" -> {
            val state = rememberDatePickerState(initialSelectedDateMillis = date * 86_400_000L)
            DatePickerDialog(
                onDismissRequest = { dialog = "" },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { date = Math.floorDiv(it, 86_400_000L) }
                        dialog = ""
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancel") } }
            ) { DatePicker(state) }
        }
        "delete" -> AlertDialog(
            onDismissRequest = { dialog = "" },
            title = { Text("Delete transaction?") },
            text = { Text(if (original?.transferGroup != null) "Both sides of this transfer will be deleted." else "This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    val o = original
                    dialog = ""
                    if (o != null) vm.launch { vm.repo.deleteTxn(o); nav.popBackStack() }
                }) { Text("Delete", color = ExpenseRed) }
            },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancel") } }
        )
    }
}

@Composable
fun FieldRow(icon: String, label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).background(CardBg, MaterialTheme.shapes.medium)
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EmojiIcon(icon, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = Muted, fontSize = 12.sp)
            Text(value, fontSize = 16.sp)
        }
    }
}

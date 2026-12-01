@file:OptIn(ExperimentalMaterial3Api::class)

package com.progresspal.app.money.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.progresspal.app.money.data.*
import java.time.LocalDate

@Composable
private fun MenuRow(icon: ImageVector, label: String, color: Color = Color.White, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = color)
        Spacer(Modifier.width(20.dp))
        Text(label, Modifier.weight(1f), color = color, fontSize = 17.sp)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Muted)
    }
}

@Composable
fun AccountScreen(vm: MainViewModel, nav: NavController) {
    var dialog by remember { mutableStateOf("") }
    val today = LocalDate.now().toString()
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(vm::exportCsv) }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::backup) }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::restore) }

    Column(Modifier.fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState())) {
        Text("Account", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
        Column(Modifier.background(CardBg)) {
            MenuRow(Icons.Default.AccountBalanceWallet, "My Wallets") { nav.navigate("wallets") }
            MenuRow(Icons.Default.Category, "Categories") { nav.navigate("categories") }
            MenuRow(Icons.Default.Assessment, "Reports") { nav.navigate("report") }
        }
        Text("Data", color = Muted, modifier = Modifier.padding(16.dp))
        Column(Modifier.background(CardBg)) {
            MenuRow(Icons.Default.FileUpload, "Import from CSV (Money Lover export)") { nav.navigate("import") }
            MenuRow(Icons.Default.FileDownload, "Export to CSV") { exportCsv.launch("money-$today.csv") }
            MenuRow(Icons.Default.Backup, "Backup (full, JSON)") { backup.launch("money-backup-$today.json") }
            MenuRow(Icons.Default.Restore, "Restore from backup") { dialog = "restore" }
        }
        Text("Settings", color = Muted, modifier = Modifier.padding(16.dp))
        Column(Modifier.background(CardBg)) {
            MenuRow(Icons.Default.CurrencyExchange, "Main currency: ${vm.baseCurrency}") { dialog = "currency" }
            MenuRow(if (vm.hideBalance) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                if (vm.hideBalance) "Show balances" else "Hide balances") { vm.toggleHide() }
            Row(
                Modifier.fillMaxWidth().clickable { vm.toggleHideUnused() }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.FilterList, null)
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f)) {
                    Text("Hide unused categories", fontSize = 17.sp)
                    Text("Categories with no transactions are hidden when choosing a category (search still finds them).",
                        color = Muted, fontSize = 12.sp)
                }
                Switch(vm.hideUnusedCategories, { vm.toggleHideUnused() })
            }
            MenuRow(Icons.Default.DeleteForever, "Delete all data", ExpenseRed) { dialog = "erase" }
        }
        Text("Money Management · data is stored only on this phone. Back up regularly.",
            color = Muted, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
    }

    when (dialog) {
        "currency" -> {
            var c by remember { mutableStateOf(vm.baseCurrency) }
            AlertDialog(onDismissRequest = { dialog = "" }, title = { Text("Main currency") },
                text = { OutlinedTextField(c, { c = it }, singleLine = true, label = { Text("Code, e.g. BDT") }) },
                confirmButton = { TextButton(onClick = { vm.setCurrency(c); dialog = "" }) { Text("Save") } },
                dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancel") } })
        }
        "restore" -> AlertDialog(onDismissRequest = { dialog = "" }, title = { Text("Restore backup?") },
            text = { Text("All current data will be replaced by the backup file.") },
            confirmButton = { TextButton(onClick = { dialog = ""; restore.launch(arrayOf("application/json", "*/*")) }) { Text("Choose file") } },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancel") } })
        "erase" -> AlertDialog(onDismissRequest = { dialog = "" }, title = { Text("Delete all data?") },
            text = { Text("Every wallet, transaction, category and budget will be deleted. Make a backup first.") },
            confirmButton = { TextButton(onClick = { dialog = ""; vm.eraseAll() }) { Text("Delete", color = ExpenseRed) } },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancel") } })
    }
}

// ---------------- Wallets ----------------

@Composable
fun WalletsScreen(vm: MainViewModel, nav: NavController) {
    val L = rememberLedger(vm)
    Scaffold(
        containerColor = Color.Black,
        topBar = { BackTopBar("My Wallets", nav) },
        floatingActionButton = {
            FloatingActionButton(onClick = { nav.navigate("wallet/0") }, containerColor = Green) { Icon(Icons.Default.Add, "Add wallet") }
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            listOf("Included in Total" to L.wallets.filter { !it.excludeFromTotal },
                "Excluded from Total" to L.wallets.filter { it.excludeFromTotal }).forEach { (title, list) ->
                if (list.isNotEmpty()) {
                    item { Text(title, color = Muted, modifier = Modifier.padding(16.dp)) }
                    items(list, key = { it.id }) { w ->
                        Row(
                            Modifier.fillMaxWidth().background(CardBg).clickable { nav.navigate("wallet/${w.id}") }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EmojiIcon(w.icon)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(w.name + if (w.archived) "  (archived)" else "", maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    color = if (w.archived) Muted else Color.White)
                                Text("${w.currency} ${Fmt.money(L.balance(w))}", color = Muted)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Switch(!w.excludeFromTotal, { inc -> vm.launch { vm.repo.setExcluded(w, !inc) } })
                                Text("In Total", fontSize = 10.sp, color = Muted)
                            }
                        }
                    }
                }
            }
            if (L.wallets.isNotEmpty()) item {
                val excluded = L.wallets.filter { it.excludeFromTotal }
                if (excluded.isNotEmpty()) Text(
                    "Excluded total ≈ ${vm.baseCurrency} " + Fmt.money(excluded.sumOf { L.balance(it) * it.rateToBase }),
                    color = Muted, modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

@Composable
fun WalletEditScreen(vm: MainViewModel, nav: NavController, id: Long) {
    val L = rememberLedger(vm)
    val w = L.walletMap[id]
    var ready by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("👛") }
    var currency by remember { mutableStateOf(vm.baseCurrency) }
    var rate by remember { mutableStateOf("1") }
    var balance by remember { mutableStateOf("0") }
    var exclude by remember { mutableStateOf(false) }
    var archived by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(w, id) {
        if (!ready && (id == 0L || w != null)) {
            if (w != null) {
                name = w.name; icon = w.icon; currency = w.currency; rate = w.rateToBase.toString()
                balance = Fmt.money(L.balance(w)).replace(",", ""); exclude = w.excludeFromTotal; archived = w.archived
            }
            ready = true
        }
    }
    Scaffold(containerColor = Color.Black, topBar = {
        BackTopBar(if (id == 0L) "Add wallet" else "Edit wallet", nav) {
            if (w != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete") }
        }
    }) { pad ->
        if (!ready) return@Scaffold
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(icon, { icon = it.take(8) }, label = { Text("Icon") }, singleLine = true, modifier = Modifier.width(90.dp))
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Text("Tip: use any emoji as the icon, e.g. 🏦 💳 📱 💼", color = Muted, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)
                .background(CardBg, MaterialTheme.shapes.medium).padding(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Excluded from Total")
                    Text("Ignore this wallet and its balance in the \"Total\" mode.", color = Muted, fontSize = 12.sp)
                }
                Switch(exclude, { exclude = it })
            }
            Row {
                OutlinedTextField(currency, { currency = it.uppercase().take(5) }, label = { Text("Currency") }, singleLine = true,
                    modifier = Modifier.weight(1f).padding(top = 8.dp, end = 8.dp))
                OutlinedTextField(rate, { rate = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("1 $currency = ? ${vm.baseCurrency}") }, singleLine = true,
                    enabled = currency != vm.baseCurrency,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).padding(top = 8.dp))
            }
            OutlinedTextField(balance, { balance = it.filter { c -> c.isDigit() || c == '.' || c == '-' } },
                label = { Text(if (id == 0L) "Initial balance" else "Current balance") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            Text("Changing the balance adjusts the wallet's opening balance; transactions stay as they are.",
                color = Muted, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Archived (hide from pickers)", Modifier.weight(1f)); Switch(archived, { archived = it })
            }
            Spacer(Modifier.height(20.dp))
            Button(modifier = Modifier.fillMaxWidth().height(50.dp), onClick = {
                if (name.isBlank()) { vm.toast("Enter a name"); return@Button }
                val bal = balance.toDoubleOrNull() ?: 0.0
                val r = if (currency.trim().uppercase() == vm.baseCurrency) 1.0 else (rate.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0)
                vm.launch {
                    vm.repo.saveWallet(
                        Wallet(id = id, name = name.trim(), icon = icon.ifBlank { "👛" }, currency = currency.trim().ifBlank { vm.baseCurrency },
                            rateToBase = r, initialBalance = w?.initialBalance ?: 0.0, excludeFromTotal = exclude, archived = archived),
                        bal
                    )
                    nav.popBackStack()
                }
            }) { Text("Save") }
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete wallet?") },
        text = { Text("The wallet and all of its transactions will be deleted.") },
        confirmButton = { TextButton(onClick = {
            confirmDelete = false
            vm.launch { if (vm.selectedWallet == id) vm.selectedWallet = null; vm.repo.deleteWallet(id); nav.popBackStack() }
        }) { Text("Delete", color = ExpenseRed) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } })
}

// ---------------- Categories ----------------

@Composable
fun CategoriesScreen(vm: MainViewModel, nav: NavController) {
    val L = rememberLedger(vm)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var showUnused by remember { mutableStateOf(false) }
    val counts = remember(L) { categoryUsage(L) }
    Scaffold(containerColor = Color.Black, topBar = { BackTopBar("Categories", nav) }) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(tab, containerColor = Color.Black) {
                listOf("EXPENSE", "INCOME", "DEBT/LOAN").forEachIndexed { i, t ->
                    Tab(tab == i, { tab = i }, text = { Text(t) }, unselectedContentColor = Muted)
                }
            }
            OutlinedTextField(query, { query = it }, placeholder = { Text("Search") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(8.dp))
            val inTab = L.categories.filter {
                when (tab) {
                    0 -> it.type == TxType.EXPENSE && it.groupKind == CatGroup.NORMAL
                    1 -> it.type == TxType.INCOME && it.groupKind == CatGroup.NORMAL
                    else -> it.groupKind != CatGroup.NORMAL
                } && (query.isBlank() || it.name.contains(query.trim(), true))
            }
            val hiding = vm.hideUnusedCategories && !showUnused && query.isBlank() && tab < 2
            val unusedCount = if (vm.hideUnusedCategories && tab < 2) inTab.count { isUnused(it, L.categories, counts) } else 0
            val list = if (hiding) inTab.filter { !isUnused(it, L.categories, counts) } else inTab
            LazyColumn {
                if (tab < 2) item {
                    Row(Modifier.fillMaxWidth().clickable { nav.navigate("category/0/$tab") }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AddCircle, null, tint = Green)
                        Spacer(Modifier.width(20.dp))
                        Text("NEW CATEGORY", color = Green, fontWeight = FontWeight.SemiBold)
                    }
                }
                items(treeOrder(list), key = { it.first.id }) { (c, child) ->
                    Row(
                        Modifier.fillMaxWidth().background(CardBg).clickable { nav.navigate("category/${c.id}/${c.type}") }
                            .padding(start = if (child) 40.dp else 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EmojiIcon(c.icon, if (child) 34.dp else 42.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${counts[c.id] ?: 0} transactions" + (if (c.groupKind == CatGroup.TRANSFER) " · transfer" else "") +
                                (if (c.excludeFromReport) " · excluded from reports" else ""),
                                color = Muted, fontSize = 13.sp)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Muted)
                    }
                    HorizontalDivider(color = Color.Black)
                }
                if (unusedCount > 0 && query.isBlank()) item {
                    Row(Modifier.fillMaxWidth().clickable { showUnused = !showUnused }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (showUnused) Icons.Default.VisibilityOff else Icons.Default.Visibility, null, tint = Green)
                        Spacer(Modifier.width(20.dp))
                        Text(if (showUnused) "Hide unused categories" else "Show $unusedCount unused categories", color = Green)
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryEditScreen(vm: MainViewModel, nav: NavController, id: Long, initType: Int) {
    val L = rememberLedger(vm)
    val c = L.catMap[id]
    var ready by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("") }
    var type by remember { mutableIntStateOf(initType.coerceIn(0, 1)) }
    var group by remember { mutableIntStateOf(CatGroup.NORMAL) }
    var parentId by remember { mutableLongStateOf(0L) }
    var excludeReport by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf("") }
    var count by remember { mutableIntStateOf(0) }
    LaunchedEffect(c, id) {
        if (!ready && (id == 0L || c != null)) {
            if (c != null) { name = c.name; icon = c.icon; type = c.type; group = c.groupKind; parentId = c.parentId; excludeReport = c.excludeFromReport; count = vm.repo.countForCategory(id) }
            ready = true
        }
    }
    Scaffold(containerColor = Color.Black, topBar = {
        BackTopBar(if (id == 0L) "New category" else "Edit category", nav) {
            if (c != null) IconButton(onClick = { dialog = "delete" }) { Icon(Icons.Default.Delete, "Delete") }
        }
    }) { pad ->
        if (!ready) return@Scaffold
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(icon, { icon = it.take(8) }, label = { Text("Icon") }, singleLine = true, modifier = Modifier.width(90.dp))
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Text("Use any emoji as the icon. Leave empty to pick one automatically.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(type == TxType.EXPENSE, { type = TxType.EXPENSE; parentId = 0L }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Expense") }
                SegmentedButton(type == TxType.INCOME, { type = TxType.INCOME; parentId = 0L }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Income") }
            }
            if (c != null && count > 0) Text("Changing the type also changes its $count transactions.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            Text("Group", color = Muted)
            listOf(CatGroup.NORMAL to "Normal", CatGroup.DEBT_LOAN to "Debt / Loan", CatGroup.TRANSFER to "Transfer between wallets").forEach { (g, l) ->
                Row(Modifier.fillMaxWidth().clickable { group = g }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(group == g, { group = g }); Text(l)
                }
            }
            Text("Debt/Loan and Transfer categories are not counted as income or expense in reports.", color = Muted, fontSize = 12.sp)
            if (group == CatGroup.NORMAL) {
                val p = L.catMap[parentId]
                FieldRow(p?.icon ?: "—", "Parent category (optional)", p?.name ?: "None (top level)") { dialog = "parent" }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Exclude from reports")
                        Text("Not counted in income/expense totals, charts and budgets. Wallet balances still change.",
                            color = Muted, fontSize = 12.sp)
                    }
                    Switch(excludeReport, { excludeReport = it })
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(modifier = Modifier.fillMaxWidth().height(50.dp), onClick = {
                if (name.isBlank()) { vm.toast("Enter a name"); return@Button }
                vm.launch {
                    vm.repo.saveCategory(
                        Category(id = id, name = name.trim(), icon = icon.ifBlank { Defaults.guessIcon(name, type) }, type = type,
                            groupKind = group, parentId = if (group == CatGroup.NORMAL && parentId != id) parentId else 0L,
                            excludeFromReport = group == CatGroup.NORMAL && excludeReport),
                        c?.type
                    )
                    nav.popBackStack()
                }
            }) { Text("Save") }
        }
    }
    when (dialog) {
        "parent" -> {
            val options = L.categories.filter { it.type == type && it.groupKind == CatGroup.NORMAL && it.parentId == 0L && it.id != id }
            AlertDialog(onDismissRequest = { dialog = "" }, title = { Text("Parent category") },
                confirmButton = { TextButton(onClick = { dialog = "" }) { Text("Close") } },
                text = {
                    LazyColumn {
                        item { PickRow("—", "None (top level)") { parentId = 0L; dialog = "" } }
                        items(options) { o -> PickRow(o.icon, o.name) { parentId = o.id; dialog = "" } }
                    }
                })
        }
        "delete" -> AlertDialog(onDismissRequest = { dialog = "" }, title = { Text("Delete category?") },
            text = { Text(if (count > 0) "This category has $count transactions. Move them into another category first (Merge)." else "This can't be undone.") },
            confirmButton = {
                if (count > 0) TextButton(onClick = { dialog = "merge" }) { Text("Merge into…") }
                else TextButton(onClick = { dialog = ""; vm.launch { vm.repo.deleteCategory(id); nav.popBackStack() } }) { Text("Delete", color = ExpenseRed) }
            },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancel") } })
        "merge" -> CategoryPickerDialog(vm, L, type, onPick = { target ->
            dialog = ""
            if (target.id != id) vm.launch { vm.repo.mergeCategory(id, target); vm.toast("Merged into ${target.name}"); nav.popBackStack() }
        }) { dialog = "" }
    }
}

// ---------------- Import ----------------

@Composable
fun ImportScreen(vm: MainViewModel, nav: NavController) {
    var replace by remember { mutableStateOf(false) }
    val existingWallets by vm.wallets.collectAsState()
    val inTotal = remember { mutableStateMapOf<String, Boolean>() }
    val rates = remember { mutableStateMapOf<String, String>() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.loadCsv(uri, uri.lastPathSegment ?: "file")
    }
    Scaffold(containerColor = Color.Black, topBar = { BackTopBar("Import CSV", nav) }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState())) {
            Text("In Money Lover: Account → Tools / Settings → Export to CSV. Then pick that file here. " +
                "Wallets and categories are created automatically from the file.", color = Muted)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { picker.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "*/*")) },
                modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.FileOpen, null); Spacer(Modifier.width(8.dp)); Text("Choose CSV file")
            }
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
            val p = vm.importPreview
            if (p != null) {
                Spacer(Modifier.height(16.dp))
                SectionCard {
                    Text(vm.importFileName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    Text("Columns: ${p.columns}", color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    val inc = p.rows.filter { it.type == TxType.INCOME }
                    val exp = p.rows.filter { it.type == TxType.EXPENSE }
                    LabeledValue("Transactions", p.rows.size.toString())
                    LabeledValue("Income rows", "${inc.size} · ${Fmt.money(inc.sumOf { it.amount })}", IncomeBlue)
                    LabeledValue("Expense rows", "${exp.size} · ${Fmt.money(exp.sumOf { it.amount })}", ExpenseRed)
                    if (p.rows.isNotEmpty()) LabeledValue("Dates",
                        Fmt.day(p.rows.minOf { it.date }.toEpochDay()) + " → " + Fmt.day(p.rows.maxOf { it.date }.toEpochDay()))
                    LabeledValue("Wallets", p.rows.map { it.wallet.ifBlank { "Imported" } }.distinct().size.toString())
                    LabeledValue("Categories", p.rows.map { it.category }.distinct().size.toString())
                    LabeledValue("Date format", p.usedOrder.label)
                    if (!p.typeFromSign) Text(
                        "⚠ The file has no negative amounts or type column, so income/expense was guessed from category names. " +
                            "After import, fix any category in Categories → change its type (its transactions follow).",
                        color = Color(0xFFE8C14A), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    if (p.errors.isNotEmpty()) {
                        Text("${p.errors.size} rows skipped:", color = ExpenseRed, modifier = Modifier.padding(top = 8.dp))
                        p.errors.take(5).forEach { Text(it, color = Muted, fontSize = 12.sp) }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Wallets in this file", fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text("Turn off 'In Total' for wallets Money Lover lists under 'Excluded from Total' " +
                    "(e.g. OT Bill, IBH Mugda Due Payment). Set the rate for foreign-currency wallets.",
                    color = Muted, fontSize = 13.sp)
                val walletRows = p.rows.groupBy { it.wallet.trim().ifBlank { "Imported" } }
                walletRows.forEach { (name, rs) ->
                    val key = name.lowercase()
                    val old = existingWallets.firstOrNull { it.name.trim().lowercase() == key }
                    val cur = rs.firstOrNull { it.currency.isNotBlank() }?.currency ?: old?.currency ?: vm.baseCurrency
                    val net = rs.sumOf { if (it.type == TxType.INCOME) it.amount else -it.amount }
                    val included = inTotal[key] ?: old?.excludeFromTotal?.not() ?: true
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).background(CardBg, MaterialTheme.shapes.medium).padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${rs.size} rows · net $cur ${Fmt.money(net)}", color = Muted, fontSize = 12.sp)
                            }
                            Text("In Total", fontSize = 12.sp, color = Muted)
                            Spacer(Modifier.width(6.dp))
                            Switch(included, { inTotal[key] = it })
                        }
                        if (cur != vm.baseCurrency) {
                            OutlinedTextField(
                                rates[key] ?: old?.rateToBase?.toString() ?: "1",
                                { rates[key] = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("1 $cur = ? ${vm.baseCurrency}") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Date format in file", color = Muted)
                Row {
                    DateOrder.entries.forEach { o ->
                        FilterChip(vm.importOrder == o, { vm.importOrder = o; vm.rebuildPreview() }, { Text(o.label, fontSize = 12.sp) },
                            modifier = Modifier.padding(end = 6.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { replace = false }) {
                    RadioButton(!replace, { replace = false }); Text("Add to existing data")
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { replace = true }) {
                    RadioButton(replace, { replace = true }); Text("Replace ALL existing data", color = if (replace) ExpenseRed else Color.White)
                }
                Spacer(Modifier.height(12.dp))
                Button(enabled = p.rows.isNotEmpty() && !vm.busy, modifier = Modifier.fillMaxWidth().height(50.dp),
                    onClick = {
                        val settings = p.rows.map { it.wallet.trim().ifBlank { "Imported" }.lowercase() }.distinct().associateWith { key ->
                            val old = existingWallets.firstOrNull { it.name.trim().lowercase() == key }
                            WalletSetting(
                                exclude = !(inTotal[key] ?: old?.excludeFromTotal?.not() ?: true),
                                rate = rates[key]?.toDoubleOrNull()?.takeIf { it > 0 } ?: old?.rateToBase ?: 1.0,
                            )
                        }
                        vm.doImport(replace, settings) { nav.popBackStack() }
                    }) {
                    Text("Import ${p.rows.size} transactions")
                }
                Spacer(Modifier.height(8.dp))
                Text("After importing, open My Wallets and set each wallet's current balance so it matches Money Lover. " +
                    "Set 'Exclude from Total' on wallets like OT Bill or IBH Mugda Due Payment.", color = Muted, fontSize = 13.sp)
            }
        }
    }
}

package com.progresspal.app.money.business

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.money.cards.CreditCards
import com.progresspal.app.money.ui.Fmt
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val ProfitBlue = Color(0xFF2F80ED)
private val LossRed = Color(0xFFE53935)
private val IncomeC = Color(0xFF42A5F5)
private val AdC = Color(0xFFEF5350)
private val OtherC = Color(0xFFFFA726)
private val Bg = Color(0xFF0B0B0D)
private val Card = Color(0xFF1A1B1F)
private val Mut = Color(0xFF9E9E9E)

private enum class Mode(val label: String) { MONTH("Month"), YEAR("Year"), ALL("All time") }

private fun tk(v: Double) = (if (v < 0) "−৳" else "৳") + Fmt.money(kotlin.math.abs(v))

/** Business profit & loss: Facebook ad costs from the credit card against income typed in by hand. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusinessScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { Business.init(ctx); CreditCards.init(ctx) }
    val d by Business.data.collectAsStateWithLifecycle()
    val card by CreditCards.data.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf(Mode.MONTH) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var year by remember { mutableIntStateOf(LocalDate.now().year) }
    var list by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<BizEntry?>(null) }
    var settings by remember { mutableStateOf(false) }

    val (from, to) = when (mode) {
        Mode.MONTH -> month.atDay(1) to month.atEndOfMonth()
        Mode.YEAR -> LocalDate.of(year, 1, 1) to LocalDate.of(year, 12, 31)
        Mode.ALL -> null to null
    }
    val title = when (mode) {
        Mode.MONTH -> month.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
        Mode.YEAR -> "$year"
        Mode.ALL -> "All time"
    }
    val p = Business.pnl(card, d, from, to)
    fun inside(x: LocalDate) = (from == null || !x.isBefore(from)) && (to == null || !x.isAfter(to))
    val ads = Business.adCosts(card, d).filter { inside(it.date) }
    val entries = d.entries.filter { inside(LocalDate.ofEpochDay(it.date)) }.sortedByDescending { it.date * 1000 + it.id }

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                title = { Text("Business P&L", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { TextButton(onClick = { settings = true }) { Text("⚙", fontSize = 18.sp) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
            )
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallFloatingActionButton(onClick = { editing = BizEntry(0, LocalDate.now().toEpochDay(), 0.0, income = false) }, containerColor = OtherC) {
                    Text("− Cost", Modifier.padding(horizontal = 12.dp), fontWeight = FontWeight.Bold, color = Color.Black)
                }
                ExtendedFloatingActionButton(
                    onClick = { editing = BizEntry(0, LocalDate.now().toEpochDay(), 0.0, income = true) },
                    containerColor = ProfitBlue, contentColor = Color.White,
                ) { Text("＋ Income", fontWeight = FontWeight.Bold) }
            }
        },
    ) { pv ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pv), contentPadding = PaddingValues(14.dp, 4.dp, 14.dp, 140.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Period
            item {
                Row(Modifier.fillMaxWidth().clip(CircleShape).background(Card).padding(4.dp)) {
                    Mode.entries.forEach { m ->
                        Text(
                            m.label, Modifier.weight(1f).clip(CircleShape).background(if (m == mode) ProfitBlue else Color.Transparent)
                                .clickable { mode = m }.padding(vertical = 8.dp),
                            textAlign = TextAlign.Center, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                        )
                    }
                }
            }
            // Hero
            item {
                val profit = p.net >= 0
                val accent = if (profit) ProfitBlue else LossRed
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(accent.copy(alpha = .22f), Card, Card)))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (mode != Mode.ALL) TextButton(onClick = { if (mode == Mode.MONTH) month = month.minusMonths(1) else year-- }) { Text("‹", fontSize = 24.sp, color = Color.White) }
                        Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, color = Color.White.copy(alpha = .85f), fontWeight = FontWeight.SemiBold)
                        if (mode != Mode.ALL) TextButton(onClick = { if (mode == Mode.MONTH) month = month.plusMonths(1) else year++ }) { Text("›", fontSize = 24.sp, color = Color.White) }
                    }
                    Text(if (profit) "NET PROFIT" else "NET LOSS", color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 2.sp)
                    Text(
                        (if (profit) "৳" else "−৳") + Fmt.money(kotlin.math.abs(p.net)),
                        color = accent, fontSize = 44.sp, fontWeight = FontWeight.Black, maxLines = 1,
                    )
                    Text(
                        listOfNotNull(
                            p.margin?.let { "Margin %.0f%%".format(it) },
                            p.roas?.let { "ROAS %.2f×".format(it) },
                        ).joinToString("  ·  ").ifEmpty { "Add income and card costs to see your result" },
                        color = Mut, fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    // Income vs cost bar
                    val total = (p.income + p.cost).coerceAtLeast(1.0)
                    Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape)) {
                        if (p.income > 0) Box(Modifier.weight((p.income / total).toFloat()).fillMaxHeight().background(IncomeC))
                        if (p.ads > 0) Box(Modifier.weight((p.ads / total).toFloat()).fillMaxHeight().background(AdC))
                        if (p.other > 0) Box(Modifier.weight((p.other / total).toFloat()).fillMaxHeight().background(OtherC))
                        if (p.income + p.cost <= 0) Box(Modifier.weight(1f).fillMaxHeight().background(Color.White.copy(alpha = .1f)))
                    }
                }
            }
            // Tiles
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tile("Income", tk(p.income), IncomeC, Modifier.weight(1f))
                    Tile("Facebook ads", tk(p.ads), AdC, Modifier.weight(1f))
                    Tile("Other costs", tk(p.other), OtherC, Modifier.weight(1f))
                }
            }
            // Monthly trend
            item {
                val end = if (mode == Mode.MONTH) month else if (mode == Mode.YEAR) YearMonth.of(year, 12) else YearMonth.now()
                val months = (5 downTo 0).map { end.minusMonths(it.toLong()) }
                val rows = months.map { m -> Business.pnl(card, d, m.atDay(1), m.atEndOfMonth()) }
                TrendChart(months, rows)
            }
            // Lists
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Income · ${entries.count { it.income }}", "Facebook · ${ads.size}", "Other · ${entries.count { !it.income }}").forEachIndexed { i, t ->
                        Text(
                            t, Modifier.clip(CircleShape).background(if (list == i) Color.White else Card).clickable { list = i }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            color = if (list == i) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            when (list) {
                1 -> {
                    if (ads.isEmpty()) item {
                        Empty(
                            if (card.txns.isEmpty()) "No credit card data yet. Connect Gmail or upload a statement in Money → Cards → Credit Card."
                            else "No Facebook charges found in this period. ⚙ lets you change the words used to find them (now: ${d.keywords.joinToString()})."
                        )
                    }
                    items(ads, key = { it.txn.id }) { a ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).clickable { Business.toggle(a.txn.id) }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(!a.excluded, { Business.toggle(a.txn.id) })
                            Column(Modifier.weight(1f)) {
                                Text(a.txn.description, color = if (a.excluded) Mut else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                                Text(
                                    a.date.format(DateTimeFormatter.ofPattern("d MMM yyyy")) +
                                        (if (a.txn.currency != "BDT") " · ${a.txn.currency} ${Fmt.money(a.txn.amount)}" else "") +
                                        if (a.txn.source == "statement") " · statement" else " · alert (est.)",
                                    color = Mut, fontSize = 11.sp,
                                )
                            }
                            Text(tk(a.bdt), color = if (a.excluded) Mut else if (a.bdt < 0) IncomeC else AdC, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                else -> {
                    val inc = list == 0
                    val l = entries.filter { it.income == inc }
                    if (l.isEmpty()) item { Empty(if (inc) "No income in this period. Tap ＋ Income to add sales or payments received." else "No other costs. Tap − Cost for costs not on the card (delivery, packaging, salaries…).") }
                    items(l, key = { it.id }) { e ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).clickable { editing = e }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(if (inc) IncomeC else OtherC))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.note.ifBlank { if (inc) "Income" else "Cost" }, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(LocalDate.ofEpochDay(e.date).format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")), color = Mut, fontSize = 11.sp)
                            }
                            Text(tk(e.amount), color = if (inc) IncomeC else OtherC, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            item {
                Text(
                    "Business P&L is kept separately: entries here never change Money Management's wallets, balances or reports.",
                    color = Mut, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }
    }

    editing?.let { e -> EntryDialog(e) { editing = null } }
    if (settings) KeywordDialog(d.keywords) { settings = false }
}

@Composable
private fun Tile(label: String, value: String, c: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Card).padding(12.dp)) {
        Box(Modifier.width(22.dp).height(4.dp).clip(CircleShape).background(c))
        Spacer(Modifier.height(8.dp))
        Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, color = Mut, fontSize = 11.sp)
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).padding(18.dp), color = Mut, fontSize = 13.sp, textAlign = TextAlign.Center)
}

/** Last six months: income (blue) beside costs (red, with other costs in orange on top); tap for numbers. */
@Composable
private fun TrendChart(months: List<YearMonth>, rows: List<PnL>) {
    val measurer = rememberTextMeasurer()
    var sel by remember(months) { mutableIntStateOf(months.lastIndex) }
    val max = rows.maxOf { maxOf(it.income, it.cost) }.coerceAtLeast(1.0).toFloat() * 1.1f
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(14.dp)) {
        Text("📊 Last 6 months", color = Color.White, fontWeight = FontWeight.Bold)
        val r = rows[sel]
        Text(
            months[sel].format(DateTimeFormatter.ofPattern("MMMM yyyy")) + " · income ${tk(r.income)} · cost ${tk(r.cost)}",
            color = Mut, fontSize = 11.sp,
        )
        Text(
            (if (r.net >= 0) "Profit " else "Loss ") + tk(kotlin.math.abs(r.net)),
            color = if (r.net >= 0) ProfitBlue else LossRed, fontWeight = FontWeight.Bold, fontSize = 15.sp,
        )
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier.fillMaxWidth().height(170.dp).pointerInput(months) {
                detectTapGestures { o -> sel = (o.x / (size.width / months.size)).toInt().coerceIn(0, months.lastIndex) }
            },
        ) {
            val bottom = size.height - 18.dp.toPx()
            val slot = size.width / months.size
            val bw = slot * .28f
            rows.forEachIndexed { i, p ->
                val x0 = slot * i + slot * .14f
                if (i == sel) drawRoundRect(Color.White.copy(alpha = .06f), Offset(slot * i, 0f), Size(slot, bottom), CornerRadius(10f, 10f))
                val hi = bottom * (p.income.toFloat() / max)
                drawRoundRect(IncomeC, Offset(x0, bottom - hi), Size(bw, hi), CornerRadius(6f, 6f))
                val ha = bottom * (p.ads.toFloat() / max); val ho = bottom * (p.other.toFloat() / max)
                drawRoundRect(AdC, Offset(x0 + bw + 4f, bottom - ha), Size(bw, ha), CornerRadius(6f, 6f))
                if (ho > 0) drawRoundRect(OtherC, Offset(x0 + bw + 4f, bottom - ha - ho), Size(bw, ho), CornerRadius(6f, 6f))
                val net = (p.net).toFloat()
                if (p.income > 0 || p.cost > 0) drawCircle(if (net >= 0) ProfitBlue else LossRed, 4.dp.toPx(), Offset(slot * i + slot / 2, 8.dp.toPx()))
                val lab = measurer.measure(months[i].format(DateTimeFormatter.ofPattern("MMM")), TextStyle(fontSize = 10.sp, color = Mut))
                drawText(lab, topLeft = Offset(slot * i + slot / 2 - lab.size.width / 2, bottom + 4.dp.toPx()))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("Income" to IncomeC, "Facebook ads" to AdC, "Other costs" to OtherC).forEach { (t, c) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(4.dp))
                    Text(t, color = Mut, fontSize = 11.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryDialog(e: BizEntry, onDone: () -> Unit) {
    var income by remember { mutableStateOf(e.income) }
    var amount by remember { mutableStateOf(if (e.amount > 0) Fmt.money(e.amount).replace(",", "") else "") }
    var note by remember { mutableStateOf(e.note) }
    var date by remember { mutableLongStateOf(e.date) }
    var pick by remember { mutableStateOf(false) }
    val value = amount.replace(",", "").let { s ->
        s.toDoubleOrNull() ?: com.progresspal.app.money.ui.Calc.eval(s.replace("*", "×").replace("/", "÷").replace("-", "−"))
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (e.id == 0L) (if (income) "Add income" else "Add cost") else "Edit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().clip(CircleShape).background(Card).padding(3.dp)) {
                    listOf(true to "Income", false to "Other cost").forEach { (v, t) ->
                        Text(
                            t, Modifier.weight(1f).clip(CircleShape).background(if (income == v) (if (v) ProfitBlue else OtherC) else Color.Transparent)
                                .clickable { income = v }.padding(vertical = 7.dp),
                            textAlign = TextAlign.Center, color = Color.White, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                OutlinedTextField(
                    amount, { amount = it.filter { c -> c.isDigit() || c in ".+-*/" } }, label = { Text("Amount (৳) — you can type 1200+850") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = { if (value != null && amount.any { it in "+-*/" }) Text("= ৳" + Fmt.money(value)) },
                )
                OutlinedTextField(note, { note = it }, label = { Text(if (income) "From / for (e.g. Order #12, bKash)" else "What for") }, singleLine = true)
                TextButton(onClick = { pick = true }) { Text("📅 " + LocalDate.ofEpochDay(date).format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy"))) }
            }
        },
        confirmButton = {
            TextButton(enabled = (value ?: 0.0) > 0, onClick = {
                Business.save(e.copy(amount = value ?: 0.0, note = note.trim(), date = date, income = income)); onDone()
            }) { Text("Save", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (e.id != 0L) TextButton(onClick = { Business.delete(e.id); onDone() }) { Text("Delete", color = LossRed) }
                TextButton(onClick = onDone) { Text("Cancel") }
            }
        },
    )
    if (pick) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { pick = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { date = Math.floorDiv(it, 86_400_000L) }; pick = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pick = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

@Composable
private fun KeywordDialog(current: List<String>, onDone: () -> Unit) {
    var text by remember { mutableStateOf(current.joinToString(", ")) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Facebook cost words") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("A credit card line counts as a Facebook ad cost when its description contains any of these words (comma separated). Tap a charge in the list to leave it out.", fontSize = 13.sp, color = Mut)
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(onClick = { Business.setKeywords(text.split(',')); onDone() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

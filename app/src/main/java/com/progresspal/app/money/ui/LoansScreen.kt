package com.progresspal.app.money.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.progresspal.app.money.cards.CreditCards
import com.progresspal.app.money.data.CatGroup
import com.progresspal.app.money.data.Category
import com.progresspal.app.money.data.TxType
import com.progresspal.app.money.data.Txn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

// ───────────── Manual loans: kept apart, never touch wallets, transactions or reports ─────────────

@Serializable
data class ManualLoan(
    val id: String = UUID.randomUUID().toString(),
    /** true = money given to someone (to get back); false = loan taken. */
    val given: Boolean,
    val person: String,
    val amount: Double,
    /** LocalDate.toEpochDay() */
    val date: Long,
    val note: String = "",
    /** How much of it has been paid back so far. */
    val repaid: Double = 0.0,
)

object LoanBook {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var file: File? = null
    private val _data = MutableStateFlow<List<ManualLoan>>(emptyList())
    val data: StateFlow<List<ManualLoan>> = _data

    fun init(c: Context) {
        if (file != null) return
        val f = File(c.applicationContext.filesDir, "manual_loans.json")
        file = f
        if (f.exists()) runCatching { _data.value = json.decodeFromString<List<ManualLoan>>(f.readText()) }
    }

    private fun save(l: List<ManualLoan>) { _data.value = l; runCatching { file?.writeText(json.encodeToString(l)) } }
    fun put(m: ManualLoan) = save(if (_data.value.any { it.id == m.id }) _data.value.map { if (it.id == m.id) m else it } else _data.value + m)
    fun delete(id: String) = save(_data.value.filterNot { it.id == id })
}

// ───────────── Reading loans from Money Management transactions ─────────────

/** One loan (from a transaction or a manual entry) and money paid back against it. */
private class LoanItem(val person: String, val amount: Double, val date: Long, val txnId: Long? = null, val manual: ManualLoan? = null)
private class Payback(val person: String, val amount: Double, val date: Long)

private val FROM = Regex("""(?i)(?:loan\s*)?(?:taken\s*)?from\s+(.+)""")
private val TO = Regex("""(?i)(?:loan\s*)?(?:given\s*)?to\s+(.+)""")
private val REPAID = Regex("""(?i)(?:repaid|repayment|paid|return(?:ed)?|collected|collection)\s*(?:to|from)?\s+(.+)""")

/** Credit-card loans are counted from the card itself, so the small "loan from MTB / credit card" entries are left out. */
private fun isCardLoan(t: Txn, c: Category?): Boolean {
    val s = (t.note + " " + (c?.name ?: "")).lowercase()
    return listOf("mtb", "credit card", "card loan", "ক্রেডিট কার্ড").any { s.contains(it) }
}

private fun personOf(t: Txn, c: Category?, rx: Regex): String {
    val n = t.note.trim()
    rx.find(n)?.groupValues?.get(1)?.trim()?.trimEnd('.', ',')?.takeIf { it.isNotBlank() }?.let { return it }
    return n.ifBlank { "Unknown" }
}

private fun loanCat(c: Category?) = c?.groupKind == CatGroup.DEBT_LOAN
private fun cname(c: Category?) = (c?.name ?: "").lowercase()

/** Borrowed: Debt (income). */
private fun isTaken(t: Txn, c: Category?) = t.type == TxType.INCOME &&
    ((loanCat(c) && !cname(c).contains("collect")) || cname(c).contains("loan taken") || t.note.lowercase().contains("loan taken"))
/** Paid back what was borrowed: Repayment (expense). */
private fun isRepaid(t: Txn, c: Category?) = t.type == TxType.EXPENSE && loanCat(c) && cname(c).contains("repay")
/** Lent: Loan (expense). */
private fun isGiven(t: Txn, c: Category?) = t.type == TxType.EXPENSE &&
    ((loanCat(c) && !cname(c).contains("repay")) || cname(c).contains("loan given") || t.note.lowercase().contains("loan given"))
/** Got back what was lent: Debt Collection (income). */
private fun isCollected(t: Txn, c: Category?) = t.type == TxType.INCOME && loanCat(c) && cname(c).contains("collect")

private enum class LPeriod(val label: String) { WEEK("Weekly"), MONTH("Monthly"), YEAR("Yearly"), LIFE("Lifetime") }

private val df = DateTimeFormatter.ofPattern("d MMM yyyy")

/** Loans tab (beside Cards): loans taken (with the credit card) and money to get back. Manual entries never change transactions. */
@Composable
fun LoansScreen(vm: MainViewModel, nav: NavController) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { LoanBook.init(ctx) }
    val txns by vm.txns.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val card by CreditCards.data.collectAsStateWithLifecycle()
    val manual by LoanBook.data.collectAsStateWithLifecycle()
    val catMap = remember(cats) { cats.associateBy { it.id } }

    fun build(given: Boolean): Pair<List<LoanItem>, List<Payback>> {
        val loans = txns.filter { val c = catMap[it.categoryId]; (if (given) isGiven(it, c) else isTaken(it, c)) && !isCardLoan(it, c) }
            .map { LoanItem(personOf(it, catMap[it.categoryId], if (given) TO else FROM), it.amount, it.date, txnId = it.id) } +
            manual.filter { it.given == given }.map { LoanItem(it.person.trim().ifBlank { "Unknown" }, it.amount, it.date, manual = it) }
        val backs = txns.filter { val c = catMap[it.categoryId]; (if (given) isCollected(it, c) else isRepaid(it, c)) && !isCardLoan(it, c) }
            .map { Payback(personOf(it, catMap[it.categoryId], REPAID), it.amount, it.date) } +
            manual.filter { it.given == given && it.repaid > 0 }.map { Payback(it.person.trim().ifBlank { "Unknown" }, it.repaid, it.date) }
        return loans to backs
    }
    val taken = remember(txns, catMap, manual) { build(false) }
    val given = remember(txns, catMap, manual) { build(true) }

    fun outstanding(p: Pair<List<LoanItem>, List<Payback>>): Double = p.first.groupBy { it.person.lowercase() }.entries.sumOf { (k, l) ->
        (l.sumOf { it.amount } - p.second.filter { b -> b.person.lowercase() == k || b.person.lowercase().contains(k) }.sumOf { it.amount }).coerceAtLeast(0.0)
    }
    val cardLoan = CreditCards.usedLimit(card) ?: 0.0
    val owe = cardLoan + outstanding(taken)
    val getBack = outstanding(given)

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<ManualLoan?>(null) }

    Column(Modifier.fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Headline("🏦 Loans", "Total loan", owe, listOf(Color(0xFFB71C1C), Color(0xFF4A148C)), tab == 0, Modifier.weight(1f)) { tab = 0 }
            Headline("🤝 To get back", "Money to get back", getBack, listOf(Color(0xFF00695C), Color(0xFF1B5E20)), tab == 1, Modifier.weight(1f)) { tab = 1 }
        }
        if (tab == 0) {
            Text("Credit card ৳${Fmt.money(cardLoan)} · People ৳${Fmt.money(owe - cardLoan)}", color = Muted, fontSize = 12.sp)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFF263238), Color(0xFF0D47A1))))
                    .clickable { nav.navigate("card") }.padding(16.dp),
            ) {
                Text("💳 ${card.bankName} Credit Card loan", fontWeight = FontWeight.SemiBold)
                Text("Total spent from the card so far (limit in use, incl. EMI)", color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
                Text(CreditCards.usedLimit(card)?.let { "৳" + Fmt.money(it) } ?: "— (set the card limit in the card page)", fontSize = 24.sp, fontWeight = FontWeight.Black)
            }
            PeopleSection(
                "👥 Loans taken from people", taken, false, listOf(LPeriod.MONTH, LPeriod.YEAR, LPeriod.LIFE),
                "Taken", "repaid", Color(0xFFFF6E6E), nav, { editing = it },
                "Add a transaction in the \"Debt\" category with a note like \"Loan taken from Rahim\", or tap ＋ Add manually.",
            )
        } else {
            PeopleSection(
                "🤝 Money to get back (loan given to people)", given, true, LPeriod.entries,
                "Given", "got back", Color(0xFF4CAF50), nav, { editing = it },
                "Add a transaction in the \"Loan\" category with a note like \"Loan given to Karim\", or tap ＋ Add manually.",
            )
        }
        Button(
            onClick = { editing = ManualLoan(given = tab == 1, person = "", amount = 0.0, date = LocalDate.now().toEpochDay()) },
            modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2C2C2E)),
        ) { Text(if (tab == 0) "＋ Add a loan taken (manual)" else "＋ Add money to get back (manual)") }
        Text("Manual entries are only for this list — they don't change wallets, transactions or reports.", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(80.dp))
    }
    editing?.let { m -> ManualDialog(m) { editing = null } }
}

@Composable
private fun Headline(title: String, sub: String, v: Double, colors: List<Color>, sel: Boolean, mod: Modifier, onClick: () -> Unit) {
    Column(
        mod.clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(colors.map { if (sel) it else it.copy(alpha = .35f) }))
            .clickable(onClick = onClick).padding(14.dp),
    ) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(sub, color = Color.White.copy(alpha = .75f), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        Text("৳" + Fmt.money(v), fontSize = 24.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

@Composable
private fun PeopleSection(
    title: String, data: Pair<List<LoanItem>, List<Payback>>, given: Boolean, periods: List<LPeriod>,
    verb: String, backVerb: String, accent: Color, nav: NavController, onEdit: (ManualLoan) -> Unit, empty: String,
) {
    val today = LocalDate.now()
    var pName by rememberSaveable(given) { mutableStateOf(LPeriod.LIFE.name) }
    val period = LPeriod.valueOf(pName)
    var off by rememberSaveable(given) { mutableIntStateOf(0) }
    val (from, to, label) = when (period) {
        LPeriod.WEEK -> today.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY)).plusWeeks(off.toLong())
            .let { s -> Triple(s, s.plusDays(6), "${s.format(DateTimeFormatter.ofPattern("d MMM"))} – ${s.plusDays(6).format(df)}") }
        LPeriod.MONTH -> today.withDayOfMonth(1).plusMonths(off.toLong()).let { s -> Triple(s, s.plusMonths(1).minusDays(1), s.format(DateTimeFormatter.ofPattern("MMMM yyyy"))) }
        LPeriod.YEAR -> LocalDate.of(today.year + off, 1, 1).let { s -> Triple(s, s.plusYears(1).minusDays(1), "${s.year}") }
        LPeriod.LIFE -> Triple(LocalDate.of(1970, 1, 1), LocalDate.of(9999, 1, 1), "All time")
    }
    val a = from.toEpochDay(); val b = to.toEpochDay()
    val loans = data.first.filter { it.date in a..b }
    val backs = data.second.filter { it.date in a..b }
    val life = period == LPeriod.LIFE
    val people = loans.groupBy { it.person.lowercase() }.map { (k, l) ->
        val back = backs.filter { it.person.lowercase() == k || it.person.lowercase().contains(k) }.sumOf { it.amount }
        Triple(l.first().person, l.sortedByDescending { it.date }, back)
    }.sortedByDescending { (_, l, back) -> l.sumOf { it.amount } - back }
    var open by remember { mutableStateOf<String?>(null) }

    Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        periods.forEach { p ->
            val sel = p == period
            Text(
                p.label, Modifier.clip(RoundedCornerShape(50)).background(if (sel) accent else Color(0xFF2C2C2E))
                    .clickable { pName = p.name; off = 0 }.padding(horizontal = 14.dp, vertical = 7.dp),
                color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
    if (!life) Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { off-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Earlier") }
        Text(label, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
        IconButton(onClick = { if (off < 0) off++ }, enabled = off < 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Later") }
    }
    val tot = loans.sumOf { it.amount }; val back = backs.sumOf { it.amount }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat("$verb${if (life) "" else " in period"}", tot, accent, Modifier.weight(1f))
        Stat(backVerb.replaceFirstChar { it.uppercase() }, back, Color(0xFF64B5F6), Modifier.weight(1f))
        if (life) Stat("Outstanding", (tot - back).coerceAtLeast(0.0), Color(0xFFFFB300), Modifier.weight(1f))
        else Stat("Count", loans.size.toDouble(), Color(0xFFB39DDB), Modifier.weight(1f), plain = true)
    }
    if (people.isEmpty()) Text(if (life) empty else "Nothing in this period.", color = Muted, fontSize = 13.sp)
    people.forEach { (person, list, bk) ->
        val isOpen = open == person
        val sum = list.sumOf { it.amount }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C1C1E))
                .clickable { open = if (isOpen) null else person }.padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(person, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(
                        "$verb ৳${Fmt.money(sum)}" + (if (bk > 0) " · $backVerb ৳${Fmt.money(bk)}" else "") +
                            " · since ${LocalDate.ofEpochDay(list.minOf { it.date }).format(df)}",
                        color = Muted, fontSize = 12.sp,
                    )
                }
                val v = if (life) (sum - bk).coerceAtLeast(0.0) else sum
                Text("৳" + Fmt.money(v), fontWeight = FontWeight.Black, fontSize = 18.sp, color = accent)
            }
            if (isOpen) list.forEach { e ->
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).clickable {
                        if (e.manual != null) onEdit(e.manual) else e.txnId?.let { nav.navigate("txn/$it") }
                    },
                ) {
                    Text(
                        LocalDate.ofEpochDay(e.date).format(df) + (if (e.manual != null) " · manual" else "") +
                            (e.manual?.note?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                        Modifier.weight(1f), fontSize = 13.sp, color = Color.White.copy(alpha = .85f),
                    )
                    Text("৳" + Fmt.money(e.amount), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, v: Double, c: Color, mod: Modifier, plain: Boolean = false) {
    Column(mod.clip(RoundedCornerShape(12.dp)).background(c.copy(alpha = .16f)).padding(10.dp)) {
        Text(label, fontSize = 11.sp, color = Muted, maxLines = 1)
        Text((if (plain) "" else "৳") + Fmt.money(v), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c, maxLines = 1)
    }
}

@Composable
private fun ManualDialog(m: ManualLoan, onDismiss: () -> Unit) {
    val isNew = LoanBook.data.value.none { it.id == m.id }
    var person by remember { mutableStateOf(m.person) }
    var amount by remember { mutableStateOf(if (m.amount > 0) Fmt.money(m.amount).replace(",", "") else "") }
    var repaid by remember { mutableStateOf(if (m.repaid > 0) Fmt.money(m.repaid).replace(",", "") else "") }
    var date by remember { mutableStateOf(LocalDate.ofEpochDay(m.date).toString()) }
    var note by remember { mutableStateOf(m.note) }
    val d = runCatching { LocalDate.parse(date.trim()) }.getOrNull()
    val amt = amount.trim().toDoubleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1C1C1E),
        title = { Text(if (m.given) "Money to get back" else "Loan taken") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(person, { person = it }, label = { Text(if (m.given) "Given to (name)" else "Taken from (name)") }, singleLine = true)
                OutlinedTextField(amount, { amount = it }, label = { Text("Amount ৳") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(date, { date = it }, label = { Text("Date (yyyy-mm-dd)") }, singleLine = true, isError = d == null)
                OutlinedTextField(repaid, { repaid = it }, label = { Text(if (m.given) "Got back so far ৳" else "Repaid so far ৳") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(note, { note = it }, label = { Text("Note") })
            }
        },
        confirmButton = {
            TextButton(enabled = person.isNotBlank() && amt != null && amt > 0 && d != null, onClick = {
                LoanBook.put(m.copy(person = person.trim(), amount = amt!!, date = d!!.toEpochDay(), note = note.trim(), repaid = repaid.trim().toDoubleOrNull() ?: 0.0))
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = { LoanBook.delete(m.id); onDismiss() }) { Text("Delete", color = Color(0xFFFF6E6E)) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

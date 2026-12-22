package com.progresspal.app.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.progresspal.app.money.cards.CreditCards
import com.progresspal.app.money.data.CatGroup
import com.progresspal.app.money.data.Category
import com.progresspal.app.money.data.TxType
import com.progresspal.app.money.data.Txn
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** One loan taken from a person (a Debt transaction in Money Management). */
private class LoanEntry(val txn: Txn, val person: String)
private class PersonLoan(val person: String, val taken: List<LoanEntry>, val repaid: Double) {
    val total = taken.sumOf { it.txn.amount }
    val outstanding = (total - repaid).coerceAtLeast(0.0)
}

private val FROM = Regex("""(?i)(?:loan\s*)?(?:taken\s*)?from\s+(.+)""")
private val TO = Regex("""(?i)(?:repaid|repayment|paid|return(?:ed)?)\s*(?:to)?\s+(.+)""")

/** Credit-card loans are counted from the card itself, so the small "loan from MTB / credit card" entries are left out. */
private fun isCardLoan(t: Txn, c: Category?): Boolean {
    val s = (t.note + " " + (c?.name ?: "")).lowercase()
    return listOf("mtb", "credit card", "card loan", "ক্রেডিট কার্ড").any { s.contains(it) }
}

private fun personOf(t: Txn, c: Category?, rx: Regex): String {
    val n = t.note.trim()
    rx.find(n)?.groupValues?.get(1)?.trim()?.trimEnd('.', ',')?.takeIf { it.isNotBlank() }?.let { return it }
    rx.find(c?.name ?: "")?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
    return n.ifBlank { "Unknown" }
}

private fun isLoanTaken(t: Txn, c: Category?): Boolean {
    val name = (c?.name ?: "").lowercase(); val note = t.note.lowercase()
    if (t.type != TxType.INCOME) return false
    if (c?.groupKind == CatGroup.DEBT_LOAN) return !name.contains("collect")
    return name.contains("loan taken") || name.contains("loan from") || note.contains("loan taken") || note.startsWith("loan from")
}

private fun isRepayment(t: Txn, c: Category?): Boolean {
    val name = (c?.name ?: "").lowercase()
    return t.type == TxType.EXPENSE && (name.contains("repay") || (c?.groupKind == CatGroup.DEBT_LOAN && name.contains("repay")))
}

/** Loans tab (beside Cards): total loan in the headline, the credit card loan and loans taken from people. */
@Composable
fun LoansScreen(vm: MainViewModel, nav: NavController) {
    val txns by vm.txns.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val card by CreditCards.data.collectAsStateWithLifecycle()
    val catMap = remember(cats) { cats.associateBy { it.id } }

    val people = remember(txns, catMap) {
        val taken = txns.filter { isLoanTaken(it, catMap[it.categoryId]) && !isCardLoan(it, catMap[it.categoryId]) }
            .map { LoanEntry(it, personOf(it, catMap[it.categoryId], FROM)) }
        val repaid = txns.filter { isRepayment(it, catMap[it.categoryId]) && !isCardLoan(it, catMap[it.categoryId]) }
        taken.groupBy { it.person.lowercase() }.map { (key, l) ->
            val rep = repaid.filter { r -> r.note.lowercase().contains(key) || personOf(r, catMap[r.categoryId], TO).lowercase() == key }.sumOf { it.amount }
            PersonLoan(l.first().person, l.sortedByDescending { it.txn.date }, rep)
        }.sortedByDescending { it.outstanding }
    }
    val cardLoan = CreditCards.usedLimit(card) ?: 0.0
    val peopleTotal = people.sumOf { it.outstanding }
    val total = cardLoan + peopleTotal
    var open by remember { mutableStateOf<String?>(null) }
    val df = DateTimeFormatter.ofPattern("d MMM yyyy")

    Column(Modifier.fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Headline: everything owed.
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFB71C1C), Color(0xFF4A148C)))).padding(18.dp),
        ) {
            Text("🏦 Loans", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Total loan", color = Color.White.copy(alpha = .75f), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Text("৳" + Fmt.money(total), fontSize = 34.sp, fontWeight = FontWeight.Black)
            Text("Credit card ৳${Fmt.money(cardLoan)} · People ৳${Fmt.money(peopleTotal)}", color = Color.White.copy(alpha = .8f), fontSize = 12.sp)
        }

        // Credit card loan (whole limit in use).
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFF263238), Color(0xFF0D47A1))))
                .clickable { nav.navigate("card") }.padding(16.dp),
        ) {
            Text("💳 ${card.bankName} Credit Card loan", fontWeight = FontWeight.SemiBold)
            Text("Total spent from the card so far (limit in use, incl. EMI)", color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
            Text(CreditCards.usedLimit(card)?.let { "৳" + Fmt.money(it) } ?: "— (set the card limit in the card page)", fontSize = 24.sp, fontWeight = FontWeight.Black)
        }

        Text("👥 Loans taken from people", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        if (people.isEmpty()) Text(
            "No loans yet. Add a transaction in the \"Debt\" category (Debt / Loan group) with a note like \"Loan taken from Rahim\" — it will show here.",
            color = Muted, fontSize = 13.sp,
        )
        people.forEach { p ->
            val isOpen = open == p.person
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C1C1E))
                    .clickable { open = if (isOpen) null else p.person }.padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.person, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(
                            "Taken ৳${Fmt.money(p.total)}" + (if (p.repaid > 0) " · repaid ৳${Fmt.money(p.repaid)}" else "") +
                                " · since ${LocalDate.ofEpochDay(p.taken.minOf { it.txn.date }).format(df)}",
                            color = Muted, fontSize = 12.sp,
                        )
                    }
                    Text("৳" + Fmt.money(p.outstanding), fontWeight = FontWeight.Black, fontSize = 18.sp, color = if (p.outstanding > 0) Color(0xFFFF6E6E) else Color(0xFF4CAF50))
                }
                if (isOpen) p.taken.forEach { e ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp).clickable { nav.navigate("txn/${e.txn.id}") }) {
                        Text(LocalDate.ofEpochDay(e.txn.date).format(df), Modifier.weight(1f), fontSize = 13.sp, color = Color.White.copy(alpha = .85f))
                        Text("৳" + Fmt.money(e.txn.amount), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Spacer(Modifier.height(80.dp))
    }
}

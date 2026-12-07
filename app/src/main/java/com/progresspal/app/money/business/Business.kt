package com.progresspal.app.money.business

import android.content.Context
import com.progresspal.app.money.cards.CardData
import com.progresspal.app.money.cards.CardTxn
import com.progresspal.app.money.cards.CreditCards
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import kotlin.math.abs

/** Business income or an extra (non-card) cost, typed in by hand. */
@Serializable
data class BizEntry(
    val id: Long,
    /** LocalDate.toEpochDay() */
    val date: Long,
    val amount: Double,
    val note: String = "",
    /** true = income, false = cost */
    val income: Boolean = true,
)

@Serializable
data class BizData(
    val entries: List<BizEntry> = emptyList(),
    /** Words that mark a credit card line as a Facebook ad cost. */
    val keywords: List<String> = listOf("facebk", "facebook", "meta ads", "meta platforms", "fb ads", "fbads"),
    /** Card lines the user has switched off (not business). */
    val excluded: List<String> = emptyList(),
)

/** One Facebook ad charge (or refund) found on the credit card. */
data class AdCost(val txn: CardTxn, val date: LocalDate, val bdt: Double, val excluded: Boolean)

data class PnL(val income: Double, val ads: Double, val other: Double) {
    val cost get() = ads + other
    val net get() = income - cost
    /** Income per taka of ad spend. */
    val roas get() = if (ads > 0) income / ads else null
    val margin get() = if (income > 0) net / income * 100 else null
}

/**
 * Business profit & loss: Facebook ad costs read from the credit card, income (and other costs) typed
 * in by hand. Kept in its own file — nothing here changes Money Management's wallets or reports.
 */
object Business {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var file: File
    private val _data = MutableStateFlow(BizData())
    val data: StateFlow<BizData> = _data

    fun init(context: Context) {
        if (::file.isInitialized) return
        file = File(context.applicationContext.filesDir, "business_pnl.json")
        if (file.exists()) runCatching { _data.value = json.decodeFromString<BizData>(file.readText()) }
    }

    @Synchronized
    private fun update(f: (BizData) -> BizData) {
        val next = f(_data.value); _data.value = next
        if (::file.isInitialized) runCatching { file.writeText(json.encodeToString(next)) }
    }

    fun save(e: BizEntry) = update { d ->
        val id = if (e.id == 0L) (d.entries.maxOfOrNull { it.id } ?: 0) + 1 else e.id
        d.copy(entries = d.entries.filterNot { it.id == id } + e.copy(id = id))
    }
    fun delete(id: Long) = update { d -> d.copy(entries = d.entries.filterNot { it.id == id }) }
    fun toggle(cardTxnId: String) = update { d -> d.copy(excluded = if (cardTxnId in d.excluded) d.excluded - cardTxnId else d.excluded + cardTxnId) }
    fun setKeywords(k: List<String>) = update { it.copy(keywords = k.map { w -> w.trim().lowercase() }.filter { w -> w.isNotEmpty() }.distinct()) }

    /**
     * Facebook charges on the card. A purchase can come twice — as an e-mail alert (estimated taka) and
     * later as a statement line (exact taka): the statement line is kept and the matching alert dropped.
     */
    fun adCosts(card: CardData, d: BizData = _data.value): List<AdCost> {
        val hits = card.txns.filter { t -> val s = t.description.lowercase(); d.keywords.any { it.isNotEmpty() && s.contains(it) } }
        val stmt = hits.filter { it.source == "statement" }
        val used = HashSet<String>()
        val kept = ArrayList<CardTxn>(stmt)
        hits.filter { it.source != "statement" }.sortedBy { it.at }.forEach { a ->
            val day = CreditCards.day(a.at)
            val twin = stmt.firstOrNull { s ->
                s.id !in used && s.credit == a.credit &&
                    abs(java.time.temporal.ChronoUnit.DAYS.between(day, CreditCards.day(s.at))) <= 5 &&
                    abs(s.bdt - a.bdt) <= maxOf(20.0, a.bdt * 0.08)
            }
            if (twin != null) used += twin.id else kept += a
        }
        return kept.map { t -> AdCost(t, CreditCards.day(t.at), if (t.credit) -t.bdt else t.bdt, t.id in d.excluded) }.sortedByDescending { it.txn.at }
    }

    fun pnl(card: CardData, d: BizData, from: LocalDate?, to: LocalDate?): PnL {
        fun inside(x: LocalDate) = (from == null || !x.isBefore(from)) && (to == null || !x.isAfter(to))
        val ads = adCosts(card, d).filter { !it.excluded && inside(it.date) }.sumOf { it.bdt }
        val e = d.entries.filter { inside(LocalDate.ofEpochDay(it.date)) }
        return PnL(e.filter { it.income }.sumOf { it.amount }, ads, e.filter { !it.income }.sumOf { it.amount })
    }
}

package com.progresspal.app.money.data

import java.time.LocalDate
import java.time.YearMonth

data class PeriodSummary(
    val opening: Double,
    val ending: Double,
    val income: Double,
    val expense: Double,
    val inflow: Double,
    val outflow: Double,
    val debt: Double,
    val loan: Double,
)

fun YearMonth.startDay() = atDay(1).toEpochDay()
fun YearMonth.endDay() = atEndOfMonth().toEpochDay()

/** In-memory view over all data, used for balances and reports. */
class Ledger(val wallets: List<Wallet>, val categories: List<Category>, val txns: List<Txn>) {
    val walletMap = wallets.associateBy { it.id }
    val catMap = categories.associateBy { it.id }
    private val sumByWallet: Map<Long, Double> =
        txns.groupBy { it.walletId }.mapValues { e -> e.value.sumOf { signed(it) } }

    fun signed(t: Txn) = if (t.type == TxType.INCOME) t.amount else -t.amount

    fun balance(w: Wallet) = w.initialBalance + (sumByWallet[w.id] ?: 0.0)

    fun scope(sel: Long?): Set<Long> =
        if (sel == null) wallets.filter { !it.excludeFromTotal }.map { it.id }.toSet() else setOf(sel)

    fun factor(walletId: Long, sel: Long?) = if (sel != null) 1.0 else (walletMap[walletId]?.rateToBase ?: 1.0)

    fun total(sel: Long?): Double {
        val ids = scope(sel)
        return wallets.filter { it.id in ids }.sumOf { balance(it) * factor(it.id, sel) }
    }

    fun isReport(t: Txn): Boolean {
        if (t.excludeFromReport) return false
        val c = catMap[t.categoryId] ?: return true
        if (c.groupKind != CatGroup.NORMAL || c.excludeFromReport) return false
        // a sub-category of an excluded parent is excluded too
        return catMap[c.parentId]?.excludeFromReport != true
    }

    fun months(): List<YearMonth> {
        val now = YearMonth.now()
        val min = txns.minOfOrNull { it.date }?.let { YearMonth.from(LocalDate.ofEpochDay(it)) } ?: now
        val start = if (min.isAfter(now)) now else min
        val maxTx = txns.maxOfOrNull { it.date }?.let { YearMonth.from(LocalDate.ofEpochDay(it)) } ?: now
        val end = if (maxTx.isAfter(now)) maxTx else now
        val out = ArrayList<YearMonth>()
        var m = start
        while (!m.isAfter(end)) { out += m; m = m.plusMonths(1) }
        return out
    }

    fun inPeriod(sel: Long?, ym: YearMonth): List<Txn> {
        val ids = scope(sel); val s = ym.startDay(); val e = ym.endDay()
        return txns.filter { it.walletId in ids && it.date in s..e }
    }

    fun summary(sel: Long?, ym: YearMonth): PeriodSummary {
        val ids = scope(sel); val s = ym.startDay(); val e = ym.endDay()
        var opening = wallets.filter { it.id in ids }.sumOf { it.initialBalance * factor(it.id, sel) }
        var income = 0.0; var expense = 0.0; var inflow = 0.0; var outflow = 0.0; var debt = 0.0; var loan = 0.0
        for (t in txns) {
            if (t.walletId !in ids) continue
            val f = factor(t.walletId, sel)
            val v = signed(t) * f
            if (t.date < s) opening += v
            else if (t.date <= e) {
                if (v >= 0) inflow += v else outflow -= v
                val g = catMap[t.categoryId]?.groupKind ?: CatGroup.NORMAL
                if (g == CatGroup.DEBT_LOAN) { if (t.type == TxType.INCOME) debt += t.amount * f else loan += t.amount * f }
                if (isReport(t)) { if (t.type == TxType.INCOME) income += t.amount * f else expense += t.amount * f }
            }
        }
        return PeriodSummary(opening, opening + inflow - outflow, income, expense, inflow, outflow, debt, loan)
    }

    /** Ids of [catId] and its sub-categories. */
    fun family(catId: Long): Set<Long> = setOf(catId) + categories.filter { it.parentId == catId }.map { it.id }

    fun reportSum(sel: Long?, ym: YearMonth, type: Int, catIds: Set<Long>? = null): Double {
        val ids = scope(sel); val s = ym.startDay(); val e = ym.endDay()
        var sum = 0.0
        for (t in txns) if (t.walletId in ids && t.date in s..e && t.type == type && isReport(t) &&
            (catIds == null || t.categoryId in catIds)) sum += t.amount * factor(t.walletId, sel)
        return sum
    }

    fun avgPrev3(sel: Long?, ym: YearMonth, type: Int, catIds: Set<Long>? = null): Double =
        (1..3).sumOf { reportSum(sel, ym.minusMonths(it.toLong()), type, catIds) } / 3.0

    /** Totals per top-level category (sub-categories rolled into parents), largest first. */
    fun categoryTotals(sel: Long?, ym: YearMonth, type: Int): List<Pair<Category, Double>> {
        val map = HashMap<Long, Double>()
        for (t in inPeriod(sel, ym)) {
            if (t.type != type || !isReport(t)) continue
            val c = catMap[t.categoryId] ?: continue
            val top = if (c.parentId != 0L && catMap.containsKey(c.parentId)) c.parentId else c.id
            map[top] = (map[top] ?: 0.0) + t.amount * factor(t.walletId, sel)
        }
        return map.mapNotNull { (id, v) -> catMap[id]?.let { it to v } }.sortedByDescending { it.second }
    }

    /** Cumulative per-day totals for a month (index 0 = day 1). */
    fun cumulative(sel: Long?, ym: YearMonth, type: Int): DoubleArray {
        val days = ym.lengthOfMonth()
        val arr = DoubleArray(days)
        val s = ym.startDay()
        for (t in inPeriod(sel, ym)) if (t.type == type && isReport(t)) {
            arr[(t.date - s).toInt()] += t.amount * factor(t.walletId, sel)
        }
        for (i in 1 until days) arr[i] += arr[i - 1]
        return arr
    }

    fun avgCumulative(sel: Long?, ym: YearMonth, type: Int): DoubleArray {
        val days = ym.lengthOfMonth()
        val out = DoubleArray(days)
        for (k in 1..3) {
            val c = cumulative(sel, ym.minusMonths(k.toLong()), type)
            for (i in 0 until days) out[i] += (if (i < c.size) c[i] else c.lastOrNull() ?: 0.0) / 3.0
        }
        return out
    }

    /** Weeks of a month split at Mondays: returns (label, firstDay, lastDay). */
    fun weeks(ym: YearMonth): List<Triple<String, Long, Long>> {
        val out = ArrayList<Triple<String, Long, Long>>()
        var d = ym.atDay(1)
        val end = ym.atEndOfMonth()
        while (!d.isAfter(end)) {
            var e = d
            while (e.dayOfWeek != java.time.DayOfWeek.SUNDAY && e.isBefore(end)) e = e.plusDays(1)
            val label = "%02d/%02d - %02d/%02d".format(d.dayOfMonth, d.monthValue, e.dayOfMonth, e.monthValue)
            out += Triple(label, d.toEpochDay(), e.toEpochDay())
            d = e.plusDays(1)
        }
        return out
    }
}

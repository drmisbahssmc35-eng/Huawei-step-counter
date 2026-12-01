package com.progresspal.app.money.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

data class CsvRow(
    val date: LocalDate,
    val amount: Double,
    val type: Int,
    val category: String,
    val wallet: String,
    val currency: String,
    val note: String,
    val exclude: Boolean,
)

enum class DateOrder(val label: String) { AUTO("Auto"), DMY("Day/Month/Year"), MDY("Month/Day/Year") }

data class ImportPreview(
    val rows: List<CsvRow>,
    val errors: List<String>,
    val columns: String,
    val typeFromSign: Boolean,
    val usedOrder: DateOrder,
)

object CsvIO {

    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte())
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte())
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        var s = String(bytes, Charsets.UTF_8)
        if (s.startsWith("﻿")) s = s.substring(1)
        return s
    }

    private fun detectDelimiter(text: String): Char {
        val line = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return ','
        val counts = listOf(';', ',', '\t', '|').associateWith { d ->
            var inQ = false; var n = 0
            for (ch in line) { if (ch == '"') inQ = !inQ else if (ch == d && !inQ) n++ }
            n
        }
        return counts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: ','
    }

    fun parse(text: String): List<List<String>> {
        val d = detectDelimiter(text)
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var inQ = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (inQ) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { cell.append('"'); i++ } else inQ = false
                } else cell.append(ch)
            } else when (ch) {
                '"' -> inQ = true
                d -> { row.add(cell.toString()); cell.setLength(0) }
                '\r' -> {}
                '\n' -> {
                    row.add(cell.toString()); cell.setLength(0)
                    if (row.any { it.isNotBlank() }) rows.add(row)
                    row = ArrayList()
                }
                else -> cell.append(ch)
            }
            i++
        }
        row.add(cell.toString())
        if (row.any { it.isNotBlank() }) rows.add(row)
        return rows
    }

    private fun norm(h: String) = h.trim().lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun findCol(headers: List<String>, vararg keys: String): Int {
        val exact = headers.indexOfFirst { it in keys }
        if (exact >= 0) return exact
        return headers.indexOfFirst { h -> keys.any { k -> k.length >= 4 && h.contains(k) } }
    }

    fun parseAmount(raw: String): Double? {
        val t = raw.trim().replace('−', '-')
        if (t.isEmpty()) return null
        val neg = t.startsWith("-") || t.endsWith("-") || (t.startsWith("(") && t.endsWith(")"))
        var s = t.filter { it.isDigit() || it == '.' || it == ',' }
        if (s.isEmpty()) return null
        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')
        s = when {
            lastDot >= 0 && lastComma >= 0 ->
                if (lastDot > lastComma) s.replace(",", "") else s.replace(".", "").replace(',', '.')
            lastComma >= 0 -> {
                val parts = s.split(',')
                if (parts.size > 2 || parts.last().length == 3) s.replace(",", "") else s.replace(',', '.')
            }
            lastDot >= 0 -> {
                val parts = s.split('.')
                if (parts.size > 2) s.replace(".", "") else s
            }
            else -> s
        }
        val v = s.toDoubleOrNull() ?: return null
        return if (neg) -abs(v) else v
    }

    private val monthNames = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    fun parseDate(raw: String, order: DateOrder): LocalDate? = runCatching {
        val t = raw.trim().lowercase()
        if (t.isEmpty()) return null
        val nums = Regex("\\d+").findAll(t).map { it.value }.toList()
        val mIdx = monthNames.indexOfFirst { Regex("\\b$it").containsMatchIn(t) }
        if (mIdx >= 0) {
            val year = nums.firstOrNull { it.length == 4 }?.toInt() ?: return null
            val day = nums.firstOrNull { it.length <= 2 }?.toInt() ?: return null
            return LocalDate.of(year, mIdx + 1, day)
        }
        if (nums.size < 3) return null
        val (a, b, c) = nums
        if (a.length == 4) return LocalDate.of(a.toInt(), b.toInt(), c.toInt())
        var year = c.take(4).toInt()
        if (c.length == 2) year += 2000
        return if (order == DateOrder.MDY) LocalDate.of(year, a.toInt(), b.toInt())
        else LocalDate.of(year, b.toInt(), a.toInt())
    }.getOrNull()

    private fun resolveOrder(samples: List<String>): DateOrder {
        var dmy = false; var mdy = false
        for (s in samples) {
            val nums = Regex("\\d+").findAll(s).map { it.value }.toList()
            if (nums.size < 3 || nums[0].length == 4) continue
            if ((nums[0].toIntOrNull() ?: 0) > 12) dmy = true
            if ((nums[1].toIntOrNull() ?: 0) > 12) mdy = true
        }
        return if (mdy && !dmy) DateOrder.MDY else DateOrder.DMY
    }

    private val incomeWords = listOf("salary", "income", "bonus", "cash back", "cashback", "interest", "ot", "refund", "debt", "collection", "incoming")

    fun build(text: String, order: DateOrder): ImportPreview {
        val table = parse(text)
        val errors = ArrayList<String>()
        if (table.isEmpty()) return ImportPreview(emptyList(), listOf("The file is empty."), "", true, order)

        // find the header row
        var headerIdx = -1
        var headers: List<String> = emptyList()
        for (i in 0 until minOf(10, table.size)) {
            val h = table[i].map(::norm)
            if (findCol(h, "date", "ngay", "time", "day") >= 0 && findCol(h, "amount", "value", "so tien", "income", "expense") >= 0) {
                headerIdx = i; headers = h; break
            }
        }
        if (headerIdx < 0) return ImportPreview(
            emptyList(),
            listOf("Couldn't find a header row with 'Date' and 'Amount' columns. First line: " + table.first().joinToString(" | ")),
            "", true, order
        )

        val cDate = findCol(headers, "date", "ngay", "time", "day")
        val cAmount = findCol(headers, "amount", "value", "so tien", "sum")
        val cIncome = findCol(headers, "income", "inflow", "credit")
        val cExpense = findCol(headers, "expense", "outflow", "debit")
        val cCategory = findCol(headers, "category", "categories", "category name", "danh muc")
        val cWallet = findCol(headers, "wallet", "account", "wallet name")
        val cNote = findCol(headers, "note", "notes", "description", "memo", "remark", "ghi chu", "with")
        val cCurrency = findCol(headers, "currency")
        val cType = findCol(headers, "type", "transaction type", "kind")
        val cExclude = findCol(headers, "exclude report", "exclude", "excluded", "exclude from report")

        val body = table.drop(headerIdx + 1)
        fun cell(r: List<String>, i: Int) = if (i >= 0 && i < r.size) r[i].trim() else ""

        val usedOrder = if (order == DateOrder.AUTO) resolveOrder(body.map { cell(it, cDate) }) else order

        // Do the amounts carry a sign?
        val anyNegative = cAmount >= 0 && body.any { (parseAmount(cell(it, cAmount)) ?: 0.0) < 0 }
        val typeFromSign = cType >= 0 || anyNegative || (cAmount < 0 && (cIncome >= 0 || cExpense >= 0))

        val rows = ArrayList<CsvRow>()
        body.forEachIndexed { idx, r ->
            val line = headerIdx + idx + 2
            val date = parseDate(cell(r, cDate), usedOrder)
            if (date == null) { errors += "Line $line: unreadable date '${cell(r, cDate)}'"; return@forEachIndexed }
            val category = cell(r, cCategory)
            var type: Int
            var amount: Double
            if (cAmount >= 0) {
                val a = parseAmount(cell(r, cAmount))
                if (a == null) { errors += "Line $line: unreadable amount '${cell(r, cAmount)}'"; return@forEachIndexed }
                amount = abs(a)
                val typeText = cell(r, cType).lowercase()
                type = when {
                    typeText.isNotEmpty() && (typeText.contains("inc") || typeText.contains("thu") || typeText == "in" || typeText.contains("credit")) -> TxType.INCOME
                    typeText.isNotEmpty() && (typeText.contains("exp") || typeText.contains("chi") || typeText == "out" || typeText.contains("debit")) -> TxType.EXPENSE
                    anyNegative -> if (a < 0) TxType.EXPENSE else TxType.INCOME
                    else -> {
                        val n = category.lowercase()
                        if (incomeWords.any { w -> if (w.length <= 3) Regex("\\b$w\\b").containsMatchIn(n) else n.contains(w) }) TxType.INCOME else TxType.EXPENSE
                    }
                }
            } else {
                val inc = parseAmount(cell(r, cIncome))?.let(::abs) ?: 0.0
                val exp = parseAmount(cell(r, cExpense))?.let(::abs) ?: 0.0
                if (inc > 0) { amount = inc; type = TxType.INCOME } else { amount = exp; type = TxType.EXPENSE }
            }
            if (amount == 0.0) return@forEachIndexed
            val ex = cell(r, cExclude).lowercase()
            rows += CsvRow(
                date = date, amount = amount, type = type, category = category,
                wallet = cell(r, cWallet), currency = cell(r, cCurrency).uppercase(),
                note = cell(r, cNote), exclude = ex == "yes" || ex == "true" || ex == "1" || ex == "x",
            )
        }
        val cols = listOf(
            "Date" to cDate, "Amount" to cAmount, "Income" to cIncome, "Expense" to cExpense,
            "Category" to cCategory, "Wallet" to cWallet, "Note" to cNote, "Currency" to cCurrency, "Type" to cType
        ).filter { it.second >= 0 }.joinToString(", ") { "${it.first} → '${table[headerIdx][it.second].trim()}'" }
        return ImportPreview(rows, errors, cols, typeFromSign, usedOrder)
    }

    // ---------- export ----------
    private fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""

    fun export(d: Backup.Data): String {
        val wallets = d.wallets.associateBy { it.id }
        val cats = d.categories.associateBy { it.id }
        val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        val sb = StringBuilder("Id,Date,Category,Amount,Currency,Note,Wallet,Type,Exclude Report\n")
        d.txns.sortedWith(compareBy({ it.date }, { it.id })).forEachIndexed { i, t ->
            val w = wallets[t.walletId]
            val signed = if (t.type == TxType.INCOME) t.amount else -t.amount
            sb.append(i + 1).append(',')
                .append(LocalDate.ofEpochDay(t.date).format(fmt)).append(',')
                .append(q(cats[t.categoryId]?.name ?: "")).append(',')
                .append(String.format(Locale.US, "%.2f", signed)).append(',')
                .append(w?.currency ?: "").append(',')
                .append(q(t.note)).append(',')
                .append(q(w?.name ?: "")).append(',')
                .append(if (t.type == TxType.INCOME) "Income" else "Expense").append(',')
                .append(if (t.excludeFromReport) "Yes" else "No").append('\n')
        }
        return sb.toString()
    }
}

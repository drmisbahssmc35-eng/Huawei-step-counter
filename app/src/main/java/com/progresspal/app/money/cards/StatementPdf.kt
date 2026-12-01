package com.progresspal.app.money.cards

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Reads the bank's password-protected monthly e-statement (MTB: the card's last 4 digits).
 * Header: statement date and payment due date, total amount due and minimum due, credit limit,
 * available limit; then "Previous Balance", the dated lines, and "Closing Balance".
 */
object StatementPdf {
    private val DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val DATE = Regex("""\b(\d{2}/\d{2}/\d{4})\b""")
    private val AMT = Regex("""(?<![\d/])(\d{1,3}(?:,\d{2,3})*\.\d{2}|\.\d{2}|\d+\.\d{2})(?![\d/])""")

    fun text(pdf: ByteArray, password: String): String? = runCatching {
        PDDocument.load(pdf, password).use { doc ->
            PDFTextStripper().apply { sortByPosition = true }.getText(doc)
        }
    }.getOrNull()

    private fun num(s: String) = s.replace(",", "").let { if (it.startsWith(".")) "0$it" else it }.toDoubleOrNull()
    private fun iso(dmy: String) = runCatching { LocalDate.parse(dmy, DMY).toString() }.getOrNull()

    fun parse(text: String, id: String): CardStatement? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val headEnd = lines.indexOfFirst { it.contains("Previous Balance", true) }.let { if (it < 0) minOf(lines.size, 30) else it }
        val head = lines.take(headEnd)
        // Statement date and due date: the first line carrying two dates.
        val dates = head.firstNotNullOfOrNull { l -> DATE.findAll(l).map { it.value }.toList().takeIf { it.size >= 2 } }
            ?: DATE.findAll(head.joinToString(" ")).map { it.value }.take(2).toList().takeIf { it.size == 2 } ?: return null
        // "…******1234  1,23,456.78  12,345.67 BDT": total due and minimum due.
        val cardLine = head.firstOrNull { it.contains("****") && AMT.findAll(it).count() >= 2 }
        val last4 = cardLine?.let { Regex("""\*+(\d{4})""").find(it)?.groupValues?.get(1) } ?: Regex("""\*+(\d{4})""").find(text)?.groupValues?.get(1).orEmpty()
        val due = cardLine?.let { AMT.findAll(it).map { m -> num(m.value) }.filterNotNull().toList() }
        // "5,00,000.00  3,00,000.00  2,00,000.00  10/01/2027  12,345.67 BDT": limit, available, cash limit, due date, minimum.
        val limitLine = head.firstOrNull { l -> AMT.findAll(l).count() >= 3 && !l.contains("****") }
        val lim = limitLine?.let { AMT.findAll(it).map { m -> num(m.value) }.filterNotNull().toList() }
        val prev = lines.firstOrNull { it.contains("Previous Balance", true) }?.let { AMT.findAll(it).lastOrNull()?.value?.let(::num) }
        val closing = lines.lastOrNull { it.contains("Closing Balance", true) }?.let { AMT.findAll(it).lastOrNull()?.value?.let(::num) }
        val total = closing ?: due?.getOrNull(0) ?: return null
        return CardStatement(
            id = id, statementDate = iso(dates[0]) ?: return null, dueDate = iso(dates[1]) ?: return null,
            totalDue = total, minDue = due?.getOrNull(1) ?: lim?.lastOrNull() ?: 0.0,
            creditLimit = lim?.getOrNull(0), available = lim?.getOrNull(1), previousBalance = prev, last4 = last4,
        )
    }

    /** The statement's dated lines (purchases, returns, fees, EMI, payments) with exact BDT amounts. */
    fun lines(text: String, id: String): List<CardTxn> {
        val out = ArrayList<CardTxn>()
        val raw = text.lines().map { it.trim() }
        var inBody = false
        var cur: StringBuilder? = null
        val done = { s: String ->
            parseLine(s, id, out.size)?.let { out += it }
        }
        for (l in raw) {
            if (l.contains("Previous Balance", true)) { inBody = true; continue }
            if (!inBody) continue
            if (l.contains("Closing Balance", true)) { cur?.let { done(it.toString()) }; cur = null; inBody = false; continue }
            if (Regex("""^\d{2}/\d{2}/\d{4}\b""").containsMatchIn(l)) { cur?.let { done(it.toString()) }; cur = StringBuilder(l) }
            else if (cur != null && l.isNotEmpty()) cur.append(' ').append(l)
        }
        cur?.let { done(it.toString()) }
        return out
    }

    private val LINE = Regex("""^(\d{2}/\d{2}/\d{4})\s+(.*?)\s+(?:([A-Z]{3})\s+)?([\d,]*\.\d{2})\s*(Cr)?\s+BDT\s+([\d,]*\.\d{2})\s*(Cr)?\s*$""")
    private val LINE_BDT_ONLY = Regex("""^(\d{2}/\d{2}/\d{4})\s+(.*?)\s+BDT\s+([\d,]*\.\d{2})\s*(Cr)?\s*$""")

    private fun parseLine(s0: String, id: String, n: Int): CardTxn? {
        val s = s0.replace(Regex("\\s+"), " ").trim()
        val zone = ZoneId.systemDefault()
        LINE.find(s)?.let { m ->
            val (d, desc, cur, amt, cr1, bdt, cr2) = m.destructured
            val date = runCatching { LocalDate.parse(d, DMY) }.getOrNull() ?: return null
            val credit = cr1.isNotEmpty() || cr2.isNotEmpty() || desc.contains("PAYMENT RECEIVED", true)
            val b = num(bdt) ?: return null
            val a = num(amt) ?: b
            return CardTxn("st-$id-$n", date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), tidy(desc), if (cur.isBlank()) b else a,
                cur.ifBlank { "BDT" }, b, credit, "statement")
        }
        LINE_BDT_ONLY.find(s)?.let { m ->
            val (d, desc, bdt, cr) = m.destructured
            val date = runCatching { LocalDate.parse(d, DMY) }.getOrNull() ?: return null
            val b = num(bdt) ?: return null
            val credit = cr.isNotEmpty() || desc.contains("PAYMENT RECEIVED", true)
            return CardTxn("st-$id-$n", date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), tidy(desc), b, "BDT", b, credit, "statement")
        }
        return null
    }

    private fun tidy(d: String) = d.replace(Regex("""\s+\.\d{2}$"""), "").replace(Regex("\\s+"), " ").trim()
        .split(' ').joinToString(" ") { w -> if (w.length > 2 && w.all { it.isLetter() }) w.lowercase().replaceFirstChar { it.uppercaseChar() } else w }

    /** BDT per USD seen in the statement's foreign purchases (average). */
    fun usdRate(text: String): Double? {
        val r = Regex("""USD\s+([\d,]*\.\d{2})\s*(?:Cr)?\s+BDT\s+([\d,]*\.\d{2})""").findAll(text.replace(Regex("\\s+"), " "))
            .mapNotNull { m -> val u = num(m.groupValues[1]); val b = num(m.groupValues[2]); if (u != null && b != null && u >= 1.0) b / u else null }.toList()
        return if (r.isEmpty()) null else r.average()
    }
}

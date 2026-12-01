package com.progresspal.app.money.cards

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One card movement: from an e-mail alert (purchase / reversal) or from a statement line. */
@Serializable
data class CardTxn(
    val id: String,
    /** Epoch ms of the transaction. */
    val at: Long,
    val description: String,
    /** Amount in the transaction's own currency. */
    val amount: Double,
    val currency: String = "BDT",
    /** Amount in BDT: exact for statement lines and BDT alerts, estimated for foreign alerts. */
    val bdt: Double,
    /** true = money back to the card (reversal, refund, payment). */
    val credit: Boolean = false,
    /** "alert", "statement" or "manual". */
    val source: String = "alert",
    /** Available balance reported with an alert (BDT). */
    val available: Double? = null,
    val last4: String = "",
)

@Serializable
data class CardStatement(
    val id: String,
    val statementDate: String,   // yyyy-MM-dd
    val dueDate: String,         // yyyy-MM-dd
    val totalDue: Double,
    val minDue: Double,
    val creditLimit: Double? = null,
    val available: Double? = null,
    val previousBalance: Double? = null,
    val last4: String = "",
    /** The original statement kept on the phone (PDF or photo), if any. */
    val file: String? = null,
    /** "email" or "upload". */
    val origin: String = "email",
)

@Serializable
data class CardData(
    val bankDomain: String = "mutualtrustbank.com",
    val bankName: String = "MTB",
    val last4: String = "",
    val creditLimit: Double? = null,
    /** BDT per USD for foreign alerts (learned from statements). */
    val usdRate: Double = 125.0,
    val txns: List<CardTxn> = emptyList(),
    val statements: List<CardStatement> = emptyList(),
    val seen: List<String> = emptyList(),
    val lastSync: Long = 0,
    val lastError: String? = null,
)

/** A day of the card's balance sheet (BDT). */
data class CardDay(val date: LocalDate, val opening: Double, val spent: Double, val credited: Double, val closing: Double, val available: Double?, val txns: List<CardTxn>)

/**
 * Credit card management: reads the bank's transaction-alert e-mails and monthly e-statements from
 * Gmail (IMAP with a Google App Password) and works out the current loan, due date, daily history and
 * a day-by-day balance sheet. Everything is kept on the phone.
 */
object CreditCards {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var file: File
    private lateinit var appContext: Context
    private val _data = MutableStateFlow(CardData())
    val data: StateFlow<CardData> = _data
    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing

    fun init(context: Context) {
        if (::file.isInitialized) return
        appContext = context.applicationContext
        file = File(appContext.filesDir, "credit_cards.json")
        if (file.exists()) runCatching { _data.value = json.decodeFromString<CardData>(file.readText()) }
        runCatching { scheduleAutoSync() }
    }

    @Synchronized
    private fun update(f: (CardData) -> CardData) {
        val next = f(_data.value)
        _data.value = next
        if (::file.isInitialized) runCatching { file.writeText(json.encodeToString(next)) }
    }

    // ───── Settings / account ─────

    fun connected() = GmailAccount.email(appContext) != null
    fun connect(email: String, appPassword: String) { GmailAccount.save(appContext, email.trim(), appPassword.replace(" ", "")); scheduleAutoSync() }
    fun disconnect() { GmailAccount.clear(appContext); scheduleAutoSync() }
    fun setBank(domain: String, name: String) = update { it.copy(bankDomain = domain.trim().lowercase(), bankName = name.trim()) }
    fun setLimit(v: Double?) = update { it.copy(creditLimit = v) }
    fun setLast4(v: String) = update { it.copy(last4 = v.filter(Char::isDigit).takeLast(4)) }
    fun setUsdRate(v: Double) = update { it.copy(usdRate = v.coerceIn(50.0, 500.0)) }

    fun addPayment(amount: Double, date: LocalDate, note: String) = update { d ->
        d.copy(txns = d.txns + CardTxn(
            id = "manual-" + System.currentTimeMillis(), at = date.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
            description = note.ifBlank { "Payment" }, amount = amount, bdt = amount, credit = true, source = "manual", last4 = d.last4,
        ))
    }
    fun deleteTxn(id: String) = update { d -> d.copy(txns = d.txns.filterNot { it.id == id }) }

    // ───── Sync ─────

    /** Reads new bank e-mails. Returns a short result text. */
    suspend fun sync(): String = withContext(Dispatchers.IO) {
        if (_syncing.value) return@withContext "Already syncing"
        _syncing.value = true
        try {
            val d = _data.value
            val since = if (d.lastSync == 0L) LocalDate.now().minusMonths(12) else
                java.time.Instant.ofEpochMilli(d.lastSync).atZone(java.time.ZoneId.systemDefault()).toLocalDate().minusDays(3)
            val mails = GmailAccount.fetch(appContext, d.bankDomain, since, d.seen.toSet())
            var alerts = 0; var statements = 0
            val newTx = ArrayList<CardTxn>(); val newSt = ArrayList<CardStatement>()
            var last4 = d.last4
            var rate = d.usdRate
            for (m in mails) {
                if (m.subject.contains("Transaction Alert", true) || m.text.contains("Transaction Amount", true)) {
                    parseAlert(m, rate)?.let { t -> newTx += t; alerts++; if (last4.isBlank() && t.last4.isNotBlank()) last4 = t.last4 }
                }
                for (pdf in m.pdfs) {
                    val pw = last4.ifBlank { _data.value.last4 }
                    val text = StatementPdf.text(pdf, pw) ?: continue
                    val st0 = StatementPdf.parse(text, m.id) ?: continue
                    val st = st0.copy(file = keepFile(pdf, "${st0.statementDate}.pdf"))
                    newSt += st; statements++
                    newTx += StatementPdf.lines(text, m.id)
                    StatementPdf.usdRate(text)?.let { rate = it }
                    if (last4.isBlank()) last4 = st.last4
                }
            }
            update { x ->
                // Statement lines replace the alerts they cover (same day, same amount), keeping exact BDT.
                val stLines = (x.txns + newTx).filter { it.source == "statement" }
                val keep = (x.txns + newTx).filter { t ->
                    t.source != "alert" || stLines.none { s -> sameDay(s.at, t.at) && s.credit == t.credit && (kotlin.math.abs(s.amount - t.amount) < 0.01 || kotlin.math.abs(s.bdt - t.bdt) < 1.0) }
                }.distinctBy { it.id }
                val sts = (x.statements + newSt).distinctBy { it.statementDate }.sortedBy { it.statementDate }
                x.copy(
                    txns = keep.sortedBy { it.at }, statements = sts, seen = (x.seen + mails.map { it.id }).takeLast(5000),
                    lastSync = System.currentTimeMillis(), lastError = null, last4 = last4, usdRate = rate,
                    creditLimit = x.creditLimit ?: sts.lastOrNull()?.creditLimit,
                )
            }
            lastNewAlerts = newTx.filter { it.source == "alert" }
            "Synced · $alerts new alerts" + if (statements > 0) ", $statements statements" else ""
        } catch (e: Exception) {
            val msg = GmailAccount.explain(e)
            update { it.copy(lastError = msg) }
            msg
        } finally { _syncing.value = false }
    }

    /** Alerts found by the last sync (for the background sync's notification). */
    var lastNewAlerts: List<CardTxn> = emptyList()
        private set

    private fun keepFile(bytes: ByteArray, name: String): String? = runCatching {
        val dir = File(appContext.filesDir, "cardstatements").apply { mkdirs() }
        File(dir, name).apply { writeBytes(bytes) }.absolutePath
    }.getOrNull()

    // ───── Uploaded statements (PDF or photo) ─────

    /** What was read from an uploaded statement, for the person to check before saving. */
    data class Draft(val statement: CardStatement, val lines: List<CardTxn>, val note: String)

    /** Reads an uploaded PDF (opened with the card's last 4 digits if protected) or a JPG/PNG photo (on-device text recognition). */
    suspend fun readUpload(uri: android.net.Uri): Draft = withContext(Dispatchers.IO) {
        val cr = appContext.contentResolver
        val mime = cr.getType(uri).orEmpty()
        val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: error("Could not open the file")
        val isPdf = mime.contains("pdf") || (bytes.size > 4 && String(bytes, 0, 4) == "%PDF")
        val id = "upload-" + System.currentTimeMillis()
        val text: String = if (isPdf) {
            StatementPdf.text(bytes, _data.value.last4) ?: StatementPdf.text(bytes, "")
                ?: error(if (_data.value.last4.isBlank()) "This PDF is protected — set the card's last 4 digits in ⚙ first" else "Couldn't open this PDF with the card's last 4 digits")
        } else StatementOcr.read(appContext, uri)
        val parsed = StatementPdf.parse(text, id)
        val lines = StatementPdf.lines(text, id)
        val today = LocalDate.now()
        val st = (parsed ?: CardStatement(id = id, statementDate = today.toString(), dueDate = today.plusDays(20).toString(), totalDue = 0.0, minDue = 0.0))
            .copy(file = keepFile(bytes, id + if (isPdf) ".pdf" else ".jpg"), origin = "upload")
        Draft(st, lines, when {
            parsed == null -> "Couldn't read the figures — please type them in."
            !isPdf -> "Read from the photo — please check the figures."
            else -> "Read from the PDF — check and save."
        })
    }

    /** Saves a statement (replacing one with the same statement date) and its lines. */
    fun saveStatement(st: CardStatement, lines: List<CardTxn>) = update { x ->
        val old = x.statements.filter { it.statementDate == st.statementDate || it.id == st.id }
        val oldIds = old.map { it.id }.toSet()
        val keptTx = x.txns.filterNot { t -> t.source == "statement" && oldIds.any { t.id.startsWith("st-$it-") } }
        val all = keptTx + lines
        val stLines = all.filter { it.source == "statement" }
        val txns = all.filter { t ->
            t.source != "alert" || stLines.none { s -> sameDay(s.at, t.at) && s.credit == t.credit && (kotlin.math.abs(s.amount - t.amount) < 0.01 || kotlin.math.abs(s.bdt - t.bdt) < 1.0) }
        }.distinctBy { it.id }.sortedBy { it.at }
        x.copy(
            statements = (x.statements - old.toSet() + st).sortedBy { it.statementDate }, txns = txns,
            creditLimit = x.creditLimit ?: st.creditLimit, last4 = x.last4.ifBlank { st.last4 },
        )
    }

    fun deleteStatement(st: CardStatement) = update { x ->
        st.file?.let { runCatching { File(it).delete() } }
        x.copy(statements = x.statements.filterNot { it.id == st.id }, txns = x.txns.filterNot { it.source == "statement" && it.id.startsWith("st-${st.id}-") })
    }

    /** A statement's own lines. */
    fun linesOf(st: CardStatement, d: CardData = _data.value) = d.txns.filter { it.source == "statement" && it.id.startsWith("st-${st.id}-") }.sortedBy { it.at }

    /** Groups a statement's lines: purchases, returns, fees & charges, EMI, payments. */
    fun kindOf(t: CardTxn): String {
        val s = t.description.lowercase()
        return when {
            s.contains("payment received") || (t.credit && s.contains("payment")) -> "Payments"
            s.contains("return") || s.contains("reversal") || s.contains(" rev") || s.endsWith("rev") || t.credit -> "Returns & reversals"
            s.contains("installment") || s.contains("instalment") || s.contains("emi") -> "EMI"
            s.contains("fee") || s.contains("charge") || s.contains("vat") || s.contains("interest") || s.contains("excise") -> "Fees & charges"
            else -> "Purchases"
        }
    }

    // ───── Automatic sync (every hour in the background) ─────

    fun scheduleAutoSync() {
        val wm = androidx.work.WorkManager.getInstance(appContext)
        if (!connected()) { wm.cancelUniqueWork("card-sync"); return }
        val req = androidx.work.PeriodicWorkRequestBuilder<CardSyncWorker>(1, java.util.concurrent.TimeUnit.HOURS)
            .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork("card-sync", androidx.work.ExistingPeriodicWorkPolicy.KEEP, req)
    }

    private fun sameDay(a: Long, b: Long) = day(a) == day(b)
    fun day(ms: Long): LocalDate = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate()

    private val ALERT_DATE = DateTimeFormatter.ofPattern("d-MMM-yyyy H:mm", Locale.ENGLISH)

    /** "Transaction Date & Time 05-JAN-2027 10:15 … Transaction Amount USD 9.99 … Merchant Name … Available Balance BDT 1,00,000.00" */
    fun parseAlert(m: GmailAccount.Mail, usdRate: Double): CardTxn? {
        val t = m.text.replace(Regex("[|*]"), " ").replace(Regex("[ \\t]+"), " ")
        fun grab(re: String) = Regex(re, setOf(RegexOption.IGNORE_CASE)).find(t)?.groupValues
        val dt = grab("""Transaction Date\s*&(?:amp;)?\s*Time\s*:?\s*(\d{1,2}-[A-Za-z]{3}-\d{4}\s+\d{1,2}:\d{2})""")?.get(1)
        val amt = grab("""Transaction Amount\s*:?\s*([A-Z]{3})\s*([\d,]*\.?\d+)""") ?: return null
        val merchant = grab("""Merchant Name\s*:?\s*(.+?)\s*(?:Merchant\s+)?Location""")?.get(1)?.trim()
            ?: grab("""Merchant Name\s*:?\s*([^\n]+)""")?.get(1)?.trim().orEmpty()
        val card = grab("""Card No\.?\s*:?\s*([\d*Xx]+)""")?.get(1).orEmpty()
        val avail = grab("""Available Balance\s*:?\s*BDT\s*([\d,]*\.?\d+)""")?.get(1)?.replace(",", "")?.toDoubleOrNull()
        val type = grab("""Transaction Type\s*:?\s*([A-Za-z ]+?)\s+Transaction Amount""")?.get(1)?.trim() ?: "Purchase"
        val reversal = m.subject.contains("Reversal", true) || t.contains("has been reversed", true) ||
            type.contains("refund", true) || type.contains("payment", true) || type.contains("credit", true)
        val cur = amt[1].uppercase()
        val value = amt[2].replace(",", "").toDoubleOrNull() ?: return null
        val at = dt?.let { raw ->
            val norm = raw.trim().replace(Regex("\\s+"), " ").replace(Regex("-([A-Za-z]{3})-")) { mm -> "-" + mm.groupValues[1].lowercase().replaceFirstChar { c -> c.uppercaseChar() } + "-" }
            runCatching { LocalDateTime.parse(norm, ALERT_DATE).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()
        } ?: m.date
        return CardTxn(
            id = "alert-" + m.id, at = at,
            description = (if (reversal) "↩ Reversal · " else "") + merchant.ifBlank { type },
            amount = value, currency = cur, bdt = if (cur == "BDT") value else value * usdRate,
            credit = reversal, source = "alert", available = avail, last4 = card.filter(Char::isDigit).takeLast(4),
        )
    }

    // ───── Figures ─────

    fun latestStatement(d: CardData = _data.value) = d.statements.maxByOrNull { it.statementDate }

    /** Loan now ≈ last statement's total + card movements after its date − payments / reversals. */
    fun outstanding(d: CardData = _data.value): Double {
        val st = latestStatement(d)
        val from = st?.let { LocalDate.parse(it.statementDate) }
        val base = st?.totalDue ?: 0.0
        val after = d.txns.filter { from == null || day(it.at).isAfter(from) }
            .filter { it.source != "statement" || from == null }
        return base + after.sumOf { if (it.credit) -it.bdt else it.bdt }
    }

    /** Limit in use including EMI blocks: credit limit − latest available balance. */
    fun usedLimit(d: CardData = _data.value): Double? {
        val lim = d.creditLimit ?: return null
        val avail = d.txns.filter { it.available != null }.maxByOrNull { it.at }?.available ?: latestStatement(d)?.available ?: return null
        return lim - avail
    }

    fun latestAvailable(d: CardData = _data.value): Double? =
        d.txns.filter { it.available != null }.maxByOrNull { it.at }?.available ?: latestStatement(d)?.available

    /** Day-by-day balance sheet from the first statement (or first transaction) to today. */
    fun days(d: CardData = _data.value): List<CardDay> {
        if (d.txns.isEmpty() && d.statements.isEmpty()) return emptyList()
        val first = d.statements.minByOrNull { it.statementDate }
        // Start balance: the oldest statement's previous balance, at its first line's date.
        val byDay = d.txns.groupBy { day(it.at) }
        // With a statement, start at its first line (its previous balance is exact from there).
        val firstLine = first?.let { f -> d.txns.filter { it.source == "statement" && it.id.startsWith("st-" + f.id) }.minOfOrNull { day(it.at) } ?: LocalDate.parse(f.statementDate) }
        val start = firstLine ?: byDay.keys.minOrNull() ?: LocalDate.now()
        var bal = first?.previousBalance ?: 0.0
        // Before the first statement covers anything, alerts alone can't give a balance: begin at 0 then.
        val out = ArrayList<CardDay>()
        var day = start
        val end = LocalDate.now()
        val statementDays = d.statements.associateBy { LocalDate.parse(it.statementDate) }
        while (!day.isAfter(end)) {
            val list = byDay[day].orEmpty().sortedBy { it.at }
            val spent = list.filter { !it.credit }.sumOf { it.bdt }
            val credited = list.filter { it.credit }.sumOf { it.bdt }
            val opening = bal
            bal = opening + spent - credited
            // A statement's closing balance resets the running figure (it is exact).
            statementDays[day]?.let { bal = it.totalDue }
            val avail = list.lastOrNull { it.available != null }?.available
            if (list.isNotEmpty() || statementDays.containsKey(day)) out += CardDay(day, opening, spent, credited, bal, avail, list)
            day = day.plusDays(1)
        }
        return out.reversed()
    }
}

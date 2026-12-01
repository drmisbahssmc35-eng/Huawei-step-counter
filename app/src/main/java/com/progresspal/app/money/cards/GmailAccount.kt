package com.progresspal.app.money.cards

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Properties
import javax.mail.Folder
import javax.mail.Message
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.search.AndTerm
import javax.mail.search.ComparisonTerm
import javax.mail.search.FromStringTerm
import javax.mail.search.ReceivedDateTerm

/**
 * The connected Gmail account: reads the bank's e-mails over IMAP (imap.gmail.com) with a Google
 * App Password. The address and password are kept encrypted on the phone and only sent to Google.
 */
object GmailAccount {
    data class Mail(val id: String, val subject: String, val date: Long, val text: String, val pdfs: List<ByteArray>)

    private fun prefs(c: Context) = runCatching {
        val key = MasterKey.Builder(c).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            c, "gmail_account", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse { c.getSharedPreferences("gmail_account_plain", Context.MODE_PRIVATE) }

    fun email(c: Context): String? = prefs(c).getString("email", null)
    fun save(c: Context, email: String, password: String) = prefs(c).edit().putString("email", email).putString("pw", password).apply()
    fun clear(c: Context) = prefs(c).edit().clear().apply()

    /** Mails from [domain] received since [since] that aren't in [seen]. */
    fun fetch(c: Context, domain: String, since: LocalDate, seen: Set<String>): List<Mail> {
        val p = prefs(c)
        val email = p.getString("email", null) ?: error("Gmail is not connected")
        val pw = p.getString("pw", null) ?: error("Gmail is not connected")
        val props = Properties().apply {
            put("mail.store.protocol", "imaps")
            put("mail.imaps.host", "imap.gmail.com"); put("mail.imaps.port", "993")
            put("mail.imaps.ssl.enable", "true")
            put("mail.imaps.connectiontimeout", "20000"); put("mail.imaps.timeout", "60000")
            put("mail.imaps.partialfetch", "false")
        }
        val store = Session.getInstance(props).getStore("imaps")
        store.connect("imap.gmail.com", email, pw)
        try {
            // "All Mail" finds archived alerts too; its name depends on the Gmail language.
            val all = runCatching {
                store.getFolder("[Gmail]").list("*").firstOrNull { f ->
                    (f as? com.sun.mail.imap.IMAPFolder)?.attributes?.any { it.equals("\\All", true) } == true
                }
            }.getOrNull() ?: store.getFolder("INBOX")
            all.open(Folder.READ_ONLY)
            try {
                val sinceDate = Date.from(since.atStartOfDay(ZoneId.systemDefault()).toInstant())
                val found = all.search(AndTerm(FromStringTerm(domain), ReceivedDateTerm(ComparisonTerm.GE, sinceDate)))
                val out = ArrayList<Mail>()
                for (m in found) {
                    val id = (m.getHeader("Message-ID")?.firstOrNull() ?: (m.receivedDate?.time?.toString() + m.subject)).trim()
                    if (id in seen) continue
                    val texts = ArrayList<String>(); val pdfs = ArrayList<ByteArray>()
                    walk(m, texts, pdfs)
                    out += Mail(id, m.subject.orEmpty(), (m.receivedDate ?: m.sentDate ?: Date()).time, texts.joinToString("\n"), pdfs)
                }
                return out.sortedBy { it.date }
            } finally { runCatching { all.close(false) } }
        } finally { runCatching { store.close() } }
    }

    private fun walk(p: Part, texts: MutableList<String>, pdfs: MutableList<ByteArray>) {
        val name = p.fileName.orEmpty()
        when {
            name.endsWith(".pdf", true) || p.isMimeType("application/pdf") -> pdfs += p.inputStream.use { it.readBytes() }
            p.isMimeType("multipart/*") -> { val mp = p.content as Multipart; for (i in 0 until mp.count) walk(mp.getBodyPart(i), texts, pdfs) }
            p.isMimeType("text/plain") -> texts += p.content.toString()
            p.isMimeType("text/html") -> texts += htmlToText(p.content.toString())
            p.isMimeType("message/rfc822") -> walk(p.content as Part, texts, pdfs)
        }
    }

    /** Table cells become "Label | Value" lines so the alert parser can read them. */
    fun htmlToText(html: String): String = html
        .replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?i)</t[dh]>"), " | ")
        .replace(Regex("(?i)<br\\s*/?>|</tr>|</p>|</div>"), "\n")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&#39;", "'").replace("&quot;", "\"")
        .replace(Regex("[ \\t]+"), " ")

    /** A message the person can act on. */
    fun explain(e: Throwable): String {
        val m = (e.message ?: e.javaClass.simpleName)
        return when {
            e is javax.mail.AuthenticationFailedException || m.contains("Invalid credentials", true) || m.contains("AUTHENTICATIONFAILED", true) ->
                "Gmail refused the sign-in. Check the address and the 16-letter App Password (and that IMAP is on in Gmail settings)."
            m.contains("Unable to resolve host", true) || e is java.net.UnknownHostException -> "No internet connection"
            else -> "Sync failed: $m"
        }
    }
}

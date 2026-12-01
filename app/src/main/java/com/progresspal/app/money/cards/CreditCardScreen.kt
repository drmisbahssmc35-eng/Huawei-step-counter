package com.progresspal.app.money.cards

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val Card = Color(0xFF1F1F22)
private val Line = Color(0xFF2C2C30)
private val Muted = Color(0xFF9E9E9E)
private val Red = Color(0xFFE35D5D)
private val Blue = Color(0xFF4A9FD8)
private val Green = Color(0xFF4CAF50)
private val Amber = Color(0xFFFFB300)

private fun tk(v: Double): String {
    // Bangladeshi grouping: 1,23,456.78
    val neg = v < 0; val a = kotlin.math.abs(v)
    val whole = a.toLong(); val frac = Math.round((a - whole) * 100).toInt().coerceAtMost(99)
    val s = whole.toString()
    val head = if (s.length > 3) s.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + s.takeLast(3) else s
    return (if (neg) "-" else "") + "৳" + head + "." + frac.toString().padStart(2, '0')
}

/** Credit card management: current loan, due date, daily transactions and a daily balance sheet, read from Gmail. */
@Composable
fun CreditCardScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { CreditCards.init(ctx) }
    val d by CreditCards.data.collectAsStateWithLifecycle()
    val syncing by CreditCards.syncing.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var connected by remember { mutableStateOf(CreditCards.connected()) }
    var msg by remember { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var paying by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)

    // Fresh data whenever the screen opens (at most every 15 minutes).
    LaunchedEffect(connected) {
        if (connected && System.currentTimeMillis() - d.lastSync > 15 * 60_000) msg = CreditCards.sync()
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
            Text("💳 Credit Card", Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            if (connected) {
                if (syncing) CircularProgressIndicator(Modifier.padding(8.dp).width(20.dp).height(20.dp), strokeWidth = 2.dp)
                else TextButton(onClick = { scope.launch { msg = CreditCards.sync() } }) { Text("Sync") }
                TextButton(onClick = { settings = true }) { Text("⚙") }
            }
        }
        if (!connected) { ConnectGmail { connected = true }; return@Column }

        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                val line = msg ?: d.lastError
                Text(
                    (line ?: "") + (if (d.lastSync > 0) "  ·  last sync " + java.time.Instant.ofEpochMilli(d.lastSync).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, h:mm a")) else ""),
                    color = if (d.lastError != null && msg == null) Red else Muted, fontSize = 11.sp,
                )
            }
            item { Summary(d) }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Transactions", "Daily balance", "Statements").forEachIndexed { i, l ->
                        Text(l, Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (tab == i) Green else Card).clickable { tab = i }.padding(vertical = 8.dp),
                            color = Color.White, textAlign = TextAlign.Center, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            when (tab) {
                0 -> {
                    val byDay = d.txns.groupBy { CreditCards.day(it.at) }.toSortedMap(compareByDescending { it })
                    if (byDay.isEmpty()) item { Empty("No card transactions yet. Tap Sync.") }
                    byDay.forEach { (day, list) ->
                        item(key = "d$day") {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Card).padding(12.dp)) {
                                Row {
                                    Text(day.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")), Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    val net = list.sumOf { if (it.credit) -it.bdt else it.bdt }
                                    Text(tk(net), color = if (net > 0) Red else Green, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                list.sortedByDescending { it.at }.forEach { t -> TxnRow(t) }
                            }
                        }
                    }
                }
                1 -> {
                    val days = CreditCards.days(d)
                    if (days.isEmpty()) item { Empty("The balance sheet starts with your first e-statement. Tap Sync.") }
                    else item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                            listOf("Date" to 1.2f, "Opening" to 1.3f, "Spent" to 1.1f, "Paid / back" to 1.1f, "Closing" to 1.3f).forEach { (h, w) ->
                                Text(h, Modifier.weight(w), color = Muted, fontSize = 10.sp, textAlign = if (h == "Date") TextAlign.Start else TextAlign.End)
                            }
                        }
                    }
                    items(days, key = { "b" + it.date }) { day ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Card).padding(horizontal = 6.dp, vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(day.date.format(DateTimeFormatter.ofPattern("d MMM")), Modifier.weight(1.2f), color = Color.White, fontSize = 12.sp)
                                Text(tk(day.opening), Modifier.weight(1.3f), color = Color.White, fontSize = 11.sp, textAlign = TextAlign.End)
                                Text(if (day.spent > 0) tk(day.spent) else "–", Modifier.weight(1.1f), color = Red, fontSize = 11.sp, textAlign = TextAlign.End)
                                Text(if (day.credited > 0) tk(day.credited) else "–", Modifier.weight(1.1f), color = Green, fontSize = 11.sp, textAlign = TextAlign.End)
                                Text(tk(day.closing), Modifier.weight(1.3f), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = TextAlign.End)
                            }
                            day.available?.let { Text("Available after: ${tk(it)}", color = Muted, fontSize = 10.sp) }
                        }
                    }
                }
                else -> {
                    if (d.statements.isEmpty()) item { Empty("No e-statement read yet. Tap Sync (the card's last 4 digits open the PDF).") }
                    items(d.statements.sortedByDescending { it.statementDate }, key = { "s" + it.statementDate }) { s ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Card).padding(12.dp)) {
                            Text("Statement " + LocalDate.parse(s.statementDate).format(DateTimeFormatter.ofPattern("d MMM yyyy")), color = Color.White, fontWeight = FontWeight.SemiBold)
                            Kv("Total amount due", tk(s.totalDue)); Kv("Minimum due", tk(s.minDue))
                            Kv("Payment due date", LocalDate.parse(s.dueDate).format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")))
                            s.previousBalance?.let { Kv("Previous balance", tk(it)) }
                            s.creditLimit?.let { Kv("Credit limit", tk(it)) }
                            s.available?.let { Kv("Available limit", tk(it)) }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { paying = true }) { Text("＋ Record a payment") }
                }
                Text("Payments made to the card are not e-mailed by the bank; they appear with the next statement, or record them here.", color = Muted, fontSize = 11.sp)
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (paying) PaymentDialog { paying = false }
    if (settings) SettingsDialog(d, onDisconnect = { CreditCards.disconnect(); connected = false; settings = false }) { settings = false }
}

@Composable
private fun Summary(d: CardData) {
    val st = CreditCards.latestStatement(d)
    val loan = CreditCards.outstanding(d)
    val used = CreditCards.usedLimit(d)
    val avail = CreditCards.latestAvailable(d)
    val dueDate = st?.let { LocalDate.parse(it.dueDate) }
    val days = dueDate?.let { ChronoUnit.DAYS.between(LocalDate.now(), it) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF263238), Color(0xFF0D47A1)))).padding(16.dp),
    ) {
        Row {
            Text("${d.bankName} Credit Card", Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.SemiBold)
            if (d.last4.isNotBlank()) Text("•••• ${d.last4}", color = Color.White.copy(alpha = .8f))
        }
        Spacer(Modifier.height(10.dp))
        Text("Current loan (outstanding)", color = Color.White.copy(alpha = .75f), fontSize = 12.sp)
        Text(tk(loan), color = Color.White, fontWeight = FontWeight.Black, fontSize = 30.sp)
        if (st != null) Text("Statement ${LocalDate.parse(st.statementDate).format(DateTimeFormatter.ofPattern("d MMM"))}: ${tk(st.totalDue)} + card use since", color = Color.White.copy(alpha = .6f), fontSize = 11.sp)
        Spacer(Modifier.height(10.dp))
        if (dueDate != null && days != null) {
            val col = when { days < 0 -> Red; days <= 3 -> Amber; else -> Color.White }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = .25f)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Payment due", color = Color.White.copy(alpha = .75f), fontSize = 11.sp)
                    Text(dueDate.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")), color = col, fontWeight = FontWeight.Bold)
                    Text(when { days < 0 -> "${-days} days overdue"; days == 0L -> "Due today"; else -> "$days days left" }, color = col, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Total due ${tk(st.totalDue)}", color = Color.White, fontSize = 12.sp)
                    Text("Minimum ${tk(st.minDue)}", color = Color.White.copy(alpha = .8f), fontSize = 12.sp)
                }
            }
        }
        val limit = d.creditLimit
        if (limit != null && used != null) {
            Spacer(Modifier.height(10.dp))
            Row { Text("Limit in use (incl. EMI)", Modifier.weight(1f), color = Color.White.copy(alpha = .75f), fontSize = 11.sp); Text("${tk(used)} of ${tk(limit)}", color = Color.White, fontSize = 11.sp) }
            LinearProgressIndicator(progress = { (used / limit).toFloat().coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 4.dp), color = Amber, trackColor = Color.White.copy(alpha = .15f))
        }
        avail?.let { Text("Available now: ${tk(it)}", Modifier.padding(top = 6.dp), color = Color.White.copy(alpha = .85f), fontSize = 12.sp) }
    }
}

@Composable
private fun TxnRow(t: CardTxn) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(t.description, color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val time = java.time.Instant.ofEpochMilli(t.at).atZone(java.time.ZoneId.systemDefault())
            Text(
                listOfNotNull(
                    if (t.source == "alert") time.format(DateTimeFormatter.ofPattern("h:mm a")) else null,
                    if (t.currency != "BDT") "${t.currency} ${"%.2f".format(t.amount)}" + if (t.source == "alert") " ≈" else "" else null,
                    when (t.source) { "statement" -> "statement"; "manual" -> "recorded"; else -> "e-mail alert" },
                ).joinToString(" · "),
                color = Muted, fontSize = 11.sp,
            )
        }
        Text((if (t.credit) "+" else "−") + tk(t.bdt), color = if (t.credit) Green else Red, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

@Composable private fun Kv(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) { Text(k, Modifier.weight(1f), color = Muted, fontSize = 13.sp); Text(v, color = Color.White, fontSize = 13.sp) }
}

@Composable private fun Empty(s: String) = Text(s, Modifier.fillMaxWidth().padding(vertical = 30.dp), color = Muted, textAlign = TextAlign.Center)

@Composable
private fun ConnectGmail(onDone: () -> Unit) {
    val ctx = LocalContext.current
    var email by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Connect your Gmail", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(
            "Progress Pal reads only your bank's card e-mails (transaction alerts and monthly e-statements) to show your loan, due date and daily balance. " +
                "It uses a Google App Password — a separate 16-letter password just for this app, which you can remove any time.",
            color = Color(0xFFBDBDBD), fontSize = 13.sp,
        )
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Card).border(1.dp, Line, RoundedCornerShape(12.dp)).padding(12.dp)) {
            Text("1. Turn on 2-Step Verification for your Google account (if it isn't on).", color = Color.White, fontSize = 13.sp)
            Text("2. Open App passwords, name it \"Progress Pal\" and tap Create.", color = Color.White, fontSize = 13.sp)
            TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/apppasswords")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }) { Text("Open App passwords ↗") }
            Text("3. Copy the 16-letter password and paste it below.", color = Color.White, fontSize = 13.sp)
        }
        OutlinedTextField(email, { email = it }, label = { Text("Gmail address") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        OutlinedTextField(pw, { pw = it }, label = { Text("App password (16 letters)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            visualTransformation = PasswordVisualTransformation())
        Button(onClick = {
            if (email.contains("@") && pw.replace(" ", "").length >= 16) { CreditCards.connect(email, pw); onDone() }
        }, enabled = email.contains("@") && pw.replace(" ", "").length >= 16, modifier = Modifier.fillMaxWidth()) { Text("Connect and sync") }
    }
}

@Composable
private fun PaymentDialog(onDone: () -> Unit) {
    var amt by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Record a card payment") },
        text = {
            Column {
                OutlinedTextField(amt, { amt = it }, label = { Text("Amount (৳)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(date, { date = it }, label = { Text("Date (yyyy-mm-dd)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val a = amt.replace(",", "").toDoubleOrNull(); val dt = runCatching { LocalDate.parse(date.trim()) }.getOrNull()
                if (a != null && a > 0 && dt != null) CreditCards.addPayment(a, dt, "Payment (recorded)")
                onDone()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

@Composable
private fun SettingsDialog(d: CardData, onDisconnect: () -> Unit, onDone: () -> Unit) {
    var domain by remember { mutableStateOf(d.bankDomain) }
    var name by remember { mutableStateOf(d.bankName) }
    var last4 by remember { mutableStateOf(d.last4) }
    var limit by remember { mutableStateOf(d.creditLimit?.let { "%.0f".format(it) } ?: "") }
    var rate by remember { mutableStateOf("%.2f".format(d.usdRate)) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Card settings") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Bank name") }, singleLine = true)
                OutlinedTextField(domain, { domain = it }, label = { Text("Bank e-mail domain") }, singleLine = true)
                OutlinedTextField(last4, { last4 = it }, label = { Text("Card's last 4 digits (opens the statement PDF)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(limit, { limit = it }, label = { Text("Credit limit (৳)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(rate, { rate = it }, label = { Text("৳ per USD for foreign alerts") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                TextButton(onClick = onDisconnect) { Text("Disconnect Gmail", color = Red) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                CreditCards.setBank(domain, name); CreditCards.setLast4(last4)
                CreditCards.setLimit(limit.replace(",", "").toDoubleOrNull())
                rate.toDoubleOrNull()?.let { CreditCards.setUsdRate(it) }
                onDone()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

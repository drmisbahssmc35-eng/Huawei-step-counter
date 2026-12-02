package com.progresspal.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.progresspal.app.data.ClaudeAnalysis
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.progresspal.app.data.AnSection
import com.progresspal.app.data.Analysis
import com.progresspal.app.ui.theme.Pal
import kotlinx.coroutines.launch

private val Indigo = Color(0xFF5B5BD6)
private val Teal = Color(0xFF14B8A6)
private val Gold = Color(0xFFF5B942)
private val Good = Color(0xFF22C55E)
private val Bad = Color(0xFFEF4444)

/** বাংলা অঙ্ক */
private fun bn(n: Any): String = n.toString().map { c -> if (c in '0'..'9') '০' + (c - '0') else c }.joinToString("")

private fun ago(ms: Long): String {
    if (ms == 0L) return "এখনো হয়নি"
    val m = (System.currentTimeMillis() - ms) / 60_000
    return when { m < 1 -> "এইমাত্র"; m < 60 -> "${bn(m)} মিনিট আগে"; m < 1440 -> "${bn(m / 60)} ঘণ্টা আগে"; else -> "${bn(m / 1440)} দিন আগে" }
}

/** বিশ্লেষণ: productivity and money analysis in Bengali, refreshed every hour. */
@Composable
fun BnAnalysisScreen(onBack: () -> Unit) {
    val d by Analysis.data.collectAsStateWithLifecycle()
    val busy by Analysis.busy.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var keyDialog by remember { mutableStateOf(false) }
    var hasKey by remember { mutableStateOf(ClaudeAnalysis.hasKey) }
    if (keyDialog) {
        var k by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { keyDialog = false },
            title = { Text("🔑 AI key (ফ্রি)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "ফ্রি: aistudio.google.com → Get API key → Create API key থেকে Google Gemini-এর ফ্রি key (AIza…) নিয়ে এখানে পেস্ট করুন। " +
                            "চাইলে Claude-এর key (sk-ant-…) দিলে Claude Opus 5.5 লিখবে (পেইড)। key শুধু এই ফোনে এনক্রিপ্ট করে রাখা হয়।" + if (hasKey) "\n\n✅ এখন একটি key দেওয়া আছে।" else "",
                        fontSize = 13.sp,
                    )
                    OutlinedTextField(k, { k = it }, singleLine = true, placeholder = { Text("AIza… / sk-ant-…") },
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = k.isNotBlank(), onClick = {
                    ClaudeAnalysis.setKey(k); hasKey = true; keyDialog = false
                    scope.launch { Analysis.refresh() }
                }) { Text("সেভ করুন") }
            },
            dismissButton = {
                Row {
                    if (hasKey) TextButton(onClick = { ClaudeAnalysis.setKey(null); hasKey = false; keyDialog = false }) { Text("key মুছুন", color = Bad) }
                    TextButton(onClick = { keyDialog = false }) { Text("বাতিল") }
                }
            },
        )
    }
    // Fresh when older than an hour.
    LaunchedEffect(Unit) { Analysis.refresh(minAgeMs = 60 * 60_000L) }

    Column(Modifier.fillMaxSize().background(Pal.c.background).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Pal.c.foreground) }
            Column(Modifier.weight(1f)) {
                Text("বিশ্লেষণ", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Pal.c.foreground)
                Text("আপডেট: ${ago(d.at)} · প্রতি ঘণ্টায় নতুন" + if (hasKey) (if (ClaudeAnalysis.isGemini) " · Gemini" else " · Claude") else "", fontSize = 12.sp, color = Pal.c.mutedForeground)
            }
            TextButton(onClick = { keyDialog = true }) { Text(if (hasKey) "🔑✓" else "🔑") }
            if (busy) CircularProgressIndicator(Modifier.padding(12.dp).size(22.dp), strokeWidth = 2.dp, color = Indigo)
            else TextButton(onClick = { scope.launch { Analysis.refresh() } }) { Text("↻ এখনই") }
        }

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            d.error?.let { e ->
                Text(e, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Bad.copy(alpha = .12f)).padding(12.dp), color = Bad, fontSize = 13.sp)
            }
            val r = d.result
            if (r == null) {
                Box(Modifier.fillMaxWidth().padding(vertical = 60.dp), contentAlignment = Alignment.Center) {
                    Text(if (busy) "আপনার সব তথ্য দেখে বিশ্লেষণ তৈরি হচ্ছে… ⏳" else if (!hasKey) "ফ্রি বিশ্লেষণের জন্য উপরে 🔑 চেপে Google AI Studio-র ফ্রি key দিন, তারপর ‘↻ এখনই’ চাপুন।" else "এখনো কোনো বিশ্লেষণ নেই। ‘↻ এখনই’ চাপুন।",
                        color = Pal.c.mutedForeground, textAlign = TextAlign.Center)
                }
                return@Column
            }
            // Headline
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(Indigo, Color(0xFF7C3AED), Teal))).padding(18.dp),
            ) {
                Text("আজকের কথা", color = Color.White.copy(alpha = .8f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(r.headline, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 27.sp)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ScoreRing("প্রোডাক্টিভিটি", r.productivity, Modifier.weight(1f)) { tab = 0 }
                    ScoreRing("আর্থিক অবস্থা", r.finance, Modifier.weight(1f)) { tab = 1 }
                }
            }
            // Tabs
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Pal.c.muted).padding(4.dp)) {
                listOf("⚡ প্রোডাক্টিভিটি", "💰 আর্থিক").forEachIndexed { i, l ->
                    Text(l, Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (tab == i) Pal.c.card else Color.Transparent)
                        .clickable { tab = i }.padding(vertical = 10.dp),
                        color = if (tab == i) Pal.c.foreground else Pal.c.mutedForeground, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                }
            }
            val s = if (tab == 0) r.productivity else r.finance
            val key = if (tab == 0) "p" else "f"
            Section(s, key, d.done, if (tab == 0) "প্রোডাক্টিভিটি বিশেষজ্ঞদের চোখে" else "মানি ম্যানেজমেন্ট বিশেষজ্ঞদের চোখে", if (tab == 0) Indigo else Teal)
            // Closing
            Text("💚 " + r.closing, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Good.copy(alpha = .10f)).padding(16.dp),
                color = Pal.c.foreground, fontSize = 15.sp, lineHeight = 23.sp)
            Text("এই বিশ্লেষণ আপনার Progress Pal ও Money Management-এর হিসাব থেকে AI দিয়ে তৈরি; গুরুত্বপূর্ণ সিদ্ধান্তের আগে নিজে যাচাই করে নিন।",
                color = Pal.c.mutedForeground, fontSize = 11.sp, modifier = Modifier.padding(bottom = 24.dp))
        }
    }
}

@Composable
private fun ScoreRing(label: String, s: AnSection, modifier: Modifier, onClick: () -> Unit) {
    val col = when { s.score >= 70 -> Good; s.score >= 45 -> Gold; else -> Bad }
    Row(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .14f)).clickable(onClick = onClick).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(54.dp)) {
                val st = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                drawArc(Color.White.copy(alpha = .25f), 0f, 360f, false, style = st)
                drawArc(col, -90f, 360f * s.score.coerceIn(0, 100) / 100f, false, style = st)
            }
            Text(bn(s.score), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(when (s.trend) { "up" -> "▲ উন্নতি"; "down" -> "▼ অবনতি"; else -> "● একই রকম" },
                color = when (s.trend) { "up" -> Color(0xFFB9F6CA); "down" -> Color(0xFFFFCDD2); else -> Color.White.copy(alpha = .8f) }, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Section(s: AnSection, key: String, done: List<String>, expertTitle: String, accent: Color) {
    Card(if (s.trend == "down") "📉 আগের তুলনায়" else "📈 আগের তুলনায়", accent) {
        Text(s.trend_text, color = Pal.c.foreground, fontSize = 15.sp, lineHeight = 23.sp)
    }
    Card("💪 আপনার সামর্থ্য", Good) { Bullets(s.strengths, "✓", Good) }
    Card("⚠️ আপনার দুর্বলতা", Bad) { Bullets(s.weaknesses, "•", Bad) }
    Card("🛠 দুর্বলতা কাটাতে করণীয়", Gold) { Bullets(s.fixes, "→", Gold) }
    Card("✅ এই সপ্তাহের কাজ", accent) {
        s.tasks.forEachIndexed { i, t ->
            val k = "$key$i"
            val ok = k in done
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { Analysis.toggleDone(k) }.padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(24.dp).clip(CircleShape).border(2.dp, accent, CircleShape).background(if (ok) accent else Color.Transparent), contentAlignment = Alignment.Center) {
                    if (ok) Text("✓", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.title, color = Pal.c.foreground.copy(alpha = if (ok) .5f else 1f), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    if (t.detail.isNotBlank()) Text(t.detail, color = Pal.c.mutedForeground, fontSize = 13.sp, lineHeight = 19.sp)
                    if (t.`when`.isNotBlank()) Text("🕒 " + t.`when`, color = accent, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(accent.copy(alpha = .10f)).border(1.dp, accent.copy(alpha = .35f), RoundedCornerShape(16.dp)).padding(16.dp)) {
        Text("🎓 $expertTitle", color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        Text("“${s.expert_view}”", color = Pal.c.foreground, fontSize = 15.sp, lineHeight = 24.sp)
    }
}

@Composable
private fun Card(title: String, accent: Color, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Pal.c.card).border(1.dp, Pal.c.border, RoundedCornerShape(16.dp)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 4.dp, height = 18.dp).clip(RoundedCornerShape(2.dp)).background(accent))
            Spacer(Modifier.width(8.dp))
            Text(title, color = Pal.c.foreground, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun Bullets(items: List<String>, mark: String, color: Color) {
    items.forEach { t ->
        Row(Modifier.padding(vertical = 4.dp)) {
            Text(mark, color = color, fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp))
            Text(t, color = Pal.c.foreground, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.weight(1f))
        }
    }
}

package com.progresspal.app.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Money Lover-style calculator for the amount: digits, 000, ., + − × ÷, C, ⌫ and =. */
object Calc {
    private val ops = setOf('+', '−', '×', '÷')
    fun hasOp(e: String) = e.drop(1).any { it in ops }

    /** Evaluates "12+3×4" with normal precedence; null when it isn't a number. */
    fun eval(expr: String): Double? {
        val e = expr.trimEnd { it in ops || it == '.' }
        if (e.isEmpty()) return null
        val nums = mutableListOf<Double>(); val opList = mutableListOf<Char>()
        var cur = StringBuilder()
        for ((i, c) in e.withIndex()) {
            if (c in ops && !(i == 0 && c == '−')) {
                nums += cur.toString().replace('−', '-').toDoubleOrNull() ?: return null
                opList += c; cur = StringBuilder()
            } else cur.append(c)
        }
        nums += cur.toString().replace('−', '-').toDoubleOrNull() ?: return null
        // × and ÷ first
        val n2 = mutableListOf(nums[0]); val o2 = mutableListOf<Char>()
        for (i in opList.indices) {
            when (opList[i]) {
                '×' -> n2[n2.lastIndex] = n2.last() * nums[i + 1]
                '÷' -> { if (nums[i + 1] == 0.0) return null; n2[n2.lastIndex] = n2.last() / nums[i + 1] }
                else -> { o2 += opList[i]; n2 += nums[i + 1] }
            }
        }
        var r = n2[0]
        for (i in o2.indices) r = if (o2[i] == '+') r + n2[i + 1] else r - n2[i + 1]
        return Math.round(r * 100) / 100.0
    }

    fun clean(v: Double): String = if (v == Math.floor(v) && !v.isInfinite()) v.toLong().toString() else v.toString()

    /** Applies one key press to the expression. */
    fun press(expr: String, key: String): String {
        val last = expr.lastOrNull()
        val segment = expr.takeLastWhile { it !in ops }
        return when (key) {
            "C" -> ""
            "⌫" -> expr.dropLast(1)
            "=" -> eval(expr)?.let { clean(it) } ?: expr
            "+", "−", "×", "÷" -> when {
                expr.isEmpty() -> expr
                last in ops || last == '.' -> expr.dropLast(1) + key
                else -> expr + key
            }
            "." -> if ('.' in segment) expr else if (segment.isEmpty()) expr + "0." else expr + "."
            "000" -> if (segment.isEmpty() || segment == "0") expr else expr + "000"
            else -> if (segment == "0") expr.dropLast(1) + key else expr + key
        }.take(40)
    }

    /** Shows the expression with thousand separators: 1288+50 → 1,288+50 */
    fun pretty(expr: String): String {
        val out = StringBuilder(); var num = StringBuilder()
        fun flush() {
            if (num.isEmpty()) return
            val s = num.toString(); val dot = s.indexOf('.')
            val int = if (dot >= 0) s.substring(0, dot) else s
            val withSep = int.reversed().chunked(3).joinToString(",").reversed()
            out.append(withSep).append(if (dot >= 0) s.substring(dot) else ""); num = StringBuilder()
        }
        for (c in expr) if (c.isDigit() || c == '.') num.append(c) else { flush(); out.append(c) }
        flush(); return out.toString()
    }
}

@Composable
fun CalcPad(expr: String, accent: Color, quick: List<Long>, onChange: (String) -> Unit, onDone: () -> Unit) {
    val keyBg = Color(0xFF2A2A2E)
    val green = Color(0xFF4CAF50)
    @Composable
    fun RowScope.Key(label: String, weight: Float = 1f, color: Color = Color.White, bg: Color = keyBg, size: Int = 24, onClick: () -> Unit) {
        Box(
            Modifier.weight(weight).fillMaxHeight().padding(3.dp).clip(RoundedCornerShape(14.dp)).background(bg).clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) { Text(label, color = color, fontSize = size.sp, fontWeight = FontWeight.Medium) }
    }
    val pending = Calc.hasOp(expr)
    Column(Modifier.fillMaxWidth().background(Color(0xFF17171A)).navigationBarsPadding().padding(6.dp)) {
        if (quick.isNotEmpty()) Row(Modifier.fillMaxWidth().height(44.dp)) {
            quick.forEach { q -> Key(Calc.pretty(q.toString()), size = 16, color = Color(0xFFBBBBBB)) { onChange(q.toString()) } }
        }
        Row(Modifier.fillMaxWidth().height(56.dp)) {
            Key("C", color = green) { onChange("") }
            Key("÷", color = green) { onChange(Calc.press(expr, "÷")) }
            Key("×", color = green) { onChange(Calc.press(expr, "×")) }
            Key("⌫", color = green) { onChange(Calc.press(expr, "⌫")) }
        }
        Row(Modifier.fillMaxWidth().height(224.dp)) {
            Column(Modifier.weight(3f).fillMaxHeight()) {
                listOf(listOf("7", "8", "9"), listOf("4", "5", "6"), listOf("1", "2", "3"), listOf("0", "000", ".")).forEach { r ->
                    Row(Modifier.fillMaxWidth().weight(1f)) { r.forEach { k -> Key(k, size = 26) { onChange(Calc.press(expr, k)) } } }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth().weight(1f)) { Key("−", color = green, size = 28) { onChange(Calc.press(expr, "−")) } }
                Row(Modifier.fillMaxWidth().weight(1f)) { Key("+", color = green, size = 28) { onChange(Calc.press(expr, "+")) } }
                Row(Modifier.fillMaxWidth().weight(2f)) {
                    Key(if (pending) "=" else "✓", bg = green, size = 30) {
                        if (pending) onChange(Calc.press(expr, "=")) else onDone()
                    }
                }
            }
        }
    }
}

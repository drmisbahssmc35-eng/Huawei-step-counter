package com.progresspal.app.money.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

private fun niceStep(raw: Double): Double {
    if (raw <= 0) return 1.0
    val mag = 10.0.pow(floor(log10(raw)))
    val n = raw / mag
    return (if (n <= 1) 1.0 else if (n <= 2) 2.0 else if (n <= 5) 5.0 else 10.0) * mag
}

@Composable
fun DonutChart(values: List<Double>, size: Dp = 140.dp, thickness: Dp = 26.dp) {
    val total = values.sum()
    Canvas(Modifier.size(size)) {
        val stroke = thickness.toPx()
        val d = this.size.minDimension - stroke
        val topLeft = Offset((this.size.width - d) / 2, (this.size.height - d) / 2)
        if (total <= 0) {
            drawArc(Color(0xFF2F4B63), 0f, 360f, false, topLeft, Size(d, d), style = Stroke(stroke))
            return@Canvas
        }
        var start = -90f
        values.forEachIndexed { i, v ->
            val sweep = (v / total * 360f).toFloat()
            drawArc(ChartColors[i % ChartColors.size], start, sweep, false, topLeft, Size(d, d), style = Stroke(stroke))
            start += sweep
        }
    }
}

@Composable
fun CumulativeChart(current: DoubleArray, average: DoubleArray, totalDays: Int, color: Color, startLabel: String, endLabel: String) {
    val tm = rememberTextMeasurer()
    val maxV = max(current.maxOrNull() ?: 0.0, average.maxOrNull() ?: 0.0).let { if (it <= 0) 1.0 else it }
    val step = niceStep(maxV / 4)
    val top = step * ceil(maxV / step)
    Canvas(Modifier.fillMaxWidth().height(200.dp)) {
        val labelW = 52.dp.toPx(); val bottomH = 22.dp.toPx()
        val w = size.width - labelW; val h = size.height - bottomH
        val style = TextStyle(color = Muted, fontSize = 10.sp)
        var v = 0.0
        while (v <= top + 1e-6) {
            val y = h - (v / top * h).toFloat()
            drawLine(Divider, Offset(0f, y), Offset(w, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            drawText(tm, Fmt.compact(v), Offset(w + 6.dp.toPx(), y - 7.dp.toPx()), style)
            v += step
        }
        fun x(i: Int) = if (totalDays <= 1) 0f else i / (totalDays - 1f) * w
        fun y(value: Double) = h - (value / top * h).toFloat()
        fun path(vals: DoubleArray): Path = Path().apply {
            vals.forEachIndexed { i, value -> if (i == 0) moveTo(x(i), y(value)) else lineTo(x(i), y(value)) }
        }
        if (average.isNotEmpty()) drawPath(path(average), Color(0xFF8A8A8A), style = Stroke(2.dp.toPx()))
        if (current.isNotEmpty()) {
            drawPath(path(current), color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            val li = current.lastIndex
            drawCircle(Color.White, 5.dp.toPx(), Offset(x(li), y(current[li])))
            drawCircle(color, 5.dp.toPx(), Offset(x(li), y(current[li])), style = Stroke(2.dp.toPx()))
        }
        drawText(tm, startLabel, Offset(0f, h + 4.dp.toPx()), style)
        val endLayout = tm.measure(endLabel, style)
        drawText(endLayout, topLeft = Offset(w - endLayout.size.width, h + 4.dp.toPx()))
    }
}

@Composable
fun BarChart(values: List<Double>, labels: List<String>, color: Color, height: Dp = 200.dp) {
    val tm = rememberTextMeasurer()
    val maxV = (values.maxOrNull() ?: 0.0).let { if (it <= 0) 1.0 else it }
    val step = niceStep(maxV / 4)
    val top = step * ceil(maxV / step)
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val labelW = 48.dp.toPx(); val bottomH = 22.dp.toPx()
        val w = size.width - labelW; val h = size.height - bottomH
        val style = TextStyle(color = Muted, fontSize = 10.sp)
        var v = 0.0
        while (v <= top + 1e-6) {
            val y = h - (v / top * h).toFloat()
            drawLine(Divider, Offset(labelW, y), Offset(size.width, y), 1.dp.toPx())
            drawText(tm, Fmt.compact(v), Offset(0f, y - 7.dp.toPx()), style)
            v += step
        }
        if (values.isEmpty()) return@Canvas
        val slot = w / values.size
        values.forEachIndexed { i, value ->
            val bh = (value / top * h).toFloat()
            val left = labelW + i * slot + slot * 0.15f
            drawRect(color, Offset(left, h - bh), Size(slot * 0.7f, bh))
            val lbl = labels.getOrNull(i) ?: ""
            val layout = tm.measure(lbl, TextStyle(color = Muted, fontSize = 9.sp), maxLines = 1)
            drawText(layout, topLeft = Offset(labelW + i * slot + (slot - layout.size.width) / 2, h + 5.dp.toPx()))
        }
    }
}

@Composable
fun Gauge(fraction: Float, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val stroke = 10.dp.toPx()
        val d = minOf(size.width - stroke * 2, (size.height - stroke) * 2)
        val topLeft = Offset((size.width - d) / 2, stroke)
        drawArc(Color(0xFF2E2E33), 180f, 180f, false, topLeft, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0) drawArc(color, 180f, 180f * f, false, topLeft, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
    }
}


/** Income bars up, expense bars down, sharing one zero line. */
@Composable
fun DivergingBarChart(income: List<Double>, expense: List<Double>, labels: List<String>, height: Dp = 260.dp) {
    val tm = rememberTextMeasurer()
    val maxV = max(income.maxOrNull() ?: 0.0, expense.maxOrNull() ?: 0.0).let { if (it <= 0) 1.0 else it }
    val step = niceStep(maxV / 2)
    val top = step * ceil(maxV / step)
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val labelW = 52.dp.toPx(); val bottomH = 22.dp.toPx()
        val w = size.width - labelW; val h = size.height - bottomH
        val mid = h / 2
        val style = TextStyle(color = Muted, fontSize = 10.sp)
        var v = 0.0
        while (v <= top + 1e-6) {
            val dy = (v / top * mid).toFloat()
            for (y in listOf(mid - dy, mid + dy)) {
                drawLine(Divider, Offset(labelW, y), Offset(size.width, y), 1.dp.toPx())
                drawText(tm, Fmt.compact(v), Offset(0f, y - 7.dp.toPx()), style)
            }
            v += step
        }
        val n = maxOf(income.size, expense.size)
        if (n == 0) return@Canvas
        val slot = w / n
        for (i in 0 until n) {
            val left = labelW + i * slot + slot * 0.12f
            val bw = slot * 0.76f
            val ih = ((income.getOrElse(i) { 0.0 }) / top * mid).toFloat()
            val eh = ((expense.getOrElse(i) { 0.0 }) / top * mid).toFloat()
            drawRect(IncomeBlue, Offset(left, mid - ih), Size(bw, ih))
            drawRect(ExpenseRed, Offset(left, mid), Size(bw, eh))
            val layout = tm.measure(labels.getOrElse(i) { "" }, TextStyle(color = Muted, fontSize = 9.sp), maxLines = 1)
            drawText(layout, topLeft = Offset(labelW + i * slot + (slot - layout.size.width) / 2, h + 5.dp.toPx()))
        }
    }
}

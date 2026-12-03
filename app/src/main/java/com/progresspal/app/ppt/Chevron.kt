package com.progresspal.app.ppt

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val ChevronBlue = listOf(Color(0xFF29C5FF), Color(0xFF0091EA))
val ChevronRed = listOf(Color(0xFFFF6B6B), Color(0xFFD50000))
private val ChevronGray = Color(0xFF4A4A4E)
private val ChevronGrayText = Color(0xFFA8A8AE)

/** Outline of segment [i] of [n]: rounded outer ends, arrow-shaped joins between segments. */
private fun segmentPath(i: Int, n: Int, w: Float, h: Float): Path {
    val seg = w / n
    val tip = minOf(h * 0.45f, seg * 0.35f)
    val l = seg * i
    val r = seg * (i + 1)
    val r0 = h / 2f
    return Path().apply {
        if (i == 0) {
            moveTo(l + r0, 0f)
        } else moveTo(l, 0f)
        // top edge to the arrow tip
        if (i == n - 1) {
            lineTo(r - r0, 0f)
            arcTo(Rect(r - 2 * r0, 0f, r, h), -90f, 180f, false)
        } else {
            lineTo(r, 0f); lineTo(r + tip, h / 2f); lineTo(r, h)
        }
        if (i == 0) {
            lineTo(l + r0, h)
            arcTo(Rect(l, 0f, l + 2 * r0, h), 90f, 180f, false)
        } else {
            lineTo(l, h); lineTo(l + tip, h / 2f); lineTo(l, 0f)
        }
        close()
    }
}

/**
 * The segmented "chevron" bar: one arrow per subtask, filled (left to right) by [fills] (0..1 each),
 * grey where still empty, with the subtask names on it.
 */
@Composable
fun ChevronBar(labels: List<String>, fills: List<Float>, colors: List<Color>, height: Dp, fontSize: Int, modifier: Modifier = Modifier) {
    val n = labels.size.coerceAtLeast(1)
    val anim = fills.mapIndexed { i, f ->
        val a by animateFloatAsState(f.coerceIn(0f, 1f), tween(700), label = "chev$i"); a
    }
    Box(modifier.fillMaxWidth().height(height)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height; val seg = w / n
            for (i in 0 until n) {
                val p = segmentPath(i, n, w, h)
                drawPath(p, ChevronGray)
                val f = anim.getOrElse(i) { 0f }
                if (f > 0f) clipPath(p) {
                    val l = seg * i
                    val fillW = if (f >= 1f) seg + h else seg * f
                    drawRect(
                        Brush.verticalGradient(listOf(colors[0], colors[1]), 0f, h),
                        Offset(l - 1f, 0f), Size(fillW + 1f, h)
                    )
                    // soft gloss on the top half
                    drawRect(
                        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), 0f, h * 0.55f),
                        Offset(l - 1f, 0f), Size(fillW + 1f, h * 0.55f)
                    )
                }
            }
            // dark seams between arrows, like the reference design
            for (i in 1 until n) {
                val x = seg * i
                val tip = minOf(h * 0.45f, seg * 0.35f)
                val seam = Path().apply { moveTo(x, 0f); lineTo(x + tip, h / 2f); lineTo(x, h) }
                drawPath(seam, Color.Black, style = Stroke(width = h * 0.09f))
            }
        }
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            for (i in 0 until n) {
                val filled = anim.getOrElse(i) { 0f } >= 0.5f
                Text(
                    labels.getOrElse(i) { "" },
                    Modifier.weight(1f).padding(start = if (i == 0) 6.dp else 12.dp, end = 4.dp),
                    color = if (filled) Color.White else ChevronGrayText,
                    fontWeight = if (filled) FontWeight.Bold else FontWeight.Medium,
                    fontSize = fontSize.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

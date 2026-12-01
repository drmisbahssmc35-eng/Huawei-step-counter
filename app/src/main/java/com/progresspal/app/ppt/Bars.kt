package com.progresspal.app.ppt

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp

/** A bright two-stop gradient made from one colour: a lighter tint flowing into the full colour. */
fun vivid(base: Color): List<Color> = listOf(lerp(base, Color.White, 0.30f), base)

// Bright, high-contrast pairs used across the app.
val ProgressDefault = listOf(Color(0xFF00E5FF), Color(0xFF2979FF))
val TimeNormal = listOf(Color(0xFFB388FF), Color(0xFFFF4081))
val TimeOverdue = listOf(Color(0xFFFF5252), Color(0xFFD50000))

/** Time bar colour: orange at the start, turning red as the time runs out. */
fun timeColors(frac: Float): List<Color> {
    val c = lerp(Color(0xFFFF9800), Color(0xFFE53935), frac.coerceIn(0f, 1f))
    return listOf(lerp(c, Color.White, 0.18f), c)
}
val TimeDone = listOf(Color(0xFF64FFDA), Color(0xFF00C853))
val OverallColors = listOf(Color(0xFF00E5FF), Color(0xFF00E676))

/**
 * A glossy 3D pill with a soft glow: horizontal colour gradient, a white highlight band on
 * top (gloss), a darker bottom edge (depth) and translucent halos around it (glow).
 */
fun DrawScope.drawGlowBar(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    colors: List<Color>,
    glow: Boolean = false
) {
    if (width <= 0f || height <= 0f) return
    val r = height / 2f
    val glowColor = colors.last()
    if (glow) {
        for (k in 4 downTo 1) {
            val spread = k * height * 0.16f
            drawRoundRect(
                glowColor.copy(alpha = 0.09f),
                Offset(left - spread, top - spread),
                Size(width + 2 * spread, height + 2 * spread),
                CornerRadius(r + spread)
            )
        }
    }
    // Body
    drawRoundRect(
        Brush.horizontalGradient(colors, startX = left, endX = left + width),
        Offset(left, top), Size(width, height), CornerRadius(r)
    )
    // Depth: darker lower edge
    drawRoundRect(
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.55f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.30f),
            startY = top,
            endY = top + height
        ),
        Offset(left, top), Size(width, height), CornerRadius(r)
    )
    // Gloss: highlight band across the top
    val gTop = top + height * 0.10f
    val gH = height * 0.42f
    val gW = (width - r).coerceAtLeast(0f)
    if (gW > 0f) {
        drawRoundRect(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.60f), Color.White.copy(alpha = 0.04f)),
                startY = gTop,
                endY = gTop + gH
            ),
            Offset(left + r * 0.5f, gTop), Size(gW, gH), CornerRadius(gH / 2f)
        )
    }
}

/** A recessed track with an inner shadow along its top edge, so bars look sunk into the card. */
fun DrawScope.drawTrack(left: Float, top: Float, width: Float, height: Float, color: Color) {
    val r = height / 2f
    drawRoundRect(color, Offset(left, top), Size(width, height), CornerRadius(r))
    drawRoundRect(
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.28f),
            0.45f to Color.Transparent,
            startY = top,
            endY = top + height
        ),
        Offset(left, top), Size(width, height), CornerRadius(r)
    )
}

/** Animated glossy progress bar. */
@Composable
fun GradientBar(
    fraction: Float,
    colors: List<Color>,
    height: Dp,
    modifier: Modifier = Modifier,
    track: Color? = null,
    glow: Boolean = false
) {
    val target = fraction.coerceIn(0f, 1f)
    val f by animateFloatAsState(target, tween(700), label = "bar")
    val trackColor = track ?: if (LocalDark.current) Color(0xFF080B16) else Color(0xFFDDE2EF)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
    ) {
        drawTrack(0f, 0f, size.width, size.height, trackColor)
        if (target > 0f) {
            val w = maxOf(size.width * f, size.height)
            drawGlowBar(0f, 0f, w, size.height, colors, glow)
        }
    }
}

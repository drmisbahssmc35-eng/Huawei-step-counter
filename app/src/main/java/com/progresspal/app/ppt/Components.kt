package com.progresspal.app.ppt

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TrackColor = Color(0x33FFFFFF)
private val Cyan = Color(0xFF00B0FF)
private val Orange = Color(0xFFFFA726)
private val Green = Color(0xFF00E676)
private val Red = Color(0xFFFF1744)
private val Violet = Color(0xFFB388FF)
private val SkyBlue = Color(0xFF40C4FF)

private val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
fun formatDateTime(ms: Long): String = dateFmt.format(Date(ms))

@Composable
fun GradientBar(fraction: Float, colors: List<Color>, height: Dp, modifier: Modifier = Modifier) {
    val f = fraction.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(height / 2)
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(TrackColor)
    ) {
        if (f > 0f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(f)
                    .clip(shape)
                    .background(Brush.horizontalGradient(colors))
            )
        }
    }
}

/**
 * The two bars every item shows:
 *  1. completion progress bar (with percent)
 *  2. directly below it, a time bar with Passed / Left in DD:HH:MM:SS
 */
@Composable
fun ProgressBlock(node: Node, progress: Float, now: Long, big: Boolean = false) {
    val total = maxOf(1L, node.endMs - node.startMs)
    val elapsed = (now - node.startMs).coerceIn(0L, total)
    val remaining = (node.endMs - now).coerceIn(0L, total)
    val complete = progress >= 1f
    val overdue = !complete && now > node.endMs
    val notStarted = now < node.startMs

    val progressColors = listOf(Cyan, lerp(Orange, Green, progress.coerceIn(0f, 1f)))
    val timeColors = when {
        complete -> listOf(Color(0xFF546E7A), Color(0xFF78909C))
        overdue -> listOf(Color(0xFFFF8A80), Red)
        else -> listOf(SkyBlue, Violet)
    }
    val mono = FontFamily.Monospace

    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Progress",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(percentText(progress), fontWeight = FontWeight.Bold, fontSize = if (big) 18.sp else 14.sp)
        }
        Spacer(Modifier.height(4.dp))
        GradientBar(progress, progressColors, if (big) 18.dp else 14.dp)
        Spacer(Modifier.height(8.dp))
        GradientBar(elapsed.toFloat() / total.toFloat(), timeColors, if (big) 10.dp else 8.dp)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "Passed ${formatDhms(elapsed)}",
                fontFamily = mono,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Left ${formatDhms(remaining)}",
                fontFamily = mono,
                fontSize = 11.sp,
                color = if (overdue) Color(0xFFFF8A80) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val status = when {
            complete -> "Completed" to Green
            overdue -> "Overdue by ${formatDhms(now - node.endMs)}" to Color(0xFFFF8A80)
            notStarted -> "Starts in ${formatDhms(node.startMs - now)}" to Orange
            else -> null
        }
        if (status != null) {
            Text(status.first, fontFamily = mono, fontSize = 11.sp, color = status.second, fontWeight = FontWeight.SemiBold)
        }
        Text(
            "${formatDateTime(node.startMs)}  →  ${formatDateTime(node.endMs)}",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun NodeCard(
    node: Node,
    tree: Tree,
    now: Long,
    onOpen: () -> Unit,
    onToggleDone: (Boolean) -> Unit
) {
    val progress = tree.progress(node)
    val childCount = tree.kids(node.id).size
    val isLeaf = childCount == 0
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isLeaf) {
                    Checkbox(checked = node.done, onCheckedChange = onToggleDone)
                }
                Column(Modifier.weight(1f)) {
                    Text(node.title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        if (isLeaf) levelNames[tree.depth(node.id)] else
                            "${levelNames[tree.depth(node.id)]} • $childCount item${if (childCount == 1) "" else "s"}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open")
            }
            Spacer(Modifier.height(10.dp))
            ProgressBlock(node, progress, now)
        }
    }
}

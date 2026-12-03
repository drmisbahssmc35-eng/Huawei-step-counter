package com.progresspal.app.ppt

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Text colours that stay readable on both the night and the day background. */
@Composable fun goodText() = if (LocalDark.current) Color(0xFF00E676) else Color(0xFF1B7F3B)
@Composable fun badText() = if (LocalDark.current) Color(0xFFFF6E6E) else Color(0xFFC62828)
@Composable fun warnText() = if (LocalDark.current) Color(0xFFFFAB40) else Color(0xFFE65100)
@Composable fun passedColor() = if (LocalDark.current) Color(0xFFC3A6FF) else Color(0xFF6A3DE8)
@Composable fun leftColor() = if (LocalDark.current) Color(0xFF40E0FF) else Color(0xFF0277BD)

private val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
fun formatDateTime(ms: Long): String = dateFmt.format(Date(ms))

// ---- 3D card look -------------------------------------------------------------------------

/**
 * A raised 3D card: soft coloured glow around it, light-to-dark gradient face,
 * a glossy highlight on the top edge and a gradient rim in the [accent] colour.
 */
@Composable
fun Modifier.card3D(accent: Color, radius: Dp = 22.dp): Modifier {
    val dark = LocalDark.current
    val shape = RoundedCornerShape(radius)
    val faceTop = if (dark) Color(0xFF1E2542) else Color.White
    val faceBottom = if (dark) Color(0xFF121830) else Color(0xFFF0F3FB)
    return this
        .shadow(if (dark) 1.dp else 3.dp, shape)
        .clip(shape)
        .background(Brush.verticalGradient(listOf(faceTop, faceBottom)))
        .border(
            1.2.dp,
            Brush.linearGradient(listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.20f), accent.copy(alpha = 0.55f))),
            shape
        )
        .drawWithContent {
            drawContent()
            // Gloss along the top edge
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (dark) 0.07f else 0.35f),
                    0.18f to Color.Transparent
                )
            )
        }
}

/** Round glossy badge with the first letter of the title, in the project's colour. */
@Composable
fun ProjectAvatar(title: String, accent: Color, size: Dp = 46.dp) {
    val letter = title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        Modifier
            .size(size)
            .shadow(2.dp, CircleShape)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(lerp(accent, Color.White, 0.35f), accent, lerp(accent, Color.Black, 0.25f))))
            .drawWithContent {
                drawContent()
                drawOval(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), endY = this.size.height * 0.5f),
                    topLeft = Offset(this.size.width * 0.18f, this.size.height * 0.06f),
                    size = Size(this.size.width * 0.64f, this.size.height * 0.40f)
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(letter, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.42f).sp)
    }
}

// ---- Time shown as labelled units ----------------------------------------------------------

/** "90d 23h 13m 20s" with bold numbers and small unit letters, so every number's unit is clear. */
fun unitText(ms: Long, color: Color): AnnotatedString {
    val t = maxOf(0L, ms) / 1000
    val d = t / 86400
    val parts = buildList {
        if (d > 0) add(d.toString() to "d")
        add(String.format(Locale.US, "%02d", (t % 86400) / 3600) to "h")
        add(String.format(Locale.US, "%02d", (t % 3600) / 60) to "m")
        add(String.format(Locale.US, "%02d", t % 60) to "s")
    }
    return buildAnnotatedString {
        parts.forEachIndexed { i, (num, unit) ->
            withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = color)) { append(num) }
            withStyle(SpanStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = color.copy(alpha = 0.75f))) {
                append(unit)
            }
            if (i < parts.lastIndex) append(" ")
        }
    }
}

/** One compact line: label on the left, "90d 23h 13m 20s" on the right. */
@Composable
fun TimeRow(label: String, ms: Long, color: Color, big: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color, modifier = Modifier.weight(1f))
        Text(
            unitText(ms, color),
            style = TextStyle(fontFeatureSettings = "tnum"),
            fontSize = if (big) 15.sp else 13.sp
        )
    }
}

/**
 * The two bars every item shows:
 *  1. completion progress bar (with percent)
 *  2. right under it, a thin time bar, then one line with the time left
 */
@Composable
fun ProgressBlock(
    node: Node,
    progress: Float,
    completedAt: Long?,
    now: Long,
    big: Boolean = false,
    accent: Color = ProgressDefault.last(),
    dateKnown: Boolean = true,
    onSetCompleted: ((Long) -> Unit)? = null,
    tree: Tree? = null,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Once complete, the clock stops at the completion time.
    val clock = completedAt ?: now
    val total = maxOf(1L, node.endMs - node.startMs)
    val elapsed = (clock - node.startMs).coerceIn(0L, total)
    val remaining = (node.endMs - clock).coerceIn(0L, total)
    val complete = completedAt != null
    val overdue = !complete && now > node.endMs
    val notStarted = !complete && now < node.startMs
    val timeColors = when {
        complete -> TimeDone
        overdue -> TimeOverdue
        else -> timeColors(elapsed.toFloat() / total.toFloat())
    }

    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("PROGRESS", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(percentText(progress), fontWeight = FontWeight.ExtraBold, fontSize = if (big) 20.sp else 16.sp, color = lerp(accent, MaterialTheme.colorScheme.onSurface, 0.25f))
        }
        Spacer(Modifier.height(4.dp))
        val kids = tree?.kids(node.id).orEmpty()
        if (tree != null && kids.isNotEmpty()) {
            // Segmented chevron bars: one arrow per subtask (blue = work done, red = time used)
            val labels = kids.map { it.title }
            ChevronBar(labels, kids.map { tree.progress(it) }, ChevronBlue, if (big) 34.dp else 28.dp, if (big) 12 else 10)
            Spacer(Modifier.height(2.dp))
            ChevronBar(labels, kids.map { k ->
                val kc = tree.completedAt(k) ?: now
                val kt = maxOf(1L, k.endMs - k.startMs)
                ((kc - k.startMs).toFloat() / kt).coerceIn(0f, 1f)
            }, ChevronRed, if (big) 26.dp else 22.dp, if (big) 10 else 9)
        } else {
            // Work progress bar with the time bar tucked right under it
            GradientBar(progress, vivid(accent), if (big) 18.dp else 14.dp)
            Spacer(Modifier.height(4.dp))
            GradientBar(elapsed.toFloat() / total.toFloat(), timeColors, if (big) 9.dp else 7.dp)
        }
        Spacer(Modifier.height(5.dp))
        when {
            complete -> Text(
                (if (dateKnown) "✓ Completed ${formatDateTime(completedAt!!)}" else "✓ Completed · date not recorded") +
                    if (onSetCompleted != null) (if (dateKnown) "  ✎" else " — tap to set it") else "",
                fontSize = 12.sp, color = if (dateKnown) goodText() else warnText(), fontWeight = FontWeight.SemiBold,
                modifier = if (onSetCompleted != null) Modifier.clickable {
                    pickDateTime(ctx, if (dateKnown) completedAt!! else minOf(now, node.endMs)) { t -> onSetCompleted(minOf(t, System.currentTimeMillis())) }
                } else Modifier,
            )
            overdue -> TimeRow("⚠ Overdue by", now - node.endMs, badText(), big)
            // Before its scheduled start nothing counts down: the full time waits for the start.
            notStarted -> {
                Text("🗓 Scheduled · starts ${formatDateTime(node.startMs)}", fontSize = 12.sp, color = warnText(), fontWeight = FontWeight.SemiBold)
                TimeRow("⏸ Time (starts at the scheduled time)", total, leftColor(), big)
            }
            else -> TimeRow("⏱ Time left", remaining, leftColor(), big)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "${formatDateTime(node.startMs)}  →  ${formatDateTime(node.endMs)}",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ItemMenu(showAnalytics: Boolean, onAnalytics: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onCopy: () -> Unit = {}, onMove: () -> Unit = {}) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "Options")
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (showAnalytics) {
                DropdownMenuItem(text = { Text("📊  Analytics") }, onClick = { menu = false; onAnalytics() })
            }
            DropdownMenuItem(text = { Text("✏️  Edit") }, onClick = { menu = false; onEdit() })
            DropdownMenuItem(text = { Text("📋  Copy to…") }, onClick = { menu = false; onCopy() })
            DropdownMenuItem(text = { Text("➡️  Move to…") }, onClick = { menu = false; onMove() })
            DropdownMenuItem(text = { Text("🗑️  Delete") }, onClick = { menu = false; onDelete() })
        }
    }
}

@Composable
fun NodeCard(
    node: Node,
    tree: Tree,
    now: Long,
    onOpen: () -> Unit,
    onToggleDone: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAnalytics: () -> Unit,
    onSetDoneAt: (Long) -> Unit = {},
    onCopy: () -> Unit = {},
    onMove: () -> Unit = {},
) {
    val progress = tree.progress(node)
    val childCount = tree.kids(node.id).size
    val isLeaf = childCount == 0
    val depth = tree.depth(node.id)
    val accent = Color(colorOf(tree.root(node)))
    Column(
        Modifier
            .fillMaxWidth()
            .card3D(accent)
            .clickable { onOpen() }
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isLeaf && depth > 0) {
                Checkbox(
                    checked = node.done,
                    onCheckedChange = onToggleDone,
                    colors = CheckboxDefaults.colors(checkedColor = accent, checkmarkColor = Color.White)
                )
            } else {
                ProjectAvatar(node.title, accent)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(node.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        levelNames[depth].uppercase(Locale.US),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(accent)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    if (!isLeaf) {
                        Text(
                            "  $childCount item${if (childCount == 1) "" else "s"} inside",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            ItemMenu(!isLeaf, onAnalytics, onEdit, onDelete, onCopy, onMove)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open", tint = accent)
        }
        if (isLeaf && depth == 0) {
            // A project with nothing inside can still be ticked off directly.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = node.done,
                    onCheckedChange = onToggleDone,
                    colors = CheckboxDefaults.colors(checkedColor = accent, checkmarkColor = Color.White)
                )
                Text("Mark project complete", fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        ProgressBlock(node, progress, tree.completedAt(node), now, accent = accent, dateKnown = tree.dateKnown(node),
            onSetCompleted = if (isLeaf && node.done) onSetDoneAt else null, tree = tree)
    }
}

/** Card in the dashboard's "Completed projects" section: expected end vs actual completion. */
@Composable
fun CompletedCard(
    node: Node,
    completedAt: Long,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAnalytics: () -> Unit,
    dateKnown: Boolean = true,
    onCopy: () -> Unit = {},
    onMove: () -> Unit = {},
) {
    val accent = Color(colorOf(node))
    val diff = completedAt - node.endMs
    Column(
        Modifier
            .fillMaxWidth()
            .card3D(Color(0xFF00C853))
            .clickable { onOpen() }
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProjectAvatar(node.title, accent)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(node.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "✓ COMPLETED",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = Color.White,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF00A844))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            ItemMenu(true, onAnalytics, onEdit, onDelete, onCopy, onMove)
        }
        Spacer(Modifier.height(10.dp))
        GradientBar(1f, TimeDone, 12.dp)
        Spacer(Modifier.height(10.dp))
        LabelValue("Started", formatDateTime(node.startMs))
        LabelValue("Expected", formatDateTime(node.endMs))
        LabelValue("Completed", if (dateKnown) formatDateTime(completedAt) else "not recorded — open the ticked items to set it")
        Spacer(Modifier.height(8.dp))
        when {
            !dateKnown -> {}
            diff > 60_000L -> TimeRow("Late by", diff, badText())
            diff < -60_000L -> TimeRow("Early by", -diff, goodText())
            else -> Text("Right on time", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = goodText())
        }
    }
}

@Composable
fun LabelValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(84.dp))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

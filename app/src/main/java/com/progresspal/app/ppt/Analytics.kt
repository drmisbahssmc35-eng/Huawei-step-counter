package com.progresspal.app.ppt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val StepLight = Color(0xFF90CAF9)
private val StepDark = Color(0xFF0B2A5B)
private val StairLine = Color(0xFF64B5F6)
private val OverdueRed = Color(0xFFFF5252)
private val DoneGreen = Color(0xFF00E676)

private val shortFmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
private fun shortDate(ms: Long): String = shortFmt.format(Date(ms))

/** Light blue on the first step, deep navy on the last — like the staircase template. */
private fun stepColor(i: Int, n: Int): Color = lerp(StepLight, StepDark, if (n <= 1) 1f else i / (n - 1f))

/**
 * Analytics for one item (normally a project). Its children become the steps of a
 * staircase, ordered by due time; the climber stands on the last step completed in a row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(node: Node, tree: Tree, now: Long, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val steps = tree.kids(node.id).sortedWith(compareBy({ it.endMs }, { it.startMs }))
    val stepName = levelNames[(tree.depth(node.id) + 1).coerceAtMost(MAX_DEPTH)]

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Analytics", fontWeight = FontWeight.Bold)
                        Text(
                            node.title,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SummaryCard(node, tree, steps, now, stepName) }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("STAIRCASE DIAGRAM", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        Text(
                            "Each step is a ${stepName.lowercase(Locale.US)}, in order of due time. Tap a step to open it.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        if (steps.isEmpty()) {
                            Text(
                                "Add a ${stepName.lowercase(Locale.US)} to build the staircase.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp)
                            )
                        } else {
                            Staircase(steps, tree, now, onOpen)
                        }
                    }
                }
            }

            if (steps.isNotEmpty()) {
                item {
                    Text(
                        "$stepName timeline",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(steps.size, key = { steps[it].id }) { i ->
                    TimelineRow(i, steps.size, steps[i], tree, now) { onOpen(steps[i].id) }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(node: Node, tree: Tree, steps: List<Node>, now: Long, stepName: String) {
    val progress = tree.progress(node)
    val completedAt = tree.completedAt(node)
    val total = maxOf(1L, node.endMs - node.startMs)
    val timeFrac = (((completedAt ?: now) - node.startMs).toFloat() / total).coerceIn(0f, 1f)

    val done = steps.count { tree.completedAt(it) != null }
    val overdue = steps.count { tree.completedAt(it) == null && now > it.endMs }
    val active = steps.size - done - overdue

    val (verdict, color) = when {
        completedAt != null -> "Completed ${formatDateTime(completedAt)}" to goodText()
        now > node.endMs -> "Overdue by ${formatDhms(now - node.endMs)}" to badText()
        progress - timeFrac > 0.05f -> "Ahead of schedule" to goodText()
        timeFrac - progress > 0.05f -> "Behind schedule" to warnText()
        else -> "On track" to MaterialTheme.colorScheme.primary
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("${steps.size}", "${stepName}s", Color(0xFF3949AB), Modifier.weight(1f))
                StatTile("$done", "Done", Color(0xFF00897B), Modifier.weight(1f))
                StatTile("$active", "Active", Color(0xFF1E88E5), Modifier.weight(1f))
                StatTile("$overdue", "Overdue", Color(0xFFD84315), Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("Work done", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(percentText(progress), fontWeight = FontWeight.Bold)
            }
            GradientBar(progress, listOf(Color(0xFF00B0FF), lerp(Color(0xFFFFA726), DoneGreen, progress)), 14.dp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("Time used", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(percentText(timeFrac), fontWeight = FontWeight.Bold)
            }
            GradientBar(timeFrac, listOf(Color(0xFF40C4FF), Color(0xFFB388FF)), 8.dp)
            Spacer(Modifier.height(10.dp))
            Text(verdict, color = color, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, color: Color, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Text(label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Staircase(steps: List<Node>, tree: Tree, now: Long, onOpen: (Long) -> Unit) {
    val n = steps.size
    // The climber stands on the last step of the unbroken run of completed steps from the bottom.
    val climbed = steps.indexOfFirst { tree.completedAt(it) == null }.let { if (it < 0) n else it }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stepH = 62.dp
        val leftPad = 46.dp
        val topPad = 52.dp
        val boxW = (maxWidth * 0.62f).coerceAtMost(260.dp)
        val shift = if (n > 1) ((maxWidth - leftPad - boxW) / (n - 1)).coerceIn(0.dp, 48.dp) else 0.dp
        val totalH = topPad + stepH * n + 4.dp
        fun x(i: Int) = leftPad + shift * i
        fun yTop(i: Int) = topPad + stepH * (n - 1 - i)

        Box(
            Modifier
                .fillMaxWidth()
                .height(totalH)
        ) {
            Canvas(Modifier.matchParentSize()) {
                val gap = 6.dp.toPx()
                val bottom = totalH.toPx()
                val path = Path().apply {
                    moveTo(0f, bottom)
                    lineTo(x(0).toPx() - gap, bottom)
                    for (i in 0 until n) {
                        lineTo(x(i).toPx() - gap, yTop(i).toPx())
                        val nextX = if (i < n - 1) x(i + 1).toPx() - gap else (x(i) + boxW).toPx()
                        lineTo(nextX, yTop(i).toPx())
                    }
                }
                drawPath(path, StairLine, style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Miter))

                val (feetX, feetY) = when {
                    climbed == 0 -> (x(0).toPx() - gap - 18.dp.toPx()) to bottom
                    climbed < n -> (x(climbed).toPx() - gap - 18.dp.toPx()) to yTop(climbed - 1).toPx()
                    else -> (x(n - 1).toPx() + 22.dp.toPx()) to yTop(n - 1).toPx()
                }
                drawClimber(feetX, feetY)
            }

            steps.forEachIndexed { i, s ->
                StepBox(
                    index = i,
                    n = n,
                    node = s,
                    tree = tree,
                    now = now,
                    modifier = Modifier
                        .offset(x = x(i), y = yTop(i) + 8.dp)
                        .width(boxW)
                        .height(stepH - 12.dp),
                    onClick = { onOpen(s.id) }
                )
            }

            if (climbed == n) {
                Text(
                    "🏆",
                    fontSize = 30.sp,
                    modifier = Modifier.offset(x = x(n - 1) + 56.dp, y = yTop(n - 1) - 42.dp)
                )
            }
        }
    }
}

/** A small businessman with a briefcase, walking right, feet centred at ([cx], [feetY]). */
private fun DrawScope.drawClimber(cx: Float, feetY: Float) {
    val u = 1.dp.toPx()
    val suit = Color(0xFF1A237E)
    val skin = Color(0xFFFFCC9C)
    val hair = Color(0xFF3E2723)
    val case = Color(0xFFD84315)

    // Legs (mid-stride) and shoes
    drawLine(suit, Offset(cx, feetY - 17 * u), Offset(cx - 6 * u, feetY - 2 * u), 4.5f * u, StrokeCap.Round)
    drawLine(suit, Offset(cx, feetY - 17 * u), Offset(cx + 7 * u, feetY - 4 * u), 4.5f * u, StrokeCap.Round)
    drawLine(Color.Black, Offset(cx - 9 * u, feetY - 1 * u), Offset(cx - 4 * u, feetY - 1 * u), 3 * u, StrokeCap.Round)
    drawLine(Color.Black, Offset(cx + 6 * u, feetY - 3 * u), Offset(cx + 11 * u, feetY - 3 * u), 3 * u, StrokeCap.Round)
    // Jacket, shirt and tie
    drawRoundRect(suit, Offset(cx - 7 * u, feetY - 35 * u), Size(14 * u, 20 * u), CornerRadius(4 * u))
    drawLine(Color.White, Offset(cx + 1 * u, feetY - 34 * u), Offset(cx + 1 * u, feetY - 27 * u), 3 * u)
    drawLine(Color(0xFFE53935), Offset(cx + 1 * u, feetY - 33 * u), Offset(cx + 1 * u, feetY - 25 * u), 1.5f * u)
    // Arm reaching forward
    drawLine(suit, Offset(cx + 4 * u, feetY - 31 * u), Offset(cx + 13 * u, feetY - 24 * u), 4 * u, StrokeCap.Round)
    drawCircle(skin, 2 * u, Offset(cx + 14 * u, feetY - 23 * u))
    // Back arm holding the briefcase
    drawLine(suit, Offset(cx - 5 * u, feetY - 31 * u), Offset(cx - 11 * u, feetY - 22 * u), 4 * u, StrokeCap.Round)
    drawRoundRect(case, Offset(cx - 19 * u, feetY - 21 * u), Size(12 * u, 9 * u), CornerRadius(1.5f * u))
    drawLine(Color(0xFF8D2B0B), Offset(cx - 15 * u, feetY - 21 * u), Offset(cx - 11 * u, feetY - 21 * u), 2 * u)
    // Head and hair
    drawCircle(skin, 5.5f * u, Offset(cx + 1 * u, feetY - 40 * u))
    drawArc(hair, 180f, 200f, true, Offset(cx - 5 * u, feetY - 46.5f * u), Size(12 * u, 9 * u))
}

@Composable
private fun StepBox(index: Int, n: Int, node: Node, tree: Tree, now: Long, modifier: Modifier, onClick: () -> Unit) {
    val bg = stepColor(index, n)
    val fg = if (bg.luminance() > 0.4f) StepDark else Color.White
    val done = tree.completedAt(node) != null
    val overdue = !done && now > node.endMs
    val shape = RoundedCornerShape(6.dp)
    val sub = when {
        done -> "✓ Done"
        overdue -> "⚠ Overdue • ${percentText(tree.progress(node))}"
        else -> "${percentText(tree.progress(node))} • due ${shortDate(node.endMs)}"
    }
    Row(
        modifier
            .clip(shape)
            .background(bg)
            .then(if (overdue) Modifier.border(2.dp, OverdueRed, shape) else Modifier)
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(String.format(Locale.US, "%02d", index + 1), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = fg)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(node.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, fontSize = 11.sp, color = fg.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TimelineRow(index: Int, n: Int, node: Node, tree: Tree, now: Long, onClick: () -> Unit) {
    val completedAt = tree.completedAt(node)
    val color = stepColor(index, n)
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(color)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    String.format(Locale.US, "%02d", index + 1),
                    fontWeight = FontWeight.ExtraBold,
                    color = if (color.luminance() > 0.4f) StepDark else Color.White
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(node.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                LabelValue("Expected", formatDateTime(node.endMs))
                if (completedAt != null) {
                    LabelValue("Completed", formatDateTime(completedAt))
                    val diff = completedAt - node.endMs
                    Text(
                        if (diff > 60_000L) "Late by ${formatDhms(diff)}" else "On time",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (diff > 60_000L) badText() else goodText()
                    )
                } else {
                    LabelValue("Progress", percentText(tree.progress(node)))
                    if (now > node.endMs) {
                        Text("Overdue by ${formatDhms(now - node.endMs)}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = badText())
                    }
                }
            }
        }
    }
}

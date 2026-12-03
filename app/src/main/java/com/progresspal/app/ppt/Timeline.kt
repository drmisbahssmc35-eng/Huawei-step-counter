package com.progresspal.app.ppt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.floor

private const val SEC = 1_000L
private const val MIN = 60 * SEC
private const val HOUR = 60 * MIN
private const val DAY = 24 * HOUR

/** Evenly spaced tick sizes, from 10 milliseconds up to two weeks. */
private val fixedSteps = listOf(
    10L, 20L, 50L, 100L, 200L, 500L,
    SEC, 2 * SEC, 5 * SEC, 10 * SEC, 15 * SEC, 30 * SEC,
    MIN, 2 * MIN, 5 * MIN, 10 * MIN, 15 * MIN, 30 * MIN,
    HOUR, 2 * HOUR, 3 * HOUR, 6 * HOUR, 12 * HOUR,
    DAY, 2 * DAY, 7 * DAY, 14 * DAY
)

/** Calendar-month tick sizes for when the view spans months or years. */
private val monthSteps = listOf(1, 2, 3, 6, 12, 24, 60, 120)

/** Most zoomed-in: 0.05 ms per pixel. Most zoomed-out: about 50 years across the chart. */
private const val MIN_MS_PER_PX = 0.05
private const val MAX_SPAN_MS = 50.0 * 365 * DAY

private fun fmt(p: String) = SimpleDateFormat(p, Locale.getDefault())
private val fMillis = fmt("ss.SSS's'")
private val fSeconds = fmt("h:mm:ss")
private val fMinutes = fmt("h:mm a")
private val fHours = fmt("h a")
private val fDayNum = fmt("EEE d")
private val fDayMonth = fmt("d MMM")
private val fMonth = fmt("MMM")
private val fYear = fmt("yyyy")
private val fMajorDay = fmt("EEEE, d MMMM yyyy")
private val fMajorMonth = fmt("MMMM yyyy")
private val fNow = fmt("h:mm:ss a")
private val fRange = fmt("d MMM yyyy")
private val fRangeTime = fmt("d MMM, h:mm a")

/** Minor ticks along the bottom row of the date header. */
private class Minor(val t: Long, val next: Long, val label: String)

/** Chosen tick size: either a fixed number of ms or a number of calendar months. */
private class Scale(val stepMs: Long?, val months: Int, val majorField: Int?)

private fun scaleFor(minGapMs: Double): Scale {
    val step = fixedSteps.firstOrNull { it >= minGapMs }
    if (step != null) {
        val major = if (step < DAY) Calendar.DAY_OF_MONTH else Calendar.MONTH
        return Scale(step, 0, major)
    }
    val months = monthSteps.firstOrNull { it * 30.0 * DAY >= minGapMs } ?: monthSteps.last()
    return Scale(null, months, if (months < 12) Calendar.YEAR else null)
}

private fun minorTicks(from: Double, to: Double, sc: Scale): List<Minor> {
    val out = ArrayList<Minor>()
    val step = sc.stepMs
    if (step != null) {
        val off = TimeZone.getDefault().getOffset(from.toLong()).toLong()
        var t = (floor((from + off) / step) * step).toLong() - off
        while (t <= to && out.size < 600) {
            val d = Date(t)
            val label = when {
                step < SEC -> fMillis.format(d)
                step < MIN -> fSeconds.format(d)
                step < HOUR -> fMinutes.format(d)
                step < DAY -> if (step % HOUR == 0L) fHours.format(d) else fMinutes.format(d)
                step < 7 * DAY -> fDayNum.format(d)
                else -> fDayMonth.format(d)
            }
            out.add(Minor(t, t + step, label))
            t += step
        }
        return out
    }
    val c = Calendar.getInstance().apply {
        timeInMillis = from.toLong()
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    while ((c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH)) % sc.months != 0) c.add(Calendar.MONTH, -1)
    while (c.timeInMillis <= to && out.size < 600) {
        val t = c.timeInMillis
        val label = if (sc.months >= 12) fYear.format(c.time) else fMonth.format(c.time)
        c.add(Calendar.MONTH, sc.months)
        out.add(Minor(t, c.timeInMillis, label))
    }
    return out
}

/** Big date bands along the top row of the header (each day, month or year). */
private fun majorTicks(from: Double, to: Double, field: Int): List<Minor> {
    val out = ArrayList<Minor>()
    val c = Calendar.getInstance().apply {
        timeInMillis = from.toLong()
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        if (field != Calendar.DAY_OF_MONTH) set(Calendar.DAY_OF_MONTH, 1)
        if (field == Calendar.YEAR) set(Calendar.MONTH, 0)
    }
    while (c.timeInMillis <= to && out.size < 400) {
        val t = c.timeInMillis
        val label = when (field) {
            Calendar.DAY_OF_MONTH -> fMajorDay.format(c.time)
            Calendar.MONTH -> fMajorMonth.format(c.time)
            else -> fYear.format(c.time)
        }
        c.add(field, 1)
        out.add(Minor(t, c.timeInMillis, label))
    }
    return out
}

private val zoomPresets = listOf(
    "Day" to DAY, "Week" to 7 * DAY, "Month" to 31 * DAY, "Quarter" to 92 * DAY, "Year" to 366 * DAY
)

/**
 * Full-screen project timeline (Gantt chart): a sticky date header with two tiers,
 * a sticky project column, one glowing bar per project from start to deadline, a live
 * "Now" line, preset zoom levels plus endless pinch zoom down to milliseconds, and a
 * details panel for the tapped project.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(projects: List<Node>, tree: Tree, now: Long, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val dark = LocalDark.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val rows = remember(projects) { projects.sortedWith(compareBy({ it.startMs }, { it.endMs })) }
    val currentRows by rememberUpdatedState(rows)

    var widthPx by remember { mutableFloatStateOf(0f) }
    var viewStart by remember { mutableDoubleStateOf(0.0) }
    var msPerPx by remember { mutableDoubleStateOf(1.0) }
    var ready by remember { mutableStateOf(false) }
    var preset by remember { mutableStateOf("All") }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = selectedId?.let { tree.byId[it] }

    // Colours
    val cs = MaterialTheme.colorScheme
    val headerBg = if (dark) Color(0xFF10152A) else Color(0xFFEEF1F9)
    val stripe = if (dark) Color(0x0AFFFFFF) else Color(0x07000000)
    val minorGrid = if (dark) Color(0x14FFFFFF) else Color(0x12000000)
    val majorGrid = if (dark) Color(0x33FFFFFF) else Color(0x2A000000)
    val divider = if (dark) Color(0x22FFFFFF) else Color(0x1F000000)
    val nowColor = Color(0xFFFF1744)
    val textColor = cs.onSurface
    val subColor = cs.onSurfaceVariant

    Scaffold(
        containerColor = cs.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Project timeline", fontWeight = FontWeight.Bold)
                        if (widthPx > 0f) {
                            val chartW0 = widthPx - with(density) { 132.dp.toPx() }
                            val endMs = viewStart + chartW0 * msPerPx
                            val showTime = endMs - viewStart < 3 * DAY
                            val f = if (showTime) fRangeTime else fRange
                            Text(
                                f.format(Date(viewStart.toLong())) + "  –  " + f.format(Date(endMs.toLong())),
                                fontSize = 12.sp,
                                color = subColor
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = cs.background,
                    titleContentColor = cs.onBackground,
                    navigationIconContentColor = cs.onBackground
                )
            )
        }
    ) { padding ->
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val nameW = (maxWidth * 0.34f).coerceIn(124.dp, 230.dp)
            val nameWPx = with(density) { nameW.toPx() }

            fun chartW() = maxOf(1f, widthPx - nameWPx)
            fun clampScale(v: Double) = v.coerceIn(MIN_MS_PER_PX, MAX_SPAN_MS / chartW())
            fun fitRange(lo: Long, hi: Long) {
                val span = maxOf(MIN.toDouble(), (hi - lo).toDouble())
                msPerPx = clampScale(span * 1.10 / chartW())
                viewStart = lo - span * 0.05
            }
            fun fitAll() {
                val t = System.currentTimeMillis()
                fitRange(
                    (rows.minOfOrNull { it.startMs } ?: (t - 3 * DAY)).coerceAtMost(t),
                    (rows.maxOfOrNull { it.endMs } ?: (t + 7 * DAY)).coerceAtLeast(t)
                )
            }
            fun setSpan(span: Long, center: Long) {
                msPerPx = clampScale(span.toDouble() / chartW())
                viewStart = center - chartW() / 2.0 * msPerPx
            }
            fun zoomAround(factor: Double, focusX: Float) {
                val t = viewStart + focusX * msPerPx
                msPerPx = clampScale(msPerPx / factor)
                viewStart = t - focusX * msPerPx
                preset = ""
            }

            LaunchedEffect(widthPx) {
                if (!ready && widthPx > 0f) {
                    fitAll()
                    ready = true
                }
            }

            val panZoom = Modifier
                .pointerInput(nameWPx) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } >= 2) {
                                val zoom = event.calculateZoom()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val pan = event.calculatePan()
                                zoomAround(zoom.toDouble(), centroid.x - nameWPx)
                                viewStart -= pan.x * msPerPx
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(nameWPx) {
                    detectHorizontalDragGestures { change, dx ->
                        change.consume()
                        viewStart -= dx * msPerPx
                        preset = ""
                    }
                }

            Column(Modifier.fillMaxSize()) {
                // Zoom presets
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = preset == "All",
                        onClick = { fitAll(); preset = "All" },
                        label = { Text("All projects") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = cs.primary, selectedLabelColor = Color.White)
                    )
                    zoomPresets.forEach { (label, span) ->
                        FilterChip(
                            selected = preset == label,
                            onClick = { setSpan(span, System.currentTimeMillis()); preset = label },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = cs.primary, selectedLabelColor = Color.White)
                        )
                    }
                    TextButton(onClick = { setSpan((chartW() * msPerPx).toLong(), System.currentTimeMillis()) }) {
                        Text("● Today", color = nowColor, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { zoomAround(1 / 2.0, chartW() / 2) }, modifier = Modifier.height(36.dp)) { Text("−", fontSize = 18.sp) }
                    OutlinedButton(onClick = { zoomAround(2.0, chartW() / 2) }, modifier = Modifier.height(36.dp)) { Text("+", fontSize = 18.sp) }
                }

                // ---- Sticky two-tier date header ----
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .onSizeChanged { widthPx = it.width.toFloat() }
                        .then(panZoom)
                ) {
                    val x0 = nameWPx
                    fun xOf(t: Long): Float = x0 + ((t - viewStart) / msPerPx).toFloat()
                    val viewEnd = viewStart + (size.width - x0) * msPerPx
                    val sc = scaleFor(with(density) { 72.dp.toPx() } * msPerPx)
                    val mid = size.height * 0.48f

                    drawRect(headerBg)
                    val head = measurer.measure("PROJECTS", TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = subColor, letterSpacing = 1.2.sp))
                    drawText(head, topLeft = Offset(16.dp.toPx(), (size.height - head.size.height) / 2f))

                    clipRect(left = x0, top = 0f, right = size.width, bottom = size.height) {
                        // Top tier: day / month / year bands with sticky labels
                        sc.majorField?.let { field ->
                            majorTicks(viewStart, viewEnd, field).forEach { m ->
                                val l = xOf(m.t)
                                val r = xOf(m.next)
                                drawLine(majorGrid, Offset(l, 0f), Offset(l, size.height), 1.dp.toPx())
                                val lay = measurer.measure(m.label, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = textColor))
                                val lx = maxOf(l, x0) + 8.dp.toPx()
                                if (lx + lay.size.width < r - 4.dp.toPx() || r > size.width) {
                                    clipRect(left = maxOf(l, x0), top = 0f, right = r, bottom = mid) {
                                        drawText(lay, topLeft = Offset(lx, (mid - lay.size.height) / 2f + 2.dp.toPx()))
                                    }
                                }
                            }
                        }
                        drawLine(divider, Offset(x0, mid), Offset(size.width, mid), 1.dp.toPx())

                        // Bottom tier: hours / days / months
                        val intervals = sc.stepMs == null || sc.stepMs >= DAY
                        minorTicks(viewStart, viewEnd, sc).forEach { m ->
                            val x = xOf(m.t)
                            drawLine(minorGrid, Offset(x, mid), Offset(x, size.height), 1.dp.toPx())
                            val lay = measurer.measure(m.label, TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = subColor))
                            val cx = if (intervals) (x + xOf(m.next)) / 2f else x
                            drawText(lay, topLeft = Offset(cx - lay.size.width / 2f, mid + (size.height - mid - lay.size.height) / 2f))
                        }

                        // "Now" pill
                        val nx = xOf(now)
                        val pill = measurer.measure("NOW  " + fNow.format(Date(now)), TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White))
                        val pw = pill.size.width + 12.dp.toPx()
                        val ph = pill.size.height + 4.dp.toPx()
                        val py = size.height - ph - 2.dp.toPx()
                        drawRoundRect(nowColor, Offset(nx - pw / 2f, py), Size(pw, ph), CornerRadius(ph / 2f))
                        drawText(pill, topLeft = Offset(nx - pill.size.width / 2f, py + 2.dp.toPx()))
                    }
                    drawLine(divider, Offset(x0, 0f), Offset(x0, size.height), 1.dp.toPx())
                    drawLine(divider, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1.dp.toPx())
                }

                // ---- Project rows ----
                BoxWithConstraints(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val n = maxOf(1, rows.size)
                    val rowH = (maxHeight / n).coerceIn(68.dp, 104.dp)
                    val rowHPx = with(density) { rowH.toPx() }
                    val canvasH = maxOf(maxHeight, rowH * n)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Canvas(
                            Modifier
                                .fillMaxWidth()
                                .height(canvasH)
                                .then(panZoom)
                                .pointerInput(nameWPx, rowHPx) {
                                    detectTapGestures(
                                        onDoubleTap = { p -> if (p.x > nameWPx) zoomAround(2.0, p.x - nameWPx) },
                                        onTap = { p ->
                                            val i = (p.y / rowHPx).toInt()
                                            val list = currentRows
                                            selectedId = if (i in list.indices) list[i].id else null
                                        }
                                    )
                                }
                        ) {
                            val x0 = nameWPx
                            fun xOf(t: Long): Float = x0 + ((t - viewStart) / msPerPx).toFloat()
                            val viewEnd = viewStart + (size.width - x0) * msPerPx
                            val sc = scaleFor(with(density) { 72.dp.toPx() } * msPerPx)

                            // Stripes and row dividers
                            rows.indices.forEach { i ->
                                val y = i * rowHPx
                                if (i % 2 == 1) drawRect(stripe, Offset(0f, y), Size(size.width, rowHPx))
                                drawLine(divider, Offset(0f, y + rowHPx), Offset(size.width, y + rowHPx), 0.7.dp.toPx())
                            }

                            clipRect(left = x0, top = 0f, right = size.width, bottom = size.height) {
                                // Grid
                                minorTicks(viewStart, viewEnd, sc).forEach { m ->
                                    val x = xOf(m.t)
                                    drawLine(minorGrid, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                                }
                                sc.majorField?.let { field ->
                                    majorTicks(viewStart, viewEnd, field).forEach { m ->
                                        val x = xOf(m.t)
                                        drawLine(majorGrid, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                                    }
                                }

                                rows.forEachIndexed { i, p ->
                                    val base = Color(colorOf(p))
                                    val y = i * rowHPx
                                    if (p.id == selectedId) drawRect(base.copy(alpha = 0.12f), Offset(x0, y), Size(size.width - x0, rowHPx))

                                    val progress = tree.progress(p)
                                    val done = tree.completedAt(p) != null
                                    val overdue = !done && now > p.endMs
                                    val kids = tree.kids(p.id)
                                    val chev = kids.isNotEmpty()
                                    val h = if (chev) minOf(rowHPx * 0.30f, 28.dp.toPx()) else minOf(rowHPx * 0.34f, 30.dp.toPx())
                                    val top = y + rowHPx * (if (chev) 0.10f else 0.20f)
                                    val th = h * 0.72f
                                    val l = xOf(p.startMs)
                                    val r = maxOf(xOf(p.endMs), l + h)
                                    val radius = CornerRadius(h / 2f)

                                    if (r < x0) {
                                        val t = measurer.measure("◀  ended " + fDayMonth.format(Date(p.endMs)), TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = base))
                                        drawText(t, topLeft = Offset(x0 + 8.dp.toPx(), top + (h - t.size.height) / 2f))
                                    } else if (l > size.width) {
                                        val t = measurer.measure("starts " + fDayMonth.format(Date(p.startMs)) + "  ▶", TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = base))
                                        drawText(t, topLeft = Offset(size.width - t.size.width - 8.dp.toPx(), top + (h - t.size.height) / 2f))
                                    } else if (chev) {
                                        // Segmented chevron bars, as on the project cards: blue work, red time right under it
                                        val labels = kids.map { it.title }
                                        drawChevron(l, top, r - l, h, kids.map { tree.progress(it) }, ChevronBlue, labels, measurer, 10)
                                        drawChevron(l, top + h + 2.dp.toPx(), r - l, th, kidTimeFills(tree, kids, now), ChevronRed, labels, measurer, 9)
                                        if (overdue) drawRoundRect(nowColor, Offset(l, top), Size(r - l, h + th + 2.dp.toPx()), CornerRadius(h / 2f), style = Stroke(width = 2.dp.toPx()))
                                        val label = (if (done) "✓ " else "") + percentText(progress)
                                        val pl = measurer.measure(label, TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = textColor))
                                        val cap = measurer.measure(
                                            label + "   " + fDayMonth.format(Date(p.startMs)) + "  →  " + fRangeTime.format(Date(p.endMs)),
                                            TextStyle(fontSize = 10.sp, color = subColor)
                                        )
                                        if (pl.size.width > 0) drawText(cap, topLeft = Offset(maxOf(l, x0) + 4.dp.toPx(), top + h + th + 5.dp.toPx()))
                                    } else {
                                        drawRoundRect(base.copy(alpha = if (dark) 0.22f else 0.15f), Offset(l, top), Size(r - l, h), radius)
                                        drawRoundRect(
                                            if (overdue) nowColor else base.copy(alpha = 0.85f),
                                            Offset(l, top), Size(r - l, h), radius,
                                            style = Stroke(width = (if (overdue) 2.dp else 1.4.dp).toPx())
                                        )
                                        val fillR = l + (r - l) * progress
                                        if (progress > 0f) drawGlowBar(l, top, maxOf(fillR - l, h), h, vivid(base))

                                        // Percent inside the bar
                                        val label = (if (done) "✓ " else "") + percentText(progress)
                                        val probe = measurer.measure(label, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold))
                                        val visL = maxOf(l, x0)
                                        val visR = minOf(r, size.width)
                                        val inX = visR - probe.size.width - 10.dp.toPx()
                                        val (lx, onFill) = if (inX > visL + 6.dp.toPx()) inX to (fillR >= inX + probe.size.width / 2f)
                                        else (r + 6.dp.toPx()) to false
                                        val st = TextStyle(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (onFill) Color.White else textColor,
                                            shadow = if (onFill) Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 1f), 4f) else null
                                        )
                                        val pl = measurer.measure(label, st)
                                        drawText(pl, topLeft = Offset(lx, top + (h - pl.size.height) / 2f))

                                        // Dates under the bar
                                        val cap = measurer.measure(
                                            fDayMonth.format(Date(p.startMs)) + "  →  " + fRangeTime.format(Date(p.endMs)),
                                            TextStyle(fontSize = 10.sp, color = subColor)
                                        )
                                        drawText(cap, topLeft = Offset(maxOf(l, x0) + 4.dp.toPx(), top + h + 5.dp.toPx()))
                                    }
                                }

                                // Now line
                                val nx = xOf(now)
                                drawLine(nowColor.copy(alpha = 0.25f), Offset(nx, 0f), Offset(nx, size.height), 6.dp.toPx())
                                drawLine(nowColor, Offset(nx, 0f), Offset(nx, size.height), 2.dp.toPx())
                            }

                            // Sticky project column
                            drawRect(cs.background, Offset(0f, 0f), Size(x0, size.height))
                            rows.indices.forEach { i ->
                                val y = i * rowHPx
                                if (i % 2 == 1) drawRect(stripe, Offset(0f, y), Size(x0, rowHPx))
                                drawLine(divider, Offset(0f, y + rowHPx), Offset(x0, y + rowHPx), 0.7.dp.toPx())
                            }
                            drawLine(divider, Offset(x0, 0f), Offset(x0, size.height), 1.dp.toPx())
                            rows.forEachIndexed { i, p ->
                                val base = Color(colorOf(p))
                                val y = i * rowHPx
                                val progress = tree.progress(p)
                                val done = tree.completedAt(p) != null
                                val overdue = !done && now > p.endMs
                                if (p.id == selectedId) drawRect(base.copy(alpha = 0.14f), Offset(0f, y), Size(x0, rowHPx))
                                drawRoundRect(
                                    vivid(base).last(),
                                    Offset(8.dp.toPx(), y + rowHPx * 0.18f),
                                    Size(4.dp.toPx(), rowHPx * 0.64f),
                                    CornerRadius(2.dp.toPx())
                                )
                                val textW = (x0 - 28.dp.toPx()).toInt()
                                val title = measurer.measure(
                                    p.title,
                                    TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = textColor, lineHeight = 16.sp),
                                    overflow = TextOverflow.Ellipsis,
                                    maxLines = 2,
                                    constraints = Constraints(maxWidth = textW)
                                )
                                val sub = when {
                                    done -> "✓ Completed"
                                    overdue -> "Overdue " + shortUnits(now - p.endMs)
                                    now < p.startMs -> "Starts " + formatDateTime(p.startMs)
                                    else -> percentText(progress) + " • " + shortUnits(p.endMs - now) + " left"
                                }
                                val subColorRow = when {
                                    done -> Color(0xFF00C853)
                                    overdue -> nowColor
                                    else -> subColor
                                }
                                val subL = measurer.measure(
                                    sub,
                                    TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = subColorRow),
                                    overflow = TextOverflow.Ellipsis,
                                    maxLines = 1,
                                    constraints = Constraints(maxWidth = textW)
                                )
                                val blockH = title.size.height + 3.dp.toPx() + subL.size.height
                                val ty = y + (rowHPx - blockH) / 2f
                                drawText(title, topLeft = Offset(20.dp.toPx(), ty))
                                drawText(subL, topLeft = Offset(20.dp.toPx(), ty + title.size.height + 3.dp.toPx()))
                            }
                            if (rows.isEmpty()) {
                                val hint = measurer.measure("No projects yet — add one from the home page.", TextStyle(fontSize = 13.sp, color = subColor))
                                drawText(hint, topLeft = Offset(x0 + 12.dp.toPx(), 24.dp.toPx()))
                            }
                        }
                    }
                }

                // ---- Details of the tapped project ----
                if (selected != null) {
                    TimelineDetails(
                        node = selected,
                        tree = tree,
                        now = now,
                        onClose = { selectedId = null },
                        onFocus = {
                            fitRange(selected.startMs, selected.endMs)
                            preset = ""
                        },
                        onOpen = { onOpen(selected.id) }
                    )
                } else if (rows.isNotEmpty()) {
                    Text(
                        "Tap a project for details • pinch or double-tap to zoom • drag sideways to move",
                        fontSize = 11.sp,
                        color = subColor,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

/** "3d 04h", "5h 12m", "42s" — compact remaining-time text for the project column. */
private fun shortUnits(ms: Long): String {
    val t = maxOf(0L, ms) / 1000
    val d = t / 86400
    val h = (t % 86400) / 3600
    val m = (t % 3600) / 60
    val s = t % 60
    return when {
        d > 0 -> "${d}d ${h}h"
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m ${s}s"
        else -> "${s}s"
    }
}

@Composable
private fun TimelineDetails(
    node: Node,
    tree: Tree,
    now: Long,
    onClose: () -> Unit,
    onFocus: () -> Unit,
    onOpen: () -> Unit
) {
    val accent = Color(colorOf(node))
    val progress = tree.progress(node)
    val completedAt = tree.completedAt(node)
    val overdue = completedAt == null && now > node.endMs
    Column(
        Modifier
            .padding(12.dp)
            .fillMaxWidth()
            .card3D(accent)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProjectAvatar(node.title, accent, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(node.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${tree.kids(node.id).size} tasks • ${percentText(progress)} done",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onClose) { Text("✕", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("START", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                Text(formatDateTime(node.startMs), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Column(Modifier.weight(1f)) {
                Text("DEADLINE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                Text(formatDateTime(node.endMs), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(10.dp))
        val kids = tree.kids(node.id)
        if (kids.isNotEmpty()) {
            val labels = kids.map { it.title }
            ChevronBar(labels, kids.map { tree.progress(it) }, ChevronBlue, 30.dp, 11)
            Spacer(Modifier.height(2.dp))
            ChevronBar(labels, kidTimeFills(tree, kids, now), ChevronRed, 22.dp, 9)
        } else GradientBar(progress, vivid(accent), 16.dp)
        Spacer(Modifier.height(10.dp))
        when {
            completedAt != null -> Text("✓ Completed " + formatDateTime(completedAt), color = goodText(), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            overdue -> TimeRow("Overdue by", now - node.endMs, badText())
            now < node.startMs -> Text("🗓 Scheduled · starts " + formatDateTime(node.startMs), color = warnText(), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            else -> TimeRow("Time left", node.endMs - now, leftColor())
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onFocus, modifier = Modifier.weight(1f)) { Text("Zoom to project") }
            Button(
                onClick = onOpen,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
            ) { Text("Open", fontWeight = FontWeight.Bold) }
        }
    }
}

/** Home-page entry to the timeline: a 3D card with a live mini preview of the project bars. */
@Composable
fun TimelineEntryCard(projects: List<Node>, tree: Tree, now: Long, onOpen: () -> Unit) {
    val accent = Color(0xFF00B0FF)
    val rows = projects.sortedWith(compareBy({ it.startMs }, { it.endMs })).take(4)
    val dark = LocalDark.current
    Column(
        Modifier
            .fillMaxWidth()
            .card3D(accent)
            .clickable { onOpen() }
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF00E5FF), Color(0xFF2979FF)))),
                contentAlignment = Alignment.Center
            ) { Text("📅", fontSize = 20.sp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Project timeline", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    "All projects on one calendar • zoom from years to seconds",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text("›", fontSize = 30.sp, color = accent, fontWeight = FontWeight.Bold)
        }
        if (rows.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            val lo = minOf(rows.minOf { it.startMs }, now)
            val hi = maxOf(rows.maxOf { it.endMs }, now)
            val span = maxOf(1L, hi - lo).toFloat()
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height((rows.size * 20 + 4).dp)
            ) {
                val bh = 10.dp.toPx()
                rows.forEachIndexed { i, p ->
                    val base = Color(colorOf(p))
                    val y = i * 20.dp.toPx() + 5.dp.toPx()
                    val l = (p.startMs - lo) / span * size.width
                    val r = maxOf((p.endMs - lo) / span * size.width, l + bh)
                    val kids = tree.kids(p.id)
                    if (kids.isNotEmpty()) {
                        drawChevron(l, y - 2.dp.toPx(), r - l, bh * 0.75f, kids.map { tree.progress(it) }, ChevronBlue)
                        drawChevron(l, y - 2.dp.toPx() + bh * 0.75f + 1.dp.toPx(), r - l, bh * 0.6f, kidTimeFills(tree, kids, now), ChevronRed)
                    } else {
                        drawRoundRect(base.copy(alpha = if (dark) 0.25f else 0.18f), Offset(l, y), Size(r - l, bh), CornerRadius(bh / 2))
                        val pr = tree.progress(p)
                        if (pr > 0f) drawGlowBar(l, y, maxOf((r - l) * pr, bh), bh, vivid(base))
                    }
                }
                val nx = (now - lo) / span * size.width
                drawLine(Color(0xFFFF1744), Offset(nx, 0f), Offset(nx, size.height), 2.dp.toPx())
            }
        }
    }
}

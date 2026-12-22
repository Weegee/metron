// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import kotlin.math.max

/**
 * Level curve since the charge with lanes below it, as in Battery Historian. A tap picks the step between two
 * snapshots, a drag picks a range; both snap to snapshot times. Chart and lanes are one target, which a screen
 * reader steps through section by section.
 *
 * While the finger moves only the marked range follows it and [onDrag] names the range it would pick; [onSelect]
 * comes once, when the finger lifts, because all values below are then worked out anew. Null in [onDrag] means that
 * nothing will be picked.
 *
 * With [onOpen] the name of each lane is a button, and a tap on the curve opens too: it is called with the lane, or
 * with null for the battery level. Lanes and curve still pick by dragging, the lanes by a tap as well.
 */
@Composable
fun Timeline(
    timeline: TimelineUi,
    selection: Pair<Long, Long>?,
    onSelect: (Pair<Long, Long>?) -> Unit,
    modifier: Modifier = Modifier,
    description: String = stringResource(R.string.timeline_label),
    plotHeight: androidx.compose.ui.unit.Dp = 120.dp,
    onDrag: (Pair<Long, Long>?) -> Unit = {},
    onUnmeasured: (Boolean) -> Unit = {},
    onOpen: ((LaneKind?) -> Unit)? = null,
) {
    val span = (timeline.endMs - timeline.startMs).coerceAtLeast(1)
    // Where the chart and the lanes begin, right of the labels; known after layout.
    val bodyLeft = remember { IntArray(1) }
    // Where the curve ends, from the top.
    val curveBottom = remember { IntArray(1) }
    val open by rememberUpdatedState(onOpen)
    fun timeAt(x: Float, width: Int) =
        timeline.startMs + ((x - bodyLeft[0]) / (width - bodyLeft[0]) * span).toLong().coerceIn(0, span)
    fun fractions(range: Pair<Long, Long>) =
        ((range.first - timeline.startMs).toFloat() / span) to ((range.second - timeline.startMs).toFloat() / span)
    // The range as drawn, in parts of the width: under the finger, then as picked until [selection] has caught up.
    var marked by remember(timeline) { mutableStateOf<Pair<Float, Float>?>(null) }
    LaunchedEffect(selection) { marked = null }
    val select by rememberUpdatedState(onSelect)
    val drag by rememberUpdatedState(onDrag)
    val unmeasured by rememberUpdatedState(onUnmeasured)
    fun pick(range: Pair<Long, Long>?) {
        marked = range?.let(::fractions)
        select(range)
    }
    val gestures = Modifier
        .pointerInput(timeline) {
            detectTapGestures { offset ->
                if (offset.x < bodyLeft[0]) return@detectTapGestures
                unmeasured(false)
                val level = open?.takeIf { offset.y < curveBottom[0] }
                if (level != null) level(null) else pick(TimelineBuilder.stepAt(timeline, timeAt(offset.x, size.width)))
            }
        }
        .pointerInput(timeline) {
            // Only sideways: an upward swipe that starts here must still scroll the page.
            var startX = 0f
            var range: Pair<Long, Long>? = null
            fun part(x: Float) = ((x - bodyLeft[0]) / (size.width - bodyLeft[0])).coerceIn(0f, 1f)
            detectHorizontalDragGestures(
                onDragStart = { startX = it.x; range = null; unmeasured(false) },
                onDragEnd = { range?.let(::pick) ?: run { marked = null; drag(null) } },
                onDragCancel = { marked = null; drag(null); unmeasured(false) },
            ) { change, _ ->
                val x = change.position.x
                marked = minOf(part(startX), part(x)) to maxOf(part(startX), part(x))
                val next = TimelineBuilder.snap(timeline, timeAt(startX, size.width), timeAt(x, size.width))
                // Before the first reading or after the last one no range covers a step.
                unmeasured(next == null)
                if (next != range) { range = next; drag(next) }
            }
        }
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    val spoken = selection?.let {
        stringResource(R.string.timeline_selected, format.time(it.first, timeline.endMs), format.time(it.second, timeline.endMs),
            format.duration(it.second - it.first))
    } ?: stringResource(R.string.timeline_period, format.time(timeline.startMs, timeline.endMs), format.time(timeline.endMs, timeline.endMs))
    // Without a finger: one section back or forth, and back to the whole period.
    val actions = listOf(
        stringResource(R.string.timeline_next) to TimelineBuilder.neighbour(timeline, selection, forward = true),
        stringResource(R.string.timeline_previous) to TimelineBuilder.neighbour(timeline, selection, forward = false),
    ).mapNotNull { (label, section) -> section?.let { CustomAccessibilityAction(label) { onSelect(section); true } } } +
        listOfNotNull(selection?.let {
            CustomAccessibilityAction(stringResource(R.string.timeline_show_all)) { onSelect(null); true }
        })
    val colors = MaterialTheme.colorScheme
    val chart = LocalChartColors.current
    val charging = chargingSteps(timeline)
    // With buttons inside, the parts that only show are hidden one by one, and a box over the body is the one stop.
    val quiet = if (onOpen == null) Modifier else Modifier.clearAndSetSemantics {}
    val picked = selection?.let(::fractions)
    // A layer of its own that reads the range only while drawing: a moving finger redraws nothing else.
    val overlay: @Composable BoxScope.() -> Unit = {
        Canvas(Modifier.matchParentSize().graphicsLayer()) {
            val (from, to) = marked ?: picked ?: return@Canvas
            val x0 = from * size.width
            val x1 = to * size.width
            drawRect(colors.primary.copy(alpha = 0.12f), Offset(x0, 0f), Size(x1 - x0, size.height))
            drawLine(colors.primary, Offset(x0, 0f), Offset(x0, size.height), 1.5.dp.toPx())
            drawLine(colors.primary, Offset(x1, 0f), Offset(x1, size.height), 1.5.dp.toPx())
        }
    }
    val rows = ArrayList<Pair<@Composable () -> Unit, @Composable () -> Unit>>()
    rows += Pair({ LevelLabels(timeline.yMax, quiet.fillMaxSize()) }, {
        Box(quiet) {
            LevelPlot(timeline, Modifier.fillMaxWidth().height(plotHeight))
            overlay()
        }
    })
    for (lane in timeline.lanes) {
        val name = stringResource(lane.kind.label)
        rows += Pair({
            if (onOpen == null) {
                Text(name, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            } else {
                LaneButton(name) { onOpen(lane.kind) }
            }
        }, {
            Box(quiet) {
            Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                drawRoundRect(colors.surfaceContainerHighest, cornerRadius = CornerRadius(4.dp.toPx()))
                for (seg in lane.segments) {
                    val x0 = (seg.fromMs - timeline.startMs).toFloat() / span * size.width
                    val x1 = (seg.toMs - timeline.startMs).toFloat() / span * size.width
                    // Full colour for contrast; the height says how much of that time.
                    val h = max(size.height * seg.share, 3.dp.toPx())
                    drawRect(chart.of(lane.kind), Offset(x0, size.height - h), Size(max(x1 - x0, 1.dp.toPx()), h))
                }
            }
            overlay()
            }
        })
    }
    rows += Pair({ Box(Modifier) }, { Box(quiet) { AxisLabels(timeline) } })
    if (charging.isNotEmpty()) {
        rows += Pair({ Box(Modifier) }, {
            Text(stringResource(R.string.timeline_charging), style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant, modifier = quiet)
        })
    }
    val stop: SemanticsPropertyReceiver.() -> Unit = {
        contentDescription = description
        stateDescription = spoken
        customActions = actions
    }
    val onBody = { left: Int, bottom: Int -> bodyLeft[0] = left; curveBottom[0] = bottom }
    if (onOpen == null) {
        // One stop for a screen reader: the axis and the names of the lanes say nothing without the picture.
        LabeledRows(rows, modifier.then(gestures).clearAndSetSemantics(stop), onBody)
    } else {
        val level = stringResource(R.string.timeline_open_level)
        LabeledRows(rows, modifier.then(gestures).semantics { isTraversalGroup = true }, onBody, rowGap = 0.dp) {
            Box(Modifier.semantics {
                stop()
                onClick(level) { onOpen(null); true }
            })
        }
    }
}

/** The heading of a timeline with the (i) that says how to read it. */
@Composable
fun TimelineTitle(title: String, explanation: Explanation) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SectionTitle(title) }
        InfoButton(explanation)
    }
}

/** The name of a lane as the button that opens its chart. */
@Composable
private fun LaneButton(name: String, onClick: () -> Unit) {
    val details = stringResource(R.string.timeline_open_lane)
    Row(
        Modifier.clickable(onClickLabel = details, role = Role.Button, onClick = onClick).heightIn(min = 48.dp).widthIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp))
    }
}

/** Steps of the level curve on the charger: the level rose, or it was plugged in at both ends. */
private fun chargingSteps(timeline: TimelineUi) = if (timeline.share) emptyList() else timeline.points.zipWithNext()
    .filter { (a, b) -> b.levelPercent > a.levelPercent || (a.plugged && b.plugged) }

/** The three marks of the value axis. */
@Composable
internal fun LevelLabels(yMax: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    Column(modifier, verticalArrangement = Arrangement.SpaceBetween) {
        listOf(yMax, yMax / 2, 0).forEach {
            Text(format.wholePercent(it), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** The curve of the battery level or of an app's share over the grid, with the time on the charger marked. */
@Composable
internal fun LevelPlot(timeline: TimelineUi, modifier: Modifier) {
    val span = (timeline.endMs - timeline.startMs).coerceAtLeast(1)
    val colors = MaterialTheme.colorScheme
    val chart = LocalChartColors.current
    val curve = if (timeline.share) colors.primary else chart.battery
    val charging = chargingSteps(timeline)
    Canvas(modifier) {
        val grid = colors.outlineVariant
        for (f in listOf(0f, 0.5f, 1f)) drawLine(grid, Offset(0f, size.height * f), Offset(size.width, size.height * f), 1.dp.toPx())
        val pts = timeline.points.map {
            Offset((it.timeMs - timeline.startMs).toFloat() / span * size.width, (1f - it.levelPercent / timeline.yMax.toFloat()) * size.height)
        }
        fun x(timeMs: Long) = (timeMs - timeline.startMs).toFloat() / span * size.width
        fun y(percent: Int) = (1f - percent / timeline.yMax.toFloat()) * size.height
        for ((a, b) in charging) {
            drawRect(chart.charging.copy(alpha = 0.18f), Offset(x(a.timeMs), 0f), Size(x(b.timeMs) - x(a.timeMs), size.height))
        }
        if (pts.size >= 2) {
            val line = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
            val fill = Path().apply { addPath(line); lineTo(pts.last().x, size.height); lineTo(pts[0].x, size.height); close() }
            drawPath(fill, curve.copy(alpha = 0.12f))
            drawPath(line, curve, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
        }
        for ((a, b) in charging) {
            drawLine(chart.charging, Offset(x(a.timeMs), y(a.levelPercent)), Offset(x(b.timeMs), y(b.levelPercent)), 4.dp.toPx())
        }
        pts.lastOrNull()?.let { drawCircle(curve, 4.dp.toPx(), it) }
    }
}

internal val LaneKind.label: Int
    get() = when (this) {
        LaneKind.SCREEN -> R.string.lane_screen
        LaneKind.CELL -> R.string.lane_cell
        LaneKind.CPU -> R.string.lane_cpu
        LaneKind.GPS -> R.string.lane_gps
        LaneKind.WAKELOCK -> R.string.lane_wakelock
        LaneKind.NETWORK -> R.string.lane_network
        LaneKind.ALARMS -> R.string.lane_alarms
    }

/** Start, full six hours in between and the end, without overlap. */
@Composable
internal fun AxisLabels(timeline: TimelineUi) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    val span = (timeline.endMs - timeline.startMs).coerceAtLeast(1)
    val nowMs = timeline.endMs
    val marks = buildList {
        add(timeline.startMs to format.time(timeline.startMs, nowMs))
        val hour = 3_600_000L
        val offset = format.zoneId.rules.getOffset(java.time.Instant.ofEpochMilli(timeline.startMs)).totalSeconds * 1000L
        var t = ((timeline.startMs + offset) / (6 * hour) + 1) * 6 * hour - offset
        while (t < timeline.endMs) { add(t to format.clock(t)); t += 6 * hour }
        add(timeline.endMs to format.clock(timeline.endMs))
    }
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Layout(content = {
        marks.forEach { Text(it.second, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1) }
    }, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val width = constraints.maxWidth
        val placeables = measurables.map { it.measure(Constraints()) }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        // Ends first; a middle mark only where it does not touch a placed one.
        val xs = arrayOfNulls<Int>(placeables.size)
        val taken = ArrayList<IntRange>()
        val order = listOf(0, placeables.lastIndex) + (1 until placeables.lastIndex)
        val gap = 8.dp.roundToPx()
        for (i in order.distinct()) {
            val p = placeables[i]
            val center = ((marks[i].first - timeline.startMs).toFloat() / span * width).toInt()
            val x = (center - p.width / 2).coerceIn(0, max(0, width - p.width))
            val range = (x - gap)..(x + p.width + gap)
            if (taken.none { it.first <= range.last && range.first <= it.last }) {
                xs[i] = x
                taken += x..(x + p.width)
            }
        }
        layout(width, height) {
            placeables.forEachIndexed { i, p -> xs[i]?.let { p.place(it, 0) } }
        }
    }
}

/**
 * Label column on the left as wide as its widest label, body on the right. When a lane name needs more than a
 * third of the width (large fonts), the lane names move above their lanes and only the axis labels stay left.
 * [onBody] learns where the bodies begin and where the first one ends; [cover] lies over all of them.
 */
@Composable
private fun LabeledRows(
    rows: List<Pair<@Composable () -> Unit, @Composable () -> Unit>>,
    modifier: Modifier,
    onBody: (left: Int, firstBottom: Int) -> Unit,
    rowGap: androidx.compose.ui.unit.Dp = 6.dp,
    cover: (@Composable () -> Unit)? = null,
) {
    Layout(content = {
        rows.forEach { (label, body) -> Box(propagateMinConstraints = true) { label() }; Box { body() } }
        if (cover != null) Box(propagateMinConstraints = true) { cover() }
    }, modifier = modifier.fillMaxWidth()) { m, c ->
        val width = c.maxWidth
        val gap = 12.dp.roundToPx()
        val between = rowGap.roundToPx()
        val cells = m.take(rows.size * 2)
        val labels = cells.filterIndexed { i, _ -> i % 2 == 0 }
        val bodies = cells.filterIndexed { i, _ -> i % 2 == 1 }
        val natural = labels.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val stacked = natural.max() > width / 3
        val labelWidth = if (stacked) natural.first() else natural.max()
        val bodyWidth = width - labelWidth - gap
        val bodyPlaceables = bodies.map { it.measure(Constraints(minWidth = bodyWidth, maxWidth = bodyWidth)) }
        val labelPlaceables = labels.mapIndexed { i, l ->
            if (i == 0) {
                val h = bodyPlaceables[0].height
                l.measure(Constraints(minWidth = labelWidth, maxWidth = labelWidth, minHeight = max(h, l.minIntrinsicHeight(labelWidth))))
            } else if (stacked) {
                l.measure(Constraints(maxWidth = bodyWidth))
            } else {
                l.measure(Constraints(minWidth = labelWidth, maxWidth = labelWidth))
            }
        }
        fun above(i: Int) = stacked && i > 0
        val heights = bodyPlaceables.indices.map {
            if (above(it)) labelPlaceables[it].height + bodyPlaceables[it].height
            else max(bodyPlaceables[it].height, labelPlaceables[it].height)
        }
        val total = heights.sum() + between * (heights.size - 1).coerceAtLeast(0)
        onBody(labelWidth + gap, heights.first())
        val covering = m.drop(rows.size * 2).firstOrNull()?.measure(Constraints.fixed(bodyWidth, total))
        layout(width, total) {
            // First, so that the names above their lanes (large fonts) lie over it for a finger exploring the screen.
            covering?.place(labelWidth + gap, 0)
            var y = 0
            for (i in heights.indices) {
                val h = heights[i]
                if (above(i)) {
                    labelPlaceables[i].place(labelWidth + gap, y)
                    bodyPlaceables[i].place(labelWidth + gap, y + labelPlaceables[i].height)
                } else {
                    labelPlaceables[i].place(0, y + (h - labelPlaceables[i].height) / 2)
                    bodyPlaceables[i].place(labelWidth + gap, y + (h - bodyPlaceables[i].height) / 2)
                }
                y += h + between
            }
        }
    }
}

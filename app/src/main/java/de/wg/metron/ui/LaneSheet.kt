// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.SystemPart
import kotlin.math.max

/** An app in the list of a sheet, with its value of that lane. */
data class LaneApp(val row: AppRow, val value: Double)

/** How many apps a sheet names. */
private const val SHEET_APPS = 10

/** The range a sheet is about: the picked section, else the whole timeline. */
fun sheetRange(state: StartUiState, timeline: TimelineUi): Pair<Long, Long> = state.selection ?: (timeline.startMs to timeline.endMs)

/** The timeline cut to [range]: its segments and points inside, and its ends as the ends of the axis. */
fun TimelineUi.within(range: Pair<Long, Long>): TimelineUi {
    val (from, to) = range
    return copy(
        startMs = from,
        endMs = to,
        points = points.filter { it.timeMs in from..to },
        lanes = lanes.map { lane ->
            Lane(lane.kind, lane.segments.mapNotNull {
                val start = maxOf(it.fromMs, from)
                val end = minOf(it.toMs, to)
                if (end > start) it.copy(fromMs = start, toMs = end) else null
            })
        },
    )
}

/**
 * The apps with the highest values of [lane], or for the battery level (null) with the largest shares. Empty where
 * there are no values per app.
 */
fun laneApps(apps: List<AppRow>, lane: LaneKind?): List<LaneApp> = apps.mapNotNull { row ->
    val value = with(row.report) {
        when (lane) {
            null -> sharePercent?.takeIf { it >= LISTED_SHARE }
            LaneKind.SCREEN -> onScreenMs.takeIf { it >= 1_000 }?.toDouble()
            LaneKind.CELL -> mobileBytes.takeIf { it >= 100_000 }?.toDouble()
            LaneKind.CPU -> cpuMs?.takeIf { it >= 1_000 }?.toDouble()
            LaneKind.GPS -> gpsMs?.takeIf { it >= 1_000 }?.toDouble()
            else -> null
        }
    }
    value?.let { LaneApp(row, it) }
}.sortedByDescending { it.value }.take(SHEET_APPS)

/**
 * One lane, or with [lane] null the battery level, over the picked section: the large chart with its height and times,
 * what the height means, the numbers, and below them the apps.
 */
@Composable
fun LaneSheetContent(state: StartUiState, lane: LaneKind?, modifier: Modifier = Modifier, onOpenApp: (String) -> Unit) {
    val timeline = state.timeline ?: return
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    val range = sheetRange(state, timeline)
    val shown = timeline.within(range)
    val title = if (lane == null) stringResource(R.string.sheet_level_title) else stringResource(lane.label)
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        val from = format.time(range.first, state.nowMs)
        val to = format.time(range.second, state.nowMs)
        TermText(
            if (state.selection == null) stringResource(R.string.timeline_period, from, to)
            else stringResource(R.string.timeline_selected, from, to, format.duration(range.second - range.first)),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val spoken = stringResource(R.string.sheet_chart_label, title, from, to)
        Column(Modifier.clearAndSetSemantics { contentDescription = spoken }) {
            if (lane == null) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LevelLabels(shown.yMax, Modifier.width(IntrinsicSize.Max).fillMaxHeight())
                    LevelPlot(shown, Modifier.weight(1f).height(CHART_HEIGHT))
                }
            } else {
                Text(stringResource(if (lane == LaneKind.CPU) R.string.sheet_top_core else R.string.sheet_top_all),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LaneBars(shown, lane, Modifier.padding(top = 4.dp).fillMaxWidth().height(CHART_HEIGHT))
            }
            AxisLabels(shown)
        }
        barLength(shown, lane, format)?.let {
            TermText(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TermText(stringResource(meaning(lane)), style = MaterialTheme.typography.bodyLarge)
        Facts(laneFacts(state, shown, lane, format))
        // As everywhere else, what belongs to Android is named apart from the apps.
        val (services, apps) = state.listApps.partition { it.androidService }
        LaneApps(appsTitle(lane), laneApps(apps, lane), lane, format, onOpenApp)
        LaneApps(R.string.list_android_services, laneApps(services, lane), lane, format, onOpenApp)
    }
}

@Composable
private fun LaneApps(title: Int, apps: List<LaneApp>, lane: LaneKind?, format: Format, onOpenApp: (String) -> Unit) {
    if (apps.isEmpty()) return
    SectionTitle(stringResource(title), Modifier.padding(top = 8.dp))
    Column {
        apps.forEach { (row, value) ->
            ListRow({ AppIcon(row.iconPackage, row.name) }, row.name, "", laneValue(value, lane, format), Modifier) {
                onOpenApp(row.report.key)
            }
        }
    }
}

/** How much time one bar stands for; null without bars. */
@Composable
private fun barLength(timeline: TimelineUi, lane: LaneKind?, format: Format): String? {
    val lengths = timeline.lanes.firstOrNull { it.kind == lane }?.segments.orEmpty().map { it.toMs - it.fromMs }
    if (lengths.isEmpty()) return null
    val shortest = format.duration(lengths.min())
    val longest = format.duration(lengths.max())
    return if (shortest == longest) stringResource(R.string.sheet_bar_one, shortest)
    else stringResource(R.string.sheet_bar_range, shortest, longest)
}

private val CHART_HEIGHT = 160.dp

/** The bars of one lane: full height means all of the time between two readings. */
@Composable
private fun LaneBars(timeline: TimelineUi, lane: LaneKind, modifier: Modifier) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val color = LocalChartColors.current.of(lane)
    val segments = timeline.lanes.firstOrNull { it.kind == lane }?.segments.orEmpty()
    val span = (timeline.endMs - timeline.startMs).coerceAtLeast(1)
    Canvas(modifier) {
        for (f in listOf(0f, 0.5f, 1f)) drawLine(grid, Offset(0f, size.height * f), Offset(size.width, size.height * f), 1.dp.toPx())
        for (seg in segments) {
            val x0 = (seg.fromMs - timeline.startMs).toFloat() / span * size.width
            val x1 = (seg.toMs - timeline.startMs).toFloat() / span * size.width
            val h = max(size.height * seg.share, 3.dp.toPx())
            // A hair apart, so that each step between two readings can be told.
            drawRect(color, Offset(x0, size.height - h), Size(max(x1 - x0 - 1.dp.toPx(), 1.dp.toPx()), h))
        }
    }
}

private fun meaning(lane: LaneKind?): Int = when (lane) {
    LaneKind.SCREEN -> R.string.sheet_screen_height
    LaneKind.CELL -> R.string.sheet_cell_height
    LaneKind.CPU -> R.string.sheet_cpu_height
    LaneKind.GPS -> R.string.sheet_gps_height
    else -> R.string.info_timeline_level
}

private fun appsTitle(lane: LaneKind?): Int = when (lane) {
    LaneKind.SCREEN -> R.string.sheet_apps_screen
    LaneKind.CELL -> R.string.sheet_apps_cell
    LaneKind.CPU -> R.string.sheet_apps_cpu
    LaneKind.GPS -> R.string.sheet_apps_gps
    else -> R.string.sheet_apps_share
}

private fun laneValue(value: Double, lane: LaneKind?, format: Format): String = when (lane) {
    null -> format.percent(value)
    LaneKind.CELL -> format.megabytes(value.toLong())
    else -> format.duration(value.toLong())
}

/** The numbers below the chart; what is unknown has no line. */
@Composable
private fun laneFacts(state: StartUiState, shown: TimelineUi, lane: LaneKind?, format: Format): List<Fact> {
    val report = state.listReport
    fun part(part: SystemPart) = state.listSystem.firstOrNull { it.part == part }
    // Without deep values the lane itself is all that tells the time.
    fun drawn() = shown.lanes.firstOrNull { it.kind == lane }?.segments.orEmpty().sumOf { ((it.toMs - it.fromMs) * it.share).toLong() }
    val facts = ArrayList<Pair<Int, String>>()
    fun add(label: Int, value: String?) {
        value?.let { facts.add(label to it) }
    }
    when (lane) {
        LaneKind.SCREEN -> {
            add(R.string.fact_on_screen, format.duration(part(SystemPart.SCREEN)?.activeMs ?: drawn()))
            add(R.string.fact_share, part(SystemPart.SCREEN)?.sharePercent?.let(format::percent))
        }
        LaneKind.CELL -> {
            add(R.string.sheet_radio_active, format.duration(part(SystemPart.CELL)?.activeMs ?: drawn()))
            add(R.string.fact_share, part(SystemPart.CELL)?.sharePercent?.let(format::percent))
            add(R.string.fact_mobile_data, format.megabytes(state.listApps.sumOf { it.report.mobileBytes }))
        }
        LaneKind.CPU -> add(R.string.sheet_cpu_time, format.duration(state.listApps.sumOf { it.report.cpuMs ?: 0 }))
        LaneKind.GPS -> add(R.string.sheet_gps_time, format.duration(state.listApps.sumOf { it.report.gpsMs ?: 0 }))
        else -> {
            add(R.string.sheet_level_start, shown.points.firstOrNull()?.let { format.wholePercent(it.levelPercent) })
            add(R.string.sheet_level_end, shown.points.lastOrNull()?.let { format.wholePercent(it.levelPercent) })
            add(R.string.sheet_per_hour, report?.drainPercentPerHour?.let(format::percent))
            add(R.string.sheet_per_hour_screen_off, report?.drainScreenOffPercentPerHour?.let(format::percent))
        }
    }
    return facts.map { (label, value) -> Fact(stringResource(label), value) }
}

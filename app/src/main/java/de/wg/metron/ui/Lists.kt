// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.AppReport
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.Report
import de.wg.metron.core.analysis.SystemGroup
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.core.analysis.SystemReport
import de.wg.metron.core.analysis.group
import de.wg.metron.core.analysis.place
import de.wg.metron.data.ServiceState
import kotlin.math.roundToInt

private const val LISTED_ROWS = 30

/** The apps a list names, and how many more there are with how much together. */
class ListedApps(val rows: List<AppRow>, val rest: Int, val restShare: Double)

/** Rows below [LISTED_SHARE] are left out; more than [LISTED_ROWS] are summed up. */
fun listedApps(rows: List<AppRow>): ListedApps {
    val listed = rows.filter { (it.report.sharePercent ?: LISTED_SHARE) >= LISTED_SHARE }
    val rest = listed.drop(LISTED_ROWS)
    return ListedApps(listed.take(LISTED_ROWS), rest.size, rest.sumOf { it.report.sharePercent ?: 0.0 })
}

/** "5 more, together 1,2 %", or only how many where no shares are known. */
@Composable
fun RestLine(listed: ListedApps, format: Format, modifier: Modifier = Modifier) {
    if (listed.rest == 0) return
    // Every listed row has at least LISTED_SHARE when shares are known.
    val text = if (listed.restShare < LISTED_SHARE) pluralStringResource(R.plurals.list_more, listed.rest, listed.rest)
    else pluralStringResource(R.plurals.list_rest, listed.rest, listed.rest, format.percent(listed.restShare))
    TermText(text, style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.padding(vertical = 12.dp))
}

/** A quiet line that says what the values mean. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    TermText(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/** Whole percent of the battery use for Apps and System, together 100; null without shares. */
fun listSums(state: StartUiState): Pair<Int, Int>? {
    val (services, apps) = state.listApps.partition { it.androidService }
    val app = apps.sumOf { it.report.sharePercent ?: 0.0 }
    val system = services.sumOf { it.report.sharePercent ?: 0.0 } + state.listSystem.sumOf { it.sharePercent ?: 0.0 }
    if (app + system <= 0) return null
    val shownApps = app.roundToInt()
    return shownApps to ((app + system).roundToInt() - shownApps)
}

/** "Since Mon 21:55, 1 h 41 min of it on battery": only that time is counted. */
@Composable
fun periodText(sinceMs: Long, onBatteryMs: Long?, format: Format): String =
    if (onBatteryMs == null) stringResource(R.string.list_since, format.dateTime(sinceMs))
    else stringResource(R.string.period_on_battery, format.dateTime(sinceMs), format.duration(onBatteryMs))

/** Whether there is something to say about the values of a list: without deep values the system has none. */
fun hasCaption(level: Level, system: Boolean) = level != Level.BASIC && !(system && level != Level.DEEP)

/** The share explanation that belongs beside a list of [report]; null without shares. */
@Composable
fun listShares(report: Report?): Explanation? = report?.powerSource?.let {
    Explanations.share(it, list = true, noCpu = report.noCpu, cpuUnattributed = report.cpuUnattributed)
}

/** What the value on the right of each row means: share with deep values, else time on screen. */
fun listCaption(report: Report?): Int = when {
    report?.sharesPending == true -> R.string.list_caption_time
    report?.powerSource != null -> R.string.list_caption_share
    else -> R.string.list_caption_screen
}

@Composable
fun AppListRow(
    row: AppRow, service: ServiceState?, nowMs: Long, format: Format, modifier: Modifier, bar: Float?,
    barColor: Color? = null, onClick: () -> Unit,
) {
    val r = row.report
    val serviceText = when {
        service is ServiceState.Running -> stringResource(R.string.row_service_running)
        // The usage events say when it ran and how long; the battery statistics only count without them.
        service is ServiceState.Ended ->
            if (service.totalMs < 60_000) null else stringResource(R.string.row_service_ended, format.time(service.atMs, nowMs))
        r.foregroundServiceMs < 60_000 -> null
        else -> stringResource(R.string.row_foreground_service, format.duration(r.foregroundServiceMs))
    }
    val parts = buildList {
        // A cause is a part of the charge: without shares it says nothing yet.
        if (r.sharePercent != null) format.mainCause(r.components)?.let { add(it) }
        if (r.sharePercent != null && r.onScreenMs >= 60_000) add(stringResource(R.string.row_on_screen, format.duration(r.onScreenMs)))
        if ((r.backgroundMs ?: 0) >= 60_000) add(stringResource(R.string.row_background, format.duration(r.backgroundMs ?: 0)))
        serviceText?.let { add(it) }
        if (r.mobileBackgroundBytes >= 1_000_000) add(stringResource(R.string.row_background_data, format.megabytes(r.mobileBackgroundBytes)))
        // Nothing of the above: the largest thing that was measured at all.
        if (isEmpty() && (r.sharePercent != null || r.cpuMs != null)) measuredCause(r, format)?.let { add(it) }
    }.take(2)
    // With a share the value is the share; without one it is the time on screen, and the line says so.
    val secondary = when {
        parts.isNotEmpty() -> parts.joinToString(", ")
        r.packages.isEmpty() -> stringResource(R.string.row_estimate_only)
        r.sharePercent == null -> stringResource(R.string.row_on_screen_plain)
        else -> stringResource(R.string.row_no_reason)
    }
    val trailing = r.sharePercent?.let { format.percent(it) } ?: format.duration(r.onScreenMs)
    ListRow({ AppIcon(row.iconPackage, row.name) }, row.name, secondary, trailing, modifier, bar, barColor, spokenShare(r.sharePercent, format), onClick)
}

/** For Android versions that split no charge: processor time, being kept awake, location or data. */
@Composable
private fun measuredCause(r: AppReport, format: Format): String? {
    val data = r.mobileBytes + r.wifiBytes
    return when {
        (r.gpsMs ?: 0) >= 60_000 -> stringResource(R.string.row_location, format.duration(r.gpsMs ?: 0))
        (r.partialWakelockMs ?: 0) >= 60_000 -> stringResource(R.string.row_awake, format.duration(r.partialWakelockMs ?: 0))
        (r.cpuMs ?: 0) >= 1_000 -> stringResource(R.string.row_cpu, format.duration(r.cpuMs ?: 0))
        data >= 1_000_000 -> stringResource(R.string.row_data, format.megabytes(data))
        else -> null
    }
}

@Composable
fun SystemListRow(
    part: SystemReport, format: Format, modifier: Modifier, bar: Float?,
    barColor: Color? = LocalChartColors.current.of(part.part), onClick: () -> Unit,
) {
    // The resting phone is not "in use": its time has a wording of its own.
    val active = if (part.part == SystemPart.IDLE) R.string.row_idle else R.string.row_active
    val secondary = part.activeMs?.let { stringResource(active, format.duration(it)) }
        ?: part.sharePercent?.let { format.mainCause(part.components) }?.let { stringResource(R.string.row_mainly, it) }
        ?: when {
            part.part == SystemPart.UNATTRIBUTED -> stringResource(R.string.row_unattributed)
            part.place.group == SystemGroup.UNATTRIBUTED -> stringResource(R.string.row_unknown_component)
            else -> ""
        }
    ListRow({ PartSymbol(part.part) }, part.title(format), secondary, part.sharePercent?.let { format.percent(it) } ?: "",
        modifier, bar, barColor, spokenShare(part.sharePercent, format), onClick)
}

@Composable
private fun spokenShare(share: Double?, format: Format): String? =
    share?.let { stringResource(R.string.row_share_spoken, format.percent(it)) }

/** The length of a row's bar: its share against the largest one in the list. */
fun shareBar(share: Double?, largest: Double): Float? =
    if (share == null || largest <= 0) null else (share / largest).toFloat().coerceIn(0f, 1f)

val SystemPart.label: Int
    get() = when (this) {
        SystemPart.SCREEN -> R.string.export_part_screen
        SystemPart.CELL -> R.string.export_part_cell
        SystemPart.WIFI -> R.string.export_part_wifi
        SystemPart.BLUETOOTH -> R.string.export_part_bluetooth
        SystemPart.GNSS -> R.string.export_part_gnss
        SystemPart.IDLE -> R.string.export_part_idle
        SystemPart.ANDROID_SYSTEM -> R.string.export_part_android_system
        SystemPart.OTHER -> R.string.part_other
        SystemPart.UNATTRIBUTED -> R.string.export_part_unattributed
    }

/** The name of a row: of its component, else of its part. */
@Composable
fun SystemReport.title(format: Format): String = place.title(format)

@Composable
fun SystemPlace.title(format: Format): String = component?.let(format::component) ?: stringResource(part.label)

/** One line per app or part: its icon or symbol, name, one secondary line, value on the right, read out as [spoken]. */
@Composable
fun ListRow(
    leading: @Composable () -> Unit, title: String, secondary: String, trailing: String, modifier: Modifier,
    bar: Float? = null, barColor: Color? = null, spoken: String? = null, onClick: () -> Unit,
) {
    Row(
        modifier.clickable(onClick = onClick).heightIn(min = 64.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            // At a large font two lines cut the longer names off.
            Text(title, style = MaterialTheme.typography.bodyLarge,
                maxLines = if (LocalDensity.current.fontScale >= STACK_FONT_SCALE) 4 else 2, overflow = TextOverflow.Ellipsis)
            if (secondary.isNotEmpty()) {
                TermText(secondary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // The share once more as a length; the number on the right says it in words.
            if (bar != null) {
                Box(Modifier.padding(top = 6.dp).fillMaxWidth(bar).height(4.dp)
                    .background(barColor ?: MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
            }
        }
        Text(trailing, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            // A row is heard alone, without the caption that says what the percentage is of.
            modifier = if (spoken == null) Modifier else Modifier.clearAndSetSemantics { text = AnnotatedString(spoken) })
    }
}

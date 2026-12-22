// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import de.wg.metron.R
import de.wg.metron.core.analysis.AppReport
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SystemReport
import de.wg.metron.data.ServiceState

/** Width beyond which the content stops growing and stays centred (tablets, landscape). */
val MaxContentWidth = 640.dp

/**
 * Start view in structure C: what drains, as a timeline since the charge. The level with the drain per hour first,
 * then the timeline with lanes, the findings, and the apps or system parts of the picked section.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartScreen(
    state: StartUiState,
    onSelect: (Pair<Long, Long>?) -> Unit,
    onTab: (ListTab) -> Unit,
    onOpenAccess: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenSystem: (SystemPart) -> Unit,
    onExport: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    onShowAllFindings: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onCapacityWhenNew: (Int?) -> Unit = {},
) {
    // Outside the list, so that the dialog is still open after a trip to the browser, wherever the list then stands.
    var entering by rememberSaveable { mutableStateOf(false) }
    val health = state.health
    if (entering && health != null) {
        CapacityEntry(
            health,
            onSave = { entering = false; onCapacityWhenNew(it) },
            onDismiss = { entering = false },
        )
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (state.report != null) {
                        IconButton(onClick = onExport) {
                            Icon(painterResource(R.drawable.ic_export), contentDescription = stringResource(R.string.action_export))
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { inner ->
        PullToRefreshBox(
            isRefreshing = state.updating,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(inner),
            contentAlignment = Alignment.TopCenter,
        ) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.padding(48.dp))
                !state.hasData -> EmptyStart(Modifier.widthIn(max = MaxContentWidth))
                else -> StartContent(state, onSelect, onTab, onOpenAccess, onOpenApp, onOpenSystem, onShowAllFindings, onRefresh) { entering = true }
            }
        }
    }
}

@Composable
private fun EmptyStart(modifier: Modifier) {
    // Scrollable so that the pull to refresh works here too.
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.start_empty_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.start_empty_text), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StartContent(
    state: StartUiState,
    onSelect: (Pair<Long, Long>?) -> Unit,
    onTab: (ListTab) -> Unit,
    onOpenAccess: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenSystem: (SystemPart) -> Unit,
    onShowAllFindings: () -> Unit,
    onRefresh: () -> Unit,
    onEnterCapacity: () -> Unit,
) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    val padded = Modifier.fillMaxWidth().widthIn(max = MaxContentWidth).padding(horizontal = 16.dp)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        item(key = "updated") { UpdatedLine(state, format, onRefresh, padded) }
        if (state.checkinFailure != null && state.access?.level == de.wg.metron.data.AccessLevel.DEEP) {
            item(key = "dump") {
                LockedRow(stringResource(R.string.start_dump_failed, failureText(state.checkinFailure)), onOpenAccess, padded.padding(top = 8.dp))
            }
        } else if (state.level != Level.DEEP) {
            item(key = "locked") {
                if (state.level == Level.BASIC) {
                    LockedRow(stringResource(R.string.locked_usage_text), onOpenAccess, padded.padding(top = 8.dp),
                        title = stringResource(R.string.locked_usage_title))
                } else {
                    LockedRow(stringResource(R.string.locked_deep_text), onOpenAccess, padded.padding(top = 8.dp),
                        title = stringResource(R.string.locked_deep_title))
                }
            }
        }
        item(key = "hero") { Hero(state, format, padded.padding(top = 16.dp)) }
        state.timeline?.let { timeline ->
            item(key = "timeline") {
                Column(padded.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (timeline.points.size >= 2) {
                        // The range under the finger; read by the line below only, so that nothing else follows it.
                        val dragged = remember { mutableStateOf<Pair<Long, Long>?>(null) }
                        LaunchedEffect(state.selection) { dragged.value = null }
                        TimelineTitle(stringResource(R.string.timeline_title), Explanations.timeline(timeline))
                        Timeline(timeline, state.selection, onSelect, onDrag = { dragged.value = it })
                        SelectionLine(state, { dragged.value }, format, onSelect)
                    } else {
                        Text(stringResource(R.string.start_empty_text), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        // Below the timeline: they already point at what to do, the state of the battery comes first.
        val shownFindings = if (state.allFindings) state.findings else state.findings.take(3)
        items(shownFindings, key = { "f:${it.kind}:${it.key}" }) { finding ->
            FindingBox(finding, format, state.nowMs, padded.padding(top = 8.dp)) {
                if (finding.kind != FindingKind.MODEM_ACTIVE) onOpenApp(finding.key) else onOpenSystem(SystemPart.CELL)
            }
        }
        if (!state.allFindings && state.findings.size > 3) {
            item(key = "morefindings") {
                Row(padded) {
                    TextButton(onClick = onShowAllFindings) {
                        Text(pluralStringResource(R.plurals.findings_more, state.findings.size - 3, state.findings.size - 3))
                    }
                }
            }
        }
        state.health?.let { health ->
            item(key = "health") { BatteryHealth(health, format, onEnterCapacity, padded.padding(top = 16.dp)) }
        }
        item(key = "listhead") {
            Column(padded.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (state.selection != null) stringResource(R.string.list_in_section)
                        else periodText(state.sinceMs ?: state.nowMs, state.report?.unpluggedMs, format),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    InfoButton(Explanations.period(state.level))
                }
                val sums = listSums(state)
                // Both segments as high as the higher one, when a large font wraps one of them.
                SingleChoiceSegmentedButtonRow(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min).semantics { isTraversalGroup = true },
                ) {
                    ListTab.entries.forEachIndexed { i, tab ->
                        SegmentedButton(
                            selected = state.tab == tab,
                            onClick = { onTab(tab) },
                            shape = SegmentedButtonDefaults.itemShape(i, ListTab.entries.size),
                            // The picked one is drawn last and would else be read out last.
                            modifier = Modifier.fillMaxHeight().semantics { traversalIndex = i.toFloat() },
                        ) {
                            val name = stringResource(if (tab == ListTab.APPS) R.string.tab_apps else R.string.tab_system)
                            val sum = if (tab == ListTab.APPS) sums?.first else sums?.second
                            Text(if (sum == null) name else stringResource(R.string.tab_with_share, name, format.wholePercent(sum)))
                        }
                    }
                }
                // What the value on the right of each row means: share with deep values, else time on screen.
                if (state.level != Level.BASIC && !(state.tab == ListTab.SYSTEM && state.level != Level.DEEP)) {
                    val source = state.listReport?.powerSource
                    val pending = state.listReport?.sharesPending == true
                    val noCpu = state.listReport?.noCpu == true
                    val cpuUnattributed = state.listReport?.cpuUnattributed == true
                    if (pending) Note(stringResource(R.string.shares_pending))
                    // Without shares the rows of the system name their time themselves.
                    if (!(pending && state.tab == ListTab.SYSTEM)) Row(verticalAlignment = Alignment.CenterVertically) {
                        val caption = when {
                            pending -> R.string.list_caption_time
                            source != null -> R.string.list_caption_share
                            else -> R.string.list_caption_screen
                        }
                        Note(stringResource(caption), Modifier.weight(1f))
                        if (source != null) InfoButton(Explanations.share(source, list = true, noCpu = noCpu, cpuUnattributed = cpuUnattributed))
                    }
                    if (noCpu) Note(Explanations.noCpuText(cpuUnattributed))
                }
            }
        }
        val (services, apps) = state.apps.partition { it.androidService }
        fun appRows(rows: List<AppRow>, largest: Double) {
            val listed = rows.filter { (it.report.sharePercent ?: LISTED_SHARE) >= LISTED_SHARE }
            items(listed.take(LISTED_ROWS), key = { "a:${it.report.key}" }) { row ->
                val bar = shareBar(row.report.sharePercent, largest)
                AppListRow(row, state.services[row.report.key], state.nowMs, format, padded, bar) { onOpenApp(row.report.key) }
            }
            val rest = listed.drop(LISTED_ROWS)
            val restShare = rest.sumOf { it.report.sharePercent ?: 0.0 }
            if (restShare >= LISTED_SHARE) {
                item(key = "rest:${rows.firstOrNull()?.androidService}") {
                    Text(stringResource(R.string.list_rest, rest.size, format.percent(restShare)), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = padded.padding(vertical = 12.dp))
                }
            }
        }
        when (state.tab) {
            ListTab.APPS -> {
                if (state.level == Level.BASIC) {
                    item(key = "appslocked") { LockedRow(stringResource(R.string.locked_apps), onOpenAccess, padded.padding(top = 8.dp)) }
                } else if (apps.isEmpty()) {
                    item(key = "noapps") {
                        Text(stringResource(R.string.list_empty), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = padded.padding(top = 12.dp))
                    }
                }
                appRows(apps, apps.maxOfOrNull { it.report.sharePercent ?: 0.0 } ?: 0.0)
            }
            ListTab.SYSTEM -> {
                if (state.level != Level.DEEP) {
                    item(key = "syslocked") { LockedRow(stringResource(R.string.locked_system), onOpenAccess, padded.padding(top = 8.dp)) }
                }
                // One scale for the parts and the services, so that their bars compare.
                val largest = maxOf(state.system.maxOfOrNull { it.sharePercent ?: 0.0 } ?: 0.0,
                    services.maxOfOrNull { it.report.sharePercent ?: 0.0 } ?: 0.0)
                items(state.system, key = { "s:${it.part}" }) { part ->
                    SystemListRow(part, format, padded, shareBar(part.sharePercent, largest)) { onOpenSystem(part.part) }
                }
                if (services.isNotEmpty()) {
                    item(key = "services") {
                        SectionTitle(stringResource(R.string.list_android_services), padded.padding(top = 16.dp, bottom = 4.dp))
                    }
                    appRows(services, largest)
                }
            }
        }
    }
}

private const val LISTED_ROWS = 30

/** A quiet line that says what the values mean. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/** Whole percent of the battery use for Apps and System, together 100; null without shares. */
private fun listSums(state: StartUiState): Pair<Int, Int>? {
    val (services, apps) = state.apps.partition { it.androidService }
    val app = apps.sumOf { it.report.sharePercent ?: 0.0 }
    val system = services.sumOf { it.report.sharePercent ?: 0.0 } + state.system.sumOf { it.sharePercent ?: 0.0 }
    if (app + system <= 0) return null
    val shownApps = app.roundToInt()
    return shownApps to ((app + system).roundToInt() - shownApps)
}

/**
 * When the values were read, as the time of the newest snapshot. It carries the refresh as an accessibility action,
 * for people who cannot pull the list down.
 */
@Composable
private fun UpdatedLine(state: StartUiState, format: Format, onRefresh: () -> Unit, modifier: Modifier) {
    val updated = state.updatedMs ?: return
    val refresh = stringResource(R.string.action_refresh)
    val text = when {
        state.updating -> stringResource(R.string.start_updating)
        format.day(updated) == format.day(state.nowMs) -> stringResource(R.string.start_updated, format.clock(updated))
        else -> stringResource(R.string.start_updated_on, format.time(updated, state.nowMs))
    }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics {
            liveRegion = LiveRegionMode.Polite
            customActions = listOf(CustomAccessibilityAction(refresh) { onRefresh(); true })
        },
    )
}

@Composable
private fun Hero(state: StartUiState, format: Format, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(format.wholePercent(state.levelPercent ?: 0), style = MaterialTheme.typography.displayMedium)
        if (state.plugged) {
            val left = Explanations.chargerLeftOut(state.level)
            Text(
                stringResource(R.string.start_charging) +
                    (if (left) " " + stringResource(R.string.start_charging_not_counted) else ""),
                style = MaterialTheme.typography.bodyLarge,
            )
            return@Column
        }
        state.sinceMs?.let { Text(periodText(it, state.report?.unpluggedMs, format), style = MaterialTheme.typography.bodyLarge) }
        state.drainPerHour?.let {
            Text(stringResource(R.string.start_drain, format.percent(it)), style = MaterialTheme.typography.bodyLarge)
        }
        state.drainScreenOffPerHour?.let {
            Text(stringResource(R.string.start_drain_screen_off, format.percent(it)), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "Since Mon 21:55, 1 h 41 min of it on battery": only that time is counted. */
@Composable
private fun periodText(sinceMs: Long, onBatteryMs: Long?, format: Format): String =
    if (onBatteryMs == null) stringResource(R.string.list_since, format.dateTime(sinceMs))
    else stringResource(R.string.period_on_battery, format.dateTime(sinceMs), format.duration(onBatteryMs))

@Composable
private fun SelectionLine(
    state: StartUiState, dragged: () -> Pair<Long, Long>?, format: Format, onSelect: (Pair<Long, Long>?) -> Unit,
) {
    val sel = dragged() ?: state.selection
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (sel == null) {
                stringResource(R.string.timeline_hint)
            } else {
                stringResource(R.string.timeline_selected, format.time(sel.first, state.nowMs), format.time(sel.second, state.nowMs),
                    format.duration(sel.second - sel.first))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (state.selection != null) FilledTonalButton(onClick = { onSelect(null) }, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            Icon(painterResource(R.drawable.ic_reset), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.timeline_show_all))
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

@Composable
fun FindingBox(finding: FindingUi, format: Format, nowMs: Long, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Surface(
        modifier = modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it },
        shape = RoundedCornerShape(12.dp),
        color = if (finding.strong) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = if (finding.strong) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FindingLead(finding)
            Text(findingText(finding, format, nowMs), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (onClick != null) Icon(painterResource(R.drawable.ic_chevron), contentDescription = null)
        }
    }
}

/** The icon of the app the finding is about, with the warning symbol at its corner. */
@Composable
private fun FindingLead(finding: FindingUi) {
    Box(contentAlignment = Alignment.BottomEnd) {
        Box(Modifier.padding(end = 6.dp, bottom = 6.dp)) {
            if (finding.kind == FindingKind.MODEM_ACTIVE) PartSymbol(SystemPart.CELL, 32.dp) else AppIcon(finding.packageName, finding.name, 32.dp)
        }
        // Weight by symbol as well as by the colour of the card.
        Icon(painterResource(if (finding.strong) R.drawable.ic_warning else R.drawable.ic_alert),
            contentDescription = stringResource(if (finding.strong) R.string.finding_strong else R.string.finding_notice),
            modifier = Modifier.size(18.dp))
    }
}

@Composable
fun findingText(f: FindingUi, format: Format, nowMs: Long): String {
    val since = format.dateTime(f.sinceMs)
    val ms = f.value.toLong()
    return when (f.kind) {
        FindingKind.BACKGROUND_CPU -> stringResource(R.string.finding_background_cpu, f.name, format.duration(ms), since)
        FindingKind.STUCK_WAKELOCK -> stringResource(R.string.finding_stuck_wakelock, f.name, format.duration(ms))
        FindingKind.LONG_WAKELOCKS -> stringResource(R.string.finding_long_wakelocks, f.name, format.duration(ms), since)
        FindingKind.FREQUENT_WAKEUPS -> stringResource(R.string.finding_frequent_wakeups, f.name, format.number(f.value, 0))
        FindingKind.WIFI_SCANS -> stringResource(R.string.finding_wifi_scans, f.name, format.number(f.value, 0))
        FindingKind.FREQUENT_JOBS -> stringResource(R.string.finding_frequent_jobs, f.name, format.number(f.value, 0))
        FindingKind.BACKGROUND_GPS -> stringResource(R.string.finding_background_gps, f.name, format.duration(ms), since)
        FindingKind.MODEM_ACTIVE -> stringResource(R.string.finding_modem_active, f.name, format.percent(f.value * 100))
        FindingKind.LONG_FOREGROUND_SERVICE -> stringResource(R.string.finding_long_foreground_service, f.name, format.duration(ms), since)
        FindingKind.BACKGROUND_DATA -> stringResource(R.string.finding_background_data, f.name, format.megabytes(f.value.toLong()), since)
    }
}

@Composable
private fun failureText(code: String): String = stringResource(
    when (code) {
        "NO_ACCESS" -> R.string.failure_no_access
        "REFUSED" -> R.string.failure_refused
        "SERVICE_ERROR" -> R.string.failure_service_error
        "TIMEOUT" -> R.string.failure_timeout
        "TOO_LARGE" -> R.string.failure_too_large
        "IO" -> R.string.failure_io
        else -> R.string.failure_parse
    },
)

@Composable
private fun AppListRow(
    row: AppRow, service: ServiceState?, nowMs: Long, format: Format, modifier: Modifier, bar: Float?, onClick: () -> Unit,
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
    ListRow({ AppIcon(row.iconPackage, row.name) }, row.name, secondary, trailing, modifier, bar, onClick = onClick)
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
private fun SystemListRow(part: SystemReport, format: Format, modifier: Modifier, bar: Float?, onClick: () -> Unit) {
    val secondary = part.activeMs?.let { stringResource(R.string.row_active, format.duration(it)) }
        ?: part.sharePercent?.let { format.mainCause(part.components) }
        ?: if (part.part == SystemPart.UNATTRIBUTED) stringResource(R.string.row_unattributed) else ""
    ListRow({ PartSymbol(part.part) }, stringResource(part.part.label), secondary, part.sharePercent?.let { format.percent(it) } ?: "",
        modifier, bar, LocalChartColors.current.of(part.part), onClick)
}

/** The length of a row's bar: its share against the largest one in the list. */
private fun shareBar(share: Double?, largest: Double): Float? =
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
        SystemPart.OTHER -> R.string.export_part_other
        SystemPart.UNATTRIBUTED -> R.string.export_part_unattributed
    }

/** One line per app or part: its icon or symbol, name, one secondary line, value on the right. */
@Composable
fun ListRow(
    leading: @Composable () -> Unit, title: String, secondary: String, trailing: String, modifier: Modifier,
    bar: Float? = null, barColor: Color? = null, onClick: () -> Unit,
) {
    Row(
        modifier.clickable(onClick = onClick).heightIn(min = 64.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (secondary.isNotEmpty()) {
                Text(secondary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // The share once more as a length; the number on the right says it in words.
            if (bar != null) {
                Box(Modifier.padding(top = 6.dp).fillMaxWidth(bar).height(4.dp)
                    .background(barColor ?: MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
            }
        }
        Text(trailing, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.core.analysis.place

/** The sheet of the battery level has no lane. */
private const val LEVEL_SHEET = "LEVEL"

/**
 * The course since the charge: the timeline, and below it the apps or the system parts of the picked section. A tap on
 * the name of a lane or on the battery curve opens its chart in a sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryPage(
    state: StartUiState,
    actions: PageActions,
    onSelect: (Pair<Long, Long>?) -> Unit,
    onTab: (ListTab) -> Unit,
    onOpenAccess: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenSystem: (SystemPlace) -> Unit,
    onExport: () -> Unit,
) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    TabPage(Page.HISTORY, state, actions, barActions = {
        if (state.report != null) {
            IconButton(onClick = onExport) {
                Icon(painterResource(R.drawable.ic_export), contentDescription = stringResource(R.string.action_export))
            }
        }
    }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            state.timeline?.let { timeline ->
                item(key = "timeline") {
                    TimelineCard(state, timeline, format, onSelect, { sheet = it?.name ?: LEVEL_SHEET }, PageWidth)
                }
            }
            item(key = "listhead") { ListHead(state, format, onTab, PageWidth.padding(top = 16.dp)) }
            val (services, apps) = state.listApps.partition { it.androidService }
            fun appRows(rows: List<AppRow>, largest: Double, kind: RingKind? = null) {
                val listed = listedApps(rows)
                items(listed.rows, key = { "a:${it.report.key}" }) { row ->
                    val bar = shareBar(row.report.sharePercent, largest)
                    AppListRow(row, state.services[row.report.key], state.nowMs, format, PageWidth, bar,
                        kind?.let { LocalChartColors.current.of(it) }) { onOpenApp(row.report.key) }
                }
                if (listed.rest > 0) {
                    item(key = "rest:${rows.firstOrNull()?.androidService}") { RestLine(listed, format, PageWidth) }
                }
            }
            when (state.tab) {
                ListTab.APPS -> {
                    if (state.level == Level.BASIC) {
                        item(key = "appslocked") { LockedRow(stringResource(R.string.locked_apps), onOpenAccess, PageWidth.padding(top = 8.dp)) }
                    } else if (apps.isEmpty()) {
                        item(key = "noapps") {
                            TermText(stringResource(R.string.list_empty), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = PageWidth.padding(top = 12.dp))
                        }
                    }
                    appRows(apps, apps.maxOfOrNull { it.report.sharePercent ?: 0.0 } ?: 0.0)
                }
                ListTab.SYSTEM -> {
                    if (state.level != Level.DEEP) {
                        item(key = "syslocked") { LockedRow(stringResource(R.string.locked_system), onOpenAccess, PageWidth.padding(top = 8.dp)) }
                    }
                    // One scale for all groups, so that their bars compare.
                    val system = state.listSystem
                    val largest = maxOf(system.maxOfOrNull { it.sharePercent ?: 0.0 } ?: 0.0,
                        services.maxOfOrNull { it.report.sharePercent ?: 0.0 } ?: 0.0)
                    val ring = if (state.level == Level.DEEP) ringSegments(state.listApps, system) else null
                    for (section in systemSections(state.listApps, system)) {
                        item(key = "g:${section.kind}") {
                            Column(PageWidth.padding(top = 16.dp, bottom = 4.dp)) {
                                SectionTitle(groupTitle(section.kind, ring, format))
                                groupNote(section.kind)?.let { Note(it) }
                            }
                        }
                        items(section.parts, key = { "s:${it.part}:${it.component}" }) { part ->
                            SystemListRow(part, format, PageWidth, shareBar(part.sharePercent, largest), LocalChartColors.current.of(section.kind)) {
                                onOpenSystem(part.place)
                            }
                        }
                        if (section.services.isNotEmpty()) appRows(section.services, largest, section.kind)
                    }
                }
            }
        }
    }
    val opened = sheet
    if (opened != null && state.timeline != null) {
        ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = rememberModalBottomSheetState()) {
            LaneSheetContent(state, LaneKind.entries.firstOrNull { it.name == opened }) { sheet = null; onOpenApp(it) }
        }
    }
}

@Composable
private fun TimelineCard(
    state: StartUiState, timeline: TimelineUi, format: Format, onSelect: (Pair<Long, Long>?) -> Unit,
    onOpen: (LaneKind?) -> Unit, modifier: Modifier,
) {
    PageCard(modifier) {
        if (timeline.points.size < 2) {
            TermText(stringResource(R.string.start_empty_text), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@PageCard
        }
        // The range under the finger; read by the line below only, so that nothing else follows it.
        val dragged = remember { mutableStateOf<Pair<Long, Long>?>(null) }
        // A drag that ends over no measurement picks nothing: the line says why, until the next gesture.
        val unmeasured = remember { mutableStateOf(false) }
        LaunchedEffect(state.selection) {
            dragged.value = null
            unmeasured.value = false
        }
        TimelineTitle(stringResource(R.string.timeline_title), Explanations.timeline(timeline))
        // A picked section has figures of its own: those of the whole period would be read as the section's.
        val picked = state.selection != null
        val drain = if (picked) state.sectionReport?.drainPercentPerHour else state.drainPerHour
        val screenOff = if (picked) state.sectionReport?.drainScreenOffPercentPerHour else state.drainScreenOffPerHour
        if (picked || !state.plugged) {
            drain?.let {
                TermText(stringResource(R.string.start_drain, format.percent(it)), style = MaterialTheme.typography.bodyMedium)
            }
            screenOff?.let {
                TermText(stringResource(R.string.start_drain_screen_off, format.percent(it)), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Timeline(timeline, state.selection, onSelect, onDrag = { dragged.value = it }, onUnmeasured = { unmeasured.value = it },
            onOpen = onOpen)
        SelectionLine(state, { dragged.value }, { unmeasured.value }, timeline, format, onSelect)
    }
}

@Composable
private fun SelectionLine(
    state: StartUiState, dragged: () -> Pair<Long, Long>?, unmeasured: () -> Boolean, timeline: TimelineUi, format: Format,
    onSelect: (Pair<Long, Long>?) -> Unit,
) {
    val sel = dragged() ?: state.selection
    Column {
        TermText(
            if (unmeasured()) {
                stringResource(R.string.timeline_unmeasured)
            } else if (sel == null) {
                stringResource(if (timeline.lanes.isEmpty()) R.string.timeline_hint_curve else R.string.timeline_hint)
            } else {
                stringResource(R.string.timeline_selected, format.time(sel.first, state.nowMs), format.time(sel.second, state.nowMs),
                    format.duration(sel.second - sel.first))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // The place of the button stays, so that nothing below jumps when a section is picked.
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state.selection != null) FilledTonalButton(onClick = { onSelect(null) }, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                Icon(painterResource(R.drawable.ic_reset), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.timeline_show_all))
            }
        }
    }
}

@Composable
private fun ListHead(state: StartUiState, format: Format, onTab: (ListTab) -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TermText(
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
        val report = state.listReport
        if (hasCaption(state.level, state.tab == ListTab.SYSTEM)) {
            val pending = report?.sharesPending == true
            if (pending) Note(stringResource(R.string.shares_pending))
            // Without shares the rows of the system name their time themselves.
            if (!(pending && state.tab == ListTab.SYSTEM)) Row(verticalAlignment = Alignment.CenterVertically) {
                Note(stringResource(listCaption(report)), Modifier.weight(1f))
                listShares(report)?.let { InfoButton(it) }
            }
            if (report?.noCpu == true) Note(Explanations.noCpuText(report.cpuUnattributed))
        }
    }
}

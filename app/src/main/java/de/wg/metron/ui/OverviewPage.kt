// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.core.analysis.place

/** Where the power went since the charge: the ring, then a card per group of the ring. */
@Composable
fun OverviewPage(
    state: StartUiState,
    actions: PageActions,
    onOpenAccess: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenSystem: (SystemPlace) -> Unit,
) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    // Without deep values the system has no shares, and shares of the apps alone would not be the whole.
    val ring = if (state.level != Level.DEEP) null else ringSegments(state.apps, state.system)
    val sections = systemSections(state.apps, state.system)
    // One scale for all cards, so that any bar compares with any other.
    val largest = maxOf(state.apps.maxOfOrNull { it.report.sharePercent ?: 0.0 } ?: 0.0,
        state.system.maxOfOrNull { it.sharePercent ?: 0.0 } ?: 0.0)
    // Where the items stand that hold an element of the tour.
    val locked = 1 + (if (state.saveFailed) 1 else 0)
    val appsCard = locked + (if (hasAccessNotice(state)) 1 else 0) + 1
    val list = rememberLazyListState()
    TabPage(Page.OVERVIEW, state, actions) {
        val hardwareCard = appsCard + 1 + sections.indexOfFirst { it.kind == RingKind.HARDWARE }.coerceAtLeast(0)
        val tourItems = mapOf(TourSteps.ACCESS to locked, TourSteps.APPS to appsCard,
            TourSteps.HARDWARE to hardwareCard, TourSteps.EXPLAIN to hardwareCard)
        LazyColumn(Modifier.fillMaxSize().tourScroll(list, tourItems), list, contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            item(key = "updated") { UpdatedLine(state, format, actions.onRefresh, PageWidth) }
            if (state.saveFailed) item(key = "unsaved") { NoticeRow(stringResource(R.string.start_save_failed), PageWidth) }
            if (hasAccessNotice(state)) item(key = "locked") { AccessNotice(state, onOpenAccess, PageWidth) }
            item(key = "ring") { RingCard(state, ring, format, PageWidth) }
            item(key = "apps") { AppsCard(state, ring, largest, format, onOpenAccess, onOpenApp, PageWidth) }
            if (state.level != Level.DEEP) item(key = "system") { LockedSystemCard(state, format, onOpenAccess, onOpenApp, PageWidth) }
            else items(sections, key = { it.kind }) { SectionCard(it, state, ring, largest, format, onOpenApp, onOpenSystem, PageWidth) }
        }
    }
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
private fun CardTitle(title: String, explanation: Explanation?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(title, Modifier.weight(1f))
        if (explanation != null) InfoButton(explanation)
    }
}

@Composable
private fun RingCard(state: StartUiState, ring: List<RingSegment>?, format: Format, modifier: Modifier) {
    PageCard(modifier) {
        CardTitle(stringResource(R.string.ring_title), Explanations.period(state.level))
        state.sinceMs?.let {
            Text(periodText(it, state.report?.unpluggedMs, format), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (state.plugged) {
            val left = Explanations.chargerLeftOut(state.level)
            Text(
                stringResource(R.string.start_charging) +
                    (if (left) " " + stringResource(R.string.start_charging_not_counted) else ""),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        PowerRing(ring, state.levelPercent ?: 0, format, Modifier.padding(top = 4.dp))
        if (ring != null) Note(stringResource(R.string.ring_base))
        if (state.level != Level.DEEP) Note(stringResource(R.string.ring_locked))
        if (state.report?.sharesPending == true) Note(stringResource(R.string.shares_pending))
    }
}

/** The apps of the whole period; the Android services stand with the system below. */
@Composable
private fun AppsCard(
    state: StartUiState, ring: List<RingSegment>?, largest: Double, format: Format, onOpenAccess: () -> Unit,
    onOpenApp: (String) -> Unit, modifier: Modifier,
) {
    val apps = state.apps.filterNot { it.androidService }
    // The tour shows the first app; without one, the card that will list them.
    val withRow = state.level != Level.BASIC && listedApps(apps).rows.isNotEmpty()
    val name = stringResource(R.string.tab_apps)
    PageCard(if (withRow) modifier else modifier.tourTarget(TourSteps.APPS, name)) {
        CardTitle(groupTitle(RingKind.APPS, ring, format), listShares(state.report))
        if (state.level == Level.BASIC) {
            LockedRow(stringResource(R.string.locked_apps), onOpenAccess)
            return@PageCard
        }
        Note(stringResource(listCaption(state.report)))
        if (state.report?.noCpu == true) Note(Explanations.noCpuText(state.report.cpuUnattributed))
        if (apps.isEmpty()) {
            Text(stringResource(R.string.list_empty), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Rows(apps, largest, LocalChartColors.current.of(RingKind.APPS), state, format, onOpenApp) { row ->
            Modifier.tourTarget(TourSteps.APPS, row.name) { onOpenApp(row.report.key) }
        }
    }
}

/** One group beside the apps under the name and share the legend gives it, so that the cards add up to the ring. */
@Composable
private fun SectionCard(
    section: SystemSection, state: StartUiState, ring: List<RingSegment>?, largest: Double, format: Format,
    onOpenApp: (String) -> Unit, onOpenSystem: (SystemPlace) -> Unit, modifier: Modifier,
) {
    val color = LocalChartColors.current.of(section.kind)
    PageCard(modifier) {
        CardTitle(groupTitle(section.kind, ring, format), listShares(state.report))
        groupNote(section.kind)?.let { Note(it) }
        section.parts.forEachIndexed { index, part ->
            val open = { onOpenSystem(part.place) }
            val row = if (index == 0 && section.kind == RingKind.HARDWARE) {
                Modifier.tourTarget(TourSteps.HARDWARE, part.title(format), open)
                    .tourTarget(TourSteps.EXPLAIN, part.title(format), open)
            } else Modifier
            SystemListRow(part, format, row, shareBar(part.sharePercent, largest), color, open)
        }
        if (section.services.isNotEmpty()) Rows(section.services, largest, color, state, format, onOpenApp)
    }
}

/** Without deep values there is nothing to group: the way to them, and the Android services with their times. */
@Composable
private fun LockedSystemCard(state: StartUiState, format: Format, onOpenAccess: () -> Unit, onOpenApp: (String) -> Unit, modifier: Modifier) {
    PageCard(modifier) {
        CardTitle(stringResource(R.string.overview_system), null)
        LockedRow(stringResource(R.string.locked_system), onOpenAccess)
        val services = state.apps.filter { it.androidService }
        if (services.isNotEmpty()) {
            SectionTitle(stringResource(R.string.list_android_services), Modifier.padding(top = 8.dp))
            Rows(services, 0.0, null, state, format, onOpenApp)
        }
    }
}

/** The name of a group of the ring, with its share as the legend names it. */
@Composable
internal fun groupTitle(kind: RingKind, ring: List<RingSegment>?, format: Format): String {
    val name = stringResource(kind.label)
    val percent = ring?.firstOrNull { it.kind == kind }?.percent ?: return name
    return stringResource(R.string.tab_with_share, name, format.wholePercent(percent))
}

/** What the figures of a group count, where its name does not say it. */
@Composable
internal fun groupNote(kind: RingKind): String? = when (kind) {
    RingKind.HARDWARE -> stringResource(R.string.group_hardware_note)
    RingKind.UNATTRIBUTED -> stringResource(R.string.group_unattributed_note)
    else -> null
}

@Composable
private fun Rows(
    rows: List<AppRow>, largest: Double, color: Color?, state: StartUiState, format: Format, onOpenApp: (String) -> Unit,
    first: @Composable (AppRow) -> Modifier = { Modifier },
) {
    val listed = listedApps(rows)
    listed.rows.forEachIndexed { index, row ->
        AppListRow(row, state.services[row.report.key], state.nowMs, format, if (index == 0) first(row) else Modifier,
            shareBar(row.report.sharePercent, largest), color) { onOpenApp(row.report.key) }
    }
    RestLine(listed, format)
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import de.wg.metron.core.analysis.SystemPart

/** Where the power went since the charge: the ring, then the apps, then the phone and Android. */
@Composable
fun OverviewPage(
    state: StartUiState,
    actions: PageActions,
    onOpenAccess: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenSystem: (SystemPart) -> Unit,
) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    TabPage(Page.OVERVIEW, state, actions) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            item(key = "updated") { UpdatedLine(state, format, actions.onRefresh, PageWidth) }
            if (hasAccessNotice(state)) item(key = "locked") { AccessNotice(state, onOpenAccess, PageWidth) }
            item(key = "ring") { RingCard(state, format, PageWidth) }
            item(key = "apps") { AppsCard(state, format, onOpenAccess, onOpenApp, PageWidth) }
            item(key = "system") { SystemCard(state, format, onOpenAccess, onOpenApp, onOpenSystem, PageWidth) }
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
private fun RingCard(state: StartUiState, format: Format, modifier: Modifier) {
    PageCard(modifier) {
        CardTitle(stringResource(R.string.ring_title), Explanations.period(state.level))
        if (state.plugged) {
            val left = Explanations.chargerLeftOut(state.level)
            Text(
                stringResource(R.string.start_charging) +
                    (if (left) " " + stringResource(R.string.start_charging_not_counted) else ""),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            state.sinceMs?.let {
                Text(periodText(it, state.report?.unpluggedMs, format), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Without deep values the system has no shares, and shares of the apps alone would not be the whole.
        val segments = if (state.level != Level.DEEP) null else ringSegments(state.apps, state.system)
        PowerRing(segments, state.levelPercent ?: 0, format, Modifier.padding(top = 4.dp))
        if (state.level != Level.DEEP) Note(stringResource(R.string.ring_locked))
        if (state.report?.sharesPending == true) Note(stringResource(R.string.shares_pending))
    }
}

/** The apps of the whole period; the Android services stand with the system below. */
@Composable
private fun AppsCard(
    state: StartUiState, format: Format, onOpenAccess: () -> Unit, onOpenApp: (String) -> Unit, modifier: Modifier,
) {
    PageCard(modifier) {
        CardTitle(stringResource(R.string.tab_apps), listShares(state.report))
        if (state.level == Level.BASIC) {
            LockedRow(stringResource(R.string.locked_apps), onOpenAccess)
            return@PageCard
        }
        Note(stringResource(listCaption(state.report)))
        if (state.report?.noCpu == true) Note(Explanations.noCpuText(state.report.cpuUnattributed))
        val apps = state.apps.filterNot { it.androidService }
        if (apps.isEmpty()) {
            Text(stringResource(R.string.list_empty), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Rows(apps, apps.maxOfOrNull { it.report.sharePercent ?: 0.0 } ?: 0.0, state, format, onOpenApp)
    }
}

@Composable
private fun SystemCard(
    state: StartUiState, format: Format, onOpenAccess: () -> Unit, onOpenApp: (String) -> Unit,
    onOpenSystem: (SystemPart) -> Unit, modifier: Modifier,
) {
    PageCard(modifier) {
        CardTitle(stringResource(R.string.overview_system), listShares(state.report))
        if (state.level != Level.DEEP) LockedRow(stringResource(R.string.locked_system), onOpenAccess)
        val services = state.apps.filter { it.androidService }
        // One scale for the parts and the services, so that their bars compare.
        val largest = maxOf(state.system.maxOfOrNull { it.sharePercent ?: 0.0 } ?: 0.0,
            services.maxOfOrNull { it.report.sharePercent ?: 0.0 } ?: 0.0)
        state.system.forEach { part ->
            SystemListRow(part, format, Modifier, shareBar(part.sharePercent, largest)) { onOpenSystem(part.part) }
        }
        if (services.isNotEmpty()) {
            SectionTitle(stringResource(R.string.list_android_services), Modifier.padding(top = 8.dp))
            Rows(services, largest, state, format, onOpenApp)
        }
    }
}

@Composable
private fun Rows(rows: List<AppRow>, largest: Double, state: StartUiState, format: Format, onOpenApp: (String) -> Unit) {
    val listed = listedApps(rows)
    listed.rows.forEach { row ->
        AppListRow(row, state.services[row.report.key], state.nowMs, format, Modifier, shareBar(row.report.sharePercent, largest)) {
            onOpenApp(row.report.key)
        }
    }
    RestLine(listed, format)
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.advice.FixPage
import de.wg.metron.core.advice.page
import de.wg.metron.core.analysis.SYSTEM_PACKAGE
import de.wg.metron.core.analysis.AppReport
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.data.ServiceState

/**
 * One app: what is recommended for it from all spans, or why nothing is, then since the charge the findings without a
 * recommendation, its activity as a timeline (structure C) and the values. Values that need deep access sit in one
 * locked row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailScreen(
    detail: AppDetailUi,
    onBack: () -> Unit,
    onOpenAccess: () -> Unit,
    onOpenSettings: (FixPage) -> Unit,
    pages: List<FixPage> = listOf(FixPage.APP_BATTERY),
    actions: AppPageActions = AppPageActions(),
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    onTips: () -> Unit = {},
    /** A question about a change shows what failed. */
    problem: Boolean = false,
    /** A change was made or found made: the open sheet goes. */
    closeSheet: Boolean = false,
    onSheetClosed: () -> Unit = {},
    onOpenSystem: (SystemPlace) -> Unit = {},
) {
    val sheetState = rememberOpenSheet(problem, closeSheet, onSheetClosed)
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, topBar = {
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppIcon(detail.iconPackage, detail.name, 32.dp)
                    Text(detail.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back)) }
            },
        )
    }) { inner ->
        val context = LocalContext.current
        val format = remember(context) { Format(context) }
        var selection by rememberSaveable { mutableStateOf<Pair<Long, Long>?>(null) }
        Box(Modifier.fillMaxSize().padding(inner), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                NameNote(detail.nameKind)
                // Every detail page begins with this figure; all others below are parts of it or no shares at all.
                detail.app?.sharePercent?.let {
                    Facts(listOf(Fact(stringResource(R.string.fact_share), format.share(it, detail.app.powerMah),
                        Explanations.share(detail.powerSource, noCpu = detail.noCpu, cpuUnattributed = detail.cpuUnattributed))))
                }
                if (detail.androidPackages.isNotEmpty()) Explained(serviceText(detail.androidPackages), onTips)
                AppRecommendations(detail, format, actions, onOpenAccess) { sheetState.opened = it }
                findingsWithoutRow(detail).forEach { FindingBox(it, format, detail.nowMs) }
                if (detail.sharesPending) TermText(stringResource(R.string.shares_pending), style = MaterialTheme.typography.bodyLarge)
                detail.timeline?.let {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TimelineTitle(stringResource(if (it.share) R.string.detail_activity_share else R.string.detail_activity),
                            Explanations.timeline(it))
                        Timeline(it, selection, { selection = it }, description = stringResource(R.string.detail_activity_label, detail.name),
                            plotHeight = 72.dp)
                        Explanations.wakeLanes(it).takeIf(String::isNotEmpty)?.let { meaning ->
                            TermText(meaning, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                val app = detail.app
                if (app == null) {
                    TermText(stringResource(R.string.detail_no_values), style = MaterialTheme.typography.bodyLarge)
                } else {
                    ComponentsSection(app, format, onOpenSystem)
                    val chart = LocalChartColors.current
                    val context = LocalContext.current
                    val explain = FactExplanations(context, detail.level)
                    Facts(buildList {
                        // Rows that would only say "0 min" are left out; the data always stay.
                        fun time(label: String, ms: Long?, info: Explanation, color: Color? = null) {
                            if (ms != null && ms >= 60_000) add(Fact(label, format.duration(ms), info, color))
                        }
                        time(stringResource(R.string.fact_on_screen), app.onScreenMs,
                            explain.of(R.string.fact_on_screen, R.string.info_on_screen, R.string.term_top), chart.screen)
                        time(stringResource(R.string.fact_background), app.backgroundMs,
                            explain.of(R.string.fact_background, R.string.info_background, R.string.term_process_state))
                        serviceValue(detail.service, app.foregroundServiceMs, detail.nowMs, format)?.let {
                            add(Fact(stringResource(R.string.fact_foreground_service), it,
                                explain.of(R.string.fact_foreground_service, R.string.info_service, R.string.term_service,
                                    // With events the total comes from them, without them from the battery statistics.
                                    if (detail.service != null) Counted.WITH_CHARGER else Counted.ON_BATTERY)))
                        }
                        time(stringResource(R.string.fact_cpu), app.cpuMs,
                            explain.of(R.string.fact_cpu, R.string.info_cpu, R.string.term_cpu), chart.cpu)
                        app.partialWakelockMs?.takeIf { it >= 60_000 }?.let { total ->
                            val count = detail.wakelockCount
                            add(Fact(stringResource(R.string.fact_wakelocks),
                                if (count != null) stringResource(R.string.fact_wakelocks_value, count, format.duration(total)) else format.duration(total),
                                explain.of(R.string.fact_wakelocks, R.string.info_wakelocks, R.string.term_wakelock, Counted.SCREEN_OFF),
                                chart.wakelock, note = stringResource(R.string.fact_wakelocks_note)))
                        }
                        time(stringResource(R.string.fact_longest_wakelock), app.longestWakelockMs,
                            explain.of(R.string.fact_longest_wakelock, R.string.info_longest_wakelock, R.string.term_wakelock, Counted.SCREEN_OFF),
                            chart.wakelock)
                        app.wakeupAlarms?.takeIf { it > 0 }?.let { add(Fact(stringResource(R.string.fact_alarms), format.number(it.toDouble(), 0), explain.of(R.string.fact_alarms, R.string.info_alarms, R.string.term_alarms, Counted.SCREEN_OFF),
                            chart.alarms, note = stringResource(R.string.fact_alarms_note))) }
                        app.jobCount?.takeIf { it > 0 }?.let { add(Fact(stringResource(R.string.fact_jobs), format.number(it.toDouble(), 0),
                            explain.of(R.string.fact_jobs, R.string.info_jobs, R.string.term_jobs))) }
                        time(stringResource(R.string.fact_gps), app.gpsMs,
                            explain.of(R.string.fact_gps, R.string.info_gps, R.string.term_gps), chart.gps)
                        add(Fact(stringResource(R.string.fact_mobile_data), format.megabytes(app.mobileBytes),
                            explain.of(R.string.fact_mobile_data, R.string.info_mobile_data), chart.data))
                        add(Fact(stringResource(R.string.fact_wifi_data), format.megabytes(app.wifiBytes),
                            explain.of(R.string.fact_wifi_data, R.string.info_wifi_data), chart.data))
                        if (app.packages.size > 1) add(Fact(stringResource(R.string.fact_packages), app.packages.joinToString("\n"),
                            explain.of(R.string.fact_packages, R.string.info_packages, R.string.term_shared_uid, Counted.ALWAYS)))
                    })
                }
                if (detail.level != Level.DEEP && noAdvice(detail) != NoAdvice.LOCKED) LockedRow(stringResource(R.string.locked_app_values), onOpenAccess)
                if (pages.isNotEmpty() && ownSettings(detail)) SettingsButtons(detail, pages, onOpenSettings)
            }
        }
        AppSheet(detail, format, actions, sheetState)
    }
}

/**
 * "Running now since 06:43, 2 h 10 min in total", "Ran until 08:53, 10 min in total", or only the total. Start, end
 * and total of one sentence come from the same source: [totalMs], of the battery statistics, only without events.
 */
@Composable
private fun serviceValue(service: ServiceState?, totalMs: Long, nowMs: Long, format: Format): String? = when (service) {
    is ServiceState.Running ->
        stringResource(R.string.fact_service_running, format.time(service.sinceMs, nowMs), format.duration(service.totalMs))
    is ServiceState.Ended -> if (service.totalMs <= 0) null else {
        stringResource(R.string.fact_service_ended, format.time(service.atMs, nowMs), format.duration(service.totalMs))
    }
    null -> if (totalMs < 60_000) null else format.duration(totalMs)
}

private fun ownSettings(detail: AppDetailUi) =
    detail.nameKind == NameKind.INSTALLED && !detail.key.startsWith("uid:") && detail.key != SYSTEM_PACKAGE

/** The pages that help with this app: its battery page and those its findings point to, each once. */
internal fun detailPages(context: Context, detail: AppDetailUi): List<FixPage> {
    if (!ownSettings(detail)) return emptyList()
    val wanted = if (detail.isProtected) {
        listOf(FixPage.APP_INFO)
    } else {
        listOf(FixPage.APP_BATTERY) + detail.findings.map { it.kind.page }
            .filter { it == FixPage.APP_BATTERY || it == FixPage.APP_DATA || it == FixPage.APP_INFO }
    }
    return wanted.mapNotNull { AppSettings.page(context, it, detail.key) }.distinct()
}

/** Each button says which page opens, the line below what can be changed there; what cannot comes once at the end. */
@Composable
private fun SettingsButtons(detail: AppDetailUi, pages: List<FixPage>, onOpen: (FixPage) -> Unit) {
    val service = detail.service != null || (detail.app?.foregroundServiceMs ?: 0) > 0
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        pages.forEach { page ->
            val (button, hint) = when (page) {
                FixPage.APP_BATTERY -> R.string.detail_open_battery_settings to R.string.detail_hint_battery
                FixPage.APP_DATA -> R.string.detail_open_data to R.string.detail_hint_data
                else -> R.string.detail_open_app_info to R.string.detail_hint_app_info
            }
            OutlinedButton(onClick = { onOpen(page) }) { Text(stringResource(button)) }
            TermText(stringResource(hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (service) {
            TermText(stringResource(R.string.detail_hint_service), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** What the app's own use was made of: the answer to "why does it use so much when I hardly used it". */
@Composable
private fun ComponentsSection(app: AppReport, format: Format, onOpen: (SystemPlace) -> Unit) {
    val rows = format.components(app.components, LocalChartColors.current, R.string.component_value_app, onOpen)
    if (rows.isEmpty() || (app.sharePercent ?: 0.0) < LISTED_SHARE) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(R.string.detail_components))
        Facts(rows)
        val screen = if (app.onScreenMs >= 60_000) stringResource(R.string.detail_components_screen, format.duration(app.onScreenMs)) else null
        TermText(listOfNotNull(stringResource(R.string.detail_components_note), screen).joinToString(" "),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Why the app has no ordinary name, with the reason behind the (i). */
@Composable
private fun NameNote(kind: NameKind) {
    val (note, reason) = when (kind) {
        NameKind.INSTALLED -> return
        NameKind.REMOVED -> R.string.name_removed to R.string.info_name_removed
        NameKind.OTHER_PROFILE -> R.string.name_other_profile to R.string.info_name_other_profile
        NameKind.SANDBOX -> R.string.name_sandbox to R.string.info_name_sandbox
        NameKind.ISOLATED -> R.string.name_isolated to R.string.info_name_isolated
        NameKind.UNKNOWN -> R.string.name_unknown to R.string.info_name_unknown
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TermText(stringResource(note), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        InfoButton(Explanation(stringResource(note), stringResource(reason)))
    }
}

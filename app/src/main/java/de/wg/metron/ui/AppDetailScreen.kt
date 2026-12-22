// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.Level

/**
 * One app since the charge: its finding first, then its activity as a timeline (structure C) and the values.
 * Values that need deep access sit in one locked row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailScreen(detail: AppDetailUi, onBack: () -> Unit, onOpenAccess: () -> Unit, onOpenSettings: (String) -> Unit) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(detail.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                detail.findings.forEach { FindingBox(it, format, detail.nowMs) }
                detail.timeline?.let {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle(stringResource(if (detail.level == Level.DEEP) R.string.detail_activity_share else R.string.detail_activity))
                        Timeline(it, selection, { selection = it }, description = stringResource(R.string.detail_activity_label, detail.name),
                            plotHeight = 72.dp)
                    }
                }
                val app = detail.app
                if (app == null) {
                    Text(stringResource(R.string.detail_no_values), style = MaterialTheme.typography.bodyLarge)
                } else {
                    Facts(buildList {
                        app.sharePercent?.let { add(stringResource(R.string.fact_share) to format.percent(it)) }
                        // Rows that would only say "0 min" are left out; the share and the data always stay.
                        fun time(label: String, ms: Long?) { if (ms != null && ms >= 60_000) add(label to format.duration(ms)) }
                        time(stringResource(R.string.fact_on_screen), app.onScreenMs)
                        time(stringResource(R.string.fact_background), app.backgroundMs)
                        time(stringResource(R.string.fact_foreground_service), app.foregroundServiceMs)
                        time(stringResource(R.string.fact_cpu), app.cpuMs)
                        app.partialWakelockMs?.takeIf { it >= 60_000 }?.let { total ->
                            val count = detail.wakelockCount
                            add(stringResource(R.string.fact_wakelocks) to
                                if (count != null) stringResource(R.string.fact_wakelocks_value, count, format.duration(total)) else format.duration(total))
                        }
                        time(stringResource(R.string.fact_longest_wakelock), app.longestWakelockMs)
                        app.wakeupAlarms?.takeIf { it > 0 }?.let { add(stringResource(R.string.fact_alarms) to format.number(it.toDouble(), 0)) }
                        app.jobCount?.takeIf { it > 0 }?.let { add(stringResource(R.string.fact_jobs) to format.number(it.toDouble(), 0)) }
                        time(stringResource(R.string.fact_gps), app.gpsMs)
                        add(stringResource(R.string.fact_mobile_data) to format.megabytes(app.mobileBytes))
                        add(stringResource(R.string.fact_wifi_data) to format.megabytes(app.wifiBytes))
                        if (app.packages.size > 1) add(stringResource(R.string.fact_packages) to app.packages.joinToString("\n"))
                    })
                }
                if (detail.level != Level.DEEP) LockedRow(stringResource(R.string.locked_app_values), onOpenAccess)
                if (!detail.key.startsWith("uid:") && detail.key != de.wg.metron.core.analysis.SYSTEM_PACKAGE) {
                    OutlinedButton(onClick = { onOpenSettings(detail.key) }) { Text(stringResource(R.string.detail_open_settings)) }
                }
            }
        }
    }
}

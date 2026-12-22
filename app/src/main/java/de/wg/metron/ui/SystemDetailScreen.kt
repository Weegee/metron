// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.SystemPart

/**
 * The system since the charge: the tapped part first, then the other parts, and the largest kernel wakelocks and
 * wakeup reasons as Android names them (raw text, not translated).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemDetailScreen(detail: SystemDetailUi, onBack: () -> Unit, onOpenAccess: () -> Unit) {
    Scaffold(topBar = {
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PartSymbol(detail.part, 32.dp)
                    Text(stringResource(detail.part.label))
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back)) }
            },
        )
    }) { inner ->
        val context = LocalContext.current
        val format = remember(context) { Format(context) }
        Box(Modifier.fillMaxSize().padding(inner), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (detail.level != Level.DEEP) {
                    LockedRow(stringResource(R.string.locked_system), onOpenAccess)
                    return@Column
                }
                val own = detail.parts.firstOrNull { it.part == detail.part }
                val share = if (detail.part == SystemPart.UNATTRIBUTED) Explanations.unattributed(detail.noCpu)
                else Explanations.share(detail.powerSource, noCpu = detail.noCpu, cpuUnattributed = detail.cpuUnattributed)
                if (detail.sharesPending) Text(stringResource(R.string.shares_pending), style = MaterialTheme.typography.bodyLarge)
                val chart = LocalChartColors.current
                val context = LocalContext.current
                val explain = FactExplanations(context, detail.level)
                Facts(buildList {
                    own?.sharePercent?.let { add(Fact(stringResource(R.string.fact_share), format.percent(it), share)) }
                    own?.activeMs?.let { add(Fact(stringResource(R.string.fact_active), format.duration(it),
                        explain.of(R.string.fact_active, R.string.info_active, R.string.term_active), chart.of(detail.part))) }
                    if (detail.part == SystemPart.CELL) {
                        val active = detail.radioActiveMs
                        val unplugged = detail.unpluggedMs
                        if (active != null && unplugged != null && unplugged > 0) {
                            add(Fact(stringResource(R.string.fact_radio_share), format.percent(active * 100.0 / unplugged),
                                explain.of(R.string.fact_radio_share, R.string.info_radio_share, R.string.term_radio)))
                        }
                    }
                })
                // The parts of a part are shares too.
                val components = format.components(own?.takeIf { it.sharePercent != null }?.components.orEmpty(), LocalChartColors.current)
                if (components.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.system_components))
                    Facts(components)
                }
                val others = detail.parts.filter { it.part != detail.part }
                if (others.isNotEmpty()) {
                    SectionTitle(stringResource(R.string.system_other_parts))
                    Facts(others.map { Fact(stringResource(it.part.label), it.sharePercent?.let(format::percent) ?: "") })
                }
                RawList(stringResource(R.string.system_kernel_wakelocks), detail.kernelWakelocks.map { it.first to format.duration(it.second) })
                RawList(stringResource(R.string.system_wakeup_reasons), detail.wakeupReasons.map { it.first to format.number(it.second.toDouble(), 0) })
            }
        }
    }
}

@Composable
private fun RawList(title: String, rows: List<Pair<String, String>>) {
    if (rows.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(title)
        Text(stringResource(R.string.system_raw_hint), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        rows.forEach { (name, value) ->
            Row2(name, value)
        }
    }
}

@Composable
private fun Row2(name: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

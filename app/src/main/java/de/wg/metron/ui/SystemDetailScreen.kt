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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.RestSum
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.WakeCause
import de.wg.metron.core.analysis.WakeGroup
import de.wg.metron.core.analysis.restSum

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
                        explain.of(R.string.fact_active, if (detail.part == SystemPart.CELL) R.string.info_cell_active else R.string.info_active,
                            R.string.term_active), chart.of(detail.part))) }
                    if (detail.part == SystemPart.CELL) {
                        val active = detail.radioActiveMs
                        val unplugged = detail.unpluggedMs
                        if (active != null && unplugged != null && unplugged > 0) {
                            add(Fact(stringResource(R.string.fact_radio_share), format.percent(active * 100.0 / unplugged),
                                explain.of(R.string.fact_radio_share, R.string.info_radio_share, R.string.term_radio)))
                        }
                    }
                })
                if (detail.part == SystemPart.UNATTRIBUTED) {
                    restSum(detail.drainedMah, detail.parts)?.let { RestExplained(it, detail.cpuUnattributed, format) }
                }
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
                WakeList(stringResource(R.string.system_kernel_wakelocks), detail.kernelWakelocks, stringResource(R.string.info_wake_overlap),
                    format::duration)
                val resources = LocalResources.current
                WakeList(stringResource(R.string.system_wakeup_reasons), detail.wakeupReasons, null) {
                    resources.getQuantityString(R.plurals.system_wakeup_count, it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), format.number(it.toDouble(), 0))
                }
            }
        }
    }
}

/** Where "Not attributed" comes from, with the figures of this period, and what it says and does not say. */
@Composable
private fun RestExplained(sum: RestSum, noCpu: Boolean, format: Format) {
    @Composable
    fun line(label: Int, sign: String, value: Long) = Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(sign + stringResource(R.string.format_mah, format.number(value.toDouble(), 0)), style = MaterialTheme.typography.bodyLarge)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.rest_title))
        line(R.string.rest_drained, "", sum.drainedMah)
        line(R.string.rest_estimated, "\u2212 ", sum.estimatedMah)
        HorizontalDivider()
        line(R.string.export_part_unattributed, "= ", sum.restMah)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(
            if (noCpu) R.string.rest_why_no_cpu else R.string.rest_why,
            R.string.rest_harmless,
            if (noCpu) R.string.rest_compare_no_cpu else R.string.rest_compare,
        ).forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyLarge) }
    }
}

/** What held or woke the phone by cause; names without an explanation follow as Android reports them. */
@Composable
private fun WakeList(title: String, groups: List<WakeGroup>, note: String?, value: (Long) -> String) {
    if (groups.isEmpty()) return
    val (known, unknown) = groups.partition { it.known }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(title)
        Facts(known.map { group ->
            val label = wakeLabel(group)
            Fact(label, value(group.value), Explanation(
                label,
                listOfNotNull(
                    if (group.aborted) stringResource(R.string.info_wake_aborted) else null,
                    *group.causes.map { stringResource(it.meaning) }.toTypedArray(),
                    note.takeIf { group.names.size > 1 },
                ).joinToString("\n\n"),
                term = group.names.take(8).joinToString("\n", prefix = "\n") { (name, own) -> "$name: ${value(own)}" },
            ))
        })
        if (unknown.isNotEmpty()) {
            Text(stringResource(R.string.system_raw_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            unknown.forEach { Row2(it.names.single().first, value(it.value)) }
        }
    }
}

@Composable
private fun wakeLabel(group: WakeGroup): String {
    val causes = group.causes.map { stringResource(it.label) }.joinToString(", ")
    return when {
        !group.aborted -> causes
        causes.isEmpty() -> stringResource(R.string.wake_aborted)
        else -> stringResource(R.string.wake_aborted_by, causes)
    }
}

private val WakeCause.label get() = when (this) {
    WakeCause.APPS -> R.string.wake_apps
    WakeCause.SCREEN -> R.string.wake_screen
    WakeCause.ANDROID -> R.string.wake_android
    WakeCause.SLEEP_DELAY -> R.string.wake_sleep_delay
    WakeCause.TIMER -> R.string.wake_timer
    WakeCause.MODEM -> R.string.wake_modem
    WakeCause.WIFI -> R.string.wake_wifi
    WakeCause.BLUETOOTH -> R.string.wake_bluetooth
    WakeCause.POWER_BUTTON -> R.string.wake_power_button
    WakeCause.BATTERY_GAUGE -> R.string.wake_battery_gauge
}

private val WakeCause.meaning get() = when (this) {
    WakeCause.APPS -> R.string.info_wake_apps
    WakeCause.SCREEN -> R.string.info_wake_screen
    WakeCause.ANDROID -> R.string.info_wake_android
    WakeCause.SLEEP_DELAY -> R.string.info_wake_sleep_delay
    WakeCause.TIMER -> R.string.info_wake_timer
    WakeCause.MODEM -> R.string.info_wake_modem
    WakeCause.WIFI -> R.string.info_wake_wifi
    WakeCause.BLUETOOTH -> R.string.info_wake_bluetooth
    WakeCause.POWER_BUTTON -> R.string.info_wake_power_button
    WakeCause.BATTERY_GAUGE -> R.string.info_wake_battery_gauge
}

@Composable
private fun Row2(name: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

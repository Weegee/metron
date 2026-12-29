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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.RestSum
import de.wg.metron.core.analysis.SystemGroup
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.core.analysis.SystemReport
import de.wg.metron.core.analysis.WakeCause
import de.wg.metron.core.analysis.WakeGroup
import de.wg.metron.core.analysis.group
import de.wg.metron.core.analysis.place
import de.wg.metron.core.analysis.restSum
import de.wg.metron.core.analysis.usedOn
import de.wg.metron.core.tips.NowHint

/**
 * One part of the system since the charge, built like the page of an app: its share of the whole, then only what that
 * share is made of. A piece of the phone also names who used it; Android what kept the phone awake and woke it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemDetailScreen(
    detail: SystemDetailUi, onBack: () -> Unit, onOpenAccess: () -> Unit, onOpenApp: (String) -> Unit = {},
    onOpenSystem: (SystemPlace) -> Unit = {}, hints: List<NowHint> = emptyList(), onTips: () -> Unit = {},
) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    val name = detail.place.title(format)
    Scaffold(topBar = {
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PartSymbol(detail.part, 32.dp)
                    Text(name)
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back)) }
            },
        )
    }) { inner ->
        Box(Modifier.fillMaxSize().padding(inner), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val about = partText(detail.place)
                if (detail.level != Level.DEEP) {
                    LockedRow(stringResource(R.string.locked_system), onOpenAccess)
                    hints.forEach { NowHintBox(it) }
                    about?.let { Explained(it, onTips) }
                    return@Column
                }
                val own = detail.parts.firstOrNull { it.place == detail.place }
                val group = detail.place.group
                val share = if (detail.part == SystemPart.UNATTRIBUTED) Explanations.unattributed(detail.noCpu)
                else Explanations.share(detail.powerSource, noCpu = detail.noCpu, cpuUnattributed = detail.cpuUnattributed)
                if (detail.sharesPending) Text(stringResource(R.string.shares_pending), style = MaterialTheme.typography.bodyLarge)
                val chart = LocalChartColors.current
                val explain = FactExplanations(context, detail.level)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    own?.sharePercent?.let { Facts(listOf(Fact(stringResource(R.string.fact_share), format.share(it, own.powerMah), share))) }
                    shareNote(detail, own, name)?.let {
                        TermText(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // The share first, then what is true right now, then what this is.
                hints.forEach { NowHintBox(it) }
                about?.let { Explained(it, onTips) }
                val facts = buildList {
                    // The resting phone is not "active": its time has a wording of its own.
                    val idle = detail.part == SystemPart.IDLE
                    val label = if (idle) R.string.fact_idle else R.string.fact_active
                    val meaning = when (detail.part) {
                        SystemPart.CELL -> R.string.info_cell_active
                        SystemPart.IDLE -> R.string.info_idle
                        else -> R.string.info_active
                    }
                    own?.activeMs?.let { add(Fact(stringResource(label), format.duration(it),
                        explain.of(label, meaning, R.string.term_active), chart.of(detail.part))) }
                    if (detail.part == SystemPart.CELL) {
                        val active = detail.radioActiveMs
                        val unplugged = detail.unpluggedMs
                        if (active != null && unplugged != null && unplugged > 0) {
                            add(Fact(stringResource(R.string.fact_radio_share), format.percent(active * 100.0 / unplugged),
                                explain.of(R.string.fact_radio_share, R.string.info_radio_share, R.string.term_radio)))
                        }
                    }
                }
                if (facts.isNotEmpty()) Facts(facts)
                if (detail.part == SystemPart.UNATTRIBUTED) {
                    restSum(detail.drainedMah, detail.parts, detail.restScreenOffMah)?.let { RestExplained(it, detail.cpuUnattributed, format) }
                }
                // The components of a part are shares of that part, never of the whole.
                val components = format.components(own?.takeIf { it.sharePercent != null }?.components.orEmpty(), chart,
                    R.string.component_value_part, onOpenSystem.takeIf { group == SystemGroup.ANDROID })
                if (components.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle(stringResource(R.string.detail_components))
                    Facts(components)
                    TermText(stringResource(R.string.system_components_note, name), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (detail.users.isNotEmpty()) UsersSection(detail, name, format, onOpenApp, onOpenSystem)
                if (group == SystemGroup.ANDROID) {
                    WakeList(stringResource(R.string.system_kernel_wakelocks), detail.kernelWakelocks,
                        stringResource(R.string.info_wake_overlap), format::duration)
                    val resources = LocalResources.current
                    WakeList(stringResource(R.string.system_wakeup_reasons), detail.wakeupReasons, null) {
                        resources.getQuantityString(R.plurals.system_wakeup_count, it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), format.number(it.toDouble(), 0))
                    }
                }
            }
        }
    }
}

/** What the share leaves out, or why there is none. */
@Composable
private fun shareNote(detail: SystemDetailUi, own: SystemReport?, name: String): String? = when {
    detail.part == SystemPart.ANDROID_SYSTEM -> stringResource(R.string.android_system_note)
    detail.place.group != SystemGroup.HARDWARE || detail.part == SystemPart.SCREEN -> null
    own?.sharePercent != null -> stringResource(R.string.hardware_share_note)
    own == null && detail.powerSource != null -> stringResource(R.string.hardware_no_share, name)
    else -> null
}

private const val LISTED_USERS = 10

/**
 * Who used a piece of the phone, the most first: the screen by time on it, everything else by the charge Android billed.
 * No percentages, because this charge is part of the share of the users and not of the one above.
 */
fun partUsers(place: SystemPlace, apps: List<AppRow>, system: List<SystemReport>): List<PartUser> {
    if (place.group != SystemGroup.HARDWARE) return emptyList()
    if (place.part == SystemPart.SCREEN) {
        return apps.filter { it.report.onScreenMs >= 60_000 }.sortedByDescending { it.report.onScreenMs }
            .map { PartUser(it.report.key, it.name, it.iconPackage, null, it.report.onScreenMs) }
    }
    val users = apps.map { PartUser(it.report.key, it.name, it.iconPackage, usedOn(place, it.report.components)) } +
        system.filter { it.part == SystemPart.ANDROID_SYSTEM }.map { PartUser(null, "", null, usedOn(place, it.components)) }
    return users.filter { (it.mah ?: 0.0) >= LISTED_MAH }.sortedByDescending { it.mah }
}

/** Less would show as "0.0 mAh". */
private const val LISTED_MAH = 0.05

@Composable
private fun UsersSection(
    detail: SystemDetailUi, name: String, format: Format, onOpenApp: (String) -> Unit, onOpenSystem: (SystemPlace) -> Unit,
) {
    val screen = detail.part == SystemPart.SCREEN
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(R.string.hardware_users, name))
        TermText(stringResource(if (screen) R.string.hardware_users_screen_note else R.string.hardware_users_note),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val android = stringResource(SystemPart.ANDROID_SYSTEM.label)
        Facts(detail.users.take(LISTED_USERS).map { user ->
            val value = user.ms?.let(format::duration) ?: stringResource(R.string.format_mah, format.milliampHours(user.mah ?: 0.0))
            Fact(if (user.key == null) android else user.name, value, open = {
                if (user.key == null) onOpenSystem(SystemPlace(SystemPart.ANDROID_SYSTEM)) else onOpenApp(user.key)
            })
        })
        val rest = detail.users.size - LISTED_USERS
        if (rest > 0) Note(pluralStringResource(R.plurals.list_more, rest, rest))
    }
}

/** Where "Not attributed" comes from, with the figures of this period, and what it says and does not say. */
@Composable
private fun RestExplained(sum: RestSum, noCpu: Boolean, format: Format) {
    // As in Facts: at a large font the figure goes below its label, or the label's words break apart.
    val stacked = LocalDensity.current.fontScale >= STACK_FONT_SCALE
    @Composable
    fun line(label: Int, sign: String, value: Long) {
        val name = stringResource(label)
        val figure = sign + stringResource(R.string.format_mah, format.number(value.toDouble(), 0))
        val whole = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
        if (stacked) {
            Column(whole) {
                Text(name, style = MaterialTheme.typography.bodyLarge)
                Text(figure, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
            }
        } else {
            Row(whole, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(figure, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.rest_title))
        line(R.string.rest_drained, "", sum.drainedMah)
        line(R.string.rest_estimated, "\u2212 ", sum.estimatedMah)
        HorizontalDivider()
        line(R.string.export_part_unattributed, "= ", sum.restMah)
    }
    val off = sum.screenOffMah
    val on = sum.screenOnMah
    if (off != null && on != null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.rest_split_title))
        line(R.string.rest_screen_on, "", on)
        line(R.string.rest_screen_off, "", off)
        Text(stringResource(R.string.rest_split_note), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(
            if (noCpu) R.string.rest_why_no_cpu else R.string.rest_why,
            if (noCpu) R.string.rest_harmless_no_cpu else R.string.rest_harmless,
            if (noCpu) R.string.rest_compare_no_cpu else R.string.rest_compare,
        ).forEach { TermText(stringResource(it), style = MaterialTheme.typography.bodyLarge) }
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
            TermText(stringResource(R.string.system_raw_hint), style = MaterialTheme.typography.bodySmall,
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

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.wg.metron.R

/** State of health, charge cycles, temperature and the capacity, below the timeline as in structure C. */
@Composable
fun BatteryHealth(health: HealthUi, format: Format, modifier: Modifier = Modifier) {
    fun mah(value: Int) = format.number(value.toDouble(), 0)
    val unknown = stringResource(R.string.health_unknown)
    val percent = health.healthPercent
    val state = when {
        percent == null -> unknown
        else -> stringResource(if (percent >= HEALTH_NORMAL) R.string.health_normal else R.string.health_reduced,
            format.wholePercent(percent))
    }
    val meaning = when {
        percent != null && health.reportedByBattery -> stringResource(R.string.info_health_reported)
        percent != null && health.capacityMah != null && health.designMah != null ->
            stringResource(R.string.info_health_estimated, mah(health.capacityMah), mah(health.designMah))
        else -> stringResource(R.string.info_health_unknown)
    }
    val rows = buildList {
        add(Fact(stringResource(if (health.reportedByBattery) R.string.info_health_title else R.string.health_state), state, Explanation(
            stringResource(R.string.info_health_title), meaning,
            stringResource(R.string.info_health_normal), stringResource(R.string.info_health_term))))
        health.cycleCount?.let {
            add(Fact(stringResource(R.string.health_cycles), format.number(it.toDouble(), 0), Explanation(
                stringResource(R.string.health_cycles), stringResource(R.string.info_cycles_meaning),
                stringResource(R.string.info_cycles_normal), stringResource(R.string.info_cycles_term))))
        }
        health.temperatureDeciC?.let {
            add(Fact(stringResource(R.string.health_temperature),
                stringResource(R.string.format_celsius, format.number(it / 10.0, 1)), Explanation(
                    stringResource(R.string.health_temperature), stringResource(R.string.info_temperature_meaning),
                    stringResource(R.string.info_temperature_normal), stringResource(R.string.info_temperature_term))))
        }
        health.capacityMah?.let {
            add(Fact(stringResource(R.string.health_capacity), stringResource(R.string.health_capacity_value, mah(it)), Explanation(
                stringResource(R.string.health_capacity), stringResource(R.string.info_capacity_meaning),
                health.designMah?.let { design -> stringResource(R.string.info_capacity_normal, mah(design)) },
                stringResource(R.string.info_capacity_term))))
        }
    }
    Column(modifier) {
        SectionTitle(stringResource(R.string.health_title), Modifier.padding(bottom = 4.dp))
        Facts(rows)
    }
}

/** From this state of health on a battery counts as normal. */
private const val HEALTH_NORMAL = 80

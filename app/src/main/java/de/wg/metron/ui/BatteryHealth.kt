// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.wg.metron.R

/** Charge cycles, temperature and the estimated capacity, below the timeline as in structure C. */
@Composable
fun BatteryHealth(health: HealthUi, format: Format, modifier: Modifier = Modifier) {
    val rows = buildList {
        health.cycleCount?.let { add(Fact(stringResource(R.string.health_cycles), format.number(it.toDouble(), 0))) }
        health.temperatureDeciC?.let { add(Fact(stringResource(R.string.health_temperature), stringResource(R.string.format_celsius, format.number(it / 10.0, 1)))) }
        health.capacityMah?.let { add(Fact(stringResource(R.string.health_capacity), stringResource(R.string.health_capacity_value, format.number(it.toDouble(), 0)))) }
    }
    if (rows.isEmpty()) return
    Column(modifier) {
        SectionTitle(stringResource(R.string.health_title), Modifier.padding(bottom = 4.dp))
        Facts(rows)
    }
}

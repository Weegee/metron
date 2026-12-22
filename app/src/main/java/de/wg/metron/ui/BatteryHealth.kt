// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.wg.metron.R

/**
 * State of health, charge cycles, temperature and the capacity, the card of the battery page. Health and its
 * sheet lead to the dialog for the capacity when new, which [onEnterCapacity] opens.
 */
@Composable
fun BatteryHealth(health: HealthUi, format: Format, onEnterCapacity: () -> Unit, modifier: Modifier = Modifier) {
    val percent = health.healthPercent
    val explanation = healthExplanation(health, format, onEnterCapacity)
    val state = when {
        percent != null -> stringResource(if (percent >= HEALTH_NORMAL) R.string.health_normal else R.string.health_reduced,
            format.wholePercent(percent))
        health.halfCounted -> stringResource(R.string.health_unclear)
        else -> stringResource(R.string.health_unknown)
    }
    // Without a percentage, a capacity today is half of it: the other half can be entered. Not so where both are
    // known and do not fit together; the (i) still leads to the dialog then.
    val enter = explanation.action.takeIf { percent == null && !health.halfCounted && health.capacityMah != null }
    val rows = buildList {
        val label = stringResource(
            if (health.reportedByBattery || enter != null) R.string.info_health_title else R.string.health_state,
        )
        add(Fact(label, state, explanation, action = enter))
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
            val value = health.designMah
                ?.let { design -> stringResource(R.string.health_capacity_value_of, format.mah(it), format.mah(design)) }
                ?: stringResource(R.string.health_capacity_value, format.mah(it))
            add(Fact(stringResource(R.string.health_capacity), value,
                Explanation(
                    stringResource(R.string.health_capacity), stringResource(R.string.info_capacity_meaning),
                    health.designMah?.let { design -> stringResource(R.string.info_capacity_normal, format.mah(design)) },
                    stringResource(R.string.info_capacity_term))))
        }
    }
    Column(modifier) { Facts(rows) }
}

/** The (i) of the health row: what the percentage compares and where both capacities come from. */
@Composable
fun healthExplanation(health: HealthUi, format: Format, onChange: () -> Unit): Explanation {
    val capacity = health.capacityMah
    val design = health.designMah
    val now = when (health.capacitySource) {
        CapacitySource.LEARNED -> stringResource(R.string.info_now_learned)
        CapacitySource.RUNS -> pluralStringResource(R.plurals.info_now_runs, health.runs, health.runs)
        CapacitySource.CHARGE -> stringResource(R.string.info_now_charge)
        null -> null
    }
    val meaning = when {
        health.halfCounted -> stringResource(R.string.info_health_half_counted)
        health.healthPercent != null && health.reportedByBattery -> stringResource(R.string.info_health_reported)
        health.healthPercent != null && capacity != null && design != null -> listOfNotNull(
            stringResource(R.string.info_health_estimated, format.mah(capacity), format.mah(design)),
            now,
            stringResource(when {
                health.enteredMah != null -> R.string.info_new_entered
                health.suppliedByList -> R.string.info_new_list
                else -> R.string.info_new_phone
            }),
        ).joinToString("\n\n")
        capacity != null && design == null -> listOfNotNull(stringResource(R.string.info_health_needs_new), now).joinToString("\n\n")
        capacity != null && design != null -> listOfNotNull(
            stringResource(R.string.info_health_mismatch, format.mah(capacity), format.mah(design)), now,
        ).joinToString("\n\n")
        else -> stringResource(R.string.info_health_unknown)
    }
    val change = if (capacity == null && design == null) null else {
        Action(stringResource(if (design == null) R.string.health_enter_new else R.string.health_change_new), onChange)
    }
    return Explanation(
        stringResource(R.string.info_health_title), meaning,
        stringResource(R.string.info_health_normal), stringResource(R.string.info_health_term), change,
    )
}

private fun Format.mah(value: Int) = number(value.toDouble(), 0)

/** From this state of health on a battery counts as normal. */
private const val HEALTH_NORMAL = 80

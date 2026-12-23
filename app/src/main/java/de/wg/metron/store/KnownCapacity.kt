// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import de.wg.metron.core.analysis.Capacity
import de.wg.metron.core.analysis.CapacityRun

// What the battery holds today, from three sources; the first that can be told counts, in this order.

/** As Android learned it, from the newest of [rows] that says so. */
internal fun learnedCapacityMah(rows: List<SnapshotEntity>, latest: SnapshotEntity): Int? =
    (listOf(latest) + rows.asReversed())
        .firstNotNullOfOrNull { row -> row.learnedCapacityMah?.takeIf { it in Capacity.PLAUSIBLE_MAH } }

/** The last larger charges and discharges, of which the median counts. */
internal fun newestRuns(stored: List<CapacityRunEntity>, now: Long): List<CapacityRun> {
    // A run that ended after now was read under a wrong clock and would stay the newest.
    val until = now + SnapshotRepository.CLOCK_TOLERANCE_MS
    return Capacity.newest(stored.filter { it.endMs <= until }.map { CapacityRun(it.endMs, it.points, it.capacityMah) })
}

/** The charge counter at the current level. */
internal fun chargeCapacityMah(latest: SnapshotEntity): Int? =
    latest.chargeCounterUah?.takeIf { it > 0 && latest.levelPercent in 5..100 }
        ?.let { (it / latest.levelPercent / 10).toInt() }
        // Too little or too much for a battery: a placeholder or another unit, as in the Android emulator.
        ?.takeIf { it in Capacity.PLAUSIBLE_MAH }

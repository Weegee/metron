// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import kotlin.math.abs
import kotlin.math.roundToInt

/** What a snapshot says about the charge of the battery. */
data class ChargeReading(
    val timeMs: Long,
    val plugged: Boolean,
    val levelPercent: Int,
    /** What is left in the battery, in µAh; null when the phone names no charge counter. */
    val counterUah: Long?,
)

/** The full capacity one run points to: the charge that went in or out for the [points] of level it covered. */
data class CapacityRun(val endMs: Long, val points: Int, val capacityMah: Int)

/**
 * The full capacity of the battery, worked out from how the charge counter moves with the level: works on every phone
 * with a charge counter and needs no access. A run is a series of readings, on the charger or off it throughout, in
 * which level and counter move the same way: both up or both down. It is measured from the last reading of its first
 * level to the first reading of its last level, so that hours at one level (100 %, a charge limit) do not count.
 */
object Capacity {
    /** From this many points of level on the rounding of the level matters little. */
    const val MIN_POINTS = 20
    /** Readings further apart may have missed a restart or a new calibration. Android may wait hours in deep sleep. */
    const val MAX_GAP_MS = 6L * 60 * 60 * 1000
    /** A phone or tablet battery; anything else is a counter in the wrong unit or a reset. */
    val PLAUSIBLE_MAH = 500..30_000
    private const val RUNS = 5

    /** The runs that are over, from [readings] in the order of their time; a run still going on is left out. */
    fun runs(readings: List<ChargeReading>): List<CapacityRun> {
        val found = ArrayList<CapacityRun>()
        var run = ArrayList<ChargeReading>()
        var direction = 0
        for (reading in readings) {
            val last = run.lastOrNull()
            if (last != null) {
                val step = step(last, reading)
                if (step != null && (direction == 0 || step == 0 || step == direction)) {
                    if (direction == 0) direction = step
                } else {
                    measure(run)?.let(found::add)
                    run = ArrayList()
                    direction = 0
                }
            }
            if (reading.counterUah != null) run.add(reading)
        }
        return found
    }

    /**
     * Which way [next] goes from [last]: 1 up, -1 down, 0 not at all. Null when they cannot belong to one run: the
     * charger came or went, too much time passed, the counter is missing or moves against the level.
     */
    private fun step(last: ChargeReading, next: ChargeReading): Int? {
        val counter = next.counterUah ?: return null
        if (next.plugged != last.plugged || next.timeMs - last.timeMs > MAX_GAP_MS) return null
        val level = (next.levelPercent - last.levelPercent).coerceIn(-1, 1)
        val charge = counter.compareTo(last.counterUah!!).coerceIn(-1, 1)
        if (level * charge < 0) return null
        return if (level != 0) level else charge
    }

    private fun measure(run: List<ChargeReading>): CapacityRun? {
        if (run.isEmpty()) return null
        val start = run.last { it.levelPercent == run.first().levelPercent }
        val end = run.first { it.levelPercent == run.last().levelPercent }
        val points = abs(end.levelPercent - start.levelPercent)
        if (points < MIN_POINTS) return null
        val mah = (abs(end.counterUah!! - start.counterUah!!) / 1000.0 * 100 / points).roundToInt()
        return if (mah in PLAUSIBLE_MAH) CapacityRun(end.timeMs, points, mah) else null
    }

    /** The newest five of [runs]: the ones the estimate rests on. */
    fun newest(runs: List<CapacityRun>): List<CapacityRun> = runs.sortedByDescending { it.endMs }.take(RUNS)

    /** The median of the newest runs, which one odd run does not move; null without any. */
    fun median(runs: List<CapacityRun>): Int? {
        val values = newest(runs).map { it.capacityMah }.sorted()
        if (values.isEmpty()) return null
        return (values[(values.size - 1) / 2] + values[values.size / 2]) / 2
    }
}

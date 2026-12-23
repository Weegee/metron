// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the counters say about one day. [apps] by Analysis.keyOf, all system UIDs together under "android". */
data class DayTotals(val device: DeviceTotals, val baseMah: Double, val apps: Map<String, UidTotals>)

/**
 * Cuts readings into days. A step between two readings belongs as a whole to the day its middle lies in: nothing is
 * split, and the error is at most half a step.
 */
object Days {
    /** The step from the reading [from] to the reading [to], both indices into the list of readings. */
    private class Step(val from: Int, val to: Int, val change: Change, val source: PowerSource)

    /**
     * Pairs of readings, by index, whose differences make up each day. Within one set of statistics the difference
     * of the ends is the sum of all steps, so consecutive steps become one pair; new or reloaded statistics stay on
     * their own. The readings may come without their UIDs.
     */
    fun pairs(readings: List<SnapshotData>, zone: ZoneId): Map<LocalDate, List<Pair<Int, Int>>> =
        steps(readings, zone).mapValues { (_, steps) ->
            val pairs = ArrayList<Pair<Int, Int>>()
            var open = false
            for (step in steps) {
                val a = readings[step.from]
                val b = readings[step.to]
                // Signal times that only one end has would be lost in the difference of the ends.
                val joins = step.change == Change.NONE && (a.device!!.signal == null) == (b.device!!.signal == null)
                if (joins && open && pairs.last().second == step.from) pairs[pairs.lastIndex] = pairs.last().first to step.to
                else pairs += step.from to step.to
                open = joins
            }
            pairs
        }

    /** The sum of the differences of the pairs; null when none of them tells anything. */
    fun total(pairs: List<Pair<SnapshotData, SnapshotData>>): DayTotals? {
        var device: DeviceTotals? = null
        val uids = LinkedHashMap<Int, UidTotals>()
        for ((a, b) in pairs) {
            val (stepDevice, stepUids) = Windows.sumOfDifferences(listOf(a, b)) ?: continue
            device = device?.let { Windows.plus(it, stepDevice) } ?: stepDevice
            for (u in stepUids) uids[u.uid] = uids[u.uid]?.let { Windows.plus(it, u) } ?: u
        }
        val sum = device ?: return null
        val apps = LinkedHashMap<String, UidTotals>()
        for (u in uids.values) {
            val key = Analysis.keyOf(u)
            apps[key] = apps[key]?.let { Windows.plus(it, u) } ?: u
        }
        val active = with(Analysis) { apps.filterValues { it.isActive() } }
        return DayTotals(sum, Analysis.baseMah(uids.values.toList(), sum), active)
    }

    /** Least radio time with the screen off per day, from the device values alone. */
    fun radioScreenOffMs(readings: List<SnapshotData>, zone: ZoneId): Map<LocalDate, Long> =
        steps(readings, zone).mapValues { (_, steps) ->
            steps.sumOf { step ->
                Windows.deviceStep(readings[step.from], readings[step.to], step.change)
                    ?.let(Windows::radioWithoutScreen) ?: 0L
            }
        }

    /** Points the level fell off the charger, per day. */
    fun levelDrop(readings: List<SnapshotData>, zone: ZoneId): Map<LocalDate, Int> {
        val drop = LinkedHashMap<LocalDate, Int>()
        for ((a, b) in readings.zipWithNext()) {
            if (a.plugged || b.plugged || chargedUnseen(a, b)) continue
            val day = dayOf(a.timeMs, b.timeMs, zone)
            drop[day] = (drop[day] ?: 0) + (a.levelPercent - b.levelPercent).coerceAtLeast(0)
        }
        return drop
    }

    /** The local date of the middle of a step. */
    fun dayOf(fromMs: Long, toMs: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(fromMs + (toMs - fromMs) / 2).atZone(zone).toLocalDate()

    /**
     * The usable steps per day: between readings with device values and the same source of charge values, without
     * those with a counter that fell. A day with several sources keeps the one of its last step.
     */
    private fun steps(readings: List<SnapshotData>, zone: ZoneId): Map<LocalDate, List<Step>> {
        val usable = readings.indices.filter { readings[it].device?.powerSource != null }
        val days = LinkedHashMap<LocalDate, MutableList<Step>>()
        for ((i, j) in usable.zipWithNext()) {
            val a = readings[i]
            val b = readings[j]
            val source = a.device!!.powerSource!!
            if (source != b.device!!.powerSource) continue
            val change = change(a, b)
            if (Windows.deviceStep(a, b, change) == null) continue
            days.getOrPut(dayOf(a.timeMs, b.timeMs, zone)) { ArrayList() } += Step(i, j, change, source)
        }
        return days.mapValues { (_, steps) -> steps.filter { it.source == steps.last().source } }
    }
}

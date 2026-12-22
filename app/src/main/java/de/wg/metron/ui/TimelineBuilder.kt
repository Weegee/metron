// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.LevelPoint
import de.wg.metron.core.analysis.SnapshotData

/**
 * Builds the timeline from the snapshots of one window. A lane shows per step between two snapshots which share
 * of the time something was active: screen and mobile radio from the checkin, CPU and GPS as the sum over all
 * apps. Below DEEP only the screen lane exists, from the time apps were in the foreground.
 */
object TimelineBuilder {
    fun build(snapshots: List<SnapshotData>, fromMs: Long): TimelineUi? {
        val points = snapshots.filter { it.timeMs >= fromMs }.sortedBy { it.timeMs }
        if (points.isEmpty()) return null
        val screen = ArrayList<LaneSegment>()
        val cell = ArrayList<LaneSegment>()
        val cpu = ArrayList<LaneSegment>()
        val gps = ArrayList<LaneSegment>()
        var deep = false
        var usage = false
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val step = (b.timeMs - a.timeMs).toFloat()
            if (step <= 0f) continue
            fun add(lane: MutableList<LaneSegment>, activeMs: Long) {
                val share = (activeMs / step).coerceIn(0f, 1f)
                if (share > 0f) lane += LaneSegment(a.timeMs, b.timeMs, share)
            }
            val da = a.device
            val db = b.device
            if (a.level == Level.DEEP && b.level == Level.DEEP && da != null && db != null &&
                da.windowStartClockMs == db.windowStartClockMs
            ) {
                deep = true
                add(screen, db.screenOnMs - da.screenOnMs)
                add(cell, db.mobileRadioActiveMs - da.mobileRadioActiveMs)
                val before = a.uids.associateBy { it.uid }
                add(cpu, b.uids.sumOf { u -> (u.cpuMs - (before[u.uid]?.cpuMs ?: u.cpuMs)).coerceAtLeast(0) })
                add(gps, b.uids.sumOf { u -> (u.gpsMs - (before[u.uid]?.gpsMs ?: u.gpsMs)).coerceAtLeast(0) })
            } else if (b.level != Level.BASIC) {
                usage = true
                add(screen, b.appUsage.sumOf { it.foregroundMs })
            }
        }
        val lanes = when {
            deep -> listOf(Lane(LaneKind.SCREEN, screen), Lane(LaneKind.CELL, cell), Lane(LaneKind.CPU, cpu), Lane(LaneKind.GPS, gps))
            usage -> listOf(Lane(LaneKind.SCREEN, screen))
            else -> emptyList()
        }
        return TimelineUi(
            startMs = minOf(fromMs, points.first().timeMs),
            endMs = points.last().timeMs,
            points = points.map { LevelPoint(it.timeMs, it.levelPercent, it.plugged, it.screenOn) },
            lanes = lanes,
            stepsMs = points.map { it.timeMs },
        )
    }

    /** The snapshot step that contains [timeMs], as (start, end); null with fewer than two snapshots. */
    fun stepAt(timeline: TimelineUi, timeMs: Long): Pair<Long, Long>? {
        val steps = timeline.stepsMs
        if (steps.size < 2) return null
        val i = steps.indexOfLast { it <= timeMs }.coerceIn(0, steps.size - 2)
        return steps[i] to steps[i + 1]
    }

    /** A range snapped outward to snapshot times; null when it covers less than one step. */
    fun snap(timeline: TimelineUi, fromMs: Long, toMs: Long): Pair<Long, Long>? {
        val steps = timeline.stepsMs
        val lo = minOf(fromMs, toMs)
        val hi = maxOf(fromMs, toMs)
        val start = steps.lastOrNull { it <= lo } ?: steps.firstOrNull() ?: return null
        val end = steps.firstOrNull { it >= hi } ?: steps.last()
        return if (end > start) start to end else null
    }
}

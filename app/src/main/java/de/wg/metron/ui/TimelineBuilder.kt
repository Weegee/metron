// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.analysis.Analysis
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.LevelPoint
import de.wg.metron.core.analysis.SYSTEM_PACKAGE
import de.wg.metron.core.analysis.SnapshotData
import de.wg.metron.core.analysis.UidTotals
import de.wg.metron.core.analysis.isSystemUid
import de.wg.metron.core.analysis.startsNewStatistics
import kotlin.math.roundToInt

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
            if (a.level == Level.DEEP && b.level == Level.DEEP && da != null && db != null && !startsNewStatistics(a, b)) {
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
            stepsMs = steps(points),
        )
    }

    /**
     * Timeline of one app: with deep values its share of the drain over time and lanes for CPU, wakelocks,
     * network and alarms; below that the battery level with the time the app was on screen.
     */
    fun forApp(snapshots: List<SnapshotData>, fromMs: Long, key: String, capacityMah: Int? = null): TimelineUi? {
        val points = snapshots.filter { it.timeMs >= fromMs }.sortedBy { it.timeMs }
        if (points.isEmpty()) return null
        fun mine(u: UidTotals) = if (key == SYSTEM_PACKAGE) isSystemUid(u.uid) else Analysis.keyOf(u) == key || "uid:${u.uid}" == key
        val deep = points.any { it.level == Level.DEEP && it.device != null }
        if (!deep) {
            val screen = ArrayList<LaneSegment>()
            for (i in 1 until points.size) {
                val step = (points[i].timeMs - points[i - 1].timeMs).toFloat()
                val on = points[i].appUsage.filter { it.packageName == key }.sumOf { it.foregroundMs }
                if (step > 0 && on > 0) screen += LaneSegment(points[i - 1].timeMs, points[i].timeMs, (on / step).coerceIn(0f, 1f))
            }
            return build(points, fromMs)?.copy(lanes = listOf(Lane(LaneKind.SCREEN, screen)))
        }
        val deepPoints = points.filter { it.level == Level.DEEP && it.device != null }
        // Only snapshots whose charge has the same source as the latest one: others are not comparable.
        val source = deepPoints.last().device?.powerSource
        // Points with too little behind them have no share: the curve starts where one means something.
        // Nor has a snapshot that carries the charge of an earlier one: it says nothing new.
        val charged = deepPoints.filter { point ->
            source != null && point.device?.let { it.powerSource == source && !it.chargeCarried } == true
        }
        val shares = charged.mapNotNull { p ->
            val device = p.device!!
            val total = Analysis.baseMah(p.uids, device)
            val own = p.uids.filter(::mine).sumOf { it.powerMah }
            if (!Analysis.enoughForShares(device, total, capacityMah)) return@mapNotNull null
            LevelPoint(p.timeMs, if (total > 0) (own * 100 / total).roundToInt() else 0, p.plugged, p.screenOn)
        }
        val lanes = mapOf(LaneKind.CPU to ArrayList<LaneSegment>(), LaneKind.WAKELOCK to ArrayList(),
            LaneKind.NETWORK to ArrayList(), LaneKind.ALARMS to ArrayList())
        for (i in 1 until deepPoints.size) {
            val a = deepPoints[i - 1]
            val b = deepPoints[i]
            val step = (b.timeMs - a.timeMs).toFloat()
            if (step <= 0f || startsNewStatistics(a, b)) continue
            fun delta(f: (UidTotals) -> Long) = (b.uids.filter(::mine).sumOf(f) - a.uids.filter(::mine).sumOf(f)).coerceAtLeast(0)
            fun add(kind: LaneKind, share: Float, limit: Float = 1f) {
                if (share > 0f) lanes.getValue(kind) += LaneSegment(a.timeMs, b.timeMs, share.coerceAtMost(limit))
            }
            add(LaneKind.CPU, delta { it.cpuMs } / step)
            add(LaneKind.WAKELOCK, delta { it.partialWakelockMs } / step)
            add(LaneKind.NETWORK, delta { it.mobileBytes + it.wifiBytes } / step, limit = Float.MAX_VALUE)
            add(LaneKind.ALARMS, delta { it.wakeupAlarms } / step, limit = Float.MAX_VALUE)
        }
        val appLanes = lanes.map { (k, v) -> Lane(k, if (k in RELATIVE) relative(v) else v) }
        val steps = steps(deepPoints)
        // A curve needs two points: before that the battery level stands above the lanes.
        if (shares.size < 2) return build(deepPoints, fromMs)?.copy(lanes = appLanes, stepsMs = steps)
        val yMax = (shares.maxOf { it.levelPercent } / 10 + 1) * 10
        return TimelineUi(
            startMs = minOf(fromMs, deepPoints.first().timeMs), endMs = deepPoints.last().timeMs, points = shares,
            lanes = appLanes, stepsMs = steps, yMax = yMax.coerceAtMost(100), share = true,
        )
    }

    /**
     * Where a picked section may begin and end: not at a snapshot that carries the charge of an earlier one, because the
     * shares of a short section would be far off.
     */
    private fun steps(points: List<SnapshotData>): List<Long> =
        points.filter { it.device?.chargeCarried != true }.map { it.timeMs }

    /** Bytes and alarms have no full height of their own: they are measured against the busiest section. */
    private val RELATIVE = setOf(LaneKind.NETWORK, LaneKind.ALARMS)

    private fun relative(segments: List<LaneSegment>): List<LaneSegment> {
        val most = segments.maxOfOrNull { it.share } ?: return segments
        return segments.map { it.copy(share = it.share / most) }
    }

    /** The snapshot step that contains [timeMs], as (start, end); null with fewer than two snapshots. */
    fun stepAt(timeline: TimelineUi, timeMs: Long): Pair<Long, Long>? {
        val steps = timeline.stepsMs
        if (steps.size < 2) return null
        val i = steps.indexOfLast { it <= timeMs }.coerceIn(0, steps.size - 2)
        return steps[i] to steps[i + 1]
    }

    /**
     * The section after or before [selection], for stepping through the timeline; without a selection the first or
     * the last one. Null past an end.
     */
    fun neighbour(timeline: TimelineUi, selection: Pair<Long, Long>?, forward: Boolean): Pair<Long, Long>? {
        val steps = timeline.stepsMs
        if (steps.size < 2) return null
        val from = if (forward) {
            if (selection == null) 0 else steps.indexOfFirst { it >= selection.second }
        } else {
            (if (selection == null) steps.lastIndex else steps.indexOfLast { it <= selection.first }) - 1
        }
        return if (from in 0 until steps.lastIndex) steps[from] to steps[from + 1] else null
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

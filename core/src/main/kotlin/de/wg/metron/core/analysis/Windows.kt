// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.checkin.SignalTimes

/**
 * Turns snapshots into the values of one range. With DEEP the checkin counters are cumulative since the last
 * full charge, so a range is either the newest snapshot (since charge) or the sum of differences of
 * consecutive snapshots. Below DEEP the per-slice usage values are added up.
 */
internal data class Window(
    val fromMs: Long,
    val toMs: Long,
    /** Length the rates and per-day limits use: time on battery with DEEP, clock time below. */
    val lengthMs: Long,
    val level: Level,
    val device: DeviceTotals?,
    val uids: List<UidTotals>,
    val slices: List<AppSlice>,
    val points: List<SnapshotData>,
    /** With DEEP, the least time the mobile radio was active with the screen off, taken reading by reading. */
    val radioScreenOffMs: Long = 0,
)

/** The age of the statistics and the time since the phone started are read shortly after each other. */
private const val READ_TOLERANCE_MS = 10_000L

/** What happened to the statistics between two snapshots; RESTORED: Android loaded them again and may lack the last minutes. */
internal enum class Change { NONE, NEW, RESTORED }

/**
 * Whether [next] counts in new statistics, not in those [previous] counted in; false unless both have device values.
 *
 * The start the statistics name does not say this: Android moves it with every correction of the clock, and the first
 * correction after a restart of the phone sets it to about that restart while the counters go on. Their age does,
 * which leaves out the time switched off.
 */
fun startsNewStatistics(previous: SnapshotData, next: SnapshotData): Boolean = change(previous, next) == Change.NEW

/**
 * True when the battery was charged between two readings that both saw no charger. One point up can be the gauge
 * correcting itself.
 */
fun chargedUnseen(a: SnapshotData, b: SnapshotData): Boolean =
    !a.plugged && !b.plugged && b.levelPercent - a.levelPercent > LEVEL_WOBBLE

private const val LEVEL_WOBBLE = 1

/**
 * Where the period since the charge starts, told by [first], the first snapshot in these statistics; null without
 * device values. Statistics that began in this start of the phone began just their age before the snapshot, whatever
 * the clock was set to since. All others only name a start, which cannot lie after the snapshot.
 */
fun periodStart(first: SnapshotData): Long? {
    val device = first.device ?: return null
    val age = device.statsAgeMs
    val up = first.elapsedMs
    if (age != null && up != null && age <= up) return first.timeMs - age
    return minOf(device.windowStartClockMs, first.timeMs)
}

internal fun change(previous: SnapshotData, next: SnapshotData): Change {
    val a = previous.device ?: return Change.NONE
    val b = next.device ?: return Change.NONE
    return changeByAge(previous, next) ?: if (countersStartAnew(previous, next, a, b)) Change.NEW else Change.NONE
}

/** Null when one of the snapshots lacks a value, as those of older versions do. */
private fun changeByAge(previous: SnapshotData, next: SnapshotData): Change? {
    val a = previous.device ?: return null
    val b = next.device ?: return null
    val ageBefore = a.statsAgeMs ?: return null
    val age = b.statsAgeMs ?: return null
    val upBefore = previous.elapsedMs ?: return null
    val up = next.elapsedMs ?: return null
    val bootBefore = previous.bootId ?: return null
    val boot = next.bootId ?: return null
    // New statistics name a new start. The other way round proves nothing: a corrected clock moves the start too.
    val sameStart = a.windowStartClockMs == b.windowStartClockMs
    if (boot == bootBefore) {
        val between = up - upBefore
        return when {
            age >= ageBefore + between - READ_TOLERANCE_MS -> Change.NONE
            // Begun in between. Older than that, only Android's system service restarted and loaded what it had saved.
            !sameStart && age <= between + READ_TOLERANCE_MS -> Change.NEW
            else -> Change.RESTORED
        }
    }
    // What the statistics already held when the phone started this time.
    val saved = age - up
    return when {
        sameStart -> Change.RESTORED
        saved < 0 -> Change.NEW
        // Older than anything that began between [previous] and this start of the phone.
        saved > next.timeMs - up - previous.timeMs -> Change.RESTORED
        // Here the age fits both; statistics that lost their last minutes look like new ones and count as such.
        aCounterFell(previous, next, a, b) -> Change.NEW
        else -> Change.RESTORED
    }
}

/**
 * The rule without the age: a counter fell, or the new start lies after [previous] and the time on battery fits
 * between it and [next].
 */
private fun countersStartAnew(previous: SnapshotData, next: SnapshotData, a: DeviceTotals, b: DeviceTotals): Boolean =
    aCounterFell(previous, next, a, b) ||
        b.windowStartClockMs > previous.timeMs && b.unpluggedMs <= next.timeMs - b.windowStartClockMs

private fun aCounterFell(previous: SnapshotData, next: SnapshotData, a: DeviceTotals, b: DeviceTotals): Boolean {
    if (b.unpluggedMs < a.unpluggedMs || b.screenOffMs < a.screenOffMs || b.screenOnMs < a.screenOnMs) return true
    if (fell(a.dischargeMah?.toDouble(), b.dischargeMah?.toDouble())) return true
    // Only UIDs in both: an app that was removed takes its counters with it.
    val before = previous.uids.associateBy { it.uid }
    val common = next.uids.filter { it.uid in before }
    return common.sumOf { it.cpuMs } < common.sumOf { before.getValue(it.uid).cpuMs }
}

private fun fell(before: Double?, after: Double?) = before != null && after != null && after < before

internal object Windows {
    fun window(snapshots: List<SnapshotData>, range: Range, nowMs: Long): Window? {
        val sorted = snapshots.filter { it.timeMs <= nowMs }.sortedBy { it.timeMs }
        val latest = sorted.lastOrNull() ?: return null
        return when (range) {
            Range.SINCE_CHARGE -> sinceCharge(sorted, latest)
            Range.LAST_24H -> between(sorted, latest, nowMs - Thresholds.DAY_MS)
            Range.LAST_10_DAYS -> between(sorted, latest, nowMs - 10 * Thresholds.DAY_MS)
        }
    }

    private fun sinceCharge(sorted: List<SnapshotData>, latest: SnapshotData): Window {
        val device = latest.device
        if (latest.level == Level.DEEP && device != null) {
            // The period starts where the first snapshot of these statistics says: a later start is only a moved one.
            var first = latest
            var index = sorted.lastIndex
            for (i in sorted.lastIndex - 1 downTo 0) {
                if (sorted[i].device == null) continue
                if (startsNewStatistics(sorted[i], first)) break
                first = sorted[i]
                index = i
            }
            val from = periodStart(first)!!
            // The first of these readings counts from the start of the statistics, as one step of its own.
            val readings = sorted.subList(index, sorted.size).filter { it.device != null }
            val radio = radioWithoutScreen(first.device!!) + radioScreenOffMs(readings)
            return Window(from, latest.timeMs, device.unpluggedMs, Level.DEEP, device, latest.uids, emptyList(),
                sorted.filterIndexed { i, s -> i >= index || s.timeMs >= from }, radio)
        }
        // Without the checkin the start is the last snapshot on the charger that came before one off it.
        val unplugIndex = sorted.indices.lastOrNull { i -> i > 0 && sorted[i - 1].plugged && !sorted[i].plugged }
        val from = if (unplugIndex != null) sorted[unplugIndex - 1].timeMs else sorted.first().timeMs
        return usageWindow(sorted, latest, from)
    }

    private fun between(sorted: List<SnapshotData>, latest: SnapshotData, rangeFromMs: Long): Window {
        val inRange = sorted.filter { it.timeMs >= rangeFromMs }
        val from = maxOf(rangeFromMs, sorted.first().timeMs)
        if (latest.level == Level.DEEP) {
            // Charge values from different sources measure different things and are never subtracted or added.
            val deep = inRange.filter {
                it.level == Level.DEEP && it.device != null && it.device.powerSource == latest.device?.powerSource
            }
            val sum = sumOfDifferences(deep)
            if (sum != null) {
                return Window(from, latest.timeMs, sum.first.unpluggedMs, Level.DEEP, sum.first, sum.second, emptyList(), inRange,
                    radioScreenOffMs(deep))
            }
        }
        return usageWindow(sorted, latest, from)
    }

    private fun usageWindow(sorted: List<SnapshotData>, latest: SnapshotData, from: Long): Window {
        val after = sorted.filter { it.timeMs > from }
        val level = if (latest.level == Level.BASIC) Level.BASIC else Level.USAGE
        val slices = if (level == Level.BASIC) emptyList() else after.flatMap { it.appUsage }
        return Window(from, latest.timeMs, latest.timeMs - from, level, null, emptyList(), slices,
            sorted.filter { it.timeMs >= from })
    }

    /**
     * Sum of the differences of consecutive DEEP snapshots, or null when there is no usable pair.
     * In new statistics (see [startsNewStatistics]) the later snapshot counts in full. Statistics that
     * Android loaded again may lack what they counted last: a counter that went down counts as nothing. Else a single counter that
     * goes down drops that difference.
     */
    fun sumOfDifferences(deep: List<SnapshotData>): Pair<DeviceTotals, List<UidTotals>>? {
        var device: DeviceTotals? = null
        val uids = LinkedHashMap<Int, UidTotals>()
        for (i in 1 until deep.size) {
            val a = deep[i - 1]
            val b = deep[i]
            val db = b.device!!
            val change = change(a, b)
            val step: Pair<DeviceTotals, List<UidTotals>> = if (change == Change.NEW) db to b.uids else {
                val restored = change == Change.RESTORED
                val d = deviceStep(a, b, change) ?: continue
                val before = a.uids.associateBy { it.uid }
                d to b.uids.mapNotNull { u ->
                    before[u.uid]?.let { minus(u, it, restored) } ?: u.takeIf { before[u.uid] == null }
                }
            }
            device = device?.let { plus(it, step.first) } ?: step.first
            for (u in step.second) uids[u.uid] = uids[u.uid]?.let { plus(it, u) } ?: u
        }
        return device?.let { it to uids.values.toList() }
    }

    /**
     * The least time the mobile radio was active with the screen off: Android counts it as a whole, so of each step
     * between two readings all the time with the screen on is taken off. A step without the screen, as over night,
     * keeps the radio time whole. Steps count as in [sumOfDifferences].
     */
    private fun radioScreenOffMs(deep: List<SnapshotData>): Long = (1 until deep.size).sumOf { i ->
        deviceStep(deep[i - 1], deep[i], change(deep[i - 1], deep[i]))?.let(::radioWithoutScreen) ?: 0L
    }

    /** The least of [device]'s radio time that was with the screen off, seen as one step. */
    fun radioWithoutScreen(device: DeviceTotals): Long =
        (device.mobileRadioActiveMs - device.screenOnMs).coerceIn(0, device.screenOffMs)

    /** What the statistics counted from [a] to [b]; null when a counter went down and they were not loaded again. */
    fun deviceStep(a: SnapshotData, b: SnapshotData, change: Change): DeviceTotals? =
        if (change == Change.NEW) b.device else minus(b.device!!, a.device!!, change == Change.RESTORED)

    /** Null when a counter went down, unless [restored] counts that as nothing. */
    private fun minus(b: DeviceTotals, a: DeviceTotals, restored: Boolean): DeviceTotals? {
        val longs = listOf(b.unpluggedMs - a.unpluggedMs, b.screenOffMs - a.screenOffMs, b.screenOnMs - a.screenOnMs,
            b.mobileRadioActiveMs - a.mobileRadioActiveMs).map { if (restored) it.coerceAtLeast(0L) else it }
        if (longs.any { it < 0 }) return null
        return DeviceTotals(
            windowStartClockMs = b.windowStartClockMs,
            unpluggedMs = longs[0], screenOffMs = longs[1], screenOnMs = longs[2], mobileRadioActiveMs = longs[3],
            componentMah = minus(b.componentMah, a.componentMah),
            kernelWakelockMs = b.kernelWakelockMs.mapValues { (k, v) -> (v - (a.kernelWakelockMs[k] ?: 0L)).coerceAtLeast(0L) },
            wakeupReasonCounts = b.wakeupReasonCounts.mapValues { (k, v) -> (v - (a.wakeupReasonCounts[k] ?: 0L)).coerceAtLeast(0L) },
            dischargeMah = if (b.dischargeMah != null && a.dischargeMah != null) (b.dischargeMah - a.dischargeMah).coerceAtLeast(0L) else null,
            powerSource = b.powerSource,
            appsMah = minus(b.appsMah, a.appsMah),
            dischargeScreenOffMah = if (b.dischargeScreenOffMah != null && a.dischargeScreenOffMah != null)
                (b.dischargeScreenOffMah - a.dischargeScreenOffMah).coerceAtLeast(0L) else null,
            screenOffEstimatedMah = if (b.screenOffEstimatedMah != null && a.screenOffEstimatedMah != null)
                (b.screenOffEstimatedMah - a.screenOffEstimatedMah).coerceAtLeast(0.0) else null,
            drainMah = if (b.drainMah != null && a.drainMah != null) (b.drainMah - a.drainMah).coerceAtLeast(0.0) else null,
            signal = if (b.signal != null && a.signal != null) SignalTimes(
                (b.signal.noneMs - a.signal.noneMs).coerceAtLeast(0L), (b.signal.poorMs - a.signal.poorMs).coerceAtLeast(0L),
                (b.signal.totalMs - a.signal.totalMs).coerceAtLeast(0L),
            ) else null,
        )
    }

    private fun minus(b: Map<String, Double>, a: Map<String, Double>): Map<String, Double> =
        b.mapValues { (k, v) -> (v - (a[k] ?: 0.0)).coerceAtLeast(0.0) }

    fun plus(a: DeviceTotals, b: DeviceTotals) = DeviceTotals(
        windowStartClockMs = b.windowStartClockMs,
        unpluggedMs = a.unpluggedMs + b.unpluggedMs, screenOffMs = a.screenOffMs + b.screenOffMs,
        screenOnMs = a.screenOnMs + b.screenOnMs, mobileRadioActiveMs = a.mobileRadioActiveMs + b.mobileRadioActiveMs,
        componentMah = merge(a.componentMah, b.componentMah, Double::plus),
        kernelWakelockMs = merge(a.kernelWakelockMs, b.kernelWakelockMs, Long::plus),
        wakeupReasonCounts = merge(a.wakeupReasonCounts, b.wakeupReasonCounts, Long::plus),
        dischargeMah = if (a.dischargeMah != null && b.dischargeMah != null) a.dischargeMah + b.dischargeMah else null,
        powerSource = b.powerSource,
        appsMah = merge(a.appsMah, b.appsMah, Double::plus),
        dischargeScreenOffMah = if (a.dischargeScreenOffMah != null && b.dischargeScreenOffMah != null)
            a.dischargeScreenOffMah + b.dischargeScreenOffMah else null,
        screenOffEstimatedMah = if (a.screenOffEstimatedMah != null && b.screenOffEstimatedMah != null)
            a.screenOffEstimatedMah + b.screenOffEstimatedMah else null,
        drainMah = if (a.drainMah != null && b.drainMah != null) a.drainMah + b.drainMah else null,
        // A step without them lacks its total time too, so the share of the others stays right.
        signal = if (a.signal != null && b.signal != null) SignalTimes(
            a.signal.noneMs + b.signal.noneMs, a.signal.poorMs + b.signal.poorMs, a.signal.totalMs + b.signal.totalMs,
        ) else a.signal ?: b.signal,
    )

    private fun <V> merge(a: Map<String, V>, b: Map<String, V>, add: (V, V) -> V): Map<String, V> =
        (a.keys + b.keys).associateWith { k -> a[k]?.let { x -> b[k]?.let { add(x, it) } ?: x } ?: b.getValue(k) }

    /** Difference of one UID, or null when a counter went down (the UID was reset), unless [restored]. */
    private fun minus(b: UidTotals, a: UidTotals, restored: Boolean): UidTotals? {
        val counters = listOf(
            b.cpuMs - a.cpuMs, b.topMs - a.topMs, b.backgroundMs - a.backgroundMs, b.foregroundServiceMs - a.foregroundServiceMs,
            b.partialWakelockMs - a.partialWakelockMs, b.wakelockCount - a.wakelockCount, b.wakeupAlarms - a.wakeupAlarms,
            b.jobCount - a.jobCount, b.jobMs - a.jobMs, b.syncCount - a.syncCount, b.gpsMs - a.gpsMs,
            b.wifiScanCountBackground - a.wifiScanCountBackground, b.mobileBytes - a.mobileBytes, b.wifiBytes - a.wifiBytes,
            b.mobileBackgroundBytes - a.mobileBackgroundBytes, b.wifiBackgroundBytes - a.wifiBackgroundBytes,
        ).map { if (restored) it.coerceAtLeast(0L) else it }
        // Android rounds the charge values, so they may shrink a little without a reset.
        if (counters.any { it < 0 } || !restored && b.powerMah < a.powerMah - ROUNDING_MAH) return null
        return UidTotals(
            uid = b.uid, packages = b.packages,
            components = minus(b.components, a.components),
            powerMah = (b.powerMah - a.powerMah).coerceAtLeast(0.0), screenMah = (b.screenMah - a.screenMah).coerceAtLeast(0.0),
            cpuMs = counters[0], topMs = counters[1], backgroundMs = counters[2], foregroundServiceMs = counters[3],
            partialWakelockMs = counters[4],
            // The longest wakelock is a maximum since the charge: it belongs to this step only when it grew.
            longestWakelockMs = if (b.longestWakelockMs > a.longestWakelockMs) b.longestWakelockMs else 0L,
            wakelockCount = counters[5], wakeupAlarms = counters[6], jobCount = counters[7], jobMs = counters[8],
            syncCount = counters[9], gpsMs = counters[10], wifiScanCountBackground = counters[11],
            mobileBytes = counters[12], wifiBytes = counters[13], mobileBackgroundBytes = counters[14],
            wifiBackgroundBytes = counters[15],
        )
    }

    fun plus(a: UidTotals, b: UidTotals) = UidTotals(
        uid = b.uid, packages = b.packages, powerMah = a.powerMah + b.powerMah, screenMah = a.screenMah + b.screenMah,
        cpuMs = a.cpuMs + b.cpuMs, topMs = a.topMs + b.topMs, backgroundMs = a.backgroundMs + b.backgroundMs,
        foregroundServiceMs = a.foregroundServiceMs + b.foregroundServiceMs,
        partialWakelockMs = a.partialWakelockMs + b.partialWakelockMs,
        longestWakelockMs = maxOf(a.longestWakelockMs, b.longestWakelockMs),
        wakelockCount = a.wakelockCount + b.wakelockCount, wakeupAlarms = a.wakeupAlarms + b.wakeupAlarms,
        jobCount = a.jobCount + b.jobCount, jobMs = a.jobMs + b.jobMs, syncCount = a.syncCount + b.syncCount,
        gpsMs = a.gpsMs + b.gpsMs, wifiScanCountBackground = a.wifiScanCountBackground + b.wifiScanCountBackground,
        mobileBytes = a.mobileBytes + b.mobileBytes, wifiBytes = a.wifiBytes + b.wifiBytes,
        mobileBackgroundBytes = a.mobileBackgroundBytes + b.mobileBackgroundBytes,
        wifiBackgroundBytes = a.wifiBackgroundBytes + b.wifiBackgroundBytes,
        components = merge(a.components, b.components, Double::plus),
    )

    /** Level drop per hour over the time without charger between consecutive points; null when that is too short to tell. */
    fun drainPerHour(points: List<SnapshotData>): Double? {
        var drop = 0.0
        var time = 0L
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            if (a.plugged || b.plugged || chargedUnseen(a, b)) continue
            drop += (a.levelPercent - b.levelPercent).coerceAtLeast(0)
            time += b.timeMs - a.timeMs
        }
        return if (time >= Thresholds.RATE_MIN_MS) drop * Thresholds.HOUR_MS / time else null
    }

    /**
     * Level drop per hour with the screen off, DEEP only: steps between DEEP snapshots of the same
     * statistics that were at least 90 % screen off by the checkin's screenOffMs.
     */
    fun drainScreenOffPerHour(points: List<SnapshotData>): Double? {
        var drop = 0.0
        var time = 0L
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val da = a.device ?: continue
            val db = b.device ?: continue
            if (a.plugged || b.plugged || chargedUnseen(a, b) || startsNewStatistics(a, b)) continue
            val step = b.timeMs - a.timeMs
            val off = db.screenOffMs - da.screenOffMs
            if (step <= 0 || off < step * SCREEN_OFF_STEP_SHARE) continue
            drop += (a.levelPercent - b.levelPercent).coerceAtLeast(0)
            time += step
        }
        return if (time >= Thresholds.RATE_MIN_MS) drop * Thresholds.HOUR_MS / time else null
    }

    private const val SCREEN_OFF_STEP_SHARE = 0.9
    private const val ROUNDING_MAH = 1.0
}

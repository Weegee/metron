// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import kotlin.math.roundToLong

enum class Level { BASIC, USAGE, DEEP }
enum class Range { SINCE_CHARGE, LAST_24H, LAST_10_DAYS }

/** Input built by the app from Room rows; core never sees Android types. */
data class SnapshotData(
    val timeMs: Long, val levelPercent: Int, val plugged: Boolean, val screenOn: Boolean,
    val level: Level, val device: DeviceTotals?, val uids: List<UidTotals>,
    val appUsage: List<AppSlice>,     // per package, for the slice since the previous snapshot
    /** When the snapshot was read: the time since the phone started, and the kernel's name for that start. */
    val elapsedMs: Long? = null,
    val bootId: String? = null,
)
data class AppSlice(val packageName: String, val foregroundMs: Long, val foregroundServiceMs: Long,
    val mobileBytes: Long, val wifiBytes: Long, val mobileBackgroundBytes: Long, val wifiBackgroundBytes: Long)

data class LevelPoint(val timeMs: Long, val levelPercent: Int, val plugged: Boolean, val screenOn: Boolean)

data class AppReport(
    val key: String,                  // package name, or "uid:N" for a shared UID, or "android"
    val packages: List<String>,
    val sharePercent: Double?,        // null below DEEP
    val powerMah: Double?,
    val onScreenMs: Long, val backgroundMs: Long?, val foregroundServiceMs: Long,
    val cpuMs: Long?, val partialWakelockMs: Long?, val longestWakelockMs: Long?, val wakeupAlarms: Long?,
    val jobCount: Long?, val gpsMs: Long?, val wifiScansBackground: Long?,
    val mobileBytes: Long, val wifiBytes: Long, val mobileBackgroundBytes: Long,
    /** What the app itself used, by component; empty when Android does not say. */
    val components: Map<String, Double> = emptyMap(),
)
enum class SystemPart { SCREEN, CELL, WIFI, BLUETOOTH, GNSS, IDLE, ANDROID_SYSTEM, OTHER, UNATTRIBUTED }
data class SystemReport(
    val part: SystemPart, val sharePercent: Double?, val powerMah: Double?, val activeMs: Long?,
    /** The components the part is made of, for OTHER and ANDROID_SYSTEM, else only if there are several. */
    val components: Map<String, Double> = emptyMap(),
    /** Set by [systemRows]: the one component of OTHER this row is about. */
    val component: String? = null,
)

enum class FindingKind { BACKGROUND_CPU, STUCK_WAKELOCK, LONG_WAKELOCKS, FREQUENT_WAKEUPS, WIFI_SCANS,
    FREQUENT_JOBS, BACKGROUND_GPS, MODEM_ACTIVE, LONG_FOREGROUND_SERVICE, BACKGROUND_DATA }
data class Finding(
    val kind: FindingKind, val subject: String,   // AppReport.key, or "system" for MODEM_ACTIVE
    val value: Double, val threshold: Double,     // unit per kind, see Thresholds.kt
    val windowMs: Long, val since: Long,          // window start (epoch ms)
)

data class Report(
    val range: Range, val fromMs: Long, val toMs: Long, val level: Level,
    val levelCurve: List<LevelPoint>,
    val drainPercentPerHour: Double?, val drainScreenOffPercentPerHour: Double?,
    val unpluggedMs: Long?, val screenOnMs: Long?, val screenOffMs: Long?,
    val apps: List<AppReport>,       // sorted: sharePercent desc, else onScreenMs + foregroundServiceMs desc
    val system: List<SystemReport>,
    val findings: List<Finding>,     // sorted by value/threshold desc
    /** Kinds that need DEEP and were not evaluated because the level is lower. */
    val lockedFindingKinds: Set<FindingKind>,
    /** Where the shares come from; null without shares. */
    val powerSource: PowerSource? = null,
    /** There is charge data, but too little time on battery for shares that mean something. */
    val sharesPending: Boolean = false,
    /** Android names no processor charge at all, in no app and no part. */
    val noCpu: Boolean = false,
    /** [noCpu], and there is a "Not attributed" which that charge is therefore part of. */
    val cpuUnattributed: Boolean = false,
    /** What the battery gave out, as far as the shares count it: their 100 %. Null without charge values. */
    val drainedMah: Double? = null,
    /** How much of "Not attributed" arose with the screen off or dozing; null when that cannot be told. */
    val restScreenOffMah: Double? = null,
)

/** The sum behind "Not attributed" in whole mAh: [drainedMah] - [estimatedMah] = [restMah]. */
data class RestSum(val drainedMah: Long, val estimatedMah: Long, val restMah: Long, val screenOffMah: Long? = null) {
    /** What is left of the rest, so that both lines add up to it. */
    val screenOnMah: Long? get() = screenOffMah?.let { restMah - it }
}

/**
 * Null without a "Not attributed" in [system]. The estimate is what remains of the two other rounded figures, so that
 * the sum adds up.
 */
fun restSum(drainedMah: Double?, system: List<SystemReport>, screenOffMah: Double? = null): RestSum? {
    val rest = system.firstOrNull { it.part == SystemPart.UNATTRIBUTED }?.powerMah?.roundToLong() ?: return null
    val drained = drainedMah?.roundToLong() ?: return null
    return RestSum(drained, drained - rest, rest, screenOffMah?.roundToLong()?.coerceAtMost(rest))
}

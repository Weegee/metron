// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.checkin

/** Result of parsing one `dumpsys batterystats --checkin` output. */
data class CheckinDump(
    val blocks: List<CheckinBlock>,
    /** Lines that were not empty and could not be used (too long, too few fields, bad numbers). */
    val droppedLines: Int,
) {
    /** The current block: the last one in the output, or null when the text had no `vers` line. */
    val current: CheckinBlock? get() = blocks.lastOrNull()
}

data class CheckinBlock(
    val checkinVersion: Int?,
    /** appId to package names, from `uid` lines; one appId may have several packages. */
    val packagesByAppId: Map<Int, List<String>>,
    val battery: BatteryLine?,
    val misc: MiscLine?,
    val discharge: DischargeLine?,
    val powerSummary: PowerSummary?,
    /** `pwi` lines of UID 0 with a component label (`scrn`, `cpu`, `cell`, ...) to mAh. */
    val componentPowerMah: Map<String, Double>,
    val globalNetwork: GlobalNetwork?,
    val kernelWakelocks: List<KernelWakelock>,
    val wakeupReasons: List<WakeupReason>,
    /** Per UID as printed (user 0: uid == appId). */
    val uids: Map<Int, UidStats>,
    val signal: SignalTimes? = null,
)

/** Time on battery by strength of the mobile signal (`sgt`); it stands still while the radio is off. */
data class SignalTimes(
    /** No signal, or an unknown one. */
    val noneMs: Long,
    val poorMs: Long,
    /** All levels together, the two above included. */
    val totalMs: Long,
) {
    val weakMs: Long get() = noneMs + poorMs
}

data class BatteryLine(
    val startCount: Long?, val batteryRealtimeMs: Long, val batteryUptimeMs: Long,
    val totalRealtimeMs: Long, val totalUptimeMs: Long, val startClockTimeMs: Long,
    val screenOffRealtimeMs: Long, val screenOffUptimeMs: Long, val estimatedCapacityMah: Long,
    val minLearnedCapacityUah: Long?, val maxLearnedCapacityUah: Long?, val screenDozeMs: Long?,
)

data class MiscLine(
    val screenOnMs: Long, val phoneOnMs: Long, val fullWakelockMs: Long, val partialWakelockMs: Long,
    val mobileRadioActiveMs: Long, val mobileRadioActiveAdjustedMs: Long, val interactiveMs: Long,
    val powerSaveModeMs: Long, val connectivityChanges: Long, val deepIdleMs: Long, val deepIdleCount: Long,
    val lightIdleMs: Long?, val lightIdleCount: Long?,
)

data class DischargeLine(
    val lowPercent: Int, val highPercent: Int, val screenOnPercent: Int, val screenOffPercent: Int,
    val dischargeMah: Long?, val dischargeScreenOffMah: Long?,
)

data class PowerSummary(val capacityMah: Double, val consumedMah: Double, val minDrainedMah: Double, val maxDrainedMah: Double)
data class GlobalNetwork(val mobileRxBytes: Long, val mobileTxBytes: Long, val wifiRxBytes: Long, val wifiTxBytes: Long)
data class KernelWakelock(val name: String, val totalMs: Long, val count: Long, val maxDurationMs: Long?)
data class WakeupReason(val name: String, val totalMs: Long, val count: Long)

data class UidStats(
    val uid: Int,
    val powerMah: Double? = null,
    val isSystemConsumer: Boolean = false,
    val screenMah: Double? = null,
    val cpuUserMs: Long = 0,
    val cpuSystemMs: Long = 0,
    /** Times in TOP, FOREGROUND_SERVICE, FOREGROUND, BACKGROUND, TOP_SLEEPING, HEAVY_WEIGHT, CACHED; null without `st`. */
    val processStateMs: List<Long>? = null,
    val foregroundActivityMs: Long = 0,
    val foregroundServiceMs: Long = 0,
    val partialWakelockTotalMs: Long = 0,
    val partialWakelockBackgroundMs: Long = 0,
    val wakelocks: List<Wakelock> = emptyList(),
    val wakeupAlarms: List<NamedCount> = emptyList(),
    val jobs: List<JobStat> = emptyList(),
    val syncs: List<JobStat> = emptyList(),
    val sensors: List<SensorStat> = emptyList(),
    val network: NetworkStat? = null,
    val wifi: WifiStat? = null,
    val processes: List<ProcessStat> = emptyList(),
)

/** One `wl` line; only the partial (p) group is kept, full and window wakelocks are rare and ignored. */
data class Wakelock(val name: String, val partialMs: Long, val partialCount: Long, val partialMaxMs: Long, val backgroundPartialMs: Long)
data class NamedCount(val name: String, val count: Long)
data class JobStat(val name: String, val totalMs: Long, val count: Long, val backgroundMs: Long, val backgroundCount: Long)
data class SensorStat(val sensor: Int, val totalMs: Long, val count: Long, val backgroundCount: Long) {
    val isGps: Boolean get() = sensor == GPS_SENSOR
    companion object { const val GPS_SENSOR = -10000 }
}
data class NetworkStat(
    val mobileRxBytes: Long, val mobileTxBytes: Long, val wifiRxBytes: Long, val wifiTxBytes: Long,
    val mobileActiveMs: Long, val mobileActiveCount: Long,
    val mobileBgRxBytes: Long?, val mobileBgTxBytes: Long?, val wifiBgRxBytes: Long?, val wifiBgTxBytes: Long?,
)
data class WifiStat(val fullLockMs: Long, val scanMs: Long, val runningMs: Long, val scanCount: Long, val scanCountBackground: Long?)
data class ProcessStat(val name: String, val userMs: Long, val systemMs: Long, val foregroundMs: Long, val starts: Long, val anrs: Long, val crashes: Long)

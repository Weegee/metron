// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.checkin.BatteryLine
import de.wg.metron.core.checkin.CheckinBlock
import de.wg.metron.core.checkin.DischargeLine
import de.wg.metron.core.checkin.SignalTimes
import de.wg.metron.core.checkin.UidStats
import de.wg.metron.core.usage.UsageDump

/** Cumulative values of one UID since the last batterystats reset, as one checkin reports them. */
data class UidTotals(
    val uid: Int,
    val packages: List<String>,
    val powerMah: Double,
    val screenMah: Double,
    val cpuMs: Long,
    val topMs: Long,                 // process state TOP
    val backgroundMs: Long,          // FOREGROUND_SERVICE + FOREGROUND + BACKGROUND + TOP_SLEEPING + HEAVY_WEIGHT
    val foregroundServiceMs: Long,   // `fgs`
    val partialWakelockMs: Long,     // `awl` total, else sum of `wl` partial
    val longestWakelockMs: Long,     // max of `wl` partialMaxMs
    val wakelockCount: Long,
    val wakeupAlarms: Long,
    val jobCount: Long,
    val jobMs: Long,
    val syncCount: Long,
    val gpsMs: Long,
    val wifiScanCountBackground: Long,
    val mobileBytes: Long,
    val wifiBytes: Long,
    val mobileBackgroundBytes: Long,
    val wifiBackgroundBytes: Long,
    /** Charge per component on battery, without the screen; empty unless the values come from `--usage`. */
    val components: Map<String, Double> = emptyMap(),
)

/** Where the charge values of a snapshot come from. */
enum class PowerSource {
    /** `dumpsys batterystats --usage`: time on battery only. */
    USAGE,

    /** The checkin itself, where `--usage` has no values per power state (Android 14 and 15): time on battery too. */
    CHECKIN,
}

/** Cumulative device values of one checkin. */
data class DeviceTotals(
    val windowStartClockMs: Long,    // `bt` startClockTime
    val unpluggedMs: Long,           // `bt` batteryRealtime
    val screenOffMs: Long,           // `bt` screenOffRealtime
    val screenOnMs: Long,            // `m` screenOn
    val mobileRadioActiveMs: Long,   // `m` mobileRadioActive
    val componentMah: Map<String, Double>,
    val kernelWakelockMs: Map<String, Long>,
    val wakeupReasonCounts: Map<String, Long>,
    val dischargeMah: Long?,         // `dc` dischargeMah, on battery only
    /** null for snapshots of Metron 0.1.1, whose charge values counted parts twice: they are not used. */
    val powerSource: PowerSource? = null,
    /** With USAGE, the part of [componentMah] that is billed to UIDs. */
    val appsMah: Map<String, Double> = emptyMap(),
    /** With USAGE, what the battery gave out, less what it was charged since. */
    val drainMah: Double? = null,
    /** `bt` totalRealtime: how long the statistics have run, the time switched off not counted. */
    val statsAgeMs: Long? = null,
    /** null without `sgt` and in snapshots before schema 4. */
    val signal: SignalTimes? = null,
    /** The counters are of this reading, but the charge and [dischargeMah] of an earlier one: see [carryCharge]. */
    val chargeCarried: Boolean = false,
    /** `dc` dischargeScreenOffMah: the part of [dischargeMah] given out with the screen off or dozing. */
    val dischargeScreenOffMah: Long? = null,
    /** With USAGE, Android's estimates for that time, apps and parts together. */
    val screenOffEstimatedMah: Double? = null,
)

/** Package name used for every UID below 10000: those belong to the system, never to one app (BatStats issue #36). */
const val SYSTEM_PACKAGE = "android"

internal const val PER_USER_RANGE = 100_000
private const val FIRST_APPLICATION_UID = 10_000

/** True for UIDs that belong to the system (appId below 10000). */
fun isSystemUid(uid: Int): Boolean = uid % PER_USER_RANGE < FIRST_APPLICATION_UID

fun CheckinBlock.uidTotals(): List<UidTotals> = uids.values.sortedBy { it.uid }.map { it.totals(this) }

private fun UidStats.totals(block: CheckinBlock): UidTotals {
    val states = processStateMs
    val packages = if (isSystemUid(uid)) listOf(SYSTEM_PACKAGE) else block.packagesByAppId[uid % PER_USER_RANGE].orEmpty().sorted()
    val wakelockSum = wakelocks.sumOf { it.partialMs }
    return UidTotals(
        uid = uid,
        packages = packages,
        powerMah = powerMah ?: 0.0,
        screenMah = screenMah ?: 0.0,
        cpuMs = cpuUserMs + cpuSystemMs,
        topMs = states?.getOrNull(0) ?: 0L,
        backgroundMs = states?.let { (1..5).sumOf { i -> it.getOrNull(i) ?: 0L } } ?: 0L,
        foregroundServiceMs = foregroundServiceMs,
        partialWakelockMs = if (partialWakelockTotalMs > 0) partialWakelockTotalMs else wakelockSum,
        longestWakelockMs = wakelocks.maxOfOrNull { it.partialMaxMs } ?: 0L,
        wakelockCount = wakelocks.sumOf { it.partialCount },
        wakeupAlarms = wakeupAlarms.sumOf { it.count },
        jobCount = jobs.sumOf { it.count },
        jobMs = jobs.sumOf { it.totalMs },
        syncCount = syncs.sumOf { it.count },
        gpsMs = sensors.filter { it.isGps }.sumOf { it.totalMs },
        wifiScanCountBackground = wifi?.scanCountBackground ?: 0L,
        mobileBytes = network?.let { it.mobileRxBytes + it.mobileTxBytes } ?: 0L,
        wifiBytes = network?.let { it.wifiRxBytes + it.wifiTxBytes } ?: 0L,
        mobileBackgroundBytes = network?.let { (it.mobileBgRxBytes ?: 0L) + (it.mobileBgTxBytes ?: 0L) } ?: 0L,
        wifiBackgroundBytes = network?.let { (it.wifiBgRxBytes ?: 0L) + (it.wifiBgTxBytes ?: 0L) } ?: 0L,
    )
}

/** null when the block has no `bt` line, because then the window is unknown. */
fun CheckinBlock.deviceTotals(): DeviceTotals? {
    val bt = battery ?: return null
    return DeviceTotals(
        windowStartClockMs = bt.startClockTimeMs,
        unpluggedMs = bt.batteryRealtimeMs,
        screenOffMs = bt.screenOffRealtimeMs,
        screenOnMs = misc?.screenOnMs ?: 0L,
        mobileRadioActiveMs = misc?.mobileRadioActiveMs ?: 0L,
        componentMah = componentPowerMah,
        kernelWakelockMs = kernelWakelocks.groupingBy { it.name }.fold(0L) { acc, k -> acc + k.totalMs },
        wakeupReasonCounts = wakeupReasons.groupingBy { it.name }.fold(0L) { acc, w -> acc + w.count },
        dischargeMah = discharge?.plausibleMah(bt.referenceMah()),
        dischargeScreenOffMah = discharge?.screenOffMah(bt.referenceMah()),
        statsAgeMs = bt.totalRealtimeMs,
        signal = signal,
    )
}

/** Some phones name 1000 mAh or less instead of a capacity. */
private const val PLACEHOLDER_MAH = 1000L

/** The capacity to check the counter against: the larger of the estimate and the learned one; 0 without either. */
private fun BatteryLine.referenceMah(): Long = maxOf(
    estimatedCapacityMah.takeIf { it > PLACEHOLDER_MAH } ?: 0L,
    (maxLearnedCapacityUah ?: 0L) / 1000,
)

/** The counted charge, or null when it does not fit the percentages: some phones count in another unit. */
private fun DischargeLine.plausibleMah(capacityMah: Long): Long? {
    val counted = dischargeMah ?: return null
    if (capacityMah <= 0) return counted
    // A percent more, because the counter runs on between two steps of the level.
    val expected = lowPercent * capacityMah / 100.0..(highPercent + 1) * capacityMah / 100.0
    return counted.takeIf { it >= expected.start / 2 && it <= expected.endInclusive * 2 }
}

/** The screen-off counter; null without a plausible total or when it is larger than that total. */
private fun DischargeLine.screenOffMah(capacityMah: Long): Long? {
    val total = plausibleMah(capacityMah) ?: return null
    return dischargeScreenOffMah?.takeIf { it in 0..total }
}

/** Components of `--usage` that hold the screen, and the one that only moves charge between consumers. */
const val COMPONENT_SCREEN = "screen"
private const val COMPONENT_REATTRIBUTED = "reattributed"

/**
 * The counters of a checkin together with their charge: the battery-only values of [usage], or without them the
 * checkin's own. Either way a UID's charge is what it used itself, the screen is not part of it.
 * null when the block has no `bt` line.
 */
fun CheckinBlock.powerTotals(usage: UsageDump): Pair<DeviceTotals, List<UidTotals>>? {
    val device = deviceTotals() ?: return null
    val counted = uidTotals()
    if (!usage.hasPowerStates) {
        val uids = counted.map { it.copy(powerMah = (it.powerMah - it.screenMah).coerceAtLeast(0.0)) }
        return device.copy(powerSource = PowerSource.CHECKIN) to uids
    }
    val known = counted.associateBy { it.uid }
    val uids = (known.keys + usage.uidMah.keys).sorted().map { uid ->
        val totals = known[uid] ?: uncounted(uid)
        val own = usage.uidMah[uid].orEmpty()
        val parts = own.filterKeys { it != COMPONENT_SCREEN && it != COMPONENT_REATTRIBUTED }
        totals.copy(powerMah = parts.values.sum(), screenMah = own[COMPONENT_SCREEN] ?: 0.0, components = parts)
    }
    return device.copy(
        powerSource = PowerSource.USAGE, componentMah = usage.deviceMah - COMPONENT_REATTRIBUTED,
        appsMah = usage.appsMah - COMPONENT_REATTRIBUTED, drainMah = usage.actualDrainMah,
        screenOffEstimatedMah = usage.screenOffMah,
    ) to uids
}

/** A UID that has charge but no line in the checkin. */
internal fun CheckinBlock.uncounted(uid: Int): UidTotals = UidStats(uid).totals(this)

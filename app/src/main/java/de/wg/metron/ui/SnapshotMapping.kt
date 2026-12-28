// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.analysis.AppSlice
import de.wg.metron.core.analysis.DeviceTotals
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.PowerSource
import de.wg.metron.core.analysis.SnapshotData
import de.wg.metron.core.analysis.UidTotals
import de.wg.metron.core.checkin.SignalTimes
import de.wg.metron.store.AppUsageEntity
import de.wg.metron.store.SnapshotEntity
import de.wg.metron.store.SystemTotalEntity
import de.wg.metron.store.UidTotalEntity

/** Turns the Room rows of one snapshot into the input of the analysis in :core. */
object SnapshotMapping {
    fun toData(
        s: SnapshotEntity,
        uids: List<UidTotalEntity>,
        usage: List<AppUsageEntity>,
        system: List<SystemTotalEntity>,
    ): SnapshotData {
        val level = runCatching { Level.valueOf(s.accessLevel) }.getOrDefault(Level.BASIC)
        val device = if (s.windowStartClockMs != null && s.unpluggedMs != null) {
            DeviceTotals(
                windowStartClockMs = s.windowStartClockMs,
                unpluggedMs = s.unpluggedMs,
                screenOffMs = s.screenOffMs ?: 0,
                screenOnMs = s.screenOnMs ?: 0,
                mobileRadioActiveMs = s.mobileRadioActiveMs ?: 0,
                componentMah = system.filter { it.kind == SystemTotalEntity.COMPONENT }.associate { it.name to it.value },
                kernelWakelockMs = system.filter { it.kind == SystemTotalEntity.KERNEL_WAKELOCK }.associate { it.name to it.value.toLong() },
                wakeupReasonCounts = system.filter { it.kind == SystemTotalEntity.WAKEUP_REASON }.associate { it.name to it.value.toLong() },
                dischargeMah = s.dischargeMah,
                powerSource = PowerSource.entries.firstOrNull { it.name == s.powerSource },
                appsMah = system.filter { it.kind == SystemTotalEntity.COMPONENT_APPS }.associate { it.name to it.value },
                drainMah = s.usageDrainMah,
                statsAgeMs = s.statsAgeMs,
                signal = if (s.signalNoneMs != null && s.signalPoorMs != null && s.signalTotalMs != null) {
                    SignalTimes(s.signalNoneMs, s.signalPoorMs, s.signalTotalMs)
                } else {
                    null
                },
                chargeCarried = s.chargeElapsedMs != null,
                dischargeScreenOffMah = system.screenOff(SystemTotalEntity.DRAIN)?.toLong(),
                screenOffEstimatedMah = system.screenOff(SystemTotalEntity.ESTIMATED),
            )
        } else {
            null
        }
        // A failed dump leaves a DEEP snapshot without checkin values: it counts as USAGE then.
        val effective = if (level == Level.DEEP && device == null) Level.USAGE else level
        return SnapshotData(
            timeMs = s.timeMs, levelPercent = s.levelPercent, plugged = s.plugged, screenOn = s.screenOn,
            level = effective, device = device, uids = uids.map { it.toTotals() },
            elapsedMs = s.elapsedRealtimeMs, bootId = s.bootId,
            appUsage = usage.map {
                AppSlice(it.packageName, it.foregroundMs, it.foregroundServiceMs, it.mobileBytes, it.wifiBytes,
                    it.mobileBackgroundBytes, it.wifiBackgroundBytes)
            },
        )
    }

    private fun List<SystemTotalEntity>.screenOff(name: String) =
        firstOrNull { it.kind == SystemTotalEntity.SCREEN_OFF && it.name == name }?.value

    private fun UidTotalEntity.toTotals() = UidTotals(
        uid = uid, packages = packages.split('\n').filter { it.isNotEmpty() }, powerMah = powerMah, screenMah = screenMah,
        cpuMs = cpuMs, topMs = topMs, backgroundMs = backgroundMs, foregroundServiceMs = foregroundServiceMs,
        partialWakelockMs = partialWakelockMs, longestWakelockMs = longestWakelockMs, wakelockCount = wakelockCount,
        wakeupAlarms = wakeupAlarms, jobCount = jobCount, jobMs = jobMs, syncCount = syncCount, gpsMs = gpsMs,
        wifiScanCountBackground = wifiScanCountBackground, mobileBytes = mobileBytes, wifiBytes = wifiBytes,
        mobileBackgroundBytes = mobileBackgroundBytes, wifiBackgroundBytes = wifiBackgroundBytes,
        components = components.lineSequence().mapNotNull { line ->
            line.substringAfter('=', "").toDoubleOrNull()?.let { line.substringBefore('=') to it }
        }.toMap(),
    )
}

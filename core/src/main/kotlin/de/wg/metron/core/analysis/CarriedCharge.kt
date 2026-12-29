// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.checkin.CheckinBlock
import de.wg.metron.core.usage.UsageDump

/** What `--usage` says on an Android that splits nothing by power state: the checkin has the charge there. */
private val WITHOUT_POWER_STATES = UsageDump(null, false, emptyMap(), emptyMap(), emptyMap(), 0)

/**
 * So much of what the battery gave out since the charge may be missing in carried values. No share can be further off
 * than this, also shortly after a charge, when an hour of rest is much of the whole.
 */
private const val MISSING_SHARE = 0.05

/** Both times of `bt` come from one moment, so they only differ by the time on the charger; this much is rounding. */
private const val CHARGER_TOLERANCE_MS = 1_000L

/**
 * The counters of this checkin with the charge of [previous], or null when only `--usage` can tell the charge.
 *
 * `--usage` costs Android several times what the checkin does. The charge it names counts from the start of the
 * statistics, so the next `--usage` holds all that was used until then, and nothing is lost by leaving one out. The
 * charge given out is carried too, so that shares compare values of one moment.
 *
 * Never on the charger or after a short stay on it, after the screen was on or the phone restarted, when the statistics are not the ones
 * [previous] counted in, or when more than [MISSING_SHARE] would be missing. [taken] is this reading as far as it is
 * known without the dumps.
 */
fun CheckinBlock.carryCharge(previous: SnapshotData, taken: SnapshotData): Pair<DeviceTotals, List<UidTotals>>? {
    val before = previous.device ?: return null
    if (previous.plugged || taken.plugged || taken.screenOn || taken.levelPercent > previous.levelPercent) return null
    if (taken.bootId == null || taken.bootId != previous.bootId) return null
    val device = deviceTotals() ?: return null
    if (misc == null || device.screenOnMs != before.screenOnMs) return null
    val passed = (device.statsAgeMs ?: return null) - (before.statsAgeMs ?: return null)
    if (passed - (device.unpluggedMs - before.unpluggedMs) > CHARGER_TOLERANCE_MS) return null
    val counted = uidTotals()
    if (change(previous, taken.copy(device = device, uids = counted)) != Change.NONE) return null
    return when (before.powerSource) {
        null -> null
        PowerSource.CHECKIN -> powerTotals(WITHOUT_POWER_STATES)
        PowerSource.USAGE -> {
            val gaveOut = device.dischargeMah ?: return null
            val then = before.dischargeMah ?: return null
            if (gaveOut - then > MISSING_SHARE * gaveOut) return null
            val now = counted.associateBy { it.uid }
            val charged = previous.uids.filter { it.powerMah > 0 || it.screenMah > 0 }.associateBy { it.uid }
            val uids = (now.keys + charged.keys).sorted().map { uid ->
                val totals = now[uid] ?: uncounted(uid)
                charged[uid]?.let { totals.copy(powerMah = it.powerMah, screenMah = it.screenMah, components = it.components) }
                    // The checkin names a charge of its own, which measures something else.
                    ?: totals.copy(powerMah = 0.0, screenMah = 0.0)
            }
            device.copy(
                powerSource = PowerSource.USAGE, componentMah = before.componentMah, appsMah = before.appsMah,
                drainMah = before.drainMah, dischargeMah = before.dischargeMah, chargeCarried = true,
                dischargeScreenOffMah = before.dischargeScreenOffMah, screenOffEstimatedMah = before.screenOffEstimatedMah,
            ) to uids
        }
    }
}

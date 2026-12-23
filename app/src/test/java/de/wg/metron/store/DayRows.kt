// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import java.time.LocalDate
import java.time.ZoneOffset

/** Invented snapshot rows for the tests of the daily values, in UTC. */
internal object DayRows {
    const val HOUR = 60L * 60 * 1000
    const val DAY = 24 * HOUR
    val TODAY: LocalDate = LocalDate.of(2026, 12, 20)
    val START_OF_TODAY = TODAY.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /** Counters that have run for [ranMs] since a charge long before. */
    fun deep(timeMs: Long, ranMs: Long) = plain(timeMs, "DEEP").copy(
        windowStartClockMs = START_OF_TODAY - 20 * DAY, unpluggedMs = ranMs, screenOffMs = ranMs / 2,
        screenOnMs = ranMs / 4, mobileRadioActiveMs = ranMs / 8, powerSource = "CHECKIN",
    )

    fun plain(timeMs: Long, accessLevel: String) = SnapshotEntity(
        timeMs = timeMs, levelPercent = 50, chargeCounterUah = null, currentAverageUa = null, temperatureDeciC = null,
        voltageMv = null, plugged = false, screenOn = false, cycleCount = null, accessLevel = accessLevel,
        deepSource = null, windowStartClockMs = null, unpluggedMs = null, screenOffMs = null, screenOnMs = null,
        mobileRadioActiveMs = null, dischargeMah = null, checkinFailure = null,
    )

    fun uid(uid: Int, cpuMs: Long, packageName: String = "org.example.app") = UidTotalEntity(
        0, uid, packageName, cpuMs / 1000.0, 0.0, cpuMs, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
    )
}

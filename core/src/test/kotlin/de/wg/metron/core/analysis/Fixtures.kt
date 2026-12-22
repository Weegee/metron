// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.checkin.CheckinParser
import de.wg.metron.core.usage.UsageDump

/** Snapshots built from the invented dumps in src/test/resources/checkin. */
internal object Fixtures {
    const val HOUR = 60L * 60 * 1000

    fun deepSnapshot(dump: String, levelPercent: Int = 60): SnapshotData {
        val block = javaClass.getResourceAsStream("/checkin/$dump")!!.reader().use { CheckinParser.parse(it) }.current!!
        // As on an Android without battery-only values: the charge comes from the checkin itself.
        val (device, uids) = block.powerTotals(UsageDump(null, false, emptyMap(), emptyMap(), emptyMap(), 0))!!
        return SnapshotData(
            timeMs = device.windowStartClockMs + device.unpluggedMs, levelPercent = levelPercent, plugged = false,
            screenOn = false, level = Level.DEEP, device = device, uids = uids, appUsage = emptyList(),
        )
    }

    fun plain(timeMs: Long, levelPercent: Int, plugged: Boolean, level: Level = Level.USAGE, usage: List<AppSlice> = emptyList()) =
        SnapshotData(timeMs, levelPercent, plugged, false, level, null, emptyList(), usage)

    fun device(start: Long, unplugged: Long, screenOff: Long = 0, radio: Long = 0) =
        DeviceTotals(start, unplugged, screenOff, 0, radio, mapOf("scrn" to 10.0), emptyMap(), emptyMap(), null, PowerSource.CHECKIN)

    fun uid(uid: Int, cpuMs: Long, powerMah: Double = 1.0, pkg: String = "org.example.app") = UidTotals(
        uid, listOf(pkg), powerMah, 0.0, cpuMs, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
    )
}

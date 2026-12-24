// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.analysis.COMPONENT_SCREEN
import de.wg.metron.core.analysis.DeviceTotals
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.PowerSource
import de.wg.metron.core.analysis.SnapshotData
import de.wg.metron.core.analysis.UidTotals
import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineBuilderTest {
    private fun snapshot(timeMs: Long, source: PowerSource?, appMah: Double) = SnapshotData(
        timeMs = timeMs, levelPercent = 80, plugged = false, screenOn = false, level = Level.DEEP,
        device = DeviceTotals(
            0, timeMs, 0, 0, 0, mapOf(COMPONENT_SCREEN to 100.0), emptyMap(), emptyMap(), null,
            powerSource = source, drainMah = 200.0,
        ),
        uids = listOf(UidTotals(10100, listOf("org.example.sync"), appMah, 0.0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
        appUsage = emptyList(),
    )

    @Test
    fun theShareOfAnAppIsOfEverythingTheBatteryGaveOut() {
        val hour = 3_600_000L
        val timeline = TimelineBuilder.forApp(
            listOf(
                snapshot(hour, null, 500.0), snapshot(2 * hour, PowerSource.USAGE, 20.0),
                snapshot(3 * hour, PowerSource.USAGE, 50.0),
            ),
            0, "org.example.sync",
        )!!
        // The snapshot without a source (stored by 0.1.1) has no share; screen and unnamed use count into the base.
        assertEquals(listOf(10, 25), timeline.points.map { it.levelPercent })
    }

    @Test
    fun aCarriedChargeIsNoPointOfTheShareAndNoEndOfASection() {
        val hour = 3_600_000L
        val carried = snapshot(3 * hour, PowerSource.USAGE, 20.0).let { it.copy(device = it.device!!.copy(chargeCarried = true)) }
        val timeline = TimelineBuilder.forApp(
            listOf(snapshot(2 * hour, PowerSource.USAGE, 20.0), carried, snapshot(4 * hour, PowerSource.USAGE, 50.0)), 0, "org.example.sync",
        )!!
        assertEquals(listOf(2 * hour, 4 * hour), timeline.points.map { it.timeMs })
        assertEquals("no end of a section", listOf(2 * hour, 4 * hour), timeline.stepsMs)
        val whole = TimelineBuilder.build(listOf(snapshot(2 * hour, PowerSource.USAGE, 20.0), carried, snapshot(4 * hour, PowerSource.USAGE, 50.0)), 0)!!
        assertEquals("its level counts", 3, whole.points.size)
        assertEquals(2 * hour to 4 * hour, TimelineBuilder.snap(whole, 2 * hour, 3 * hour))
    }

    @Test
    fun alarmsAreMeasuredAgainstTheBusiestSection() {
        val hour = 3_600_000L
        fun at(h: Int, alarms: Long) = snapshot(h * hour, PowerSource.USAGE, 20.0)
            .let { s -> s.copy(uids = s.uids.map { it.copy(wakeupAlarms = alarms) }) }
        val timeline = TimelineBuilder.forApp(listOf(at(1, 0), at(2, 40), at(3, 50), at(4, 50)), 0, "org.example.sync")!!
        val alarms = timeline.lanes.single { it.kind == LaneKind.ALARMS }.segments
        assertEquals(listOf(1f, 0.25f), alarms.map { it.share })
    }

    @Test
    fun withTooLittleBehindItAPointHasNoShare() {
        val minute = 60_000L
        val early = TimelineBuilder.forApp(
            listOf(snapshot(5 * minute, PowerSource.USAGE, 20.0), snapshot(20 * minute, PowerSource.USAGE, 30.0)),
            0, "org.example.sync",
        )!!
        // One point with a share is no curve: the battery level stands above the lanes then.
        assertEquals(false, early.share)
        assertEquals(listOf(80, 80), early.points.map { it.levelPercent })
    }
}

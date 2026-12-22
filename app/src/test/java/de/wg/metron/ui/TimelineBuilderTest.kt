// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.analysis.DeviceTotals
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.SnapshotData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineBuilderTest {
    private val min = 60_000L

    private fun device(screenOnMin: Long, radioMin: Long) = DeviceTotals(
        windowStartClockMs = 0, unpluggedMs = 0, screenOffMs = 0, screenOnMs = screenOnMin * min,
        mobileRadioActiveMs = radioMin * min, componentMah = emptyMap(), kernelWakelockMs = emptyMap(),
        wakeupReasonCounts = emptyMap(), dischargeMah = null,
    )

    private fun snap(t: Long, level: Level, device: DeviceTotals? = null) =
        SnapshotData(t * min, 90, false, false, level, device, emptyList(), emptyList())

    @Test
    fun deepStepsGiveFourLanesWithShares() {
        val tl = TimelineBuilder.build(listOf(snap(0, Level.DEEP, device(0, 0)), snap(30, Level.DEEP, device(15, 30))), 0)!!
        assertEquals(listOf(LaneKind.SCREEN, LaneKind.CELL, LaneKind.CPU, LaneKind.GPS), tl.lanes.map { it.kind })
        assertEquals(0.5f, tl.lanes[0].segments.single().share)
        assertEquals(1f, tl.lanes[1].segments.single().share)
    }

    @Test
    fun basicHasNoLanes() {
        val tl = TimelineBuilder.build(listOf(snap(0, Level.BASIC), snap(30, Level.BASIC)), 0)!!
        assertEquals(emptyList<Lane>(), tl.lanes)
    }

    @Test
    fun tapAndDragSnapToSnapshots() {
        val tl = TimelineBuilder.build((0..4).map { snap(it * 30L, Level.BASIC) }, 0)!!
        assertEquals(30 * min to 60 * min, TimelineBuilder.stepAt(tl, 45 * min))
        assertEquals(30 * min to 120 * min, TimelineBuilder.snap(tl, 100 * min, 40 * min))
        assertNull(TimelineBuilder.build(emptyList(), 0))
    }
}

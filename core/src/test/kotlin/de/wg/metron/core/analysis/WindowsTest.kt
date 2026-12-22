// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.analysis.Fixtures.HOUR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowsTest {
    private val start = 1_766_000_000_000L

    private fun deep(time: Long, windowStart: Long, unplugged: Long, cpu: Long, level: Int = 80) = SnapshotData(
        time, level, false, false, Level.DEEP, Fixtures.device(windowStart, unplugged),
        listOf(Fixtures.uid(10101, cpu)), emptyList(),
    )

    @Test
    fun growingCountersGiveTheDifference() {
        val snaps = listOf(
            deep(start, start - HOUR, HOUR, 1_000),
            deep(start + HOUR, start - HOUR, 2 * HOUR, 4_000),
            deep(start + 2 * HOUR, start - HOUR, 3 * HOUR, 10_000),
        )
        val r = Analysis.report(snaps, Range.LAST_24H, start + 2 * HOUR)
        assertEquals(Level.DEEP, r.level)
        assertEquals(9_000L, r.apps.single().cpuMs)
        assertEquals(2 * HOUR, r.unpluggedMs)
    }

    @Test
    fun aResetInBetweenIsNeverNegative() {
        val snaps = listOf(
            deep(start, start - HOUR, HOUR, 50_000),
            deep(start + HOUR, start - HOUR, 2 * HOUR, 60_000),
            // Full charge at start + 90 min: a new window with small counters.
            deep(start + 2 * HOUR, start + 90 * 60 * 1000, HOUR / 2, 3_000),
            deep(start + 3 * HOUR, start + 90 * 60 * 1000, HOUR / 2 + HOUR, 7_000),
        )
        val r = Analysis.report(snaps, Range.LAST_24H, start + 3 * HOUR)
        val cpu = r.apps.single().cpuMs!!
        assertTrue(cpu >= 0)
        // 10 000 before the reset, 3 000 counted from the new window, 4 000 after.
        assertEquals(17_000L, cpu)
    }

    @Test
    fun withoutDeepSinceChargeStartsAtTheLastUnplug() {
        val snaps = listOf(
            Fixtures.plain(start, 40, plugged = false),
            Fixtures.plain(start + HOUR, 90, plugged = true),
            Fixtures.plain(start + 2 * HOUR, 100, plugged = true),
            Fixtures.plain(start + 3 * HOUR, 95, plugged = false),
            Fixtures.plain(start + 4 * HOUR, 90, plugged = false),
        )
        val r = Analysis.report(snaps, Range.SINCE_CHARGE, start + 4 * HOUR)
        assertEquals(start + 2 * HOUR, r.fromMs)
        assertEquals(Level.USAGE, r.level)
        assertNull(r.screenOffMs)
    }

    @Test
    fun drainPerHourCountsOnlyTimeOffTheCharger() {
        val minutes = 18 * 60 + 30L
        val snaps = listOf(
            Fixtures.plain(start - HOUR, 80, plugged = true),
            Fixtures.plain(start, 100, plugged = false),
            Fixtures.plain(start + minutes * 60 * 1000, 31, plugged = false),
        )
        val r = Analysis.report(snaps, Range.LAST_24H, start + minutes * 60 * 1000)
        assertEquals(3.73, r.drainPercentPerHour!!, 0.001)
        assertNull(r.drainScreenOffPercentPerHour)
    }

    @Test
    fun noSnapshotsGiveAnEmptyBasicReport() {
        val r = Analysis.report(emptyList(), Range.LAST_24H, start)
        assertEquals(Level.BASIC, r.level)
        assertTrue(r.apps.isEmpty() && r.findings.isEmpty())
    }

    /** Five hours into statistics with 4 h on battery. */
    private val before = deep(start + 5 * HOUR, start, 4 * HOUR, 40_000)

    /** One hour later, 30 min more on battery, the start as named [movedBy] later. */
    private fun after(movedBy: Long) = deep(start + 6 * HOUR + movedBy, start + movedBy, 4 * HOUR + HOUR / 2, 45_000)

    @Test
    fun aMovedStartIsStillTheSameStatistics() {
        for (movedBy in listOf(300L, -300L, 3 * HOUR, -3 * HOUR)) {
            val next = after(movedBy)
            assertEquals("moved by $movedBy", false, startsNewStatistics(before, next))
            // Reports order snapshots by their time; a clock set back by hours puts them in the wrong order.
            if (movedBy < -HOUR) continue
            val r = Analysis.report(listOf(before, next), Range.LAST_10_DAYS, next.timeMs)
            assertEquals(5_000L, r.apps.single().cpuMs)
        }
    }

    @Test
    fun theFirstCorrectionAfterARestartOfThePhoneKeepsTheStatisticsAndTheirStart() {
        // Restarted 10 min after the last snapshot; the start now names that restart, the counters go on.
        val restart = start + 5 * HOUR + 10 * 60_000
        val next = deep(start + 6 * HOUR, restart, 4 * HOUR + HOUR / 2, 45_000)
        assertEquals(false, startsNewStatistics(before, next))
        val r = Analysis.report(listOf(before, next), Range.SINCE_CHARGE, next.timeMs)
        assertEquals(start, r.fromMs)
    }

    @Test
    fun newStatisticsShowInTheCounters() {
        // Charged and unplugged again: small counters.
        val small = deep(start + 7 * HOUR, start + 6 * HOUR, HOUR / 2, 1_000)
        assertTrue(startsNewStatistics(before, small))
        assertEquals(start + 6 * HOUR, Analysis.report(listOf(before, small), Range.SINCE_CHARGE, small.timeMs).fromMs)
        // Days without a snapshot: the counters are larger than before, but all of the time on battery is after it.
        val large = deep(start + 40 * HOUR, start + 7 * HOUR, 20 * HOUR, 900_000)
        assertTrue(startsNewStatistics(before, large))
        assertEquals(start + 7 * HOUR, Analysis.report(listOf(before, large), Range.SINCE_CHARGE, large.timeMs).fromMs)
    }

    @Test
    fun aRemovedAppIsNoRestartOfTheStatistics() {
        val two = before.copy(uids = before.uids + Fixtures.uid(10102, 500_000))
        assertEquals(false, startsNewStatistics(two, after(0)))
    }
}

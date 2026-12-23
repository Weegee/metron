// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.analysis.Fixtures.HOUR
import de.wg.metron.core.checkin.SignalTimes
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
    fun aChargeNobodySawCountsNeitherAsDrainNorAsTimeOnBattery() {
        val snaps = listOf(
            Fixtures.plain(start, 80, plugged = false),
            Fixtures.plain(start + HOUR, 90, plugged = false),
            Fixtures.plain(start + 2 * HOUR, 80, plugged = false),
        )
        val r = Analysis.report(snaps, Range.LAST_24H, start + 2 * HOUR)
        assertEquals(10.0, r.drainPercentPerHour!!, 0.001)
        assertNull(r.unpluggedMs)
    }

    @Test
    fun oneLevelUpIsTheGaugeAndNoCharge() {
        val levels = listOf(80, 81, 70)
        val snaps = levels.mapIndexed { i, level -> Fixtures.plain(start + i * HOUR, level, plugged = false) }
        val r = Analysis.report(snaps, Range.LAST_24H, start + 2 * HOUR)
        assertEquals(5.5, r.drainPercentPerHour!!, 0.001)
        assertEquals(2 * HOUR, r.unpluggedMs)
    }

    @Test
    fun aMinuteIsTooShortForARate() {
        val snaps = listOf(Fixtures.plain(start, 80, plugged = false), Fixtures.plain(start + 61_000, 79, plugged = false))
        assertNull(Analysis.report(snaps, Range.LAST_24H, start + 61_000).drainPercentPerHour)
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

    private val minute = 60_000L

    /** A snapshot that knows the age of its statistics, the time since the phone started and which start that is. */
    private fun aged(time: Long, age: Long, up: Long, boot: Int, unplugged: Long, cpu: Long, windowStart: Long = start) =
        deep(time, windowStart, unplugged, cpu).let {
            it.copy(device = it.device!!.copy(statsAgeMs = age), elapsedMs = up, bootId = "start $boot")
        }

    @Test
    fun youngStatisticsAreNewEvenWithLargerCounters() {
        val first = aged(start + 10 * minute, 10 * minute, 100 * minute, 3, 5 * minute, 1_000)
        // Charged and unplugged half an hour later, then heavy use.
        val next = aged(start + 190 * minute, 150 * minute, 280 * minute, 3, 100 * minute, 900_000, start + 40 * minute)
        assertTrue(startsNewStatistics(first, next))
    }

    @Test
    fun aCorrectedClockKeepsTheStatistics() {
        val first = aged(start + 10 * minute, 10 * minute, 100 * minute, 3, 5 * minute, 1_000)
        for (moved in listOf(3 * HOUR, -3 * HOUR)) {
            val next = aged(start + 40 * minute + moved, 40 * minute - 4_000, 130 * minute, 3, 35 * minute, 2_000, start + moved)
            assertEquals("moved by $moved", false, startsNewStatistics(first, next))
        }
    }

    @Test
    fun aRestartOnTheCableKeepsTheStatistics() {
        // New at 10:00, 5 min on battery, read at 10:10, restarted at 10:20 on the cable, read at 10:40.
        val first = aged(start + 10 * minute, 10 * minute, 100 * minute, 3, 5 * minute, 1_000)
        val next = aged(start + 40 * minute, 40 * minute - 30_000, 20 * minute, 4, 5 * minute, 1_000, start + 20 * minute)
        assertEquals(false, startsNewStatistics(first, next))
        assertEquals(start, Analysis.report(listOf(first, next), Range.SINCE_CHARGE, next.timeMs).fromMs)
    }

    @Test
    fun timeSwitchedOffIsNotInTheAge() {
        val first = aged(start + 2 * HOUR, 2 * HOUR, 5 * HOUR, 3, HOUR, 1_000)
        // Off for 8 hours, 10 minutes after the snapshot; read 20 minutes after the start.
        val next = aged(start + 10 * HOUR + 30 * minute, 2 * HOUR + 30 * minute, 20 * minute, 4, HOUR + 30 * minute, 2_000,
            start + 10 * HOUR + 10 * minute)
        assertEquals(false, startsNewStatistics(first, next))
    }

    @Test
    fun aHardSwitchOffCountsWhatIsLostAsNothing() {
        val first = aged(start + 3 * HOUR, 3 * HOUR, 4 * HOUR, 3, 2 * HOUR, 40_000)
        // Android saved last 10 minutes before the snapshot and loads that.
        val back = aged(start + 3 * HOUR + 15 * minute, 2 * HOUR + 55 * minute - 30_000, 5 * minute, 4,
            HOUR + 50 * minute, 38_000, start + 3 * HOUR + 10 * minute)
        assertEquals(false, startsNewStatistics(first, back))
        val lost = Windows.sumOfDifferences(listOf(first, back))!!
        assertEquals(0L, lost.first.unpluggedMs)
        assertEquals(0L, lost.second.single().cpuMs)
        val later = aged(start + 4 * HOUR + 15 * minute, 3 * HOUR + 55 * minute - 30_000, HOUR + 5 * minute, 4,
            2 * HOUR + 50 * minute, 45_000, start + 3 * HOUR + 10 * minute)
        val sum = Windows.sumOfDifferences(listOf(first, back, later))!!
        assertEquals(HOUR, sum.first.unpluggedMs)
        assertEquals(7_000L, sum.second.single().cpuMs)
    }

    @Test
    fun aHardSwitchOffThatLosesHoursKeepsTheStatistics() {
        // 20 hours old, off 5 minutes after the snapshot, 2 hours of them never saved; started again 5 minutes later.
        val first = aged(start + 20 * HOUR, 20 * HOUR, 30 * HOUR, 3, 10 * HOUR, 40_000)
        val back = aged(start + 20 * HOUR + 15 * minute, 18 * HOUR + 5 * minute - 30_000, 5 * minute, 4, 9 * HOUR, 36_000,
            start + 20 * HOUR + 10 * minute)
        assertEquals(false, startsNewStatistics(first, back))
    }

    @Test
    fun statisticsStartedShortlyBeforeARestartAreNew() {
        // New 10 minutes after the snapshot, restarted 20 minutes later, read 5 minutes after that.
        val first = aged(start + 3 * HOUR, 3 * HOUR, 4 * HOUR, 3, 2 * HOUR, 40_000)
        val next = aged(start + 3 * HOUR + 35 * minute, 25 * minute - 30_000, 5 * minute, 4, 15 * minute, 1_000,
            start + 3 * HOUR + 10 * minute)
        assertTrue(startsNewStatistics(first, next))
    }

    @Test
    fun statisticsStartedAfterARestartAreNew() {
        val first = aged(start + 3 * HOUR, 3 * HOUR, 4 * HOUR, 3, 2 * HOUR, 40_000)
        // Charged after the restart: younger than the time since the phone started, however large the counters.
        val after = aged(start + 8 * HOUR, HOUR, 2 * HOUR, 4, 30 * minute, 90_000, start + 7 * HOUR)
        assertTrue(startsNewStatistics(first, after))
    }

    @Test
    fun aRestartOfTheSystemServiceKeepsTheStatistics() {
        // The kernel runs on, 120 hours already; the statistics lack the minute since Android last saved them.
        val first = aged(start + 20 * HOUR, 20 * HOUR, 120 * HOUR, 3, 10 * HOUR, 40_000)
        for (named in listOf(start, start + 2_000)) {
            val next = aged(start + 20 * HOUR + 15 * minute, 20 * HOUR + 14 * minute, 120 * HOUR + 15 * minute, 3,
                10 * HOUR + 14 * minute, 39_000, named)
            assertEquals("named start $named", false, startsNewStatistics(first, next))
            assertEquals(0L, Windows.sumOfDifferences(listOf(first, next))!!.second.single().cpuMs)
        }
    }

    @Test
    fun statisticsStartedRightAfterASnapshotAreNew() {
        val first = aged(start + 3 * HOUR, 3 * HOUR, 4 * HOUR, 3, 2 * HOUR, 40_000)
        val next = aged(start + 3 * HOUR + 30 * minute, 30 * minute - 5_000, 4 * HOUR + 30 * minute, 3, 30 * minute, 90_000,
            start + 3 * HOUR + 5_000)
        assertTrue(startsNewStatistics(first, next))
    }

    @Test
    fun aLongTimeSwitchedOffLeavesTheNamedStartToDecide() {
        // A hard switch-off lost 10 minutes and the phone was off longer than the statistics are old.
        val first = aged(start + 3 * HOUR, 3 * HOUR, 30 * HOUR, 3, 2 * HOUR, 40_000)
        fun back(named: Long) = aged(start + 11 * HOUR + 5 * minute, 2 * HOUR + 54 * minute, 5 * minute, 4,
            HOUR + 55 * minute, 39_000, named)
        assertEquals(false, startsNewStatistics(first, back(start)))
        // With another start they cannot be told from new ones.
        assertTrue(startsNewStatistics(first, back(start + 11 * HOUR)))
    }

    @Test
    fun aSnapshotWithoutTheAgeFollowsTheCounters() {
        val first = aged(start + 5 * HOUR, 5 * HOUR, 6 * HOUR, 3, 4 * HOUR, 40_000)
        assertTrue(startsNewStatistics(first, deep(start + 7 * HOUR, start + 6 * HOUR, HOUR / 2, 1_000)))
        assertEquals(false, startsNewStatistics(first, after(0)))
    }

    @Test
    fun aClockSetBackNeverStartsThePeriodAfterItsFirstSnapshot() {
        // The statistics name a start half an hour after the first snapshot that saw them.
        val snaps = listOf(
            deep(start, start + 30 * minute, HOUR, 1_000),
            deep(start + HOUR, start + 30 * minute, 2 * HOUR, 2_000),
        )
        assertEquals(start, Analysis.report(snaps, Range.SINCE_CHARGE, start + HOUR).fromMs)
        assertEquals(start, periodStart(snaps.first()))
    }

    @Test
    fun thePeriodMovesWithItsFirstSnapshotWhenTheClockIsSet() {
        // Read 10 min after the statistics began; the clock was set an hour forward since, which moved the snapshot.
        val moved = aged(start + 70 * minute, 10 * minute, 100 * minute, 3, 5 * minute, 1_000)
        assertEquals(start + 60 * minute, periodStart(moved))
        // Statistics older than this start of the phone: their age leaves out the time switched off.
        val older = aged(start + 5 * HOUR, 3 * HOUR, HOUR, 3, 2 * HOUR, 1_000)
        assertEquals(start, periodStart(older))
    }

    private fun SnapshotData.signal(none: Long, poor: Long, total: Long) =
        copy(device = device!!.copy(signal = SignalTimes(none, poor, total)))

    @Test
    fun signalTimesAreDifferences() {
        val snaps = listOf(
            deep(start, start - HOUR, HOUR, 1_000).signal(100, 200, 1_000),
            deep(start + HOUR, start - HOUR, 2 * HOUR, 2_000).signal(150, 500, 3_000),
        )
        assertEquals(SignalTimes(50, 300, 2_000), Windows.sumOfDifferences(snaps)!!.first.signal)
    }

    @Test
    fun aStepWithoutSignalTimesLeavesTheSumOfTheOthers() {
        val snaps = listOf(
            deep(start, start - HOUR, HOUR, 1_000),
            deep(start + HOUR, start - HOUR, 2 * HOUR, 2_000).signal(100, 200, 1_000),
            deep(start + 2 * HOUR, start - HOUR, 3 * HOUR, 3_000).signal(150, 500, 3_000),
        )
        assertEquals(SignalTimes(50, 300, 2_000), Windows.sumOfDifferences(snaps)!!.first.signal)
    }
}

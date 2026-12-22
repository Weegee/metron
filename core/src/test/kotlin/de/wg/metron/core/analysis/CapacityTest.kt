// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** An invented battery of 4000 mAh: each point of level is 40 mAh. */
class CapacityTest {
    private val minute = 60_000L

    private fun on(min: Int, level: Int, counterUah: Long? = level * 40_000L) = ChargeReading(min * minute, true, level, counterUah)

    private fun off(min: Int, level: Int, counterUah: Long? = level * 40_000L) = ChargeReading(min * minute, false, level, counterUah)

    private fun runs(vararg readings: ChargeReading) = Capacity.runs(readings.toList())

    private fun run(endMin: Int, points: Int, mah: Int = 4000) = CapacityRun(endMin * minute, points, mah)

    @Test
    fun aChargeGivesTheCapacity() {
        assertEquals(listOf(run(90, 50)), runs(on(30, 20), on(60, 45), on(90, 70), off(120, 68)))
    }

    @Test
    fun timeOnBatteryGivesItToo() {
        assertEquals(listOf(run(600, 52)), runs(off(0, 80), off(200, 61), off(500, 40), off(600, 28), on(630, 35)))
    }

    @Test
    fun fromTwentyPointsOnARunCounts() {
        assertEquals(emptyList<CapacityRun>(), runs(on(0, 20), on(30, 39), off(60, 39)))
        assertEquals(listOf(run(30, 20)), runs(on(0, 20), on(30, 40), off(60, 39)))
    }

    @Test
    fun aRunStillGoingOnIsLeftOut() {
        assertEquals(emptyList<CapacityRun>(), runs(on(0, 20), on(30, 70)))
        assertEquals(emptyList<CapacityRun>(), runs(off(0, 90), off(300, 40)))
    }

    @Test
    fun aShortChargeSeenOnceIsNoRunButSplitsTheTimeOnBattery() {
        // 25 minutes on the charger fall between two snapshots but one.
        val found = runs(off(0, 80), off(200, 55), on(230, 60), off(260, 90), off(500, 66), on(530, 70))
        assertEquals(listOf(run(200, 25), run(500, 24)), found)
        assertEquals(emptyList<CapacityRun>(), runs(on(0, 80)))
        // With a recent reading before the charger, one reading on it is enough.
        assertEquals(listOf(run(30, 70)), runs(off(0, 20), on(30, 90), off(60, 89)))
    }

    @Test
    fun hoursAtOneLevelDoNotStretchARun() {
        // On the charger the counter keeps creeping while the level stays at 100; off it, the first points take long.
        val found = runs(
            on(0, 40), on(30, 75), on(60, 100), on(90, 100, counterUah = 4_100_000), on(150, 100, counterUah = 4_200_000),
            off(180, 100, counterUah = 4_200_000), off(240, 100, counterUah = 4_000_000), off(360, 70), off(480, 50), on(500, 52),
        )
        assertEquals(listOf(run(60, 60), run(480, 50)), found)
    }

    @Test
    fun theChargerEndsARun() {
        // Ten points before, fifteen after: neither is long enough, and they are not added up.
        assertEquals(emptyList<CapacityRun>(), runs(off(0, 60), off(30, 50), on(60, 50), off(90, 45), off(120, 30), on(150, 30)))
    }

    @Test
    fun aTurnWithoutSeeingTheChargerEndsARun() {
        // Charged and unplugged again between two readings: the level rose on battery.
        assertEquals(listOf(run(60, 30)), runs(off(0, 90), off(60, 60), off(120, 75), off(150, 60), on(180, 60)))
    }

    @Test
    fun aLongGapOrAMissingCounterEndsARun() {
        assertEquals(emptyList<CapacityRun>(), runs(off(0, 80), off(30, 70), off(30 + 361, 40), on(500, 40)))
        assertEquals(1, runs(off(0, 80), off(30, 70), off(30 + 360, 40), on(500, 40)).size)
        assertEquals(emptyList<CapacityRun>(), runs(on(0, 10), on(30, 25), on(60, 30, counterUah = null), on(90, 45), off(120, 45)))
    }

    @Test
    fun aCounterAgainstTheLevelOrResetEndsARun() {
        assertEquals(emptyList<CapacityRun>(), runs(on(0, 10), on(30, 25), on(60, 30, counterUah = 300_000), on(90, 45), off(120, 45)))
        // What comes after the reset can still be a run of its own.
        val after = runs(on(0, 10), on(30, 25), on(60, 40, counterUah = 0), on(90, 85, counterUah = 1_800_000), off(120, 85))
        assertEquals(listOf(run(90, 45)), after)
    }

    @Test
    fun aCounterInAnotherUnitIsDropped() {
        // Named in mAh instead of µAh, the capacity would come out as 4 mAh.
        assertEquals(emptyList<CapacityRun>(), runs(on(0, 10, counterUah = 400), on(30, 90, counterUah = 3600), off(60, 90)))
        assertEquals(emptyList<CapacityRun>(), runs(on(0, 10, counterUah = 0), on(30, 60, counterUah = 40_000_000), off(60, 60)))
    }

    @Test
    fun theMedianOfTheNewestFiveCounts() {
        fun of(day: Int, mah: Int) = CapacityRun(day * 1000L, 50, mah)
        assertNull(Capacity.median(emptyList()))
        assertEquals(4000, Capacity.median(listOf(of(1, 4000))))
        assertEquals(4050, Capacity.median(listOf(of(1, 4000), of(2, 4100))))
        // The oldest, far off, no longer counts; neither does one wild value move the median.
        val six = listOf(of(1, 9000), of(2, 3900), of(3, 3950), of(4, 4000), of(5, 4050), of(6, 8000))
        assertEquals(4000, Capacity.median(six))
    }

    @Test
    fun aSmallStepOfTheCounterTheOtherWayKeepsTheRun() {
        // Off the charger the counter rises by 1 mAh at the same level, and by 3 mAh while the level falls.
        assertEquals(listOf(run(120, 30)), runs(off(0, 80), off(30, 70), off(60, 70, 2_801_000), off(90, 65, 2_804_000), off(120, 50), on(150, 55)))
        // More than 0.5 % of the counter is not jitter.
        assertEquals(listOf(run(30, 30)), runs(off(0, 80), off(30, 50), off(60, 50, 2_100_000), off(90, 45), on(120, 45)))
    }

    @Test
    fun aChargeStartsWithARecentReadingBeforeTheCharger() {
        assertEquals(listOf(run(60, 30)), runs(off(0, 40), on(30, 55), on(60, 70), off(90, 69)))
        // Too old, or the level fell in between: the charge starts on the charger.
        assertEquals(emptyList<CapacityRun>(), runs(off(0, 40), on(46, 55), on(60, 70), off(90, 69)))
        assertEquals(emptyList<CapacityRun>(), runs(off(0, 60), on(30, 55), on(60, 74), off(90, 73)))
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.tips

import java.time.LocalDate
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HOUR = 60L * 60 * 1000
private const val CAPACITY = 5000.0
private const val RUNS = 200
private const val SEED = 20261223L
private val START = LocalDate.of(2026, 11, 2)

class TipFollowUpTest {
    private val kinds = listOf(TipKind.REFRESH_RATE, TipKind.ALWAYS_ON_DISPLAY)

    private fun day(i: Int, share: Double, mahPerHour: Double, lengthMs: Long = 24 * HOUR) = UseDay(
        START.plusDays(i.toLong()), lengthMs, (share * lengthMs).toLong(), ((1 - share) * lengthMs).toLong(), null,
        Math.round(mahPerHour * lengthMs / HOUR), null,
    )

    /**
     * Days with a screen share of 5 to 25 % (times [use]), 30 mAh per hour idle and 500 with the screen on,
     * daily noise of 10 % of the drain; [saving] is the part of the drain that is gone.
     */
    private fun simulate(random: Random, from: Int, count: Int, saving: Double = 0.0, use: Double = 1.0) =
        List(count) {
            val share = (0.05 + 0.2 * random.nextDouble()) * use
            val drain = (30 + 470 * share) * (1 - saving)
            day(from + it, share, drain * (1 + 0.1 * random.nextGaussian()))
        }

    private fun results(kind: TipKind, saving: Double = 0.0, use: Double = 1.0): List<TipResult> {
        val random = Random(SEED)
        return List(RUNS) {
            val before = simulate(random, 0, 14 + random.nextInt(15))
            val after = simulate(random, 100, 28, saving, use)
            TipFollowUp.judge(kind, before, after, CAPACITY)
        }
    }

    private fun share(results: List<TipResult>, match: (TipResult) -> Boolean) =
        results.count(match).toDouble() / results.size

    private fun wrong(results: List<TipResult>) = share(results) { it is TipResult.Less || it is TipResult.More }

    @Test
    fun noEffectRarelyLooksLikeOne() {
        kinds.forEach { assertTrue(it.name, wrong(results(it)) <= 0.08) }
    }

    @Test
    fun aSavingOf15PercentIsSeen() {
        kinds.forEach { kind ->
            val seen = share(results(kind, saving = 0.15)) { it is TipResult.Less }
            assertTrue("${kind.name} $seen", seen >= 0.8)
        }
    }

    @Test
    fun moreScreenTimeAloneIsNoEffect() {
        kinds.forEach { kind ->
            val found = wrong(results(kind, use = 2.0))
            assertTrue("${kind.name} $found", found <= 0.08)
        }
    }

    /** Before: 20 days, after: [after] days; the drain per hour is [factor] times as high after the change. */
    private fun judge(
        factor: Double, after: Int = 28, noise: Double = 0.01, capacity: Double? = CAPACITY,
        kind: TipKind = TipKind.REFRESH_RATE,
    ): TipResult {
        fun days(from: Int, count: Int, scale: Double) = List(count) {
            val share = 0.05 + 0.01 * (it % 20)
            day(from + it, share, (30 + 470 * share) * scale * (1 + if (it % 2 == 0) noise else -noise))
        }
        return TipFollowUp.judge(kind, days(0, 20, 1.0), days(100, after, factor), capacity)
    }

    @Test
    fun savingAndRiseNameAnInterval() {
        val less = judge(0.8) as TipResult.Less
        // The drain is (30 + 470 s) * 24 mAh a day; at s about 0.17 that is 53 % of 5000 mAh, a fifth of it about 10.
        assertTrue(less.toString(), less.lowPercent in 6.0..less.highPercent && less.highPercent < 14.0)
        assertEquals(28, less.days)
        assertEquals(false, less.provisional)
        val more = judge(1.2) as TipResult.More
        assertTrue(more.toString(), more.lowPercent in 6.0..more.highPercent && more.highPercent < 14.0)
    }

    @Test
    fun noDifferenceNeedsANarrowInterval() {
        assertEquals(TipResult.NoDifference(28), judge(1.0))
        val undecided = judge(1.0, noise = 0.2) as TipResult.Undecided
        assertTrue(undecided.toString(), undecided.atMostPercent!! > 1.0)
        // 5 % less drain at 20 % noise: too little to tell, but the bound lies above it (2.6 % of the battery).
        assertTrue((judge(0.95, noise = 0.2) as TipResult.Undecided).atMostPercent!! > 2.6)
        // Zero lies inside, but a saving above 1 % is still possible.
        val open = judge(0.9885, noise = 0.022) as TipResult.Undecided
        assertTrue(open.toString(), open.atMostPercent!! > 1.0)
    }

    @Test
    fun daysBeforeAndAfter() {
        val days = List(40) { day(it, 0.05 + 0.005 * it, 100.0 + it % 3) }
        fun judge(before: List<UseDay>, after: List<UseDay>) =
            TipFollowUp.judge(TipKind.DARK_THEME, before, after, CAPACITY)
        assertEquals(TipResult.NotEnoughBefore(13, 14), judge(days.take(13), days))
        assertEquals(TipResult.Measuring(6, 7), judge(days.take(14), days.take(6)))
        assertEquals(7, (judge(days.take(14), days.take(7)) as TipResult.Judged).days)
        assertTrue((judge(days, days.take(27)) as TipResult.Judged).provisional)
        assertEquals(28, (judge(days, days) as TipResult.Judged).days)
        val unusable = listOf(
            day(50, 0.1, 100.0, lengthMs = 4 * HOUR - 1), day(51, 0.1, 100.0).copy(dischargeMah = null),
            day(52, 0.1, 100.0).copy(screenOnMs = null), day(53, 0.1, 100.0).copy(screenOffMs = null),
        )
        assertEquals(TipResult.NotEnoughBefore(13, 14), judge(days.take(13) + unusable, days))
        assertEquals(TipResult.Measuring(6, 7), judge(days, days.take(6) + unusable))
    }

    @Test
    fun theLast28DaysBeforeAndTheFirst28AfterCount() {
        val random = Random(SEED)
        val before = simulate(random, 0, 28)
        val after = simulate(random, 100, 28)
        val far = simulate(random, -50, 20, saving = -3.0)
        val late = simulate(random, 200, 20, saving = 0.9)
        assertEquals(
            TipFollowUp.judge(TipKind.BRIGHTNESS, before, after, CAPACITY),
            TipFollowUp.judge(TipKind.BRIGHTNESS, far + before, after + late, CAPACITY),
        )
    }

    @Test
    fun nothingToFitIsUndecided() {
        val undecided = TipResult.Undecided(28)
        val same = List(28) { day(it, 0.1, 100.0 + it % 3) }
        val flat = List(28) { day(it, 0.05 + 0.005 * it, 100.0) }
        val dark = List(28) { day(it, 0.0, 100.0 + it % 3) }
        TipKind.entries.filter { it.measurable }.forEach { kind ->
            assertEquals(undecided, TipFollowUp.judge(kind, same, same, CAPACITY))
            assertEquals(undecided, TipFollowUp.judge(kind, flat, flat, CAPACITY))
        }
        // No screen time after the change: a screen setting cannot have acted.
        val used = List(28) { day(it, 0.05 + 0.005 * it, 100.0 + it % 3) }
        assertEquals(undecided, TipFollowUp.judge(TipKind.DARK_THEME, used, dark, CAPACITY))
        listOf(null, 0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY).forEach {
            assertEquals(undecided, judge(0.8, capacity = it))
        }
    }

    @Test
    fun theTimeoutCannotBeMeasured() {
        val days = List(28) { day(it, 0.05 + 0.005 * it, 100.0 + it % 3) }
        assertEquals(TipResult.NotMeasurable, TipFollowUp.judge(TipKind.SCREEN_TIMEOUT, days, days, CAPACITY))
    }

    @Test
    fun studentTQuantiles() {
        // Two-sided 95 %, from the usual tables.
        mapOf(10 to 2.228, 18 to 2.101, 25 to 2.060, 30 to 2.042, 53 to 2.006, 1_000_000 to 1.960).forEach { (n, t) ->
            assertEquals(t, TipFollowUp.studentT95(n), 0.001)
        }
    }
}

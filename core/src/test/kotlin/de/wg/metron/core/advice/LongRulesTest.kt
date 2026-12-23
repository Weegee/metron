// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.Level
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HOUR = 60L * 60 * 1000
private const val MB = 1e6
private const val APP = "org.example.app"
private const val OTHER = "org.example.other"
private val MONDAY = LocalDate.of(2026, 11, 2)

/** The rules over single days of the last four weeks, and the jump of background values. */
class LongRulesTest {
    private fun days(count: Int, base: Double? = 1000.0) =
        List(count) { DayFacts(MONDAY.plusDays(it.toLong()), 24 * HOUR, base, null, null, null, null, null) }

    private fun row(
        i: Int, vararg values: Pair<Metric, Double>, screenMs: Long = 0, longest: Long? = null,
    ) = AppDay(MONDAY.plusDays(i.toLong()), mapOf(*values), screenMs, longest)

    private fun rules(count: Int, own: List<AppDay>, level: Level = Level.DEEP, key: String = APP) =
        AdviceRules.long(emptyList(), emptyList(), Recent(level, days(count), mapOf(key to own)))

    private fun often(count: Int, own: List<AppDay>, level: Level = Level.DEEP) =
        rules(count, own, level).filter { it.rule == Rule.OFTEN_OVER }

    // 3 h of wakelocks in 24 hours; the limit is 2 h.
    private fun awake(over: Int) = List(over) { row(it, Metric.WAKELOCK to 3.0 * HOUR) }

    @Test
    fun aLimitCrossedOnHalfOfTheDaysIsNamed() {
        val advice = often(14, awake(9)).single()
        assertEquals(FindingKind.LONG_WAKELOCKS, advice.finding)
        assertEquals(9 to 14, advice.overDays to advice.basis)
        assertEquals(AdviceKind.STOP, advice.kind)
        assertEquals(Span.LONG, advice.span)
        assertNull(advice.normal)
        assertEquals(0.125 * HOUR, advice.rate, 0.001)
        assertEquals(27.0 * HOUR, advice.value, 0.001)
        assertTrue(often(14, awake(7)).isNotEmpty())
        assertTrue(often(14, awake(6)).isEmpty())
    }

    @Test
    fun atLeastFiveDaysAndSevenValidOnes() {
        assertTrue(often(7, awake(4)).isEmpty())
        assertEquals(5, often(7, awake(5)).single().overDays)
        assertTrue(often(6, awake(6)).isEmpty())
    }

    @Test
    fun theLimitsAreThoseOfTheFindingsScaledToTheDay() {
        val cpu = List(7) { row(it, Metric.CPU to 3.0 * HOUR, screenMs = HOUR) }
        assertEquals(FindingKind.BACKGROUND_CPU, often(7, cpu).single().finding)
        // Not more than twice the time on screen.
        assertTrue(often(7, List(7) { row(it, Metric.CPU to 3.0 * HOUR, screenMs = 2 * HOUR) }).isEmpty())
        // 2 h of processor time are less than a tenth of 24 hours.
        assertTrue(often(7, List(7) { row(it, Metric.CPU to 2.0 * HOUR) }).isEmpty())
    }

    @Test
    fun oneActionOfAnAppOnceWithTheKindOfMostDays() {
        // Awake in one go on 7 days, in total on 5 of them: both ask to stop the app. The service asks something else.
        val own = List(7) {
            row(
                it, Metric.WAKELOCK to if (it < 5) 3.0 * HOUR else 1.5 * HOUR, Metric.SERVICE to 3.0 * HOUR,
                longest = 90 * HOUR / 60,
            )
        }
        val advice = often(7, own)
        assertEquals(
            listOf(FindingKind.STUCK_WAKELOCK, FindingKind.LONG_FOREGROUND_SERVICE),
            advice.map { it.finding },
        )
        assertEquals(listOf(AdviceKind.STOP, AdviceKind.END_SERVICE), advice.map { it.kind })
    }

    @Test
    fun withoutDeepAccessOnlyServiceAndData() {
        val own = List(7) { row(it, Metric.WAKELOCK to 3.0 * HOUR, Metric.BACKGROUND_DATA to 300 * MB) }
        assertEquals(listOf(FindingKind.BACKGROUND_DATA), often(7, own, Level.USAGE).map { it.finding })
        assertTrue(often(7, own, Level.BASIC).isEmpty())
    }

    private fun unused(count: Int, own: List<AppDay>) = rules(count, own).filter { it.rule == Rule.UNUSED }

    @Test
    fun anAppNobodyOpenedIsNamedFromOnePercent() {
        val advice = unused(20, List(20) { row(it, Metric.POWER to 10.0) }).single()
        assertEquals(Metric.POWER_SHARE, advice.metric)
        assertEquals(0.01, advice.value, 1e-9)
        assertEquals(AdviceKind.UNINSTALL, advice.kind)
        assertEquals(FixPage.APP_INFO, advice.page)
        assertNull(advice.setting)
        assertNull(advice.laterSetting)
        assertTrue(advice.measurable)
        assertTrue(unused(19, List(19) { row(it, Metric.POWER to 10.0) }).isEmpty())
        assertTrue(unused(20, List(20) { row(it, Metric.POWER to 9.0) }).isEmpty())
        assertTrue(unused(20, List(20) { row(it, Metric.POWER to 10.0, screenMs = if (it == 3) 1L else 0L) }).isEmpty())
    }

    @Test
    fun orFromDataOrProcessorTimeOfAWeek() {
        // 28 days are four weeks: 400 MB are 100 MB a week.
        fun data(mb: Double) = unused(28, listOf(row(0, Metric.BACKGROUND_DATA to mb * MB)))
        assertEquals(Metric.BACKGROUND_DATA, data(400.0).single().metric)
        assertTrue(data(399.0).isEmpty())
        // All of it on one day: the middle day shows nothing that could get smaller.
        assertFalse(data(400.0).single().measurable)

        val cpu = unused(28, List(28) { row(it, Metric.CPU to 0.2 * HOUR) }).single()
        assertEquals(Metric.CPU, cpu.metric)
        assertEquals(AdviceKind.UNINSTALL, cpu.kind)
        assertNull(cpu.laterSetting)
        assertTrue(unused(28, List(28) { row(it, Metric.CPU to HOUR / 7.5) }).isEmpty())
        assertEquals(Metric.WAKELOCK, unused(28, List(28) { row(it, Metric.WAKELOCK to 0.3 * HOUR) }).single().metric)
    }

    private fun unrestricted(count: Int, own: List<AppDay>) = rules(count, own).filter { it.rule == Rule.UNRESTRICTED }

    @Test
    fun anAppThatWorksUnseenIsACandidateForOptimised() {
        fun own(power: Double, screenMs: Long) =
            List(7) { row(it, Metric.POWER to power, Metric.SERVICE to 1.0 * HOUR, screenMs = screenMs) }
        val advice = unrestricted(7, own(10.0, HOUR / 4)).single()
        assertEquals(AdviceKind.OPTIMISE, advice.kind)
        assertEquals(FixPage.APP_BATTERY, advice.page)
        // Metron does not end an exemption itself.
        assertNull(advice.setting)
        assertNull(advice.laterSetting)
        assertEquals(0.01, advice.value, 1e-9)
        assertTrue(unrestricted(7, own(9.0, HOUR / 4)).isEmpty())
        assertTrue(unrestricted(7, own(10.0, HOUR / 2)).isEmpty())
        assertTrue(unrestricted(6, own(10.0, 0)).isEmpty())
    }

    private fun week(metric: Metric, value: Double, screenMs: Long = 0, power: Double = 100.0, key: String = APP) = Week(
        100 * HOUR, 7, 1000.0, mapOf(key to AppWeek(screenMs, mapOf(metric to value, Metric.POWER to power))),
    )

    private fun busy(metric: Metric, now: Double, before: Double, screenNow: Long = 0, screenBefore: Long = 0) =
        AdviceRules.week(listOf(week(metric, now, screenNow)) + List(3) { week(metric, before, screenBefore) })

    @Test
    fun aJumpInTheBackgroundWithoutMorePowerIsNamed() {
        val advice = busy(Metric.WAKEUPS, 1000.0, 400.0).single()
        assertEquals(Rule.MORE_BACKGROUND to Metric.WAKEUPS, advice.rule to advice.cause)
        assertEquals(Span.WEEK, advice.span)
        assertEquals(AdviceKind.RESTRICT, advice.kind)
        assertEquals(400.0, advice.normal!!, 0.001)
        // Extra below the amount worth naming, and less than twice as much.
        assertTrue(busy(Metric.WAKEUPS, 899.0, 400.0).isEmpty())
        assertTrue(busy(Metric.WAKEUPS, 1999.0, 1000.0).isEmpty())
    }

    @Test
    fun screenTimeExplainsOnlyProcessorAndLocation() {
        for (metric in listOf(Metric.CPU, Metric.GPS)) {
            assertEquals(1, busy(metric, 4.0 * HOUR, 1.0 * HOUR).size)
            assertTrue(busy(metric, 4.0 * HOUR, 1.0 * HOUR, 8 * HOUR, 2 * HOUR).isEmpty())
        }
        assertEquals(1, busy(Metric.JOBS, 20_000.0, 5000.0, 8 * HOUR, 2 * HOUR).size)
    }

    @Test
    fun theMetricWithTheLargestRatioAndNotBesideMorePower() {
        fun both(cpu: Double, jobs: Double, power: Double) = Week(
            100 * HOUR, 7, 1000.0,
            mapOf(APP to AppWeek(0, mapOf(Metric.CPU to cpu, Metric.JOBS to jobs, Metric.POWER to power))),
        )
        val before = List(3) { both(1.0 * HOUR, 5000.0, 100.0) }
        assertEquals(Metric.JOBS, AdviceRules.week(listOf(both(3.0 * HOUR, 20_000.0, 100.0)) + before).single().cause)
        assertEquals(Rule.MORE_POWER, AdviceRules.week(listOf(both(3.0 * HOUR, 20_000.0, 300.0)) + before).single().rule)
    }

    private fun advice(span: Span, rule: Rule, cause: Metric, subject: String = APP) =
        Advice(span, rule, subject, cause, 1.0, null, 1.0, null, cause)

    @Test
    fun eachActionOfAnAppOnceFromTheShortestSpan() {
        val all = listOf(
            advice(Span.LONG, Rule.OFTEN_OVER, Metric.CPU), advice(Span.TODAY, Rule.FINDING, Metric.WAKELOCK),
            advice(Span.WEEK, Rule.MORE_DATA, Metric.BACKGROUND_DATA), advice(Span.LONG, Rule.OFTEN_OVER, Metric.SERVICE),
        )
        assertEquals(all.drop(1), AdviceRules.distinct(all))
    }

    @Test
    fun notUsedWinsOverAlwaysInTheBackground() {
        val always = advice(Span.LONG, Rule.ALWAYS_BACKGROUND, Metric.POWER_SHARE)
        val other = advice(Span.LONG, Rule.ALWAYS_BACKGROUND, Metric.POWER_SHARE, OTHER)
        val unused = advice(Span.LONG, Rule.UNUSED, Metric.POWER_SHARE)
        assertEquals(listOf(unused, other), AdviceRules.distinct(listOf(unused, always, other)))
        assertEquals(listOf(always, other), AdviceRules.distinct(listOf(always, other)))
    }
}

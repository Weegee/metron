// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

import de.wg.metron.core.analysis.AppReport
import de.wg.metron.core.analysis.Finding
import de.wg.metron.core.analysis.FindingKind
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HOUR = 60L * 60 * 1000
private const val APP = "org.example.app"
private const val OTHER = "org.example.other"
private val MONDAY = LocalDate.of(2026, 11, 2)

class AdviceRulesTest {
    private fun day(
        i: Int, lengthMs: Long = 10 * HOUR, radio: Long? = null, screenOff: Long? = null, weak: Long? = null,
        total: Long? = 10 * HOUR, cell: Double? = 100.0, base: Double? = 1000.0,
    ) = DayFacts(MONDAY.plusDays(i.toLong()), lengthMs, base, cell, radio, screenOff, weak, weak?.let { total })

    private fun app(cpuMs: Long) = AppReport(
        APP, listOf(APP), null, null, 0, null, 0, cpuMs, 0, 0, 0, 0, 0, 0, 0, 0, 0,
    )

    private fun finding(kind: FindingKind = FindingKind.BACKGROUND_CPU, subject: String = APP, value: Double = 1.0) =
        Finding(kind, subject, value, 1.0, 10 * HOUR, 0)

    private fun cpuDays(rates: List<Long>) =
        rates.mapIndexed { i, rate -> AppDay(MONDAY.plusDays(i.toLong()), mapOf(Metric.CPU to rate * 10.0)) }

    private fun todayFor(days: Int, own: List<AppDay>) =
        AdviceRules.today(listOf(finding()), listOf(app(HOUR)), 10 * HOUR, { own }, List(days) { day(it) }).single()

    @Test
    fun medianOfAnEvenCountLiesBetween() {
        assertEquals(2.5, AdviceRules.median(listOf(4.0, 1.0, 3.0, 2.0)), 0.0)
        assertEquals(2.0, AdviceRules.median(listOf(3.0, 1.0, 2.0)), 0.0)
    }

    @Test
    fun todayComparesWithTheMedianOfValidDays() {
        val rates = List(9) { 100L } + 1_000_000L
        val advice = todayFor(10, cpuDays(rates))
        assertEquals(HOUR.toDouble(), advice.value, 0.0)
        assertEquals(1000.0, advice.normal!!, 0.001)
        assertEquals(100.0, advice.normalRate!!, 0.001)
        assertEquals(10, advice.basis)
        assertEquals(Metric.CPU, advice.cause)
    }

    @Test
    fun todayNeedsSevenValidDaysAndCountsADayWithoutRowAsNothing() {
        assertNull(todayFor(6, cpuDays(List(6) { 100L })).normal)
        assertEquals(0.0, todayFor(7, emptyList()).normal!!, 0.0)
        val short = List(7) { day(it, lengthMs = 4 * HOUR - 1) }
        assertNull(AdviceRules.today(listOf(finding()), listOf(app(1)), HOUR, { emptyList() }, short).single().normal)
    }

    @Test
    fun theRadioIsAShareOfTheTimeWithTheScreenOff() {
        val days = List(7) { day(it, radio = HOUR, screenOff = 10 * HOUR) }
        val modem = finding(FindingKind.MODEM_ACTIVE, "system", 0.6)
        val advice = AdviceRules.today(listOf(modem), emptyList(), HOUR, { emptyList() }, days).single()
        assertEquals(0.6, advice.value, 0.0)
        assertEquals(0.1, advice.normal!!, 0.0001)
    }

    private fun week(power: Double, screenMs: Long = 0, data: Double = 0.0, other: Double = 10.0, days: Int = 7) = Week(
        100 * HOUR, days, 1000.0,
        mapOf(
            APP to AppWeek(screenMs, mapOf(Metric.POWER to power, Metric.BACKGROUND_DATA to data)),
            OTHER to AppWeek(0, mapOf(Metric.POWER to other)),
        ),
    )

    private fun usual(power: Double = 100.0, data: Double = 0.0) = List(3) { week(power, data = data) }

    @Test
    fun moreThanDoubleTheNormalIsNamed() {
        val advice = AdviceRules.week(listOf(week(250.0)) + usual()).single()
        assertEquals(Rule.MORE_POWER, advice.rule)
        assertEquals(APP, advice.subject)
        assertEquals(250.0, advice.value, 0.001)
        assertEquals(100.0, advice.normal!!, 0.001)
        assertEquals(3, advice.basis)
    }

    @Test
    fun justBelowEachLimitNothingIsNamed() {
        assertTrue(AdviceRules.week(listOf(week(199.0)) + usual()).isEmpty())
        // Twice as much, but only 49 mAh more of 1000.
        assertTrue(AdviceRules.week(listOf(week(98.0)) + usual(49.0)).isEmpty())
        // Not more than in one week before.
        assertTrue(AdviceRules.week(listOf(week(250.0), week(100.0), week(100.0), week(250.0))).isEmpty())
        assertTrue(AdviceRules.week(listOf(week(250.0), week(100.0), week(100.0))).isEmpty())
        assertTrue(AdviceRules.week(listOf(week(250.0, days = 4)) + usual()).isEmpty())
        assertTrue(AdviceRules.week(listOf(week(250.0), null) + usual().drop(1)).isEmpty())
    }

    @Test
    fun aWeekThatStandsOutDoesNotMoveTheNormal() {
        val weeks = listOf(week(250.0), week(100.0), week(100.0), week(100.0), week(240.0))
        assertEquals(100.0, AdviceRules.week(weeks).single().normal!!, 0.001)
    }

    @Test
    fun moreScreenTimeExplainsMoreUse() {
        val earlier = List(3) { week(100.0, screenMs = 10 * HOUR) }
        assertTrue(AdviceRules.week(listOf(week(250.0, screenMs = 25 * HOUR)) + earlier).isEmpty())
        assertEquals(1, AdviceRules.week(listOf(week(250.0, screenMs = 10 * HOUR)) + earlier).size)
    }

    @Test
    fun withoutAnyUseBeforeThereIsNoNormal() {
        assertTrue(AdviceRules.week(listOf(week(250.0)) + usual(0.0)).isEmpty())
    }

    @Test
    fun moreBackgroundData() {
        val advice = AdviceRules.week(listOf(week(100.0, data = 500e6)) + usual(data = 100e6)).single()
        assertEquals(Rule.MORE_DATA, advice.rule)
        assertEquals(Metric.BACKGROUND_DATA, advice.cause)
        assertTrue(AdviceRules.week(listOf(week(100.0, data = 440e6)) + usual(data = 100e6)).isEmpty())
    }

    @Test
    fun theAndroidSystemAsAWholeIsNotNamed() {
        fun system(power: Double, data: Double) =
            Week(100 * HOUR, 7, 1000.0, mapOf("android" to AppWeek(0, mapOf(Metric.POWER to power, Metric.BACKGROUND_DATA to data))))
        val usual = List(3) { system(100.0, 100e6) }
        assertTrue(AdviceRules.week(listOf(system(250.0, 100e6)) + usual).isEmpty())
        assertTrue(AdviceRules.week(listOf(system(100.0, 500e6)) + usual).isEmpty())
    }

    private fun quiet(power: Double = 60.0, screenMs: Long = 0, cpu: Double = 1e6) = Week(
        100 * HOUR, 7, 1000.0,
        mapOf(
            APP to AppWeek(screenMs, mapOf(Metric.POWER to power, Metric.CPU to cpu)),
            OTHER to AppWeek(100 * HOUR, mapOf(Metric.POWER to 10.0)),
        ),
    )

    @Test
    fun anAppThatAlwaysRunsUnused() {
        val advice = AdviceRules.long(emptyList(), List(4) { quiet() }).single()
        assertEquals(Rule.ALWAYS_BACKGROUND, advice.rule)
        assertEquals(0.06, advice.value, 0.0001)
        assertEquals(0.01, advice.normal!!, 0.0001)
    }

    @Test
    fun alwaysRunningNeedsEveryWeekAndNoUse() {
        assertTrue(AdviceRules.long(emptyList(), List(4) { quiet(49.0) }).isEmpty())
        assertTrue(AdviceRules.long(emptyList(), List(3) { quiet() }).isEmpty())
        assertTrue(AdviceRules.long(emptyList(), List(3) { quiet(80.0) } + quiet(29.0)).isEmpty())
        assertTrue(AdviceRules.long(emptyList(), List(4) { quiet(screenMs = 2 * HOUR) }).isEmpty())
        assertTrue(AdviceRules.long(emptyList(), List(4) { quiet(cpu = 0.0) }).isEmpty())
    }

    /** MONDAY starts the week: days 5 and 6 of each are the weekend. */
    private fun signal(count: Int, weekend: Long, workday: Long) =
        List(count) { day(it, weak = if (it % 7 >= 5) weekend else workday) }

    @Test
    fun weakReceptionOnWorkdays() {
        val advice = AdviceRules.long(signal(28, weekend = HOUR, workday = 4 * HOUR), emptyList()).single()
        assertEquals(Rule.WEAK_SIGNAL, advice.rule)
        assertEquals(true, advice.workdays)
        assertEquals(0.4, advice.value, 0.0001)
        assertEquals(0.1, advice.normal!!, 0.0001)
        assertEquals(0.1, advice.cellShare!!, 0.0001)
    }

    @Test
    fun weakReceptionOnAllDays() {
        val advice = AdviceRules.long(signal(28, weekend = 3 * HOUR, workday = 3 * HOUR), emptyList()).single()
        assertNull(advice.workdays)
        assertNotNull(advice.normal)
        assertNull(advice.cellShareOther)
    }

    @Test
    fun noReceptionAdviceWithoutDataOrSim() {
        assertTrue(AdviceRules.long(signal(19, 4 * HOUR, 4 * HOUR), emptyList()).isEmpty())
        assertTrue(AdviceRules.long(signal(28, 2 * HOUR, 2 * HOUR), emptyList()).isEmpty())
        // Without a SIM every moment counts as no signal.
        assertTrue(AdviceRules.long(signal(28, 10 * HOUR, 10 * HOUR), emptyList()).isEmpty())
    }

    @Test
    fun atMostThreeOfAWeekAndOfFourWeeksEach() {
        fun advice(span: Span, subject: String) =
            Advice(span, Rule.MORE_POWER, subject, Metric.POWER, 1.0, 0.5, 1.0, 0.5, Metric.POWER)
        val all = Span.entries.flatMap { span -> List(5) { advice(span, "$span$it") } }
        assertEquals(
            List(5) { "TODAY$it" } + List(3) { "WEEK$it" } + List(3) { "LONG$it" },
            AdviceRules.top(all).map { it.subject },
        )
    }

    @Test
    fun aSubjectIsNamedForItsShortestSpanOnly() {
        fun advice(span: Span, subject: String) =
            Advice(span, Rule.FINDING, subject, Metric.CPU, 1.0, 1.0, 1.0, 1.0, Metric.CPU)
        val all = listOf(advice(Span.WEEK, APP), advice(Span.TODAY, APP), advice(Span.LONG, "system"), advice(Span.WEEK, OTHER))
        assertEquals(all.drop(1), AdviceRules.distinct(all))
    }

    @Test
    fun daysStillMissingForFourWeeks() {
        assertEquals(28, AdviceRules.missingDays(emptyList(), MONDAY))
        assertEquals(18, AdviceRules.missingDays(listOf(day(0)), MONDAY.plusDays(10)))
        assertEquals(0, AdviceRules.missingDays(listOf(day(0)), MONDAY.plusDays(40)))
    }

    @Test
    fun aFollowUpJudgesAfterSevenDays() {
        assertEquals(FollowResult.Measuring(10.0, 6, 7), FollowUp.judge(10.0, List(6) { 1.0 }))
        assertEquals(FollowResult.Less(10.0, 7.0, 7), FollowUp.judge(10.0, List(6) { 7.0 } + 100.0))
        assertEquals(FollowResult.Same(10.0, 7.1, 7), FollowUp.judge(10.0, List(7) { 7.1 }))
        assertEquals(FollowResult.Less(10.0, 1.0, 28), FollowUp.judge(10.0, List(28) { 1.0 }))
    }
}

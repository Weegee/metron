// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.core.advice.FollowResult
import de.wg.metron.core.advice.FollowUp
import de.wg.metron.core.advice.Rule
import de.wg.metron.core.advice.Span
import de.wg.metron.store.DayRows.HOUR
import de.wg.metron.store.DayRows.TODAY
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.DayOfWeek

/** Invented daily values: what the rules read from them. */
@RunWith(RobolectricTestRunner::class)
class AdviceSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val source = AdviceSource(db.days())
    private val today = TODAY.toEpochDay()

    @After
    fun close() = db.close()

    private fun keep(ago: Int, powerMah: Double, cpuMs: Long = 0, powerSource: String = "CHECKIN") = runBlocking {
        val day = today - ago
        db.days().keep(
            DayEntity(day, "DEEP", powerSource, 24 * HOUR, 80, null, null, null, null, null, null, null, 2000.0, null, null, null),
            listOf(AppDayEntity(day, "org.example.app", powerMah, 0, 0, cpuMs, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
        )
    }

    @Test
    fun nothingWithoutADay() = runBlocking { assertNull(source.longer(TODAY)) }

    @Test
    fun aWeekOfThreeTimesTheUseIsNamed() {
        for (ago in 1..63) keep(ago, if (ago <= 7) 300.0 else 100.0)
        val longer = runBlocking { source.longer(TODAY)!! }
        val advice = longer.advice.single()
        assertEquals(listOf(Span.WEEK, Rule.MORE_POWER, "org.example.app"), listOf(advice.span, advice.rule, advice.subject))
        assertEquals(2100.0, advice.value, 0.001)
        assertEquals(700.0, advice.normal!!, 0.001)
        assertEquals(8, advice.basis)
        assertEquals("DEEP" to "CHECKIN", longer.accessLevel to longer.powerSource)
        assertEquals(0, longer.missingDays)
    }

    @Test
    fun daysOfAnotherSourceDoNotCount() {
        for (ago in 1..63) keep(ago, if (ago <= 7) 300.0 else 100.0, powerSource = if (ago <= 7) "CHECKIN" else "USAGE")
        val longer = runBlocking { source.longer(TODAY)!! }
        assertEquals(emptyList<Any>(), longer.advice)
        assertEquals(7, longer.days.size)
    }

    @Test
    fun theDaysAfterAnActionLeaveOutItsOwnDay() {
        for (ago in 1..10) keep(ago, 100.0, cpuMs = ago * 24L)
        val reaction = ReactionEntity(
            kind = "FOLLOWED", span = "TODAY", rule = "FINDING", finding = "BACKGROUND_CPU", metric = "CPU",
            subject = "org.example.app", atMs = 0, epochDay = today - 4, measured = 100.0, normal = null,
        )
        assertEquals(listOf(3.0, 2.0, 1.0), runBlocking { source.after(reaction, TODAY) })
        assertEquals(10, runBlocking { source.own("org.example.app", TODAY) }.size)
    }

    private fun followed(metric: String, epochDay: Long) = ReactionEntity(
        kind = "FOLLOWED", span = "WEEK", rule = "MORE_POWER", finding = null, metric = metric,
        subject = "org.example.app", atMs = 0, epochDay = epochDay, measured = 10.0, normal = null,
    )

    @Test
    fun missingDaysOnlyDelayTheResult() {
        // Every fourth day only: seven of them take 28 days, and the last one lies outside of four weeks.
        for (ago in 1..41 step 4) keep(ago, 100.0, cpuMs = 24)
        assertEquals(10, runBlocking { source.after(followed("CPU", today - 40), TODAY) }.size)
    }

    @Test
    fun atMostTheFirst28DaysCount() {
        for (ago in 1..60) keep(ago, 100.0, cpuMs = if (ago > 32) 24 else 48)
        assertEquals(List(28) { 1.0 }, runBlocking { source.after(followed("CPU", today - 61), TODAY) })
    }

    @Test
    fun chargeOfAnotherSourceIsNotComparedAfterAnAction() {
        for (ago in 1..20) keep(ago, if (ago in 4..6) 2400.0 else 240.0, cpuMs = 24, powerSource = if (ago in 4..6) "USAGE" else "CHECKIN")
        assertEquals(List(7) { 10.0 }, runBlocking { source.after(followed("POWER", today - 11), TODAY) })
        assertEquals(10, runBlocking { source.after(followed("CPU", today - 11), TODAY) }.size)
    }

    @Test
    fun aDayWithoutSignalDoesNotTurnAWeekendIntoImprovement() = runBlocking {
        val acted = TODAY.minusDays(14)
        var day = acted.minusDays(63)
        var n = 0
        // Reception is weak on weekends before and after the action; one day shortly before it has too little signal.
        while (day.isBefore(TODAY)) {
            val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
            val share = if (weekend) 0.50 + 0.003 * (n % 37) else 0.04 + 0.0005 * (n % 41)
            val total = if (day == acted.minusDays(3)) HOUR else 10 * HOUR
            db.days().keep(
                DayEntity(
                    day.toEpochDay(), "DEEP", "CHECKIN", 20 * HOUR, 60, null, null, null, null,
                    0L, (share * total).toLong(), total, 2000.0, null, 200.0, null,
                ),
                emptyList(),
            )
            day = day.plusDays(1)
            n++
        }
        val advice = source.longer(acted)!!.advice.single { it.rule == Rule.WEAK_SIGNAL }
        val reaction = ReactionEntity(
            kind = "FOLLOWED", span = "LONG", rule = "WEAK_SIGNAL", finding = null, metric = "WEAK_SIGNAL",
            subject = "system", atMs = 0, epochDay = acted.toEpochDay(), measured = advice.rate,
            normal = advice.normalRate,
        )
        val result = FollowUp.judge(advice.rate, source.after(reaction, TODAY))
        assertTrue(result.toString(), result is FollowResult.Measuring)
    }
}

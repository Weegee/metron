// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.core.advice.Rule
import de.wg.metron.core.advice.Span
import de.wg.metron.store.DayRows.HOUR
import de.wg.metron.store.DayRows.TODAY
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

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
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DayDaoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val dao = db.days()

    @After
    fun close() = db.close()

    private fun day(epochDay: Long, level: String = "DEEP", source: String? = "USAGE") = DayEntity(
        epochDay, level, source, 1_000, 10, null, null, null, null, null, null, null, null, null, null, null,
    )

    private fun app(epochDay: Long, wakelockMs: Long = 100) = AppDayEntity(
        epochDay, "org.example.app", 2.0, 10, 0, 50, wakelockMs, wakelockMs, 1, 1, 0, 0, 5, 6, 7,
    )

    @Test
    fun keepingADayAgainReplacesIt() = runTest {
        dao.keep(day(1), listOf(app(1)))
        dao.keep(day(1).copy(levelDrop = 20), listOf(app(1)))
        assertEquals(20, dao.days(0, 10).single().levelDrop)
        assertEquals(1, dao.appDays("org.example.app", 0, 10).size)
        val size = dao.size()
        assertEquals(1, size.days)
        assertEquals(1, size.appRows)
        assertEquals(15L, size.keyChars)
        assertEquals(1L, size.firstDay)
    }

    @Test
    fun deletingADayTakesItsApps() = runTest {
        for (d in 1L..3L) dao.keep(day(d), listOf(app(d)))
        assertEquals(2, dao.deleteBefore(3))
        assertEquals(listOf(3L), dao.appDays("org.example.app", 0, 10).map { it.epochDay })
        assertEquals(1, dao.deleteFrom(3))
        assertTrue(dao.appDays("org.example.app", 0, 10).isEmpty())
    }

    @Test
    fun weeksOfOneLevelAreSummed() = runTest {
        for (d in 1L..14L) dao.keep(day(d), listOf(app(d, wakelockMs = d)))
        dao.keep(day(15, level = "USAGE", source = null), listOf(app(15)))
        dao.keep(day(16, source = "CHECKIN"), listOf(app(16)))
        val weeks = dao.appWeeks(1, 14, "DEEP", "USAGE", 0).associateBy { it.week }
        assertEquals(setOf(0, 1), weeks.keys)
        assertEquals(14.0, weeks.getValue(0).powerMah!!, 0.0001)
        assertEquals(70L, weeks.getValue(0).onScreenMs)
        assertEquals(14L, weeks.getValue(0).longestWakelockMs)
        assertEquals(7L, weeks.getValue(1).longestWakelockMs)
        assertEquals(1, dao.appWeeks(15, 15, "USAGE", null, 0).size)
        assertTrue(dao.appWeeks(1, 14, "DEEP", "USAGE", 1_001).isEmpty())
    }

    @Test
    fun anEndedReactionNoLongerCounts() = runTest {
        val id = dao.react(ReactionEntity(0, "HIDDEN", "DAY", "FINDING", "WAKELOCK", "SHARE", "org.example.app", 1, 1, 0.5, null))
        assertEquals(id, dao.observeReactions().first().single().id)
        dao.endReaction(id, 2)
        assertTrue(dao.observeReactions().first().isEmpty())
    }
}

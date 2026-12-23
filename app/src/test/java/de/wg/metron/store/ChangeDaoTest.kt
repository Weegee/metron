// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChangeDaoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val dao = db.changes()

    @After
    fun close() = db.close()

    private fun change(atMs: Long, setting: String = "BACKGROUND_USE") =
        SettingChangeEntity(0, setting, "org.example.app", atMs, "ALLOWED", "RESTRICTED")

    private fun reaction() = ReactionEntity(
        0, "FOLLOWED", "WEEK", "MORE_POWER", null, "POWER", "org.example.app", 1, 1, 2.0, null,
    )

    private fun endedReactions(): List<Long?> = db.query("SELECT endedMs FROM reaction ORDER BY id", null).use {
        buildList { while (it.moveToNext()) add(if (it.isNull(0)) null else it.getLong(0)) }
    }

    @Test
    fun startingAndFinishingKeepsWhatWasReadAndStartsToMeasure() = runTest {
        val id = dao.start(change(1))
        assertNull(dao.byId(id)!!.stateAfter)
        dao.finish(id, "RESTRICTED", reaction())
        val kept = dao.byId(id)!!
        assertEquals("RESTRICTED", kept.stateAfter)
        assertEquals(db.days().observeReactions().first().single().id, kept.reactionId)
    }

    @Test
    fun closingEndsTheChangeAndItsMeasurementOnce() = runTest {
        val id = dao.start(change(1))
        dao.finish(id, "RESTRICTED", reaction())
        dao.close(id, 50, ChangeDao.TAKEN_BACK)
        dao.close(id, 99, ChangeDao.FAILED)
        assertEquals(50L, dao.byId(id)!!.undoneMs)
        assertEquals(ChangeDao.TAKEN_BACK, dao.byId(id)!!.undoneHow)
        assertEquals(listOf<Long?>(50L), endedReactions())
        assertEquals(emptyList<SettingChangeEntity>(), dao.observeOpen().first())
    }

    @Test
    fun aSecondChangeOfTheSameSettingReplacesTheFirst() = runTest {
        val first = dao.start(change(1))
        dao.finish(first, "RESTRICTED", reaction())
        val data = dao.start(change(2, "BACKGROUND_DATA"))
        val second = dao.start(change(3))
        assertEquals(ChangeDao.REPLACED, dao.byId(first)!!.undoneHow)
        assertEquals(listOf<Long?>(3L), endedReactions())
        assertEquals(listOf(second, data), dao.observeOpen().first().map { it.id })
    }
}

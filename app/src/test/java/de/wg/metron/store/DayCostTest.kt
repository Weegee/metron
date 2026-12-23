// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.store.DayRows.DAY
import de.wg.metron.store.DayRows.HOUR
import de.wg.metron.ui.SnapshotMapping
import java.io.File
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the daily values cost a background run, counted in statements; the times are only printed. */
@RunWith(RobolectricTestRunner::class)
class DayCostTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val file = File(context.cacheDir, "day-cost.db").also { it.delete() }
    private val statements: MutableList<String> = CopyOnWriteArrayList()
    private val db = Room.databaseBuilder(context, MetronDatabase::class.java, file.absolutePath)
        .setQueryCallback(RoomDatabase.QueryCallback { sql, _ -> statements += sql }) { it.run() }
        .allowMainThreadQueries().build()

    @After
    fun close() = db.close()

    private fun queries() = statements.filter { it.startsWith("SELECT") && "room_table_modification_log" !in it }

    private fun ms(block: suspend () -> Unit): Long {
        val before = System.nanoTime()
        runBlocking { block() }
        return (System.nanoTime() - before) / 1_000_000
    }

    @Test
    fun theFirstDayCostsOneQueryPerRun() = runBlocking {
        repeat(20) { db.snapshots().insertSnapshot(DayRows.deep(DayRows.START_OF_TODAY + it * HOUR / 2, it * HOUR / 4), emptyList(), emptyList(), emptyList()) }
        statements.clear()
        assertEquals(0, DayKeeper(db) { ZoneOffset.UTC }.keep(DayRows.START_OF_TODAY + 10 * HOUR, 730))
        assertEquals(queries().toString(), 1, queries().size)
    }

    @Test
    fun aRunOfTheDayReadsOnlyTheEnds() = runBlocking {
        val now = DayRows.START_OF_TODAY + DAY - HOUR / 2
        repeat(96) { i ->
            val time = DayRows.START_OF_TODAY - DAY + i * HOUR / 2
            val uids = List(200) { DayRows.uid(10_000 + it, i * 100L + it, "org.example.app$it") }
            db.snapshots().insertSnapshot(DayRows.deep(time, i * HOUR / 4), uids, emptyList(), emptyList())
        }
        val keeper = DayKeeper(db) { ZoneOffset.UTC }

        statements.clear()
        var written = 0
        val daily = ms { written = keeper.keep(now, 730) }
        assertEquals(1, written)
        val reads = queries().count { "FROM uid_total" in it }
        assertTrue("uid_total read $reads times", reads <= 4)

        statements.clear()
        val idle = ms { written = keeper.keep(now, 730) }
        assertEquals(0, written)
        assertEquals(queries().toString(), 1, queries().size)

        val fullRead = ms {
            val dao = db.snapshots()
            dao.between(DayRows.START_OF_TODAY - DAY, DayRows.START_OF_TODAY - 1).forEach {
                SnapshotMapping.toData(it, dao.uidTotals(it.id), emptyList(), dao.systemTotals(it.id))
            }
        }
        println("day-cost: idle=$idle ms daily=$daily ms full-read=$fullRead ms")
    }
}

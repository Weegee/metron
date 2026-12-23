// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The estimate of the settings against what the database really grows. */
@RunWith(RobolectricTestRunner::class)
class DayStorageTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val file = File(context.cacheDir, "day-storage.db").also { it.delete() }
    private val db = Room.databaseBuilder(context, MetronDatabase::class.java, file.absolutePath)
        .allowMainThreadQueries().build()

    private fun pragma(name: String): Long =
        db.openHelper.writableDatabase.query("PRAGMA $name").use { it.moveToFirst(); it.getLong(0) }

    private fun bytes(): Long {
        pragma("wal_checkpoint(TRUNCATE)")
        return pragma("page_count") * pragma("page_size")
    }

    @Test
    fun theEstimateIsWithinAFifth() = runBlocking {
        val dao = db.days()
        assertNull(bytesPerDay(dao.size()))
        val empty = bytes()
        for (day in 20_000L until 20_060L) {
            dao.keep(
                DayEntity(day, "DEEP", "USAGE", 50_000_000, 40, 1, 2, 3, 4, 5, 6, 7, 4000.0, 500.0, 90.0, 1600),
                List(200) {
                    AppDayEntity(
                        day, "org.example.app$it", 12.345, 123_456, 2_345, 34_567, 45_678, 5_678, 12, 34, 4_567, 3,
                        1_234_567, 2_345_678, 34_567,
                    )
                },
            )
        }
        val grown = bytes() - empty
        val estimate = bytesPerDay(dao.size())!! * 60
        assertTrue("estimate $estimate, measured $grown", estimate in grown * 8 / 10..grown * 12 / 10)
        db.close()
    }
}

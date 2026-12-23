// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.data.AccessState
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DumpFailure
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.store.DayRows.DAY
import de.wg.metron.store.DayRows.HOUR
import java.io.File
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DayKeeperTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val keeper = DayKeeper(db) { ZoneOffset.UTC }
    private val today = DayRows.TODAY.toEpochDay()
    private val start = DayRows.START_OF_TODAY
    private val now = start + 12 * HOUR

    @After
    fun close() = db.close()

    private suspend fun add(row: SnapshotEntity, cpuMs: Long? = null, usage: List<AppUsageEntity> = emptyList()) =
        db.snapshots().insertSnapshot(row, listOfNotNull(cpuMs?.let { DayRows.uid(10101, it) }), usage, emptyList())

    /** A reading every six hours, from [fromDaysAgo] days ago until [now]. */
    private suspend fun history(fromDaysAgo: Int) {
        var i = 0L
        var time = start - fromDaysAgo * DAY
        while (time <= now) {
            add(DayRows.deep(time, i * HOUR), i * 1_000)
            time += 6 * HOUR
            i++
        }
    }

    private fun day(epochDay: Long) = DayEntity(
        epochDay, "BASIC", null, 0, 0, null, null, null, null, null, null, null, null, null, null, null,
    )

    @Test
    fun theDaysStillKnownAreWrittenAtOnce() = runTest {
        history(10)
        assertEquals(10, keeper.keep(now, 730))
        val days = db.days().days(0, today)
        assertEquals((today - 10 until today).toList(), days.map { it.epochDay })
        assertEquals(List(10) { "DEEP" }, days.map { it.accessLevel })
        // Four steps of a day, each counting an hour on battery and 1000 ms of CPU.
        assertEquals(4 * HOUR, days.last().lengthMs)
        assertEquals(4_000L, db.days().appDays("org.example.app", today - 1, today - 1).single().cpuMs)
    }

    @Test
    fun aSecondRunOfTheDayWritesNothing() = runTest {
        history(3)
        keeper.keep(now, 730)
        assertEquals(0, keeper.keep(now + HOUR, 730))
    }

    @Test
    fun aDayWithoutReadingsHasNoRowUnlessItIsYesterday() = runTest {
        add(DayRows.deep(start - 4 * DAY + HOUR, HOUR), 1_000)
        add(DayRows.deep(start - 4 * DAY + 2 * HOUR, 2 * HOUR), 2_000)
        add(DayRows.deep(start + HOUR, 3 * HOUR), 3_000)
        keeper.keep(now, 730)
        val days = db.days().days(0, today).associateBy { it.epochDay }
        // The long step over the gap lies with its middle two days ago.
        assertNull(days[today - 3])
        assertEquals(0L, days.getValue(today - 1).lengthMs)
        assertEquals("BASIC", days.getValue(today - 1).accessLevel)
    }

    @Test
    fun rowsFromAWrongClockGo() = runTest {
        db.days().keep(day(today + 3), emptyList())
        history(2)
        keeper.keep(now, 730)
        assertEquals(listOf(today - 2, today - 1), db.days().days(0, today + 10).map { it.epochDay })
    }

    @Test
    fun onlyOlderDaysGoWhenTheTimeIsShortened() = runTest {
        db.days().keep(day(today - 100), emptyList())
        db.days().keep(day(today - 50), emptyList())
        history(2)
        keeper.keep(now, 90)
        assertEquals(listOf(today - 50, today - 2, today - 1), db.days().days(0, today).map { it.epochDay })
    }

    @Test
    fun aDayWithUsageValuesOnly() = runTest {
        val usage = listOf(AppUsageEntity(0, "org.example.app", 1_000, 2_000, 30, 40, 10, 0))
        add(DayRows.plain(start - 20 * HOUR, "USAGE"))
        add(DayRows.plain(start - 19 * HOUR, "USAGE"), usage = usage)
        add(DayRows.plain(start - 18 * HOUR, "USAGE"), usage = usage)
        add(DayRows.plain(start + HOUR, "USAGE"))
        keeper.keep(now, 730)
        val day = db.days().days(today - 1, today - 1).single()
        assertEquals("USAGE", day.accessLevel)
        // Two steps of an hour and the one over the night, whose middle is still yesterday.
        assertEquals(21 * HOUR, day.lengthMs)
        val app = db.days().appDays("org.example.app", today - 1, today - 1).single()
        assertEquals(2_000L, app.onScreenMs)
        assertEquals(20L, app.mobileBackgroundBytes)
        assertNull(app.cpuMs)
    }

    @Test
    fun aFailureLeavesTheSnapshots() = runTest {
        history(2)
        val count = db.snapshots().count()
        db.openHelper.writableDatabase.execSQL("DROP TABLE day")
        val repository = SnapshotRepository(
            db = db,
            readBattery = { BatteryReading(now, 70, null, null, null, null, null, false, 3, 2, null, false) },
            readAccess = { AccessState(false, false, false, false, false, false, false) },
            readUsage = { _, _ -> null },
            readTraffic = { _, _ -> null },
            dumpsys = object : DumpsysRunner {
                override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "")
                override suspend fun batterystatsUsage() = batterystatsCheckin()
            },
            packagesForUid = { emptyList() },
            lastCheckinFile = File(context.cacheDir, "unused.txt"),
            clock = { now },
        )
        assertEquals(0, repository.keepDays(730))
        assertEquals(count, db.snapshots().count())
    }
}

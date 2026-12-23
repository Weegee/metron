// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.work

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import de.wg.metron.data.AccessState
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DumpFailure
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.SnapshotEntity
import de.wg.metron.store.SnapshotRepository
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SnapshotWorkerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val default = SnapshotWorker.repositoryFor

    @After
    fun restore() {
        SnapshotWorker.repositoryFor = default
        db.close()
    }

    private fun old(daysAgo: Long) = SnapshotEntity(
        timeMs = System.currentTimeMillis() - daysAgo * 24 * 60 * 60 * 1000, levelPercent = 50, chargeCounterUah = null,
        currentAverageUa = null, temperatureDeciC = null, voltageMv = null, plugged = false, screenOn = false,
        cycleCount = null, accessLevel = "BASIC", deepSource = null, windowStartClockMs = null, unpluggedMs = null,
        screenOffMs = null, screenOnMs = null, mobileRadioActiveMs = null, dischargeMah = null, checkinFailure = null,
    )

    private fun useRepository() {
        val repository = SnapshotRepository(
            db = db,
            readBattery = { BatteryReading(System.currentTimeMillis(), 70, null, null, null, null, null, false, 3, 2, null, false) },
            readAccess = { AccessState(false, false, false, false, false, false, false) },
            readUsage = { _, _ -> null },
            readTraffic = { _, _ -> null },
            dumpsys = object : DumpsysRunner {
                override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "")
                override suspend fun batterystatsUsage() = batterystatsCheckin()
            },
            packagesForUid = { emptyList() },
            lastCheckinFile = File(context.cacheDir, "unused.txt"),
        )
        SnapshotWorker.repositoryFor = { repository }
    }

    @Test
    fun takesASnapshotAndDropsOldOnes() = runTest {
        val dao = db.snapshots()
        dao.insertSnapshot(old(11), emptyList(), emptyList(), emptyList())
        dao.insertSnapshot(old(9), emptyList(), emptyList(), emptyList())
        useRepository()
        val result = TestListenableWorkerBuilder<SnapshotWorker>(context).build().doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        // The 11-day-old one is gone; the 9-day-old one and the new one stay.
        assertEquals(2, dao.count())
    }

    @Test
    fun writesYesterdayIntoTheDailyValues() = runTest {
        val dao = db.snapshots()
        dao.insertSnapshot(old(2), emptyList(), emptyList(), emptyList())
        dao.insertSnapshot(old(1), emptyList(), emptyList(), emptyList())
        useRepository()
        TestListenableWorkerBuilder<SnapshotWorker>(context).build().doWork()
        assertEquals(LocalDate.now().toEpochDay() - 1, db.days().lastDay())
    }
}

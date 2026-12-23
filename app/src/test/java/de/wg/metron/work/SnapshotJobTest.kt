// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.work

import android.app.job.JobParameters
import android.content.Context
import android.database.sqlite.SQLiteFullException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowJobService

@RunWith(RobolectricTestRunner::class)
class SnapshotJobTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val default = SnapshotJob.repositoryFor

    @After
    fun restore() {
        SnapshotJob.repositoryFor = default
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
        SnapshotJob.repositoryFor = { repository }
    }

    @Test
    fun takesASnapshotAndDropsOldOnes() = runTest {
        val dao = db.snapshots()
        dao.insertSnapshot(old(11), emptyList(), emptyList(), emptyList())
        dao.insertSnapshot(old(9), emptyList(), emptyList(), emptyList())
        useRepository()
        SnapshotJob.run(context)
        // The 11-day-old one is gone; the 9-day-old one and the new one stay.
        assertEquals(2, dao.count())
    }

    @Test
    fun writesYesterdayIntoTheDailyValues() = runTest {
        val dao = db.snapshots()
        dao.insertSnapshot(old(2), emptyList(), emptyList(), emptyList())
        dao.insertSnapshot(old(1), emptyList(), emptyList(), emptyList())
        useRepository()
        SnapshotJob.run(context)
        assertEquals(LocalDate.now().toEpochDay() - 1, db.days().lastDay())
    }

    /** Starts the service as Android does and waits for the end of the run. */
    private fun started(): ShadowJobService {
        val service = Robolectric.buildService(SnapshotJob::class.java).create().get()
        assertTrue(service.onStartJob(Shadow.newInstanceOf(JobParameters::class.java)))
        val shadow = shadowOf(service)
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (!shadow.isJobFinished && System.nanoTime() < deadline) Thread.sleep(10)
        assertTrue("the run did not end", shadow.isJobFinished)
        assertFalse(shadow.isRescheduleNeeded)
        return shadow
    }

    @Test
    fun theServiceTellsAndroidWhenTheRunIsOver() = runTest {
        useRepository()
        started()
        assertEquals(1, db.snapshots().count())
    }

    @Test
    fun aRunThatFailsEndsWithoutTakingTheAppAlong() {
        SnapshotJob.repositoryFor = { throw SQLiteFullException("test") }
        started()
    }
}

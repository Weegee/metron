// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.AccessState
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DumpFailure
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.SnapshotRepository
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Returning to the app aligns the newest snapshot with the live access level, even inside the 5-minute gap. */
@RunWith(RobolectricTestRunner::class)
class MainViewModelTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private var now = 1_766_400_000_000L
    private var access: AccessState = UiFixtures.accessBasic

    private val repository = SnapshotRepository(
        db = db,
        readBattery = { BatteryReading(now, 64, 3_000_000, -200_000, -180_000, 300, 3900, false, 3, 2, 582, false) },
        readAccess = { access },
        readUsage = { _, _ -> null },
        readTraffic = { _, _ -> null },
        dumpsys = object : DumpsysRunner {
            override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "test")
        },
        packagesForUid = { emptyList() },
        lastCheckinFile = File(context.cacheDir, "last-checkin-vm.txt"),
        clock = { now },
    )

    @After
    fun close() = db.close()

    /** A new process: the view model has not read the access yet, and the newest snapshot is from [before]. */
    private fun restartWith(before: AccessState, live: AccessState): MainViewModel {
        access = before
        runBlocking { repository.takeSnapshot() }
        access = live
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        return MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector) { now }
    }

    /** Lets the view model's coroutines run on the main looper and the IO dispatcher until they are done. */
    private fun settle(done: () -> Boolean) {
        val end = System.currentTimeMillis() + 3_000
        while (!done() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun count() = runBlocking { db.snapshots().count() }

    private fun newestLevel() = runBlocking { db.snapshots().latest()!!.accessLevel }

    @Test
    fun grantMadeWhileTheAppWasClosedTakesASnapshotAtOnce() {
        val vm = restartWith(UiFixtures.accessBasic, UiFixtures.accessDeep)
        vm.refresh()
        settle { count() == 2 }
        assertEquals(2, count())
        assertEquals("DEEP", newestLevel())
    }

    @Test
    fun revokedGrantTakesASnapshotAtTheLowerLevel() {
        val vm = restartWith(UiFixtures.accessDeep, UiFixtures.accessBasic)
        vm.refresh()
        settle { count() == 2 }
        assertEquals(2, count())
        assertEquals("BASIC", newestLevel())
    }

    @Test
    fun unchangedLevelTakesNoSnapshot() {
        val vm = restartWith(UiFixtures.accessBasic, UiFixtures.accessBasic)
        vm.refresh()
        settle { false }
        assertEquals(1, count())
    }

    @Test
    fun aSnapshotOlderThanAMinuteIsReplacedOnReturn() {
        val vm = restartWith(UiFixtures.accessBasic, UiFixtures.accessBasic)
        now += 61_000
        vm.refresh()
        settle { count() == 2 }
        assertEquals(2, count())
    }

    @Test
    fun pullToRefreshAlwaysTakesASnapshot() {
        val vm = restartWith(UiFixtures.accessBasic, UiFixtures.accessBasic)
        now += 1_000
        vm.refresh(0L)
        settle { count() == 2 }
        assertEquals(2, count())
    }
}

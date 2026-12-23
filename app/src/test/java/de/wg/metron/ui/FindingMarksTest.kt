// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.AppUsage
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DumpFailure
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.SnapshotRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** A finding can be hidden until the next charge or be called fine for good; both can be taken back. */
@RunWith(RobolectricTestRunner::class)
class FindingMarksTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    // Never closed: the view model may still read when a test ends, and the exception would fail the next test.
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private var now = 1_766_400_000_000L
    private var plugged = false
    private var level = 64
    private var serviceMs = 12 * HOUR
    private val music = "org.example.music"

    private val repository = SnapshotRepository(
        db = db,
        readBattery = { BatteryReading(now, level, 3_000_000, -200_000, -180_000, 300, 3900, plugged, 3, 2, 582, false) },
        readAccess = { UiFixtures.accessUsage },
        // A service that ran nearly all of the time.
        readUsage = { _, _ -> listOf(AppUsage(music, 0, serviceMs)) },
        readTraffic = { _, _ -> null },
        dumpsys = object : DumpsysRunner {
            override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "test")
            override suspend fun batterystatsUsage() = batterystatsCheckin()
        },
        packagesForUid = { emptyList() },
        lastCheckinFile = File(context.cacheDir, "last-checkin-marks.txt"),
        clock = { now },
    )

    private var shown = StartUiState()
    private lateinit var vm: MainViewModel
    private var job: kotlinx.coroutines.Job? = null

    @Before
    fun start() {
        installApps(context, "org.example.music")
        runBlocking { repository.takeSnapshot() }
        now += 2 * HOUR
        open()
    }

    @After
    fun close() {
        job?.cancel()
    }

    private fun open(read: Boolean = true) {
        job?.cancel()
        val detector = object : AccessDetector(context) {
            override fun current() = UiFixtures.accessUsage
        }
        vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector) { now }
        shown = StartUiState()
        job = GlobalScope.launch(Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        if (read) refresh()
        settle { shown.hasData && shown.updatedMs == now }
    }

    private fun refresh() = vm.refresh(0L)

    private fun settle(done: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!done() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun kinds() = shown.findings.map { it.kind }

    private fun later(ms: Long) {
        now += ms
        refresh()
        settle { shown.updatedMs == now }
    }

    @Test
    fun aHiddenFindingIsNotCountedButStillExported() {
        settle { shown.findings.isNotEmpty() }
        assertEquals(listOf(FindingKind.LONG_FOREGROUND_SERVICE), kinds())
        vm.hide(shown.findings.single())
        settle { shown.findings.isEmpty() }
        assertEquals(emptyList<FindingKind>(), kinds())
        assertEquals(listOf(music), shown.report!!.findings.map { it.subject })
        assertTrue(shown.fine.isEmpty())
    }

    @Test
    fun hidingLastsOverLaterReadingsAndARestartAndCanBeTakenBack() {
        settle { shown.findings.isNotEmpty() }
        val finding = shown.findings.single()
        vm.hide(finding)
        serviceMs = 0
        later(HOUR)
        assertEquals(emptyList<FindingKind>(), kinds())
        open()
        assertEquals(emptyList<FindingKind>(), kinds())
        vm.unhide(finding)
        settle { shown.findings.isNotEmpty() }
        assertEquals(listOf(FindingKind.LONG_FOREGROUND_SERVICE), kinds())
    }

    @Test
    fun aHiddenFindingComesBackOnceItIsTwiceAsBad() {
        settle { shown.findings.isNotEmpty() }
        val before = shown.findings.single().ratio
        vm.hide(shown.findings.single())
        settle { shown.findings.isEmpty() }
        // Worse, but not twice as bad.
        later(HOUR)
        assertEquals(emptyList<FindingKind>(), kinds())
        assertTrue(shown.hiddenFindings.single().ratio in before..<2 * before)
        serviceMs = 60 * HOUR
        later(HOUR)
        settle { shown.findings.isNotEmpty() }
        assertEquals(listOf(FindingKind.LONG_FOREGROUND_SERVICE), kinds())
        assertTrue(shown.hiddenFindings.isEmpty())
    }

    @Test
    fun hiddenFindingsAreCountedAndAllComeBack() {
        settle { shown.findings.isNotEmpty() }
        vm.hide(shown.findings.single())
        settle { shown.hiddenFindings.isNotEmpty() }
        assertEquals(listOf(music), shown.hiddenFindings.map { it.key })
        shown.hiddenFindings.forEach(vm::unhide)
        settle { shown.findings.isNotEmpty() }
        assertTrue(shown.hiddenFindings.isEmpty())
        assertTrue(context.getSharedPreferences("findings", Context.MODE_PRIVATE).all.isEmpty())
    }

    @Test
    fun aMarkWithoutARatioStaysUntilTheCharge() {
        val old = FindingMarks.Marks(hidden = mapOf("BACKGROUND_CPU:a" to 10L))
        assertTrue(old.covers(FindingKind.BACKGROUND_CPU, "a", 10, 100.0))
        val marked = old.copy(ratios = mapOf("BACKGROUND_CPU:a" to 1.5f))
        assertTrue(marked.covers(FindingKind.BACKGROUND_CPU, "a", 10, 2.9))
        assertFalse(marked.covers(FindingKind.BACKGROUND_CPU, "a", 10, 3.0))
    }

    @Test
    fun aHiddenFindingComesBackAfterTheNextCharge() {
        settle { shown.findings.isNotEmpty() }
        vm.hide(shown.findings.single())
        settle { shown.findings.isEmpty() }
        plugged = true
        later(10 * 60_000L)
        plugged = false
        later(10 * 60_000L)
        later(2 * HOUR)
        settle { shown.findings.isNotEmpty() }
        assertEquals(listOf(FindingKind.LONG_FOREGROUND_SERVICE), kinds())
    }

    @Test
    fun aHiddenFindingComesBackThoughAndroidKeepsCounting() {
        settle { shown.findings.isNotEmpty() }
        vm.hide(shown.findings.single())
        settle { shown.findings.isEmpty() }
        plugged = true
        later(10 * 60_000L)
        plugged = false
        later(10 * 60_000L)
        later(2 * HOUR)
        // A short charge: the statistics Android names began before all of it.
        db.openHelper.writableDatabase.execSQL("UPDATE snapshot SET unpluggedMs = 1, windowStartClockMs = (SELECT MIN(timeMs) FROM snapshot)")
        open(read = false)
        settle { shown.findings.isNotEmpty() }
        assertEquals(listOf(FindingKind.LONG_FOREGROUND_SERVICE), kinds())
    }

    @Test
    fun aChargeNobodySawBringsAHiddenFindingBack() {
        settle { shown.findings.isNotEmpty() }
        vm.hide(shown.findings.single())
        settle { shown.findings.isEmpty() }
        // One point up is the gauge correcting itself.
        level = 65
        serviceMs = 0
        later(HOUR)
        assertEquals(emptyList<FindingKind>(), kinds())
        level = 90
        later(HOUR)
        settle { shown.findings.isNotEmpty() }
        assertEquals(listOf(FindingKind.LONG_FOREGROUND_SERVICE), kinds())
    }

    @Test
    fun fineHoldsOverChargesUntilItIsTakenBack() {
        settle { shown.findings.isNotEmpty() }
        vm.markFine(shown.findings.single())
        settle { shown.findings.isEmpty() && shown.fine.isNotEmpty() }
        assertEquals(listOf("app:$music"), shown.fine.map { it.id })
        assertEquals(music, shown.fine.single().name)
        plugged = true
        later(10 * 60_000L)
        plugged = false
        later(10 * 60_000L)
        later(2 * HOUR)
        assertEquals(emptyList<FindingKind>(), kinds())
        vm.unmarkFine("app:$music")
        settle { shown.findings.isNotEmpty() }
        assertEquals(listOf(FindingKind.LONG_FOREGROUND_SERVICE), kinds())
        assertTrue(shown.fine.isEmpty())
    }

    @Test
    fun anAppIsFineForItselfAndARuleWithoutAnAppForTheRule() {
        val marks = FindingMarks.Marks(
            hidden = mapOf("BACKGROUND_CPU:a" to 10L),
            fine = setOf(FindingMarks.fineId(FindingKind.BACKGROUND_GPS, "b"), FindingMarks.fineId(FindingKind.MODEM_ACTIVE, "system")),
        )
        assertTrue(marks.covers(FindingKind.BACKGROUND_CPU, "a", 10))
        assertTrue(marks.covers(FindingKind.BACKGROUND_CPU, "a", 3))
        assertFalse(marks.covers(FindingKind.BACKGROUND_CPU, "a", 11))
        assertFalse(marks.covers(FindingKind.BACKGROUND_GPS, "a", 3))
        assertFalse(marks.covers(FindingKind.BACKGROUND_CPU, "b2", 3))
        assertTrue(marks.covers(FindingKind.FREQUENT_JOBS, "b", 99))
        assertTrue(marks.covers(FindingKind.MODEM_ACTIVE, "system", 99))
    }

    private companion object {
        const val HOUR = 60 * 60_000L
    }
}

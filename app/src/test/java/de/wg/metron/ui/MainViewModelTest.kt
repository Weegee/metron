// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import de.wg.metron.store.SettingChangeEntity
import de.wg.metron.data.shell.CommandId
import de.wg.metron.data.SettingControl
import de.wg.metron.data.InventedPhone
import de.wg.metron.data.ChangeProblem
import de.wg.metron.core.advice.setting
import de.wg.metron.core.advice.SettingState
import de.wg.metron.core.advice.Setting
import de.wg.metron.change.SettingChanges
import de.wg.metron.change.ChangeResult
import de.wg.metron.store.ReactionEntity
import org.junit.Before
import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.data.AccessDetector
import de.wg.metron.core.analysis.Finding
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.data.AccessState
import de.wg.metron.data.AppUsage
import de.wg.metron.data.LiveReader
import de.wg.metron.data.ServiceState
import de.wg.metron.data.UidTraffic
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DumpFailure
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.store.DayEntity
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.SnapshotRepository
import de.wg.metron.store.upToLastDeep
import de.wg.metron.core.advice.FollowResult
import de.wg.metron.core.advice.Rule
import de.wg.metron.store.AppDayEntity
import kotlinx.coroutines.flow.first
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Returning to the app aligns the newest snapshot with the live access level, even inside the 5-minute gap. */
@RunWith(RobolectricTestRunner::class)
class MainViewModelTest {
    private val VPN_UID = 10_123
    private val context: Context = ApplicationProvider.getApplicationContext()
    // Never closed: the view model may still read when a test ends, and the exception would fail the next test.
    private val statements: MutableList<String> = java.util.concurrent.CopyOnWriteArrayList()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries()
        .setQueryCallback(androidx.room.RoomDatabase.QueryCallback { sql, _ -> statements += sql }) { it.run() }.build()
    private var now = 1_766_400_000_000L
    private var access: AccessState = UiFixtures.accessBasic
    private var usage: List<AppUsage>? = null
    private var traffic: List<UidTraffic>? = null
    /** What the next reading fails with. */
    private var broken: Exception? = null
    private var battery = BatteryReading(now, 64, 3_000_000, -200_000, -180_000, 300, 3900, false, 3, 2, 582, false)

    private val repository = SnapshotRepository(
        db = db,
        readBattery = {
            broken?.let { throw it }
            battery.copy(timeMs = now)
        },
        readAccess = { access },
        readUsage = { _, _ -> usage },
        readTraffic = { _, _ -> traffic },
        dumpsys = object : DumpsysRunner {
            override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "test")
            override suspend fun batterystatsUsage() = batterystatsCheckin()
        },
        packagesForUid = { if (it == VPN_UID) listOf("org.example.vpn") else emptyList() },
        lastCheckinFile = File(context.cacheDir, "last-checkin-vm.txt"),
        clock = { now },
    )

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

    @Before
    fun install() = installApps(context, "org.example.vpn", "org.example.music", "org.example.sync")

    private fun remove(name: String) = shadowOf(context.packageManager).deletePackage("org.example.$name")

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
    fun aDeepSnapshotWithoutChargeValuesIsReplacedAtOnce() {
        val vm = restartWith(UiFixtures.accessDeep, UiFixtures.accessDeep)
        db.openHelper.writableDatabase.execSQL("UPDATE snapshot SET checkinFailure = NULL")
        vm.refresh()
        settle { count() == 2 }
        assertEquals(2, count())
    }

    @Test
    fun aFailedReadingLeavesTheLastGoodOneOnScreen() {
        access = UiFixtures.accessDeep
        val hour = 60 * 60_000L
        fun read(level: Int, plugged: Boolean) {
            now += hour
            battery = battery.copy(levelPercent = level, plugged = plugged)
            runBlocking { repository.takeSnapshot(0L) }
        }
        read(80, plugged = false)
        read(64, plugged = false)
        val good = now
        val since = good - 5 * hour
        db.openHelper.writableDatabase.execSQL(
            "UPDATE snapshot SET checkinFailure = NULL, powerSource = 'USAGE', windowStartClockMs = $since, unpluggedMs = ${5 * hour}, " +
                "screenOffMs = ${4 * hour}, screenOnMs = $hour, mobileRadioActiveMs = 0 WHERE timeMs = $good",
        )
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        fun state(): StartUiState {
            val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector) { now }
            var shown = StartUiState()
            val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
            settle { shown.hasData }
            job.cancel()
            return shown
        }
        assertEquals(listOf(good, since, null), state().let { listOf(it.updatedMs, it.sinceMs, it.checkinFailure) })
        // Every reading from here on fails, as the dumpsys of this test does.
        read(60, plugged = false)
        read(61, plugged = false)
        val held = state()
        assertEquals(listOf(good, since, "NO_ACCESS"), held.let { listOf(it.updatedMs, it.sinceMs, it.checkinFailure) })
        assertEquals(Level.DEEP to 64, held.level to held.levelPercent)
        // On the charger the period goes on.
        read(80, plugged = true)
        assertEquals(good, state().updatedMs)
        // Off it a new one begins, and the old values say nothing about it.
        read(79, plugged = false)
        assertEquals(now to Level.USAGE, state().let { it.updatedMs to it.level })
    }

    @Test
    fun aChargeNobodySawOrLessAccessEndsTheLastGoodReading() {
        access = UiFixtures.accessDeep
        runBlocking { repository.takeSnapshot(0L) }
        val failed = runBlocking { db.snapshots().latest()!! }
        val good = failed.copy(checkinFailure = null, windowStartClockMs = 1)
        assertEquals(listOf(good), listOf(good, failed).upToLastDeep())
        assertEquals(2, listOf(good, failed.copy(levelPercent = 90)).upToLastDeep().size)
        assertEquals(2, listOf(good, failed.copy(accessLevel = "USAGE", checkinFailure = null)).upToLastDeep().size)
        assertEquals(2, listOf(failed, failed).upToLastDeep().size)
        assertEquals(2, listOf(failed, good).upToLastDeep().size)
    }

    @Test
    fun aRunningServiceIsNeverMarkedStrongly() {
        fun finding(kind: FindingKind, value: Double) = Finding(kind, "org.example.vpn", value, 10.0, 60_000, now)
        assertEquals(false, MainViewModel.stronglyMarked(finding(FindingKind.LONG_FOREGROUND_SERVICE, 100.0)))
        assertEquals(true, MainViewModel.stronglyMarked(finding(FindingKind.BACKGROUND_CPU, 20.0)))
        assertEquals(false, MainViewModel.stronglyMarked(finding(FindingKind.BACKGROUND_CPU, 19.0)))
    }

    @Test
    fun aRowFromTheFutureIsNotShownAsTheNewest() {
        val vm = restartWith(UiFixtures.accessBasic, UiFixtures.accessBasic)
        runBlocking {
            val dao = db.snapshots()
            val right = dao.latest()!!
            dao.insertSnapshot(right.copy(id = 0, timeMs = now + 60 * 60_000L), emptyList(), emptyList(), emptyList())
            dao.insertSnapshot(right.copy(id = 0, timeMs = now + 60_000L), emptyList(), emptyList(), emptyList())
        }
        var shown = StartUiState()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        settle { !shown.loading }
        assertEquals(now + 60_000L, shown.updatedMs)
        job.cancel()
    }

    /** Opens the state as the screen does and keeps every value that was shown. */
    private fun shownBy(vm: MainViewModel): MutableList<StartUiState> {
        val seen = java.util.concurrent.CopyOnWriteArrayList<StartUiState>()
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { seen += it } }
        return seen
    }

    @Test
    fun onlyAPullByHandTurnsTheWheel() {
        val vm = restartWith(UiFixtures.accessBasic, UiFixtures.accessBasic)
        val seen = shownBy(vm)
        vm.refresh(0L)
        settle { seen.any { it.updating } && !seen.last().updating }
        assertEquals(emptyList<StartUiState>(), seen.filter { it.pulling })
        seen.clear()
        vm.refresh(0L, byHand = true)
        settle { seen.any { it.pulling } && !seen.last().pulling }
        assertTrue(seen.any { it.pulling })
        assertEquals(false, seen.last().pulling)
    }

    @Test
    fun anotherListOrSectionReadsNothingAgain() {
        val vm = restartWith(UiFixtures.accessBasic, UiFixtures.accessBasic)
        val first = now
        runBlocking {
            val right = db.snapshots().latest()!!
            for (i in 1..3) db.snapshots().insertSnapshot(right.copy(id = 0, timeMs = first + i * 600_000L), emptyList(), emptyList(), emptyList())
        }
        now = first + 3 * 600_000L
        val seen = shownBy(vm)
        settle { seen.lastOrNull()?.updatedMs == now }
        settle { false }
        statements.clear()
        // A first pick: the start may work out two equal reports, and the state keeps the older instance until then.
        vm.select(first + 600_000L to first + 1_200_000L)
        settle { seen.last().sectionReport != null }
        val report = seen.last().report
        vm.showTab(ListTab.SYSTEM)
        settle { seen.last().tab == ListTab.SYSTEM }
        val other = first + 1_200_000L to first + 1_800_000L
        vm.select(other)
        settle { seen.last().selection == other }
        assertEquals(other, seen.last().selection)
        assertSame(report, seen.last().report)
        assertEquals(emptyList<String>(), statements.toList())
    }

    @Test
    fun manySnapshotsAreReadTogether() {
        val vm = restartWith(UiFixtures.accessBasic, UiFixtures.accessBasic)
        val first = now
        val vpn = { i: Int -> de.wg.metron.store.AppUsageEntity(0, "org.example.vpn", i * 60_000L, 0, 0, 0, 0, 0) }
        runBlocking {
            val right = db.snapshots().latest()!!
            for (i in 1..100) {
                db.snapshots().insertSnapshot(right.copy(id = 0, timeMs = first + i * 600_000L, accessLevel = "USAGE"), emptyList(), listOf(vpn(i)), emptyList())
            }
        }
        now = first + 100 * 600_000L
        statements.clear()
        val seen = shownBy(vm)
        settle { seen.lastOrNull()?.updatedMs == now }
        // 100 minutes on screen in all, whatever was read together.
        val row = seen.last().apps.single { it.report.key == "org.example.vpn" }
        assertEquals((1..100).sumOf { it * 60_000L }, row.report.onScreenMs)
        val reads = statements.count { "FROM uid_total" in it || "FROM app_usage" in it || "FROM system_total" in it }
        assertTrue("$reads reads", reads <= 12)
    }

    @Test
    fun aPickedSectionBringsItsOwnReport() {
        val vm = restartWith(UiFixtures.accessBasic, UiFixtures.accessBasic)
        val first = now
        runBlocking {
            val right = db.snapshots().latest()!!
            for (i in 1..3) db.snapshots().insertSnapshot(right.copy(id = 0, timeMs = first + i * 600_000L), emptyList(), emptyList(), emptyList())
        }
        now = first + 3 * 600_000L
        var shown = StartUiState()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        settle { shown.updatedMs == now }
        assertEquals(shown.report, shown.listReport)
        vm.select(first + 600_000L to first + 1_200_000L)
        settle { shown.sectionReport != null }
        assertEquals(first + 600_000L to first + 1_200_000L, shown.listReport!!.let { it.fromMs to it.toMs })
        assertEquals(now, shown.report!!.toMs)
        vm.select(null)
        settle { shown.sectionReport == null }
        assertEquals(shown.report, shown.listReport)
        // Picked, then charged: the section belongs to the time before and is let go.
        vm.select(first + 600_000L to first + 1_200_000L)
        settle { shown.selection != null }
        runBlocking {
            val row = db.snapshots().latest()!!
            for (i in 4..7) {
                db.snapshots().insertSnapshot(row.copy(id = 0, timeMs = first + i * 600_000L, plugged = i < 6), emptyList(), emptyList(), emptyList())
            }
        }
        now = first + 7 * 600_000L
        settle { shown.updatedMs == now }
        assertEquals(null, shown.selection)
        assertEquals(null, shown.sectionReport)
        job.cancel()
    }

    @Test
    fun aCorrectedTimeOfAStoredRowReachesTheOpenApp() {
        val vm = restartWith(UiFixtures.accessBasic, UiFixtures.accessBasic)
        db.openHelper.writableDatabase.execSQL("UPDATE snapshot SET bootId = 'a', elapsedRealtimeMs = 1000")
        var shown = StartUiState()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        settle { !shown.loading }
        assertEquals(now, shown.sinceMs)
        // The clock is set an hour forward; the row was read once already and must not come from memory.
        val moved = now + 60 * 60_000L
        runBlocking { db.snapshots().retime("a", moved, 1000, SnapshotRepository.CLOCK_TOLERANCE_MS) }
        settle { shown.updatedMs == moved }
        assertEquals(moved, shown.updatedMs)
        assertEquals(moved, shown.sinceMs)
        job.cancel()
    }

    @Test
    fun aReadingThatCannotBeSavedIsReportedAndDoesNotEndTheApp() {
        val vm = restartWith(UiFixtures.accessBasic, UiFixtures.accessBasic)
        var shown = StartUiState()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        for (failure in listOf(android.database.sqlite.SQLiteFullException(), java.io.IOException())) {
            broken = failure
            now += 61_000
            vm.refresh()
            settle { shown.saveFailed }
            assertEquals(true, shown.saveFailed)
            broken = null
            // A skipped reading wrote nothing and proves nothing.
            vm.refresh(Long.MAX_VALUE)
            settle { false }
            assertEquals(true, shown.saveFailed)
            vm.refresh(0L)
            settle { !shown.saveFailed }
            assertEquals(false, shown.saveFailed)
        }
        job.cancel()
    }

    @Test
    fun pullToRefreshAlwaysTakesASnapshot() {
        val vm = restartWith(UiFixtures.accessBasic, UiFixtures.accessBasic)
        now += 1_000
        vm.refresh(0L)
        settle { count() == 2 }
        assertEquals(2, count())
    }

    @Test
    fun anEndedServiceIsNoFindingAnyMore() {
        access = UiFixtures.accessUsage
        usage = listOf(AppUsage("org.example.music", 0, 3 * 60 * 60_000L))
        runBlocking { repository.takeSnapshot() }
        now += 2 * 60 * 60_000L
        var state: ServiceState = ServiceState.Running(now - 60_000, 60_000)
        val reader = object : LiveReader {
            override fun services(fromMs: Long, toMs: Long) = mapOf("org.example.music" to state)
            override fun backgroundRestricted(packageName: String): Boolean? = null
        }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector, reader) { now }
        var shown = StartUiState()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        vm.refresh(0L)
        settle { shown.services.isNotEmpty() && shown.findings.isNotEmpty() }
        assertEquals(listOf(FindingKind.LONG_FOREGROUND_SERVICE), shown.findings.map { it.kind })
        state = ServiceState.Ended(now, 60_000)
        vm.refresh(0L)
        settle { shown.services.values.any { it is ServiceState.Ended } }
        assertEquals(emptyList<FindingKind>(), shown.findings.map { it.kind })
        job.cancel()
    }

    @Test
    fun healthComesFromWhatIsKnownAndAndroidServicesAreMarked() {
        access = UiFixtures.accessUsage
        usage = listOf(AppUsage("org.example.music", 60_000, 0), AppUsage("org.example.systemui", 60_000, 0))
        runBlocking { repository.takeSnapshot() }
        now += 10 * 60_000L
        runBlocking { repository.takeSnapshot() }
        var design: Int? = 5022
        var listed: Int? = null
        var reported: Int? = null
        val reader = object : LiveReader {
            override fun services(fromMs: Long, toMs: Long) = emptyMap<String, ServiceState>()
            override fun backgroundRestricted(packageName: String): Boolean? = null
            override fun isAndroidService(packageName: String) = packageName == "org.example.systemui"
            override fun stateOfHealth() = reported
            override fun designCapacityMah() = design
            override fun listedCapacityMah() = listed
        }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector, reader) { now }
        var shown = StartUiState()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        settle { shown.health != null && shown.apps.isNotEmpty() }
        // 3000 mAh at 64 % are about 4687 mAh full.
        assertEquals(93, shown.health!!.healthPercent)
        assertEquals(4687, shown.health!!.capacityMah)
        assertEquals(
            mapOf("org.example.music" to false, "org.example.systemui" to true),
            shown.apps.associate { it.report.key to it.androidService },
        )
        for ((percent, profile, expected) in listOf(Triple(81, 5022, 81), Triple(104, 5022, 93), Triple(null, null, null))) {
            reported = percent
            design = profile
            now += 60_000
            vm.refresh(0L)
            settle { shown.updatedMs == now }
            assertEquals(expected, shown.health!!.healthPercent)
        }
        // Whoever enters the capacity when new gets the measurement, not the percentage the phone claims.
        reported = 81
        vm.enterCapacityWhenNew(5000)
        settle { shown.health!!.healthPercent != null }
        assertEquals(94, shown.health!!.healthPercent)
        assertEquals(false, shown.health!!.reportedByBattery)
        vm.enterCapacityWhenNew(null)
        settle { shown.health!!.healthPercent == 81 }
        assertEquals(true, shown.health!!.reportedByBattery)
        // The capacity Android measured beats a phone that reports 100 % for a worn battery.
        db.openHelper.writableDatabase.execSQL("UPDATE snapshot SET learnedCapacityMah = 4342")
        reported = 100
        design = 5022
        now += 60_000
        vm.refresh(0L)
        settle { shown.updatedMs == now }
        assertEquals(86, shown.health!!.healthPercent)
        assertEquals(false, shown.health!!.reportedByBattery)
        // Without the first capacity there is nothing to compare with: 100 % after 582 cycles is not believed.
        design = null
        now += 60_000
        vm.refresh(0L)
        settle { shown.updatedMs == now }
        assertEquals(null, shown.health!!.healthPercent)
        assertEquals(4342, shown.health!!.capacityMah)
        // What the person enters counts from then on, also against a value the phone names.
        vm.enterCapacityWhenNew(5000)
        settle { shown.health!!.healthPercent != null }
        assertEquals(87, shown.health!!.healthPercent)
        design = 6000
        now += 60_000
        vm.refresh(0L)
        settle { shown.updatedMs == now }
        assertEquals(87, shown.health!!.healthPercent)
        assertEquals(6000, shown.health!!.suppliedMah)
        // A value that cannot be right shows no percentage; taking it back returns to the phone's.
        vm.enterCapacityWhenNew(30_000)
        settle { shown.health!!.healthPercent == null }
        vm.enterCapacityWhenNew(null)
        settle { shown.health!!.healthPercent != null }
        assertEquals(72, shown.health!!.healthPercent)
        // The list Metron carries comes before the phone, and the person before the list.
        listed = 5050
        now += 60_000
        vm.refresh(0L)
        settle { shown.updatedMs == now }
        assertEquals(5050 to true, shown.health!!.suppliedMah to shown.health!!.suppliedByList)
        assertEquals(5050, shown.health!!.designMah)
        assertEquals(86, shown.health!!.healthPercent)
        vm.enterCapacityWhenNew(4800)
        settle { shown.health!!.enteredMah == 4800 }
        assertEquals(4800, shown.health!!.designMah)
        assertEquals(90, shown.health!!.healthPercent)
        vm.enterCapacityWhenNew(null)
        settle { shown.health!!.enteredMah == null }
        assertEquals(5050, shown.health!!.designMah)
        // The battery measures far more than the list says: another variant, so the list does not count.
        listed = 3700
        now += 60_000
        vm.refresh(0L)
        settle { shown.updatedMs == now }
        assertEquals(6000 to false, shown.health!!.suppliedMah to shown.health!!.suppliedByList)
        job.cancel()
    }

    @Test
    fun chargesAndDischargesAreKeptAndMeasureTheCapacity() {
        access = UiFixtures.accessUsage
        // An invented 4000 mAh battery: 20 % to 70 % on the charger, then down to 40 % on battery.
        val steps = listOf(
            Triple(20, true, 800_000L), Triple(70, true, 2_800_000L), Triple(68, false, 2_720_000L), Triple(40, false, 1_600_000L),
            Triple(41, true, 1_640_000L),
        )
        for ((level, plugged, counter) in steps) {
            battery = battery.copy(levelPercent = level, plugged = plugged, chargeCounterUah = counter)
            runBlocking { repository.takeSnapshot(0L) }
            now += 30 * 60_000L
        }
        val kept = runBlocking { db.snapshots().capacityRuns() }.map { it.points to it.capacityMah }
        assertEquals(listOf(28 to 4000, 50 to 4000), kept)
        // The estimates outlive the readings they came from.
        runBlocking { repository.deleteOlderThan(now) }
        battery = battery.copy(levelPercent = 50, chargeCounterUah = 2_300_000L)
        runBlocking { repository.takeSnapshot(0L) }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector) { now }
        var shown = StartUiState()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        settle { shown.health != null }
        assertEquals(4000, shown.health!!.capacityMah)
        assertEquals(CapacitySource.RUNS, shown.health!!.capacitySource)
        assertEquals(2, shown.health!!.runs)
        job.cancel()

        // The runs say 80 % of 5022 mAh. A phone that reports clearly more is not believed, one that is close is.
        // Against 8000 mAh they say half: a counter that sees one of two cells, so the phone is believed.
        var reported = 90
        var design = 5022
        val reader = object : LiveReader {
            override fun services(fromMs: Long, toMs: Long) = emptyMap<String, ServiceState>()
            override fun backgroundRestricted(packageName: String): Boolean? = null
            override fun stateOfHealth() = reported
            override fun designCapacityMah() = design
        }
        for ((percent, whenNew, expected) in listOf(Triple(90, 5022, 80), Triple(84, 5022, 84), Triple(97, 8000, 97))) {
            reported = percent
            design = whenNew
            val measured = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector, reader) { now }
            var state = StartUiState()
            val collect = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { measured.state.collect { state = it } }
            settle { state.health != null }
            assertEquals(expected, state.health!!.healthPercent)
            assertEquals(expected == percent, state.health!!.reportedByBattery)
            collect.cancel()
        }
    }

    @Test
    fun halfTheCapacityAfterFewCyclesShowsNoPercentage() {
        access = UiFixtures.accessUsage
        // 1920 mAh at 64 % are 3000 mAh full, half of the 6000 the model has when new.
        battery = battery.copy(chargeCounterUah = 1_920_000L, cycleCount = 20)
        runBlocking { repository.takeSnapshot(0L) }
        var reported: Int? = null
        val reader = object : LiveReader {
            override fun services(fromMs: Long, toMs: Long) = emptyMap<String, ServiceState>()
            override fun backgroundRestricted(packageName: String): Boolean? = null
            override fun stateOfHealth() = reported
            override fun listedCapacityMah() = 6000
        }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector, reader) { now }
        var shown = StartUiState()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        settle { shown.health != null }
        assertEquals(null to true, shown.health!!.healthPercent to shown.health!!.halfCounted)
        fun reread(cycles: Int?) {
            battery = battery.copy(cycleCount = cycles)
            now += 60_000
            vm.refresh(0L)
            settle { shown.updatedMs == now }
        }
        // Unknown cycles are few cycles; a worn battery may well hold half.
        reread(null)
        assertEquals(null to true, shown.health!!.healthPercent to shown.health!!.halfCounted)
        reread(400)
        assertEquals(50 to false, shown.health!!.healthPercent to shown.health!!.halfCounted)
        // What the battery reports about itself is shown.
        reported = 98
        reread(20)
        assertEquals(98 to false, shown.health!!.healthPercent to shown.health!!.halfCounted)
        // Also where Android itself learned the half.
        db.openHelper.writableDatabase.execSQL("UPDATE snapshot SET learnedCapacityMah = 3000")
        reread(20)
        assertEquals(CapacitySource.LEARNED, shown.health!!.capacitySource)
        assertEquals(98 to false, shown.health!!.healthPercent to shown.health!!.halfCounted)
        db.openHelper.writableDatabase.execSQL("UPDATE snapshot SET learnedCapacityMah = NULL")
        // And so is the comparison with a capacity the person entered.
        reported = null
        vm.enterCapacityWhenNew(6000)
        reread(20)
        settle { shown.health!!.healthPercent != null }
        assertEquals(50 to false, shown.health!!.healthPercent to shown.health!!.halfCounted)
        vm.enterCapacityWhenNew(null)
        job.cancel()
    }

    @Test
    fun aCapacityNoBatteryHasIsNotShown() {
        access = UiFixtures.accessUsage
        battery = battery.copy(levelPercent = 100, chargeCounterUah = 10_000L)
        runBlocking { repository.takeSnapshot(0L) }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector) { now }
        var shown = StartUiState()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        settle { shown.health != null }
        assertEquals(null, shown.health!!.capacityMah)
        assertEquals(null, shown.health!!.capacitySource)
        job.cancel()
    }

    @Test
    fun kernelWakelocksUnderAMinuteAreLeftOut() {
        val all = mapOf("modem" to 59_999L, "wlan" to 60_000L, "alarmtimer" to 3_600_000L)
        assertEquals(listOf("alarmtimer" to 3_600_000L, "wlan" to 60_000L), largestKernelWakelocks(all).flatMap { it.names })
    }

    @Test
    fun aVpnThatRunsAllDayIsNoFinding() {
        access = UiFixtures.accessUsage
        usage = listOf(AppUsage("org.example.vpn", 0, 3 * 60 * 60_000L), AppUsage("org.example.music", 0, 3 * 60 * 60_000L))
        runBlocking { repository.takeSnapshot() }
        now += 2 * 60 * 60_000L
        val reader = object : LiveReader {
            override fun services(fromMs: Long, toMs: Long) = emptyMap<String, ServiceState>()
            override fun backgroundRestricted(packageName: String): Boolean? = null
            override fun isVpnApp(packageName: String) = packageName == "org.example.vpn"
        }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector, reader) { now }
        var shown = StartUiState()
        val job = kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        vm.refresh(0L)
        settle { shown.findings.isNotEmpty() }
        assertEquals(listOf("org.example.music"), shown.findings.map { it.key })
        assertEquals(listOf("org.example.music"), shown.report!!.findings.map { it.subject })
        job.cancel()
    }

    @Test
    fun aVpnThatRunsAllDayIsNotToldToStop() {
        access = UiFixtures.accessUsage
        runBlocking {
            for (ago in 1..63) {
                val day = today - ago
                db.days().keep(
                    DayEntity(day, "DEEP", "CHECKIN", 24 * 60 * 60_000L, 50, null, null, null, null, null, null, null, 4000.0, null, null, null),
                    listOf(
                        AppDayEntity(day, "org.example.vpn", 400.0, 0, 20 * 60 * 60_000L, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
                        AppDayEntity(day, "org.example.music", 40.0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
                    ),
                )
            }
            repository.takeSnapshot()
        }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        fun open(vpn: String?): () -> StartUiState {
            val reader = object : LiveReader {
                override fun services(fromMs: Long, toMs: Long) = emptyMap<String, ServiceState>()
                override fun backgroundRestricted(packageName: String): Boolean? = null
                override fun isVpnApp(packageName: String) = packageName == vpn
            }
            val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector, reader) { now }
            var shown = StartUiState()
            kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
            return { shown }
        }
        val other = open(null)
        settle { other().advice.isNotEmpty() }
        // To be restricted for running all the time, and its service to be ended for being above the limit every day.
        assertEquals(listOf(Rule.ALWAYS_BACKGROUND, Rule.OFTEN_OVER), other().advice.map { it.advice.rule })
        val vpn = open("org.example.vpn")
        settle { false }
        assertEquals(false, vpn().loading)
        assertEquals(emptyList<String>(), vpn().spans())
    }

    @Test
    fun aProtectedAppGetsNoRecommendation() {
        access = UiFixtures.accessUsage
        usage = emptyList()
        runBlocking {
            for (ago in 1..63) {
                val day = today - ago
                val bytes = if (ago <= 7) 100_000_000L else 10_000_000L
                db.days().keep(
                    DayEntity(day, "USAGE", null, 24 * 60 * 60_000L, 50, null, null, null, null, null, null, null, null, null, null, null),
                    listOf("org.example.music", "org.example.sync").map {
                        AppDayEntity(day, it, null, 0, 0, null, null, null, null, null, null, null, 0, 0, bytes)
                    },
                )
            }
            repository.takeSnapshot()
        }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        fun open(service: String?, needed: String?): () -> StartUiState {
            val reader = object : LiveReader {
                override fun services(fromMs: Long, toMs: Long) = emptyMap<String, ServiceState>()
                override fun backgroundRestricted(packageName: String): Boolean? = null
                override fun isAndroidService(packageName: String) = packageName == service
                override fun inUse() = setOfNotNull(needed)
            }
            val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector, reader) { now }
            var shown = StartUiState()
            kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
            return { shown }
        }
        val both = open(null, null)
        settle { both().spans().size == 2 }
        val service = open("org.example.sync", null)
        settle { service().spans().isNotEmpty() }
        assertEquals(listOf("music WEEK"), service().spans())
        val needed = open(null, "org.example.sync")
        settle { needed().spans().isNotEmpty() }
        assertEquals(listOf("music WEEK"), needed().spans())
    }

    @Test
    fun theSignalRecommendationStaysWhateverIsProtected() {
        access = UiFixtures.accessUsage
        usage = emptyList()
        val hour = 60 * 60_000L
        runBlocking {
            for (ago in 1..63) {
                db.days().keep(
                    DayEntity(today - ago, "USAGE", null, 24 * hour, 50, null, null, null, null, 3 * hour, 3 * hour, 12 * hour, null, null, null, null),
                    emptyList(),
                )
            }
            repository.takeSnapshot()
        }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val reader = object : LiveReader {
            override fun services(fromMs: Long, toMs: Long) = emptyMap<String, ServiceState>()
            override fun backgroundRestricted(packageName: String): Boolean? = null
            override fun isAndroidService(packageName: String) = true
            override fun setsAlarms(packageName: String) = true
        }
        val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector, reader) { now }
        var shown = StartUiState()
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        settle { shown.advice.isNotEmpty() }
        assertEquals(listOf("system LONG"), shown.spans())
    }

    /** Restricted in Android's settings, with or without Metron: there is nothing left to restrict. */
    @Test
    fun anAppRestrictedAlreadyIsNotAdvisedToBeRestricted() {
        access = UiFixtures.accessUsage
        usage = emptyList()
        runBlocking { repository.takeSnapshot() }
        for (ago in 1..63) runBlocking {
            val power = if (ago <= 7) 900.0 else 100.0
            db.days().keep(
                DayEntity(today - ago, "DEEP", "CHECKIN", 24 * 60 * 60_000L, 50, null, null, null, null, null, null, null, 2000.0, null, null, null),
                listOf(AppDayEntity(today - ago, "org.example.sync", power, 0, 0, null, null, null, null, null, null, null, 0, 0, 0)),
            )
        }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        fun open(restricted: Boolean): () -> StartUiState {
            val reader = object : LiveReader {
                override fun services(fromMs: Long, toMs: Long) = emptyMap<String, ServiceState>()
                override fun backgroundRestricted(packageName: String) = restricted
            }
            val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector, reader) { now }
            var shown = StartUiState()
            kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
            return { shown }
        }
        val free = open(false)
        settle { free().advice.isNotEmpty() }
        assertEquals(Setting.BACKGROUND_USE, free().advice.first().advice.setting)
        val restricted = open(true)
        settle { restricted().adviceMissingDays != null }
        assertEquals(false, restricted().loading)
        assertEquals(emptyList<AdviceUi>(), restricted().advice.filter { it.advice.setting == Setting.BACKGROUND_USE })
    }

    private val phone = InventedPhone()
    private var vpnApp: String? = null
    private var shared = emptyList<String>()

    private fun open(state: AccessState = shizuku()): Pair<MainViewModel, () -> StartUiState> {
        access = state
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val reader = object : LiveReader {
            override fun services(fromMs: Long, toMs: Long) = emptyMap<String, ServiceState>()
            override fun backgroundRestricted(packageName: String): Boolean? = null
            override fun isVpnApp(packageName: String) = packageName == vpnApp
        }
        val control = SettingControl(
            "de.wg.metron", reader, { if (it == "org.example.sync") 10123 else null }, packagesOf = { shared }, shell = phone,
        ) {}
        val vm = MainViewModel(
            context as android.app.Application, SavedStateHandle(), repository, detector, reader,
            changes = SettingChanges(repository, control) { now }, clock = { now },
        )
        var shown = StartUiState()
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        vm.refresh()
        return vm to { shown }
    }

    private fun shizuku() = UiFixtures.accessUsage.copy(shizukuInstalled = true, shizukuRunning = true, shizukuPermitted = true)

    /** Far more data in the background this week than before: the recommendation is to block it. */
    private fun busyWeek() {
        usage = emptyList()
        runBlocking {
            for (ago in 1..63) {
                val bytes = if (ago <= 7) 100_000_000L else 10_000_000L
                db.days().keep(
                    DayEntity(today - ago, "USAGE", null, 24 * 60 * 60_000L, 50, null, null, null, null, null, null, null, null, null, null, null),
                    listOf(AppDayEntity(today - ago, "org.example.sync", null, 0, 0, null, null, null, null, null, null, null, 0, 0, bytes)),
                )
            }
            repository.takeSnapshot()
        }
    }

    @Test
    fun theAppPageWaitsForTheValues() {
        // The reading of the week is taken at the level the page is to show.
        access = shizuku()
        busyWeek()
        val (vm, _) = open()
        val pages = mutableListOf<AppDetailUi>()
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) {
            vm.appDetail("org.example.sync").collect { pages += it }
        }
        settle { pages.isNotEmpty() }
        assertEquals(Level.USAGE, pages.first().level)
    }

    @Test
    fun theAppPageHasTheRecommendationAndWhatWasHiddenComesBack() {
        busyWeek()
        val (vm, state) = open()
        var page: AppDetailUi? = null
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) {
            vm.appDetail("org.example.sync").collect { page = it }
        }
        // Whether Shizuku can change something is read beside the advice and may arrive after it.
        settle { page?.advice?.let { it.rows.isNotEmpty() && it.canChange } == true }
        val row = page!!.advice.rows.single()
        assertEquals(state().advice.single(), row)
        assertTrue(page!!.advice.canChange)

        vm.hideAdvice(row)
        settle { page!!.advice.hiddenIds.isNotEmpty() }
        assertEquals(emptyList<AdviceUi>(), page!!.advice.rows)
        assertEquals(NoAdvice.HIDDEN, noAdvice(page!!))

        vm.showHidden(page!!.advice.hiddenFindings, page!!.advice.hiddenIds)
        settle { page!!.advice.rows.isNotEmpty() }
        assertEquals(listOf(row), page!!.advice.rows)
        assertEquals(emptyList<Long>(), page!!.advice.hiddenIds)
    }

    @Test
    fun theAppPageTakesWhatIsAboutItsAppTheShortestSpanFirst() {
        val (today, week, long) = UiFixtures.appAdvised.advice.rows
        val other = week.copy(advice = week.advice.copy(subject = "org.example.music"))
        val state = StartUiState(advice = listOf(long, other, week, today))
        assertEquals(listOf(today, week, long), appAdvice(state, "org.example.pods").rows)
    }

    private fun asked(vm: MainViewModel, step: ChangeStep) = settle { vm.change.value?.step == step }

    @Test
    fun aChangeIsKeptMeasuredAndTakenBack() {
        busyWeek()
        val (vm, state) = open()
        settle { state().advice.isNotEmpty() }
        assertTrue(state().canChange)
        val advice = state().advice.single()
        val results = mutableListOf<ChangeResult>()
        vm.askChange(advice, advice.advice.setting!!) { _, r -> results += r }
        asked(vm, ChangeStep.ASK)
        vm.confirmChange { _, r -> results += r }
        vm.confirmChange { _, r -> results += r }
        settle { state().changes.isNotEmpty() && state().advice.isEmpty() }
        assertEquals(listOf<ChangeResult>(ChangeResult.Done(SettingState.RESTRICTED)), results)
        val change = state().changes.single()
        assertTrue(change.certain)
        assertTrue(change.follow!!.result is FollowResult.Measuring)
        assertEquals(emptyList<Any>(), state().followed)

        vm.askTakeBack(change) { _, r -> results += r }
        asked(vm, ChangeStep.ASK)
        vm.confirmChange { _, r -> results += r }
        settle { state().changes.isEmpty() && state().advice.isNotEmpty() }
        assertEquals(ChangeResult.Done(SettingState.ALLOWED), results.last())
        assertFalse(phone.blocked)
    }

    @Test
    fun whatIsSetBackAlreadyIsTakenBackWithoutAQuestion() {
        busyWeek()
        runBlocking {
            val id = repository.startChange(SettingChangeEntity(0, "BACKGROUND_USE", "org.example.sync", now, "ALLOWED", "RESTRICTED"))
            repository.finishChange(id, "RESTRICTED", null)
            phone.run(CommandId.BACKGROUND_OP_IGNORE, null)
            phone.run(CommandId.RESTRICTION_LEVEL, null)
            // Set back by hand; the level follows two readings later.
            phone.lag = 2
            phone.run(CommandId.BACKGROUND_OP_ALLOW, null)
        }
        val (vm, state) = open()
        settle { state().changes.isNotEmpty() }
        val steps = mutableListOf<ChangeStep>()
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) {
            vm.change.collect { it?.let { change -> steps += change.step } }
        }
        val results = mutableListOf<ChangeResult>()
        vm.askTakeBack(state().changes.single()) { _, r -> results += r }
        settle { results.isNotEmpty() }
        assertEquals(listOf<ChangeResult>(ChangeResult.Done(SettingState.ALLOWED)), results)
        assertEquals(listOf(ChangeStep.READING, ChangeStep.WORKING), steps)
    }

    @Test
    fun whatIsLiftedInAndroidIsNoLongerFollowedAndIsAdvisedAgain() {
        busyWeek()
        val (vm, state) = open()
        settle { state().advice.isNotEmpty() }
        vm.askChange(state().advice.single(), Setting.BACKGROUND_DATA) { _, _ -> }
        asked(vm, ChangeStep.ASK)
        vm.confirmChange { _, _ -> }
        settle { vm.change.value == null && state().changes.singleOrNull()?.certain == true }
        assertEquals(emptyList<AdviceUi>(), state().advice)
        phone.blocked = false
        vm.checkChanges()
        settle { state().changes.isEmpty() && state().advice.isNotEmpty() }
        assertEquals(emptyList<ChangedUi>(), state().changes)
        assertEquals(1, state().advice.size)
    }

    /** Android answers something Metron does not know; the way back must not be closed for that. */
    @Test
    fun aChangeCanBeTakenBackWhateverAppliesNow() {
        busyWeek()
        runBlocking {
            val id = repository.startChange(SettingChangeEntity(0, "BACKGROUND_USE", "org.example.sync", now, "ALLOWED", "RESTRICTED"))
            repository.finishChange(id, "RESTRICTED", null)
        }
        phone.mode = "something new"
        val (vm, state) = open()
        settle { state().changes.isNotEmpty() }
        vm.askTakeBack(state().changes.single()) { _, _ -> }
        asked(vm, ChangeStep.ASK)
        assertNull(vm.change.value!!.from)
        val results = mutableListOf<ChangeResult>()
        vm.confirmChange { _, r -> results += r }
        settle { results.isNotEmpty() }
        assertEquals(listOf<ChangeResult>(ChangeResult.Done(SettingState.ALLOWED)), results)
    }

    /** Set back in Android's settings, opened from the question itself. */
    @Test
    fun closingAQuestionLooksWhatWasLiftedMeanwhile() {
        busyWeek()
        val (vm, state) = open()
        settle { state().advice.isNotEmpty() }
        vm.askChange(state().advice.single(), Setting.BACKGROUND_DATA) { _, _ -> }
        asked(vm, ChangeStep.ASK)
        vm.confirmChange { _, _ -> }
        settle { vm.change.value == null && state().changes.singleOrNull()?.certain == true }
        vm.askTakeBack(state().changes.single()) { _, _ -> }
        asked(vm, ChangeStep.ASK)
        phone.blocked = false
        vm.checkChanges()
        vm.dismissChange()
        settle { state().changes.isEmpty() }
        assertEquals(emptyList<ChangedUi>(), state().changes)
    }

    @Test
    fun theQuestionNamesTheAppsSharingTheAppId() {
        installApps(context, "org.example.store")
        shared = listOf("org.example.sync", "org.example.store")
        busyWeek()
        val (vm, state) = open()
        settle { state().advice.isNotEmpty() }
        vm.askChange(state().advice.single(), Setting.BACKGROUND_DATA) { _, _ -> }
        asked(vm, ChangeStep.ASK)
        assertEquals(listOf("org.example.store"), vm.change.value!!.others)
    }

    @Test
    fun withoutShizukuNothingCanBeChanged() {
        busyWeek()
        val (_, state) = open(UiFixtures.accessUsage)
        settle { state().advice.isNotEmpty() }
        assertFalse(state().canChange)
    }

    @Test
    fun nothingIsChangedBeforeTheQuestionIsConfirmed() {
        busyWeek()
        val (vm, state) = open()
        settle { state().advice.isNotEmpty() }
        vm.askChange(state().advice.single(), Setting.BACKGROUND_DATA) { _, _ -> }
        asked(vm, ChangeStep.ASK)
        assertEquals(emptyList<CommandId>(), phone.writes)
        vm.dismissChange()
        assertNull(vm.change.value)
        vm.confirmChange { _, _ -> }
        assertEquals(emptyList<CommandId>(), phone.writes)
    }

    @Test
    fun aProtectedAppIsNeverChanged() {
        busyWeek()
        val (vm, state) = open()
        settle { state().advice.isNotEmpty() }
        val advice = state().advice.single()
        vpnApp = "org.example.sync"
        val results = mutableListOf<ChangeResult>()
        vm.askChange(advice, Setting.BACKGROUND_DATA) { _, r -> results += r }
        asked(vm, ChangeStep.ASK)
        vm.confirmChange { _, r -> results += r }
        settle { results.isNotEmpty() }
        assertEquals(ChangeResult.Failed(ChangeProblem.PROTECTED), results.single())
        assertEquals(emptyList<CommandId>(), phone.writes)
    }

    @Test
    fun whatIsAlreadyRestrictedByMetronIsNotAdvisedAgain() {
        busyWeek()
        runBlocking {
            val id = repository.startChange(SettingChangeEntity(0, "BACKGROUND_DATA", "org.example.sync", now, "ALLOWED", "RESTRICTED"))
            repository.finishChange(id, "RESTRICTED", null)
        }
        val (_, state) = open()
        settle { state().changes.isNotEmpty() }
        assertEquals(emptyList<AdviceUi>(), state().advice)
    }

    @Test
    fun aVpnGetsNoRecommendationForTheWeekOrForToday() {
        access = UiFixtures.accessUsage
        usage = emptyList()
        runBlocking {
            for (ago in 1..63) {
                val day = today - ago
                val bytes = if (ago <= 7) 100_000_000L else 10_000_000L
                db.days().keep(
                    DayEntity(day, "USAGE", null, 24 * 60 * 60_000L, 50, null, null, null, null, null, null, null, null, null, null, null),
                    listOf("org.example.vpn", "org.example.sync").map {
                        AppDayEntity(day, it, null, 0, 0, null, null, null, null, null, null, null, 0, 0, bytes)
                    },
                )
            }
            repository.takeSnapshot()
            now += 2 * 60 * 60_000L
            traffic = listOf(UidTraffic(VPN_UID, 100_000_000L, 0, 100_000_000L, 0))
            repository.takeSnapshot(0L)
        }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        fun open(vpn: String?): () -> StartUiState {
            val reader = object : LiveReader {
                override fun services(fromMs: Long, toMs: Long) = emptyMap<String, ServiceState>()
                override fun backgroundRestricted(packageName: String): Boolean? = null
                override fun isVpnApp(packageName: String) = packageName == vpn
            }
            val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector, reader) { now }
            var shown = StartUiState()
            kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
            return { shown }
        }
        val other = open(null)
        settle { other().spans().size == 2 }
        assertEquals(listOf("sync WEEK", "vpn TODAY"), other().spans().sorted())
        val vpn = open("org.example.vpn")
        settle { vpn().spans().isNotEmpty() }
        assertEquals(listOf("sync WEEK"), vpn().spans())
        assertEquals(listOf("org.example.vpn"), vpn().findings.map { it.key })
    }

    private fun day(epochDay: Long) = DayEntity(
        epochDay, "BASIC", null, 0, 0, null, null, null, null, null, null, null, null, null, null, null,
    )

    private fun keptDays() = runBlocking { db.days().days(0, Long.MAX_VALUE).map { it.epochDay } }

    @Test
    fun shorteningDropsOldDaysAndLengtheningDropsNone() {
        val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        runBlocking { listOf(today - 200, today - 1).forEach { db.days().keep(day(it), emptyList()) } }
        val viewModel = restartWith(UiFixtures.accessBasic, UiFixtures.accessBasic)
        viewModel.keepDaysFor(1825)
        settle { false }
        assertEquals(listOf(today - 200, today - 1), keptDays())
        viewModel.keepDaysFor(90)
        settle { keptDays().size == 1 }
        assertEquals(listOf(today - 1), keptDays())
    }

    private val today get() = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    /**
     * Nine weeks of invented days in which two apps send ten times their usual data in the last one; the music app
     * also has a finding today.
     */
    private fun advised(): Pair<MainViewModel, () -> StartUiState> {
        access = UiFixtures.accessUsage
        usage = listOf(AppUsage("org.example.music", 0, 3 * 60 * 60_000L))
        runBlocking {
            for (ago in 1..63) {
                val day = today - ago
                val bytes = if (ago <= 7) 100_000_000L else 10_000_000L
                db.days().keep(
                    DayEntity(day, "USAGE", null, 24 * 60 * 60_000L, 50, null, null, null, null, null, null, null, null, null, null, null),
                    listOf("org.example.music", "org.example.sync").map {
                        AppDayEntity(day, it, null, 0, 0, null, null, null, null, null, null, null, 0, 0, bytes)
                    },
                )
            }
            repository.takeSnapshot()
            now += 2 * 60 * 60_000L
            repository.takeSnapshot(0L)
        }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector) { now }
        var shown = StartUiState()
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
        settle { shown.advice.size == 3 }
        return vm to { shown }
    }

    private fun StartUiState.spans() = advice.map { it.advice.subject.removePrefix("org.example.") + " " + it.advice.span }

    // Each action once: the service of the music app today, its data in the week.
    private val both = listOf("music TODAY", "music WEEK", "sync WEEK")
    private val withoutSync = listOf("music TODAY", "music WEEK")

    @Test
    fun whatWasFollowedIsMeasuredUntilItIsEnded() {
        val (vm, shown) = advised()
        assertEquals(both, shown().spans())
        var id = 0L
        vm.follow(shown().advice[2]) { id = it }
        settle { shown().followed.size == 1 && id > 0 }
        assertEquals(withoutSync, shown().spans())
        assertEquals(FollowResult.Measuring::class, shown().followed.single().result::class)
        vm.endReaction(id)
        settle { shown().followed.isEmpty() }
        assertEquals(both, shown().spans())
        vm.resumeReaction(id)
        settle { shown().followed.size == 1 }
        assertEquals(withoutSync, shown().spans())
        vm.endReaction(id)
        settle { shown().followed.isEmpty() }
        // The finding of today goes with its recommendation; what the week asks of the same app stays.
        vm.follow(shown().advice[0]) { id = it }
        settle { shown().findings.isEmpty() }
        assertEquals(emptyList<FindingKind>(), shown().findings.map { it.kind })
        assertEquals(listOf("music WEEK", "sync WEEK"), shown().spans().sorted())
        vm.endReaction(id)
        settle { shown().findings.isNotEmpty() }
        assertEquals(both, shown().spans())
    }

    @Test
    fun aHiddenWeekComesBackAfterSevenDays() {
        val (vm, shown) = advised()
        var id = 0L
        vm.hideAdvice(shown().advice[2]) { id = it }
        settle { shown().advice.size == 2 && id > 0 }
        assertEquals(withoutSync, shown().spans())
        val kept = runBlocking { db.days().observeReactions().first() }.single()
        fun hiddenFor(days: Long) = runBlocking {
            repository.endReaction(id)
            id = repository.react(kept.copy(id = 0, epochDay = today - days))
        }
        hiddenFor(6)
        settle { false }
        assertEquals(withoutSync, shown().spans())
        hiddenFor(7)
        settle { shown().advice.size == 3 }
        assertEquals(both, shown().spans())
    }

    @Test
    fun whatIsCalledFineIsGoneForEverySpan() {
        val (vm, shown) = advised()
        vm.fineAdvice(shown().advice[0])
        settle { shown().advice.size == 1 }
        assertEquals(listOf("sync WEEK"), shown().spans())
        assertEquals(emptyList<FindingKind>(), shown().findings.map { it.kind })
    }

    @Test
    fun whatAndroidSaysNowDecidesAboutUnusedAndExemptApps() {
        access = UiFixtures.accessUsage
        usage = emptyList()
        val hour = 60 * 60_000L
        fun row(day: Long, name: String, power: Double, cpu: Long) =
            AppDayEntity(day, "org.example.$name", power, 0, 0, cpu, 0, 0, 0, 0, 0, 0, 0, 0, 0)
        runBlocking {
            for (ago in 1..28) {
                val day = today - ago
                db.days().keep(
                    DayEntity(day, "DEEP", "CHECKIN", 24 * hour, 50, null, null, null, null, null, null, null, 1000.0, null, null, null),
                    listOf(row(day, "music", 100.0, 3 * hour), row(day, "sync", 1.0, 0)),
                )
            }
            repository.takeSnapshot()
        }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        fun rules(system: Boolean = false, exempt: Boolean = true, opened: Set<String> = emptySet(), installed: Long = 0): List<Rule> {
            val reader = object : LiveReader {
                override fun services(fromMs: Long, toMs: Long) = emptyMap<String, ServiceState>()
                override fun backgroundRestricted(packageName: String): Boolean? = null
                override fun isSystemApp(packageName: String) = system
                override fun hasLauncherIcon(packageName: String) = true
                override fun batteryExempt(packageName: String) = exempt
                override fun shownSince(sinceMs: Long) = opened
                override fun installedMs(packageName: String) = installed
            }
            val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector, reader) { now }
            var shown = StartUiState()
            kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { vm.state.collect { shown = it } }
            settle { shown.advice.isNotEmpty() }
            return shown.advice.map { it.advice.rule }
        }
        assertEquals(listOf(Rule.UNUSED, Rule.OFTEN_OVER, Rule.UNRESTRICTED), rules())
        // The exemption was ended in Android's settings.
        assertEquals(listOf(Rule.UNUSED, Rule.OFTEN_OVER), rules(exempt = false))
        // Opened on the charger, which the daily values do not see: it runs all the time, but it is used.
        assertEquals(
            listOf(Rule.ALWAYS_BACKGROUND, Rule.OFTEN_OVER, Rule.UNRESTRICTED), rules(opened = setOf("org.example.music")),
        )
        assertEquals(listOf(Rule.ALWAYS_BACKGROUND, Rule.OFTEN_OVER), rules(system = true))
        // Installed a week ago: nobody can say it was not used for four weeks.
        assertFalse(Rule.UNUSED in rules(installed = now - 7L * 24 * 60 * 60 * 1000))
        // Who follows or hides stopping the app after a finding of today is not asked for it again by the days before.
        for (kind in listOf("FOLLOWED", "HIDDEN")) {
            val answered = ReactionEntity(
                kind = kind, span = "TODAY", rule = "FINDING", finding = "STUCK_WAKELOCK", metric = "WAKELOCK",
                subject = "org.example.music", atMs = now, epochDay = today, measured = 1.0, normal = null,
            )
            val id = runBlocking { repository.react(answered) }
            assertEquals(kind, listOf(Rule.UNUSED, Rule.UNRESTRICTED), rules())
            runBlocking { repository.endReaction(id) }
        }
    }

    @Test
    fun aRemovedAppGetsNoRecommendationAndIsNotCounted() {
        val (vm, shown) = advised()
        assertEquals(3, openCount(shown()))
        vm.follow(shown().advice[2])
        settle { shown().followed.size == 1 }
        remove("music")
        remove("sync")
        // Robolectric does not count changes of packages, so a new view model asks again who is installed.
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val again = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector) { now }
        var after = StartUiState()
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.Unconfined) { again.state.collect { after = it } }
        settle { after.followed.size == 1 }
        assertEquals(emptyList<String>(), after.spans())
        assertEquals(emptyList<String>(), after.findings.map { it.key })
        assertEquals(0, openCount(after))
        // What was followed stays, and the report still names the finding.
        assertEquals(listOf("org.example.sync"), after.followed.map { it.subject })
        assertEquals(listOf("org.example.music"), after.report!!.findings.map { it.subject })
    }

    @Test
    fun shorteningWorksOutAgainWhatWasFollowed() {
        val (vm, shown) = advised()
        runBlocking {
            for (ago in 80L..110L) {
                val bytes = if (ago > 90) 100_000_000L else 10_000_000L
                db.days().keep(
                    DayEntity(today - ago, "USAGE", null, 24 * 60 * 60_000L, 50, null, null, null, null, null, null, null, null, null, null, null),
                    listOf(AppDayEntity(today - ago, "org.example.sync", null, 0, 0, null, null, null, null, null, null, null, 0, 0, bytes)),
                )
            }
            repository.react(
                ReactionEntity(kind = "FOLLOWED", span = "WEEK", rule = "MORE_DATA", finding = null, metric = "BACKGROUND_DATA",
                    subject = "org.example.sync", atMs = 0, epochDay = today - 111, measured = 100_000_000.0 / 24, normal = null),
            )
        }
        settle { shown().followed.size == 1 }
        assertEquals(FollowResult.Same::class, shown().followed.single().result::class)
        vm.keepDaysFor(90)
        settle { shown().followed.single().result is FollowResult.Less }
        assertEquals(FollowResult.Less::class, shown().followed.single().result::class)
    }

    @Test
    fun aSecondSnapshotOfTheDayDoesNotWorkTheWeeksOutAgain() {
        val (vm, shown) = advised()
        fun weekQueries() = statements.count { it.startsWith("SELECT app_day.appKey") }
        val before = weekQueries()
        assertEquals(1, before)
        now += 61_000
        vm.refresh(0L)
        settle { shown().updatedMs == now }
        assertEquals(now, shown().updatedMs)
        assertEquals(both, shown().spans())
        assertEquals(before, weekQueries())
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.data.AccessState
import de.wg.metron.data.AppUsage
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DeepSource
import de.wg.metron.data.DumpFailure
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.data.UidTraffic
import java.io.File
import kotlinx.coroutines.test.runTest
import de.wg.metron.core.analysis.Capacity
import de.wg.metron.core.analysis.ChargeReading
import de.wg.metron.core.analysis.PowerSource
import de.wg.metron.core.checkin.SignalTimes
import de.wg.metron.ui.SnapshotMapping
import de.wg.metron.data.InstalledApp
import org.junit.Assert.assertArrayEquals
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SnapshotRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val lastCheckin = File(context.cacheDir, "last-checkin-test.txt").also { it.delete() }
    private val exports = File(context.cacheDir, "exports-test").also { it.deleteRecursively(); it.mkdirs() }
    private val libRePods = File("../core/src/test/resources/checkin/librepods.txt").readText()
    private var now = 1_766_400_000_000L
    private var elapsed = 5_000_000L
    private var boot: String? = null
    private val usageFrom = ArrayList<Long>()
    private val usageTo = ArrayList<Long>()
    private var accessTakesMs = 0L
    private var usageTakesMs = 0L
    /** Answers of the next checkin commands, before the usual one. */
    private val checkins = ArrayDeque<DumpResult>()
    private var checkinReads = 0
    /** An Android without battery-only values: the charge comes from the checkin. */
    private var usageDump: DumpResult =
        DumpResult.Success("Estimated power use (mAh):\n  Capacity: 4000", DeepSource.ADB_GRANT, 100)

    private val basic = AccessState(false, false, false, false, false, false, false)
    private val usage = AccessState(true, false, false, false, false, false, false)
    private val deep = AccessState(true, true, true, true, false, false, false)

    @After
    fun close() = db.close()

    private var plugged = false
    private var levelPercent = 64
    private var screenOn = false
    private var usageReads = 0

    private fun battery() = BatteryReading(now, 64, 3_000_000, -200_000, -180_000, 300, 3900, false, 3, 2, 582, false)
        .copy(plugged = plugged, levelPercent = levelPercent, screenOn = screenOn)

    private fun repo(
        access: AccessState, dump: DumpResult = DumpResult.Success(libRePods, DeepSource.ADB_GRANT, 900),
        noteTips: suspend (Long) -> Unit = {},
    ) =
        SnapshotRepository(
            db = db,
            readBattery = ::battery,
            readAccess = { pass(accessTakesMs); access },
            readUsage = { from, to ->
                pass(usageTakesMs)
                usageFrom += from
                usageTo += to
                listOf(AppUsage("org.example.player", 60_000, 1_800_000))
            },
            readTraffic = { _, _ -> listOf(UidTraffic(10123, 5_000, 7_000, 4_000, 1_000), UidTraffic(1000, 10, 20, 0, 0)) },
            dumpsys = object : DumpsysRunner {
                override suspend fun batterystatsCheckin() = (checkins.removeFirstOrNull() ?: dump).also { checkinReads++ }
                override suspend fun batterystatsUsage() = usageDump.also { usageReads++ }
            },
            packagesForUid = { if (it == 10123) listOf("org.example.player") else emptyList() },
            lastCheckinFile = lastCheckin,
            exportDirectory = exports,
            clock = { now },
            elapsedRealtime = { elapsed },
            bootId = { boot },
            noteTips = noteTips,
        )

    @Test
    fun theTipsAreNotedOnceForEachStoredSnapshot() = runTest {
        val noted = ArrayList<Pair<Long, Int>>()
        val repo = repo(basic, noteTips = { noted += it to db.snapshots().count() })
        repo.takeSnapshot()
        assertEquals(SnapshotOutcome.Skipped, repo.takeSnapshot())
        assertEquals(listOf(now to 1), noted)
    }

    @Test
    fun aFailingNoteOfTheTipsKeepsTheSnapshot() = runTest {
        val outcome = repo(basic, noteTips = { throw SecurityException("invented") }).takeSnapshot()
        assertTrue(outcome is SnapshotOutcome.Saved)
        assertEquals(1, db.snapshots().count())
    }

    @Test
    fun basicWritesOnlyTheSnapshot() = runTest {
        val outcome = repo(basic).takeSnapshot() as SnapshotOutcome.Saved
        val dao = db.snapshots()
        assertEquals(1, dao.count())
        assertEquals("BASIC", dao.latest()!!.accessLevel)
        assertEquals(64, dao.latest()!!.levelPercent)
        assertTrue(dao.uidTotals(outcome.snapshotId).isEmpty())
        assertTrue(dao.appUsage(outcome.snapshotId).isEmpty())
        assertTrue(dao.systemTotals(outcome.snapshotId).isEmpty())
    }

    @Test
    fun usageWritesAppRowsWithTraffic() = runTest {
        val outcome = repo(usage).takeSnapshot() as SnapshotOutcome.Saved
        val rows = db.snapshots().appUsage(outcome.snapshotId).associateBy { it.packageName }
        assertEquals(1_800_000L, rows["org.example.player"]!!.foregroundServiceMs)
        assertEquals(4_000L, rows["org.example.player"]!!.mobileBackgroundBytes)
        assertEquals(10L, rows["android"]!!.mobileBytes)
    }

    @Test
    fun deepWritesUidTotalsFromTheDump() = runTest {
        val outcome = repo(deep).takeSnapshot() as SnapshotOutcome.Saved
        val dao = db.snapshots()
        val pods = dao.uidTotals(outcome.snapshotId).single { it.uid == 10150 }
        assertEquals(8_520_000L, pods.cpuMs)
        assertEquals("me.kavishdevar.librepods", pods.packages)
        assertEquals("android", dao.uidTotals(outcome.snapshotId).single { it.uid == 1000 }.packages)
        val snapshot = dao.latest()!!
        assertEquals("ADB_GRANT", snapshot.deepSource)
        assertEquals(19_200_000L, snapshot.screenOffMs)
        assertNull(snapshot.checkinFailure)
        assertTrue(dao.systemTotals(outcome.snapshotId).any { it.kind == SystemTotalEntity.COMPONENT && it.name == "scrn" })
        assertEquals(libRePods, lastCheckin.readText())
    }

    @Test
    fun aFailedDumpStillSavesTheSnapshot() = runTest {
        val outcome = repo(deep, DumpResult.Failure(DumpFailure.REFUSED, "Permission Denial")).takeSnapshot() as SnapshotOutcome.Saved
        assertEquals("REFUSED", outcome.checkinFailure)
        assertEquals("REFUSED", db.snapshots().latest()!!.checkinFailure)
        assertTrue(db.snapshots().uidTotals(outcome.snapshotId).isEmpty())
    }

    @Test
    fun aSecondCallWithinFiveMinutesIsSkipped() = runTest {
        val r = repo(basic)
        assertTrue(r.takeSnapshot() is SnapshotOutcome.Saved)
        now += 4 * 60 * 1000
        assertEquals(SnapshotOutcome.Skipped, r.takeSnapshot())
        now += 2 * 60 * 1000
        assertTrue(r.takeSnapshot() is SnapshotOutcome.Saved)
        assertEquals(2, db.snapshots().count())
    }

    /** Time passes: both clocks move; setting the clock moves only [now]. */
    private fun pass(ms: Long) {
        now += ms
        elapsed += ms
    }

    private suspend fun times() = db.snapshots().between(0, Long.MAX_VALUE).map { it.timeMs }

    @Test
    fun aClockSetForwardAndBackLeavesTheRowsInOrder() = runTest {
        boot = "a"
        val r = repo(usage)
        val start = now
        r.takeSnapshot(0)
        pass(TEN_MINUTES)
        now += HOUR
        r.takeSnapshot(0)
        assertEquals(listOf(start + HOUR, start + HOUR + TEN_MINUTES), times())
        pass(TEN_MINUTES)
        now -= HOUR
        val last = r.takeSnapshot(0) as SnapshotOutcome.Saved
        assertEquals(listOf(start, start + TEN_MINUTES, start + 2 * TEN_MINUTES), times())
        assertEquals(last.snapshotId, db.snapshots().latest()!!.id)
        // The app usage of each row begins where the row before it ends: nothing counts twice.
        assertEquals(listOf(start + HOUR, start + TEN_MINUTES), usageFrom.drop(1))
    }

    @Test
    fun aClockSetBackMovesTheRowsAndCapacityRunsAlong() = runTest {
        boot = "a"
        val r = repo(basic)
        val start = now
        r.takeSnapshot(0)
        db.snapshots().keepRuns(listOf(CapacityRunEntity(start, 20, 4000)))
        pass(TEN_MINUTES)
        now -= HOUR
        r.takeSnapshot(0)
        assertEquals(listOf(start - HOUR, start + TEN_MINUTES - HOUR), times())
        assertEquals(listOf(start - HOUR), db.snapshots().capacityRuns().map { it.endMs })
    }

    @Test
    fun aRowOfAnotherStartInTheFutureStaysButIsNotTheNewest() = runTest {
        val start = now
        boot = "old"
        now += HOUR
        repo(basic).takeSnapshot(0)
        boot = "a"
        now = start
        elapsed = 60_000
        // It does not hold back the next one.
        assertTrue(repo(basic).takeSnapshot() is SnapshotOutcome.Saved)
        assertEquals(start, db.snapshots().latest()!!.timeMs)
        assertEquals(listOf(start + HOUR, start), times())
        // Still so when the clock has caught up with it.
        pass(2 * HOUR)
        repo(basic).takeSnapshot(0)
        assertEquals(listOf(start, start + 2 * HOUR), db.snapshots().between(0, Long.MAX_VALUE).withoutWrongTimes().map { it.timeMs })
    }

    @Test
    fun theUsageOfASnapshotBeginsWhereTheOneBeforeEnded() = runTest {
        accessTakesMs = 5_000
        val r = repo(usage)
        repeat(3) { r.takeSnapshot(0); pass(TEN_MINUTES) }
        assertEquals(usageTo.dropLast(1), usageFrom.drop(1))
        assertEquals(usageTo, times())
    }

    @Test
    fun aSmallCorrectionOfTheClockChangesNoRow() = runTest {
        boot = "a"
        val r = repo(basic)
        val start = now
        r.takeSnapshot(0)
        pass(TEN_MINUTES)
        now += 1_500
        r.takeSnapshot(0)
        assertEquals(listOf(start, start + TEN_MINUTES + 1_500), times())
    }

    @Test
    fun theBatteryOnlyChargeIsStored() = runTest {
        val checkin = File("../core/src/test/resources/checkin/usage-window.txt").readText()
        usageDump = DumpResult.Success(File("../core/src/test/resources/usage/window.txt").readText(), DeepSource.ADB_GRANT, 100)
        val outcome = repo(deep, DumpResult.Success(checkin, DeepSource.ADB_GRANT, 900)).takeSnapshot() as SnapshotOutcome.Saved
        val dao = db.snapshots()
        assertEquals("USAGE", dao.latest()!!.powerSource)
        assertEquals(200.0, dao.latest()!!.usageDrainMah!!, 0.0)
        val sync = dao.uidTotals(outcome.snapshotId).single { it.uid == 10100 }
        assertEquals(80.0, sync.powerMah, 0.001)
        assertEquals("mobile_radio=70.0\ncpu=10.0", sync.components)
        val read = SnapshotMapping.toData(dao.latest()!!, dao.uidTotals(outcome.snapshotId), emptyList(), dao.systemTotals(outcome.snapshotId))
        assertEquals(PowerSource.USAGE, read.device!!.powerSource)
        assertEquals(70.0, read.device!!.appsMah.getValue("mobile_radio"), 0.001)
        assertEquals(mapOf("mobile_radio" to 70.0, "cpu" to 10.0), read.uids.single { it.uid == 10100 }.components)
    }

    private var screenOnMs = 3_600_000L
    private var radioMs = 1_800_000L
    private var discharge = 600L
    private var onChargerMs = 0L

    /** A run half an hour later, off the charger; true when it asked for the charge. */
    private suspend fun asksForTheCharge(background: Boolean = true, passMs: Long = halfAnHour): Boolean {
        now += passMs
        elapsed += passMs
        val text = File("../core/src/test/resources/checkin/usage-window.txt").readText()
            .replace(Regex("9,0,l,bt,.*"), "9,0,l,bt,0,${elapsed - onChargerMs},0,$elapsed,$elapsed,1000,$elapsed,$elapsed,4000,3900000,4000000,0")
            .replace(Regex("9,0,l,m,.*"), "9,0,l,m,$screenOnMs,0,0,1800000,$radioMs,$radioMs,$screenOnMs,0,4,0,0,0,0,30,0,0,0,0,0,0,0\n" +
                "9,0,l,dc,15,16,0,0,$discharge,${discharge / 2},0,0,0,0")
        usageReads = 0
        val gap = if (background) SnapshotRepository.MIN_GAP_MS else SnapshotRepository.OPEN_GAP_MS
        repo(deep, DumpResult.Success(text, DeepSource.ADB_GRANT, 0)).takeSnapshot(gap, background)
        assertNull(db.snapshots().latest()!!.checkinFailure)
        return usageReads > 0
    }

    private suspend fun newest() = db.snapshots().latest()!!.let {
        SnapshotMapping.toData(it, db.snapshots().uidTotals(it.id), emptyList(), db.snapshots().systemTotals(it.id))
    }

    private fun asOnAndroid17() {
        boot = "one"
        usageDump = DumpResult.Success(File("../core/src/test/resources/usage/window.txt").readText(), DeepSource.ADB_GRANT, 100)
    }

    @Test
    fun theChargeIsReadOnceAnHourWhileTheScreenStaysOff() = runTest {
        asOnAndroid17()
        assertTrue(asksForTheCharge())
        val first = newest()
        radioMs += 60_000
        discharge += 5
        assertFalse(asksForTheCharge())
        val carried = newest()
        assertEquals("counters of now", first.device!!.mobileRadioActiveMs + 60_000, carried.device!!.mobileRadioActiveMs)
        assertEquals("charge of before", first.uids.associate { it.uid to it.components }, carried.uids.associate { it.uid to it.components })
        assertEquals(first.device!!.componentMah, carried.device!!.componentMah)
        assertEquals(600L, carried.device!!.dischargeMah)
        assertEquals("stored and read back", 300L, carried.device!!.dischargeScreenOffMah)
        assertEquals(100.0, carried.device!!.screenOffEstimatedMah!!, 0.001)
        assertTrue(carried.device!!.chargeCarried)
        assertTrue("an hour later", asksForTheCharge())
        assertFalse(newest().device!!.chargeCarried)
        assertEquals(605L, newest().device!!.dischargeMah)
        assertEquals(listOf(false, true, false, true), List(4) { asksForTheCharge() })
        assertFalse("20 minutes", asksForTheCharge(passMs = 20 * 60_000L))
        assertFalse("40 minutes", asksForTheCharge(passMs = 20 * 60_000L))
        assertTrue("an hour after it was read, not after the last run", asksForTheCharge(passMs = 20 * 60_000L))
    }

    @Test
    fun whateverHappenedInBetweenBringsTheCharge() = runTest {
        asOnAndroid17()
        asksForTheCharge()
        suspend fun after(what: String, change: () -> Unit) {
            change()
            assertTrue(what, asksForTheCharge())
            assertFalse("$what, then rest", asksForTheCharge())
            assertTrue(asksForTheCharge())
        }
        after("the screen was on for a moment") { screenOnMs += 1_000 }
        after("much was used") { discharge += 100 }
        after("five minutes on the charger") { onChargerMs += 5 * 60_000L }
        after("a restart") { boot = "two" }
        after("a higher level") { levelPercent += 1 }
        screenOn = true
        assertTrue("the screen is on", asksForTheCharge())
        screenOn = false
        plugged = true
        assertTrue("plugged in", asksForTheCharge())
        plugged = false
        assertTrue("plugged out", asksForTheCharge())
    }

    @Test
    fun openingTheAppReadsTheChargeAlsoRightAfterARun() = runTest {
        asOnAndroid17()
        asksForTheCharge()
        assertFalse(asksForTheCharge())
        assertTrue(asksForTheCharge(background = false, passMs = 10_000))
        assertFalse("then it is there", asksForTheCharge(background = false, passMs = 10_000))
    }

    /** There the checkin holds the charge of now, so nothing old is carried and nothing else is asked. */
    @Test
    fun anAndroidWithTheChargeInTheCheckinNeedsNoSecondCommand() = runTest {
        boot = "one"
        assertTrue(asksForTheCharge())
        repeat(4) {
            assertFalse(asksForTheCharge())
            assertNull(db.snapshots().latest()!!.chargeElapsedMs)
            assertEquals("CHECKIN", db.snapshots().latest()!!.powerSource)
        }
    }

    @Test
    fun aFailedUsageCommandCountsAsAFailedDump() = runTest {
        usageDump = DumpResult.Failure(DumpFailure.TIMEOUT, "test")
        val outcome = repo(deep).takeSnapshot() as SnapshotOutcome.Saved
        assertEquals("TIMEOUT", outcome.checkinFailure)
        assertTrue(db.snapshots().uidTotals(outcome.snapshotId).isEmpty())
        assertNull(db.snapshots().latest()!!.powerSource)
    }

    private fun checkin(ageMs: Long, start: Long) = DumpResult.Success(
        libRePods.replace(Regex("9,0,l,bt,.*"), "9,0,l,bt,0,$ageMs,$ageMs,$ageMs,$ageMs,$start,0,0,4950,4800000,5000000,0"),
        DeepSource.ADB_GRANT, 900,
    )

    /** Takes a snapshot half an hour after the last one, with [texts] as answers; returns how many were read. */
    private suspend fun readsHalfAnHourLater(vararg texts: DumpResult): Int {
        now += HALF_HOUR
        elapsed += HALF_HOUR
        checkins.clear()
        checkins += texts
        checkinReads = 0
        repo(deep).takeSnapshot(0)
        return checkinReads
    }

    @Test
    fun theLastTextOfOldStatisticsIsNotTakenForTheNewOnes() = runTest {
        boot = "a"
        val start = now
        // Nothing to compare the first one with: it is read twice.
        assertEquals(2, readsHalfAnHourLater(checkin(HALF_HOUR, start), checkin(HALF_HOUR, start)))
        assertEquals(1, readsHalfAnHourLater(checkin(2 * HALF_HOUR, start)))

        // Unplugged ten minutes later: Android prints the old statistics once more, then the new ones.
        val new = checkin(1_200_000, now + 600_000)
        assertEquals(3, readsHalfAnHourLater(checkin(2 * HALF_HOUR + 600_000, start), new, new))
        assertNewest(1_200_000)
        assertTrue(",1200000,1200000,1200000,1200000," in lastCheckin.readText())
    }

    @Test
    fun anOldTextFromTheMomentOfUnpluggingIsNotTaken() = runTest {
        boot = "a"
        val start = now
        plugged = true
        readsHalfAnHourLater(checkin(HALF_HOUR, start), checkin(HALF_HOUR, start))
        // Unplugged one second before the reading: the age of the old text fits.
        plugged = false
        val new = checkin(1_000, now + HALF_HOUR - 1_000)
        assertEquals(3, readsHalfAnHourLater(checkin(2 * HALF_HOUR - 1_000, start), new, new))
        assertNewest(1_000)
    }

    @Test
    fun aHigherLevelMeansThePhoneWasPluggedInBetween() = runTest {
        boot = "a"
        val start = now
        readsHalfAnHourLater(checkin(HALF_HOUR, start), checkin(HALF_HOUR, start))
        levelPercent = 95
        val new = checkin(1_000, now + HALF_HOUR - 1_000)
        assertEquals(3, readsHalfAnHourLater(checkin(2 * HALF_HOUR - 1_000, start), new, new))
        assertNewest(1_000)
    }

    @Test
    fun anOldTextWrittenBetweenTwoReadingsIsNotTaken() = runTest {
        boot = "a"
        val start = now
        readsHalfAnHourLater(checkin(HALF_HOUR, start), checkin(HALF_HOUR, start))
        // Android 14 begins anew before it has written the old statistics: the second text is the old one.
        val new = checkin(10, now + HALF_HOUR - 10)
        assertEquals(3, readsHalfAnHourLater(new, checkin(2 * HALF_HOUR, start), new))
        assertNewest(10)
    }

    @Test
    fun withoutABootIdTheTextIsReadOnceToo() = runTest {
        val start = now
        readsHalfAnHourLater(checkin(HALF_HOUR, start), checkin(HALF_HOUR, start))
        assertEquals(1, readsHalfAnHourLater(checkin(2 * HALF_HOUR, start)))
    }

    @Test
    fun slowAppUsageDoesNotCauseASecondReading() = runTest {
        boot = "a"
        usageTakesMs = 5_000
        val start = now
        readsHalfAnHourLater(checkin(HALF_HOUR + 5_000, start), checkin(HALF_HOUR + 5_000, start))
        assertEquals(1, readsHalfAnHourLater(checkin(2 * HALF_HOUR + 10_000, start)))
    }

    private suspend fun assertNewest(ageMs: Long) {
        val newest = db.snapshots().latest()!!
        assertEquals(ageMs, newest.statsAgeMs)
        assertEquals(now - ageMs, newest.windowStartClockMs)
    }

    @Test
    fun theRawTextLosesAccountNamesBeforeItIsWritten() = runTest {
        val sync = """9,10150,l,sy,"com.example.provider/com.example/person@example.org",12,1,-1,-1"""
        repo(deep, DumpResult.Success(libRePods + sync, DeepSource.ADB_GRANT, 900)).takeSnapshot()
        val written = lastCheckin.readText()
        assertTrue(""""com.example.provider/com.example",12""" in written)
        assertFalse("person@example.org" in written)
    }

    @Test
    fun theRawTextGoesWithTheAccessAndWithTheHistory() = runTest {
        repo(deep).takeSnapshot(0)
        assertTrue(lastCheckin.isFile)
        // Also when no snapshot is due yet: the access is gone now.
        repo(basic).takeSnapshot()
        assertFalse(lastCheckin.exists())

        val failing = repo(deep, DumpResult.Failure(DumpFailure.TIMEOUT, "test"))
        repo(deep).takeSnapshot(0)
        failing.takeSnapshot(0)
        assertTrue(lastCheckin.isFile)
        lastCheckin.setLastModified(now - SnapshotRepository.RETENTION_MS - 1)
        failing.takeSnapshot(0)
        assertFalse(lastCheckin.exists())

        repo(deep).takeSnapshot(0)
        lastCheckin.setLastModified(now - SnapshotRepository.RETENTION_MS - 1)
        failing.deleteOlderThan(now - SnapshotRepository.RETENTION_MS)
        assertFalse(lastCheckin.exists())
    }

    @Test
    fun anExportedRawTextGoesWithTheOneItWasMadeFrom() = runTest {
        val raw = File(exports, "metron-2025-12-22-1142-checkin.txt")
        val report = File(exports, "metron-2025-12-22-1142.md").apply { writeText("report") }
        repo(deep).takeSnapshot(0)
        raw.writeText("raw")
        raw.setLastModified(now)
        repo(deep).takeSnapshot(0)
        assertTrue(raw.exists())
        raw.setLastModified(now - SnapshotRepository.RETENTION_MS - 1)
        repo(deep).takeSnapshot(0)
        assertFalse(raw.exists())
        raw.writeText("raw")
        repo(basic).takeSnapshot(0)
        assertFalse(raw.exists())
        assertTrue(report.exists())
    }

    @Test
    fun aReaderNeverSeesHalfOfANewRawText() = runTest {
        repo(deep).takeSnapshot(0)
        // Whoever opened the old text keeps it whole: the new one is another file under the same name.
        lastCheckin.inputStream().use { open ->
            val other = libRePods + "9,0,l,xx,1\n"
            repo(deep, DumpResult.Success(other, DeepSource.ADB_GRANT, 900)).takeSnapshot(0)
            assertEquals(libRePods, open.reader().readText())
            assertEquals(other, lastCheckin.readText())
        }
        assertEquals(listOf(lastCheckin.name), lastCheckin.parentFile!!.list()!!.filter { it.startsWith(lastCheckin.name) })
    }

    @Test
    fun theCheckinTextOfAnOlderVersionGoesOnceWithItsExport() {
        val files = File(context.cacheDir, "old-files").apply { mkdirs() }
        val cache = File(context.cacheDir, "old-cache")
        val old = File(files, "last-checkin.txt").apply { writeText("old") }
        val export = File(cache, "exports/metron-checkin.txt").apply { parentFile!!.mkdirs(); writeText("old") }
        SnapshotRepository.dropOldCheckin(files, cache)
        assertFalse(old.exists())
        assertFalse(export.exists())
        // Without the old file an export of this version stays.
        export.apply { parentFile!!.mkdirs(); writeText("new") }
        SnapshotRepository.dropOldCheckin(files, cache)
        assertTrue(export.exists())
    }

    @Test
    fun installedAppsAreRememberedFor60Days() = runTest {
        var installed = listOf(
            InstalledApp(10101, "org.example.notes", "Notes", removable = true),
            InstalledApp(1000, "android", "Android", removable = false),
        )
        val icons = ArrayList<String>()
        var now = 1_766_000_000_000L
        val dumps = object : DumpsysRunner {
            override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "test")
            override suspend fun batterystatsUsage() = batterystatsCheckin()
        }
        val repo = SnapshotRepository(
            db, ::battery, { basic }, { _, _ -> null }, { _, _ -> null }, dumps, { emptyList() }, lastCheckin,
            { now }, { installed }, { icons += it; byteArrayOf(1, 2) },
        )
        repo.takeSnapshot(0)
        installed = installed.drop(1)
        now += 30L * 24 * 60 * 60_000
        repo.takeSnapshot(0)
        val kept = repo.dao.knownApps().associateBy { it.packageName }
        assertEquals("Notes", kept.getValue("org.example.notes").label)
        assertEquals(now - 30L * 24 * 60 * 60_000, kept.getValue("org.example.notes").lastSeenMs)
        assertArrayEquals(byteArrayOf(1, 2), repo.dao.knownIcon("org.example.notes"))
        assertNull(repo.dao.knownIcon("android"))
        assertEquals(listOf("org.example.notes"), icons)
        // A new name is written without reading the icon again, and the stored icon stays.
        installed = installed.map { it.copy(label = "Android system") } +
            InstalledApp(10101, "org.example.notes", "Notes 2", removable = true)
        repo.takeSnapshot(0)
        val renamed = repo.dao.knownApps().associate { it.packageName to it.label }
        assertEquals(mapOf("android" to "Android system", "org.example.notes" to "Notes 2"), renamed)
        assertArrayEquals(byteArrayOf(1, 2), repo.dao.knownIcon("org.example.notes"))
        assertEquals(listOf("org.example.notes"), icons)
        installed = installed.dropLast(1)
        now += 61L * 24 * 60 * 60_000
        repo.takeSnapshot(0)
        assertEquals(listOf("android"), repo.dao.knownApps().map { it.packageName })
    }

    @Test
    fun theAppsAreNotedOnlyAfterAChangeOrADay() = runTest {
        var state: String? = "boot 1 de"
        var reads = 0
        val dumps = object : DumpsysRunner {
            override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "test")
            override suspend fun batterystatsUsage() = batterystatsCheckin()
        }
        // Not the file of the app itself, whose own background run may write to it during the test.
        val context: Context = ApplicationProvider.getApplicationContext()
        val preferences = context.getSharedPreferences("apps-test", Context.MODE_PRIVATE)
        // A new repository each time, as in a new process.
        suspend fun run() = SnapshotRepository(
            db, ::battery, { basic }, { _, _ -> null }, { _, _ -> null }, dumps, { emptyList() }, lastCheckin, { now },
            { reads++; listOf(InstalledApp(10101, "org.example.notes", "Notes", removable = false)) },
            appsNoted = AppsNoted(preferences) { state },
        ).takeSnapshot(0)
        run()
        now += HOUR
        run()
        assertEquals(1, reads)
        state = "boot 2 de"
        run()
        assertEquals(2, reads)
        now += 24 * HOUR
        run()
        assertEquals(3, reads)
        assertEquals(now, db.snapshots().knownApps().single().lastSeenMs)
        // A phone that does not tell its state is read every time.
        state = null
        run()
        run()
        assertEquals(5, reads)
    }

    private companion object {
        const val HALF_HOUR = 1_800_000L
        const val TEN_MINUTES = 10 * 60_000L
        const val HOUR = 60 * 60_000L
    }

    @Test
    fun theReceptionTimesAreKept() = runTest {
        val text = libRePods.trimEnd() + "\n9,0,l,sgt,1000,2000,3000,4000,5000\n"
        repo(deep, DumpResult.Success(text, DeepSource.ADB_GRANT, 900)).takeSnapshot()
        val row = db.snapshots().latest()!!
        assertEquals(1_000L, row.signalNoneMs)
        assertEquals(2_000L, row.signalPoorMs)
        assertEquals(15_000L, row.signalTotalMs)
        val data = SnapshotMapping.toData(row, emptyList(), emptyList(), emptyList())
        assertEquals(SignalTimes(1_000, 2_000, 15_000), data.device!!.signal)
    }

    private val halfAnHour = 30L * 60 * 1000

    private suspend fun runs(r: SnapshotRepository, count: Int): Int {
        val before = db.snapshots().count()
        repeat(count) {
            now += halfAnHour
            elapsed += halfAnHour
            r.takeSnapshot(background = true)
        }
        return db.snapshots().count() - before
    }

    @Test
    fun aBatteryRestingOnTheChargerIsReadEveryTwoHours() = runTest {
        val r = repo(deep)
        plugged = true
        levelPercent = 100
        r.takeSnapshot(background = true)
        assertEquals(0, runs(r, 3))
        assertEquals(1, runs(r, 1))
        // Opening the app and pulling to refresh read as before.
        now += halfAnHour
        assertTrue(r.takeSnapshot(SnapshotRepository.OPEN_GAP_MS) is SnapshotOutcome.Saved)
    }

    @Test
    fun whateverChangesOnTheChargerIsReadAtOnce() = runTest {
        val r = repo(deep)
        boot = "one"
        plugged = true
        levelPercent = 80
        r.takeSnapshot(background = true)
        levelPercent = 81
        assertEquals("level", 1, runs(r, 1))
        boot = "two"
        assertEquals("restart", 1, runs(r, 1))
        assertEquals("access", 1, runs(repo(usage), 1))
        assertEquals("access back", 1, runs(r, 1))
        plugged = false
        assertEquals("unplugged", 1, runs(r, 1))
        plugged = true
        assertEquals("plugged in", 1, runs(r, 1))
    }

    @Test
    fun aFailedReadingOnTheChargerIsTriedAgain() = runTest {
        plugged = true
        val failing = repo(deep, DumpResult.Failure(DumpFailure.TIMEOUT, "test"))
        failing.takeSnapshot(background = true)
        assertEquals(1, runs(failing, 1))
    }

    /** Without deep access app times count by the clock, so a pause would put use on the charger into the time after it. */
    @Test
    fun withoutDeepAccessEveryRunOnTheChargerReads() = runTest {
        for (access in listOf(basic, usage)) {
            db.clearAllTables()
            usageFrom.clear()
            val r = repo(access)
            plugged = true
            levelPercent = 100
            r.takeSnapshot(background = true)
            assertEquals(3, runs(r, 3))
            val last = now
            plugged = false
            assertEquals(1, runs(r, 1))
            if (access == usage) assertEquals(last, usageFrom.last())
        }
    }

    /** Longer steps would change what is told step by step, such as the drain with the screen off. */
    @Test
    fun offTheChargerEveryRunReadsAlsoWithoutAChange() = runTest {
        val r = repo(basic)
        r.takeSnapshot(background = true)
        assertEquals(6, runs(r, 6))
    }

    @Test
    fun aClockSetBackDoesNotStopTheReadings() = runTest {
        val r = repo(deep)
        plugged = true
        r.takeSnapshot(background = true)
        now -= 10 * halfAnHour
        elapsed += halfAnHour
        assertTrue(r.takeSnapshot(background = true) is SnapshotOutcome.Saved)
    }

    private var counter = 3_000_000L

    /** The capacity runs are worked out when the charger comes or goes; none is missed over some days. */
    @Test
    fun theCapacityRunsAreTheSameAsWithEveryReading() = runTest {
        val r = SnapshotRepository(
            db = db, readBattery = { battery().copy(chargeCounterUah = counter) }, readAccess = { basic },
            readUsage = { _, _ -> null }, readTraffic = { _, _ -> null },
            dumpsys = object : DumpsysRunner {
                override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "test")
                override suspend fun batterystatsUsage() = batterystatsCheckin()
            },
            packagesForUid = { emptyList() }, lastCheckinFile = lastCheckin, clock = { now }, elapsedRealtime = { elapsed },
        )
        levelPercent = 90
        repeat(3) {
            plugged = false
            repeat(20) { levelPercent -= 3; counter = levelPercent * 45_000L; now += halfAnHour; elapsed += halfAnHour; r.takeSnapshot() }
            plugged = true
            repeat(6) { levelPercent += 10; counter = levelPercent * 45_000L; now += halfAnHour; elapsed += halfAnHour; r.takeSnapshot() }
        }
        val rows = db.snapshots().between(0, Long.MAX_VALUE)
        val all = Capacity.runs(rows.map { ChargeReading(it.timeMs, it.plugged, it.levelPercent, it.chargeCounterUah) })
        assertEquals(5, all.size)
        assertEquals(all.map { it.endMs to it.capacityMah }.toSet(),
            db.snapshots().capacityRuns().map { it.endMs to it.capacityMah }.toSet())
    }
}

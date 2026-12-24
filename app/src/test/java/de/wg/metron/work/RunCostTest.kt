// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.work

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.data.AccessState
import de.wg.metron.data.AppUsage
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DeepSource
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.data.InstalledApp
import de.wg.metron.data.PhoneStateReader
import de.wg.metron.data.UidTraffic
import de.wg.metron.store.AppsNoted
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.SnapshotRepository
import de.wg.metron.store.TipChanges
import de.wg.metron.store.TipMemory
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * What one background run costs, counted in what it asks of the phone: commands, SQL statements and reads of the app
 * list. Counts are the same on every computer, times are not. A change that raises a limit here makes Metron itself
 * use more battery, 48 times a day: raise it only with a reason in the commit. The real cost on a phone is measured
 * with tools/measure-run.sh.
 */
@RunWith(RobolectricTestRunner::class)
class RunCostTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val file = File(context.cacheDir, "run-cost.db").also { it.delete() }
    private val statements: MutableList<String> = CopyOnWriteArrayList()
    private val db = Room.databaseBuilder(context, MetronDatabase::class.java, file.absolutePath)
        .setQueryCallback(RoomDatabase.QueryCallback { sql, _ -> statements += sql }) { it.run() }
        .allowMainThreadQueries().build()
    private val default = SnapshotJob.repositoryFor
    private val checkin = File("../core/src/test/resources/checkin/librepods.txt").readText()
    private val usage = File("../core/src/test/resources/usage/window.txt").readText()

    private var checkins = 0
    private var usages = 0
    private var screenOnMs = 600_000L
    private var appLists = 0
    private var usageReads = 0
    private var plugged = false
    private var elapsed = 5_000_000L
    // Today, because the run itself drops old snapshots by the real clock; at noon, so that no run crosses midnight and
    // writes the totals of a day on top.
    private var now = LocalDate.now().atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @After
    fun close() {
        SnapshotJob.repositoryFor = default
        db.close()
    }

    private val repository = SnapshotRepository(
        db = db,
        readBattery = { BatteryReading(now, 64, 3_000_000, -200_000, -180_000, 300, 3900, plugged, 3, 2, 582, false) },
        readAccess = { AccessState(true, true, true, true, false, false, false) },
        readUsage = { _, _ -> usageReads++; List(60) { AppUsage("org.example.app$it", 60_000, 0) } },
        readTraffic = { _, _ -> List(60) { UidTraffic(10_000 + it, 5_000, 7_000, 4_000, 1_000) } },
        dumpsys = object : DumpsysRunner {
            // The age of the statistics grows with the time, as on a phone: one text is enough then.
            override suspend fun batterystatsCheckin(): DumpResult {
                checkins++
                val text = checkin.replace(Regex("9,0,l,bt,.*"), "9,0,l,bt,0,$elapsed,$elapsed,$elapsed,$elapsed,1000,0,0,4950,4800000,5000000,0")
                    .replace("9,0,l,m,600000,", "9,0,l,m,$screenOnMs,")
                return DumpResult.Success(text, DeepSource.ADB_GRANT, 0)
            }

            override suspend fun batterystatsUsage(): DumpResult {
                usages++
                return DumpResult.Success(usage, DeepSource.ADB_GRANT, 0)
            }
        },
        packagesForUid = { listOf("org.example.app${it - 10_000}") },
        lastCheckinFile = File(context.cacheDir, "run-cost.txt"),
        clock = { now },
        elapsedRealtime = { elapsed },
        bootId = { "boot" },
        installedApps = { appLists++; List(200) { InstalledApp(10_000 + it, "org.example.app$it", "App $it", true) } },
        appsNoted = AppsNoted(context.getSharedPreferences("run-cost", Context.MODE_PRIVATE)) { "same" },
        noteTips = { TipChanges(db.tips(), TipMemory(context)).note(PhoneStateReader(context).readForChanges(), it) },
    )

    private class Cost(val checkins: Int, val usages: Int, val statements: Int, val appLists: Int, val usageReads: Int, val ms: Long)

    private fun run(): Cost {
        now += HALF_HOUR
        elapsed += HALF_HOUR
        statements.clear()
        checkins = 0
        usages = 0
        appLists = 0
        usageReads = 0
        SnapshotJob.repositoryFor = { repository }
        val start = System.nanoTime()
        runBlocking { SnapshotJob.run(context) }
        // One for each kind: the rows of a snapshot are as many as the phone has apps. Room's own are not counted.
        val kinds = statements.filter { "room_table_modification_log" !in it && "TRANSACTION" !in it }.distinct()
        return Cost(checkins, usages, kinds.size, appLists, usageReads,
            (System.nanoTime() - start) / 1_000_000)
    }

    @Test
    fun aRunStaysUnderItsLimits() {
        repeat(3) { run() }
        screenOnMs += 1_000
        val reading = run()
        val resting = run()
        plugged = true
        run()
        val charging = run()
        for ((name, cost) in listOf("reading" to reading, "screen off" to resting, "charging" to charging)) {
            println("run-cost: $name: checkin=${cost.checkins} usage=${cost.usages} statements=${cost.statements} ms=${cost.ms}")
        }
        assertEquals("checkins", 1, reading.checkins)
        assertEquals("usage commands", 1, reading.usages)
        assertEquals("app lists", 0, reading.appLists)
        assertEquals("usage reads", 1, reading.usageReads)
        assertTrue("statements ${reading.statements}", reading.statements <= 14)
        assertEquals("checkins with the screen off", 1, resting.checkins)
        assertEquals("usage commands with the screen off", 0, resting.usages)
        assertTrue("statements with the screen off ${resting.statements}", resting.statements <= 14)
        assertEquals("commands on the charger", 0, charging.checkins + charging.usages)
        assertEquals("usage reads on the charger", 0, charging.usageReads)
        assertTrue("statements on the charger ${charging.statements}", charging.statements <= 8)
    }

    /** What Android's system service does for Metron in a night, with the times measured on a phone. */
    @Test
    fun androidStaysUnderItsLimitWhileTheScreenIsOff() {
        run()
        val night = List(16) { run() }
        val perHour = night.sumOf { it.checkins * CHECKIN_SERVER_MS + it.usages * USAGE_SERVER_MS } / 8
        println("run-cost: night: checkin=${night.sumOf { it.checkins }} usage=${night.sumOf { it.usages }} system_server=$perHour ms per hour")
        assertTrue("system_server $perHour ms per hour", perHour <= 2500)
    }

    private companion object {
        const val HALF_HOUR = 30L * 60 * 1000
        /** Pixel 8 Pro, Metron 0.5.0, 2026-12-24, median of 6 rounds: the checkin alone, and what `--usage` adds to it. */
        const val CHECKIN_SERVER_MS = 460
        const val USAGE_SERVER_MS = 1495
    }
}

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

    private var commands = 0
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
                commands++
                val text = checkin.replace(Regex("9,0,l,bt,.*"), "9,0,l,bt,0,$elapsed,$elapsed,$elapsed,$elapsed,1000,0,0,4950,4800000,5000000,0")
                return DumpResult.Success(text, DeepSource.ADB_GRANT, 0)
            }

            override suspend fun batterystatsUsage(): DumpResult {
                commands++
                return DumpResult.Success("Estimated power use (mAh):\n  Capacity: 4000", DeepSource.ADB_GRANT, 0)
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

    private class Cost(val commands: Int, val statements: Int, val appLists: Int, val usageReads: Int, val ms: Long)

    private fun run(): Cost {
        now += HALF_HOUR
        elapsed += HALF_HOUR
        statements.clear()
        commands = 0
        appLists = 0
        usageReads = 0
        SnapshotJob.repositoryFor = { repository }
        val start = System.nanoTime()
        runBlocking { SnapshotJob.run(context) }
        // One for each kind: the rows of a snapshot are as many as the phone has apps. Room's own are not counted.
        val kinds = statements.filter { "room_table_modification_log" !in it && "TRANSACTION" !in it }.distinct()
        return Cost(commands, kinds.size, appLists, usageReads,
            (System.nanoTime() - start) / 1_000_000)
    }

    @Test
    fun aRunStaysUnderItsLimits() {
        repeat(3) { run() }
        val reading = run()
        plugged = true
        run()
        val resting = run()
        println("run-cost: reading: commands=${reading.commands} statements=${reading.statements} ms=${reading.ms}; " +
            "resting: commands=${resting.commands} statements=${resting.statements} ms=${resting.ms}")
        assertEquals("commands", 2, reading.commands)
        assertEquals("app lists", 0, reading.appLists)
        assertEquals("usage reads", 1, reading.usageReads)
        assertTrue("statements ${reading.statements}", reading.statements <= 14)
        assertEquals("commands on the charger", 0, resting.commands)
        assertEquals("usage reads on the charger", 0, resting.usageReads)
        assertTrue("statements on the charger ${resting.statements}", resting.statements <= 8)
    }

    private companion object {
        const val HALF_HOUR = 30L * 60 * 1000
    }
}

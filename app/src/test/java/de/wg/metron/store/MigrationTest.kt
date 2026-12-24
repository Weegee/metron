// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A database of 0.1.1 keeps its data; its charge values stay without a source and its screen times go. One of 0.1.2
 * keeps everything.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), MetronDatabase::class.java)

    @Test
    fun fromOneToTwoKeepsTheData() {
        helper.createDatabase(NAME, 1).apply {
            execSQL(
                "INSERT INTO snapshot (id, timeMs, levelPercent, plugged, screenOn, accessLevel, windowStartClockMs, unpluggedMs) " +
                    "VALUES (1, 1000, 64, 0, 1, 'DEEP', 100, 900)",
            )
            execSQL(
                "INSERT INTO uid_total (snapshotId, uid, packages, powerMah, screenMah, cpuMs, topMs, backgroundMs, " +
                    "foregroundServiceMs, partialWakelockMs, longestWakelockMs, wakelockCount, wakeupAlarms, jobCount, jobMs, " +
                    "syncCount, gpsMs, wifiScanCountBackground, mobileBytes, wifiBytes, mobileBackgroundBytes, wifiBackgroundBytes) " +
                    "VALUES (1, 10100, 'org.example.app', 12.5, 0, 700, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)",
            )
            execSQL(
                "INSERT INTO app_usage (snapshotId, packageName, foregroundMs, foregroundServiceMs, mobileBytes, wifiBytes, " +
                    "mobileBackgroundBytes, wifiBackgroundBytes) VALUES (1, 'org.example.app', 5000, 600, 70, 80, 0, 0)",
            )
            close()
        }
        helper.runMigrationsAndValidate(NAME, 2, true, MetronDatabase.MIGRATION_1_2).close()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, MetronDatabase::class.java, NAME)
            .addMigrations(
                MetronDatabase.MIGRATION_1_2, MetronDatabase.MIGRATION_2_3, MetronDatabase.MIGRATION_3_4,
                MetronDatabase.MIGRATION_4_5, MetronDatabase.MIGRATION_5_6, MetronDatabase.MIGRATION_6_7,
            )
            .allowMainThreadQueries().build()
        runBlocking {
            val dao = db.snapshots()
            assertNull(dao.latest()!!.powerSource)
            assertEquals(64, dao.latest()!!.levelPercent)
            assertEquals(700L, dao.uidTotals(1).single().cpuMs)
            assertEquals("", dao.uidTotals(1).single().components)
            val usage = dao.appUsage(1).single()
            assertEquals(0L, usage.foregroundMs)
            assertEquals(600L, usage.foregroundServiceMs)
            assertEquals(70L, usage.mobileBytes)
            dao.rememberApps(listOf(KnownAppEntity(10100, "org.example.app", "App", 1000)))
            assertEquals("App", dao.knownApps().single().label)
            dao.keepRuns(listOf(CapacityRunEntity(1000, 60, 4000)))
            assertEquals(4000, dao.capacityRuns().single().capacityMah)
        }
        db.close()
    }

    @Test
    fun fromTwoToThreeKeepsTheData() {
        helper.createDatabase(NAME, 2).apply {
            execSQL(
                "INSERT INTO snapshot (id, timeMs, levelPercent, plugged, screenOn, accessLevel, windowStartClockMs, " +
                    "unpluggedMs, powerSource) VALUES (1, 1000, 64, 0, 1, 'DEEP', 100, 900, 'USAGE')",
            )
            close()
        }
        helper.runMigrationsAndValidate(NAME, 3, true, MetronDatabase.MIGRATION_2_3).close()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, MetronDatabase::class.java, NAME)
            .addMigrations(
                MetronDatabase.MIGRATION_2_3, MetronDatabase.MIGRATION_3_4, MetronDatabase.MIGRATION_4_5,
                MetronDatabase.MIGRATION_5_6, MetronDatabase.MIGRATION_6_7,
            )
            .allowMainThreadQueries().build()
        runBlocking {
            val row = db.snapshots().latest()!!
            assertEquals("USAGE", row.powerSource)
            assertEquals(900L, row.unpluggedMs)
            assertNull(row.statsAgeMs)
            assertNull(row.elapsedRealtimeMs)
            assertNull(row.bootId)
        }
        db.close()
    }

    @Test
    fun fromThreeToFourKeepsTheData() {
        helper.createDatabase(NAME, 3).apply {
            execSQL(
                "INSERT INTO snapshot (id, timeMs, levelPercent, plugged, screenOn, accessLevel, windowStartClockMs, " +
                    "unpluggedMs, powerSource) VALUES (1, 1000, 64, 0, 1, 'DEEP', 100, 900, 'USAGE')",
            )
            execSQL(
                "INSERT INTO uid_total (snapshotId, uid, packages, powerMah, screenMah, cpuMs, topMs, backgroundMs, " +
                    "foregroundServiceMs, partialWakelockMs, longestWakelockMs, wakelockCount, wakeupAlarms, jobCount, jobMs, " +
                    "syncCount, gpsMs, wifiScanCountBackground, mobileBytes, wifiBytes, mobileBackgroundBytes, wifiBackgroundBytes) " +
                    "VALUES (1, 10100, 'org.example.app', 12.5, 0, 700, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)",
            )
            execSQL(
                "INSERT INTO app_usage (snapshotId, packageName, foregroundMs, foregroundServiceMs, mobileBytes, wifiBytes, " +
                    "mobileBackgroundBytes, wifiBackgroundBytes) VALUES (1, 'org.example.app', 5000, 600, 70, 80, 0, 0)",
            )
            execSQL("INSERT INTO system_total (snapshotId, kind, name, value) VALUES (1, 'component', 'screen', 3.5)")
            execSQL("INSERT INTO known_app (uid, packageName, label, lastSeenMs) VALUES (10100, 'org.example.app', 'App', 1000)")
            execSQL("INSERT INTO capacity_run (endMs, points, capacityMah) VALUES (1000, 60, 4000)")
            close()
        }
        helper.runMigrationsAndValidate(NAME, 4, true, MetronDatabase.MIGRATION_3_4).close()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, MetronDatabase::class.java, NAME)
            .addMigrations(MetronDatabase.MIGRATION_3_4, MetronDatabase.MIGRATION_4_5, MetronDatabase.MIGRATION_5_6,
                MetronDatabase.MIGRATION_6_7)
            .allowMainThreadQueries().build()
        runBlocking {
            val dao = db.snapshots()
            val row = dao.latest()!!
            assertEquals(900L, row.unpluggedMs)
            assertNull(row.signalNoneMs)
            assertNull(row.signalPoorMs)
            assertNull(row.signalTotalMs)
            assertEquals(700L, dao.uidTotals(1).single().cpuMs)
            assertEquals(600L, dao.appUsage(1).single().foregroundServiceMs)
            assertEquals(3.5, dao.systemTotals(1).single().value, 0.0)
            assertEquals("App", dao.knownApps().single().label)
            assertEquals(4000, dao.capacityRuns().single().capacityMah)
            assertNull(db.days().lastDay())
        }
        db.close()
    }

    @Test
    fun fromFourToFiveKeepsTheData() {
        helper.createDatabase(NAME, 4).apply {
            execSQL(
                "INSERT INTO day (epochDay, accessLevel, lengthMs, levelDrop) VALUES (20000, 'USAGE', 1000, 10)",
            )
            execSQL(
                "INSERT INTO app_day (epochDay, appKey, onScreenMs, foregroundServiceMs, mobileBytes, wifiBytes, " +
                    "mobileBackgroundBytes) VALUES (20000, 'org.example.app', 1, 2, 3, 4, 5)",
            )
            execSQL(
                "INSERT INTO reaction (id, kind, span, rule, metric, subject, atMs, epochDay, measured) " +
                    "VALUES (1, 'FOLLOWED', 'WEEK', 'MORE_DATA', 'BACKGROUND_DATA', 'org.example.app', 1000, 20000, 5.0)",
            )
            close()
        }
        helper.runMigrationsAndValidate(NAME, 5, true, MetronDatabase.MIGRATION_4_5).close()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, MetronDatabase::class.java, NAME)
            .addMigrations(MetronDatabase.MIGRATION_4_5, MetronDatabase.MIGRATION_5_6, MetronDatabase.MIGRATION_6_7).allowMainThreadQueries().build()
        runBlocking {
            assertEquals(20000L, db.days().lastDay())
            assertEquals(1, db.days().appDays("org.example.app", 0, 30_000).size)
            assertEquals(1L, db.days().observeReactions().first().single().id)
            assertTrue(db.changes().observeOpen().first().isEmpty())
        }
        db.close()
    }

    @Test
    fun fromFiveToSixKeepsTheData() {
        helper.createDatabase(NAME, 5).apply {
            execSQL("INSERT INTO day (epochDay, accessLevel, lengthMs, levelDrop) VALUES (20000, 'USAGE', 1000, 10)")
            execSQL(
                "INSERT INTO reaction (id, kind, span, rule, metric, subject, atMs, epochDay, measured) " +
                    "VALUES (1, 'FOLLOWED', 'WEEK', 'MORE_DATA', 'BACKGROUND_DATA', 'org.example.app', 1000, 20000, 5.0)",
            )
            execSQL(
                "INSERT INTO setting_change (id, setting, packageName, atMs, stateBefore, stateWanted) " +
                    "VALUES (1, 'BACKGROUND', 'org.example.app', 1000, 'ALLOWED', 'RESTRICTED')",
            )
            close()
        }
        helper.runMigrationsAndValidate(NAME, 6, true, MetronDatabase.MIGRATION_5_6).close()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, MetronDatabase::class.java, NAME)
            .addMigrations(MetronDatabase.MIGRATION_5_6, MetronDatabase.MIGRATION_6_7).allowMainThreadQueries().build()
        runBlocking {
            assertEquals(20000L, db.days().lastDay())
            assertEquals(1L, db.days().observeReactions().first().single().id)
            assertEquals("org.example.app", db.changes().observeOpen().first().single().packageName)
            assertTrue(db.tips().all().isEmpty())
        }
        db.close()
    }

    @Test
    fun fromSixToSevenKeepsTheData() {
        helper.createDatabase(NAME, 6).apply {
            execSQL(
                "INSERT INTO snapshot (id, timeMs, levelPercent, plugged, screenOn, accessLevel, windowStartClockMs, " +
                    "unpluggedMs, powerSource, elapsedRealtimeMs) VALUES (1, 1000, 64, 0, 1, 'DEEP', 100, 900, 'USAGE', 5000)",
            )
            close()
        }
        helper.runMigrationsAndValidate(NAME, 7, true, MetronDatabase.MIGRATION_6_7).close()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, MetronDatabase::class.java, NAME)
            .addMigrations(MetronDatabase.MIGRATION_6_7).allowMainThreadQueries().build()
        runBlocking {
            val row = db.snapshots().latest()!!
            assertEquals(5000L, row.elapsedRealtimeMs)
            assertNull("an old row has its own charge", row.chargeElapsedMs)
        }
        db.close()
    }

    @Test
    fun fromOneToSeven() {
        helper.createDatabase(NAME, 1).apply {
            execSQL(
                "INSERT INTO snapshot (id, timeMs, levelPercent, plugged, screenOn, accessLevel) VALUES (1, 1000, 64, 0, 1, 'BASIC')",
            )
            close()
        }
        helper.runMigrationsAndValidate(
            NAME, 7, true, MetronDatabase.MIGRATION_1_2, MetronDatabase.MIGRATION_2_3, MetronDatabase.MIGRATION_3_4,
            MetronDatabase.MIGRATION_4_5, MetronDatabase.MIGRATION_5_6, MetronDatabase.MIGRATION_6_7,
        ).close()
    }

    private companion object {
        const val NAME = "migration-test.db"
    }
}

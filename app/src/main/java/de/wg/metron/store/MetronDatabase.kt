// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Schema 7. A later schema needs a migration; never a destructive fallback. */
@Database(
    entities = [
        SnapshotEntity::class, UidTotalEntity::class, AppUsageEntity::class, SystemTotalEntity::class, KnownAppEntity::class,
        CapacityRunEntity::class, DayEntity::class, AppDayEntity::class, ReactionEntity::class, SettingChangeEntity::class,
        TipChangeEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
abstract class MetronDatabase : RoomDatabase() {
    abstract fun snapshots(): SnapshotDao
    abstract fun days(): DayDao
    abstract fun changes(): ChangeDao
    abstract fun tips(): TipDao

    companion object {
        const val FILE_NAME = "metron.db"

        /**
         * 0.1.1 to 0.1.2. Charge values now name their source; the old ones have none and are not used. The times
         * on screen 0.1.1 took from the usage statistics were counted several times over, so they are dropped:
         * a wrong value is worse than none.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE snapshot ADD COLUMN powerSource TEXT")
                db.execSQL("ALTER TABLE snapshot ADD COLUMN usageDrainMah REAL")
                db.execSQL("ALTER TABLE snapshot ADD COLUMN learnedCapacityMah INTEGER")
                db.execSQL("ALTER TABLE uid_total ADD COLUMN components TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE app_usage SET foregroundMs = 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `known_app` (`uid` INTEGER NOT NULL, `packageName` TEXT NOT NULL, " +
                        "`label` TEXT NOT NULL, `lastSeenMs` INTEGER NOT NULL, `icon` BLOB, PRIMARY KEY(`uid`, `packageName`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `capacity_run` (`endMs` INTEGER NOT NULL, `points` INTEGER NOT NULL, " +
                        "`capacityMah` INTEGER NOT NULL, PRIMARY KEY(`endMs`))",
                )
            }
        }

        /** 0.1.2 to the next: what tells new statistics from older ones. Old rows have none of it. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE snapshot ADD COLUMN statsAgeMs INTEGER")
                db.execSQL("ALTER TABLE snapshot ADD COLUMN elapsedRealtimeMs INTEGER")
                db.execSQL("ALTER TABLE snapshot ADD COLUMN bootId TEXT")
            }
        }

        /** 0.1.3 to 0.2: the reception times of a snapshot, and tables for daily values and reactions. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE snapshot ADD COLUMN signalNoneMs INTEGER")
                db.execSQL("ALTER TABLE snapshot ADD COLUMN signalPoorMs INTEGER")
                db.execSQL("ALTER TABLE snapshot ADD COLUMN signalTotalMs INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `day` (`epochDay` INTEGER NOT NULL, `accessLevel` TEXT NOT NULL, " +
                        "`powerSource` TEXT, `lengthMs` INTEGER NOT NULL, `levelDrop` INTEGER NOT NULL, `screenOnMs` INTEGER," +
                        " `screenOffMs` INTEGER, `mobileRadioActiveMs` INTEGER, `radioScreenOffMs` INTEGER, `signalNoneMs` " +
                        "INTEGER, `signalPoorMs` INTEGER, `signalTotalMs` INTEGER, `baseMah` REAL, `screenMah` REAL, " +
                        "`cellMah` REAL, `dischargeMah` INTEGER, PRIMARY KEY(`epochDay`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `app_day` (`epochDay` INTEGER NOT NULL, `appKey` TEXT NOT NULL, " +
                        "`powerMah` REAL, `onScreenMs` INTEGER NOT NULL, `foregroundServiceMs` INTEGER NOT NULL, `cpuMs` " +
                        "INTEGER, `partialWakelockMs` INTEGER, `longestWakelockMs` INTEGER, `wakeupAlarms` INTEGER, " +
                        "`jobCount` INTEGER, `gpsMs` INTEGER, `wifiScansBackground` INTEGER, `mobileBytes` INTEGER NOT NULL, " +
                        "`wifiBytes` INTEGER NOT NULL, `mobileBackgroundBytes` INTEGER NOT NULL, PRIMARY KEY(`epochDay`, " +
                        "`appKey`), FOREIGN KEY(`epochDay`) REFERENCES `day`(`epochDay`) ON UPDATE NO ACTION ON DELETE " +
                        "CASCADE )",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reaction` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT " +
                        "NOT NULL, `span` TEXT NOT NULL, `rule` TEXT NOT NULL, `finding` TEXT, `metric` TEXT NOT NULL, " +
                        "`subject` TEXT NOT NULL, `atMs` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, `measured` REAL NOT " +
                        "NULL, `normal` REAL, `endedMs` INTEGER)",
                )
            }
        }

        /** 0.2 to 0.3: the log of changed settings. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `setting_change` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`setting` TEXT NOT NULL, `packageName` TEXT NOT NULL, `atMs` INTEGER NOT NULL, `stateBefore` " +
                        "TEXT NOT NULL, `stateWanted` TEXT NOT NULL, `stateAfter` TEXT, `reactionId` INTEGER, " +
                        "`undoneMs` INTEGER, `undoneHow` TEXT)",
                )
            }
        }

        /** 0.3 to the next: since when a setting is as a tip suggests. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tip_change` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`kind` TEXT NOT NULL, `atMs` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, `endedMs` INTEGER)",
                )
            }
        }

        /** 0.5 to the next: whose charge values a snapshot carries. All old rows have their own. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE snapshot ADD COLUMN chargeElapsedMs INTEGER")
            }
        }

        fun open(context: Context): MetronDatabase =
            Room.databaseBuilder(context.applicationContext, MetronDatabase::class.java, FILE_NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .build()
    }
}

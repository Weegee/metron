// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Schema 2. A later schema needs a migration; never a destructive fallback. */
@Database(
    entities = [
        SnapshotEntity::class, UidTotalEntity::class, AppUsageEntity::class, SystemTotalEntity::class, KnownAppEntity::class,
        CapacityRunEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class MetronDatabase : RoomDatabase() {
    abstract fun snapshots(): SnapshotDao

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

        fun open(context: Context): MetronDatabase =
            Room.databaseBuilder(context.applicationContext, MetronDatabase::class.java, FILE_NAME)
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}

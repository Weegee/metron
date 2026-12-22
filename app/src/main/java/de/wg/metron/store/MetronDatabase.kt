// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** Schema 1. A later schema needs a migration; never a destructive fallback. */
@Database(
    entities = [SnapshotEntity::class, UidTotalEntity::class, AppUsageEntity::class, SystemTotalEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class MetronDatabase : RoomDatabase() {
    abstract fun snapshots(): SnapshotDao

    companion object {
        const val FILE_NAME = "metron.db"

        fun open(context: Context): MetronDatabase =
            Room.databaseBuilder(context.applicationContext, MetronDatabase::class.java, FILE_NAME).build()
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction

/** From [epochDay] on a setting is as its tip suggests; [endedMs]: it was set back. */
@Entity(tableName = "tip_change")
data class TipChangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Name of the TipKind in core/tips. */
    val kind: String,
    val atMs: Long,
    val epochDay: Long,
    val endedMs: Long? = null,
)

@Dao
abstract class TipDao {
    /** Opens [change], unless its kind already has an open row. */
    @Transaction
    open suspend fun start(change: TipChangeEntity) {
        if (openOf(change.kind) == 0) insert(change)
    }

    /** Ends the open row of [kind], if any. */
    @Query("UPDATE tip_change SET endedMs = :ms WHERE kind = :kind AND endedMs IS NULL")
    abstract suspend fun end(kind: String, ms: Long)

    @Query("SELECT * FROM tip_change ORDER BY atMs, id")
    abstract suspend fun all(): List<TipChangeEntity>

    @Insert
    protected abstract suspend fun insert(change: TipChangeEntity)

    @Query("SELECT COUNT(*) FROM tip_change WHERE kind = :kind AND endedMs IS NULL")
    protected abstract suspend fun openOf(kind: String): Int
}

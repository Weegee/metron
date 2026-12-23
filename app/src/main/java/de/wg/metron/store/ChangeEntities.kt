// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** One setting Metron changed. The row is written before the first command, so a change is never without one. */
@Entity(tableName = "setting_change")
data class SettingChangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Names of Setting and SettingState in core/advice. */
    val setting: String,
    val packageName: String,
    val atMs: Long,
    val stateBefore: String,
    val stateWanted: String,
    /** Read afterwards; null while nobody knows, as when the app ended in between. */
    val stateAfter: String? = null,
    /** The reaction that measures whether it helped. */
    val reactionId: Long? = null,
    val undoneMs: Long? = null,
    /** How it ended: TAKEN_BACK, BY_HAND, GONE (app removed), REPLACED or FAILED. */
    val undoneHow: String? = null,
)

@Dao
abstract class ChangeDao {
    /** Starts a change. An older one of the same setting and app that is still open no longer holds: REPLACED. */
    @Transaction
    open suspend fun start(change: SettingChangeEntity): Long {
        openOf(change.setting, change.packageName).forEach { close(it, change.atMs, REPLACED) }
        return insert(change)
    }

    /** Keeps what was read, and with [reaction] starts to measure. */
    @Transaction
    open suspend fun finish(id: Long, stateAfter: String?, reaction: ReactionEntity?) {
        keep(id, stateAfter, reaction?.let { insertReaction(it) })
    }

    /** Ends a change and its measurement. */
    @Transaction
    open suspend fun close(id: Long, ms: Long, how: String) {
        endMeasurement(id, ms)
        end(id, ms, how)
    }

    @Query("SELECT * FROM setting_change WHERE id = :id")
    abstract suspend fun byId(id: Long): SettingChangeEntity?

    /** Newest first. */
    @Query("SELECT * FROM setting_change WHERE undoneMs IS NULL ORDER BY atMs DESC, id DESC")
    abstract fun observeOpen(): Flow<List<SettingChangeEntity>>

    @Insert
    protected abstract suspend fun insert(change: SettingChangeEntity): Long

    @Insert
    protected abstract suspend fun insertReaction(reaction: ReactionEntity): Long

    @Query("SELECT id FROM setting_change WHERE setting = :setting AND packageName = :packageName AND undoneMs IS NULL")
    protected abstract suspend fun openOf(setting: String, packageName: String): List<Long>

    @Query("UPDATE setting_change SET stateAfter = :stateAfter, reactionId = :reactionId WHERE id = :id")
    protected abstract suspend fun keep(id: Long, stateAfter: String?, reactionId: Long?)

    @Query(
        "UPDATE reaction SET endedMs = :ms WHERE endedMs IS NULL AND id = " +
            "(SELECT reactionId FROM setting_change WHERE id = :id AND undoneMs IS NULL)",
    )
    protected abstract suspend fun endMeasurement(id: Long, ms: Long)

    @Query("UPDATE setting_change SET undoneMs = :ms, undoneHow = :how WHERE id = :id AND undoneMs IS NULL")
    protected abstract suspend fun end(id: Long, ms: Long, how: String)

    companion object {
        const val TAKEN_BACK = "TAKEN_BACK"
        const val BY_HAND = "BY_HAND"
        const val GONE = "GONE"
        const val REPLACED = "REPLACED"
        const val FAILED = "FAILED"
    }
}

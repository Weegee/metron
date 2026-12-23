// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import androidx.room.Upsert
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class SnapshotDao {
    @Insert
    protected abstract suspend fun insert(snapshot: SnapshotEntity): Long

    @Insert
    protected abstract suspend fun insertUids(rows: List<UidTotalEntity>)

    @Insert
    protected abstract suspend fun insertUsage(rows: List<AppUsageEntity>)

    @Insert
    protected abstract suspend fun insertSystem(rows: List<SystemTotalEntity>)

    /** Writes a snapshot with all its rows in one transaction; the rows get the new snapshot id. */
    @Transaction
    open suspend fun insertSnapshot(
        snapshot: SnapshotEntity,
        uids: List<UidTotalEntity>,
        usage: List<AppUsageEntity>,
        system: List<SystemTotalEntity>,
    ): Long {
        val id = insert(snapshot.copy(id = 0))
        if (uids.isNotEmpty()) insertUids(uids.map { it.copy(snapshotId = id) })
        if (usage.isNotEmpty()) insertUsage(usage.map { it.copy(snapshotId = id) })
        if (system.isNotEmpty()) insertSystem(system.map { it.copy(snapshotId = id) })
        return id
    }

    /**
     * Sets the rows of this start of the phone to the times the clock would give them now, so that a clock set forward
     * or back neither reorders rows nor leaves them in the future; capacity runs ending in such a row move along. The
     * time passed since a row is a difference of `elapsedRealtime`, which no clock setting changes.
     */
    @Transaction
    open suspend fun retime(bootId: String, nowMs: Long, elapsedMs: Long, toleranceMs: Long) {
        // The runs first: they are found by the old times of the rows.
        retimeRuns(bootId, nowMs, elapsedMs, toleranceMs)
        retimeSnapshots(bootId, nowMs, elapsedMs, toleranceMs)
    }

    @Query(
        "UPDATE OR REPLACE capacity_run SET endMs = (SELECT :nowMs - (:elapsedMs - elapsedRealtimeMs) FROM snapshot " +
            "WHERE timeMs = capacity_run.endMs AND bootId = :bootId AND elapsedRealtimeMs IS NOT NULL LIMIT 1) " +
            "WHERE endMs IN (SELECT timeMs FROM snapshot WHERE bootId = :bootId AND elapsedRealtimeMs IS NOT NULL " +
            "AND ABS(timeMs - (:nowMs - (:elapsedMs - elapsedRealtimeMs))) > :toleranceMs)",
    )
    protected abstract suspend fun retimeRuns(bootId: String, nowMs: Long, elapsedMs: Long, toleranceMs: Long)

    @Query(
        "UPDATE snapshot SET timeMs = :nowMs - (:elapsedMs - elapsedRealtimeMs) " +
            "WHERE bootId = :bootId AND elapsedRealtimeMs IS NOT NULL " +
            "AND ABS(timeMs - (:nowMs - (:elapsedMs - elapsedRealtimeMs))) > :toleranceMs",
    )
    protected abstract suspend fun retimeSnapshots(bootId: String, nowMs: Long, elapsedMs: Long, toleranceMs: Long)

    /** Rows come in the order they were taken, which the id tells: a clock that was wrong may have mixed up the times. */
    @Query("SELECT * FROM snapshot ORDER BY id DESC LIMIT 1")
    abstract suspend fun latest(): SnapshotEntity?

    @Query("SELECT * FROM snapshot WHERE timeMs BETWEEN :fromMs AND :toMs ORDER BY id")
    abstract suspend fun between(fromMs: Long, toMs: Long): List<SnapshotEntity>

    @Query("DELETE FROM snapshot WHERE timeMs < :ms")
    abstract suspend fun deleteOlderThan(ms: Long): Int

    @Query("SELECT * FROM snapshot ORDER BY id DESC LIMIT 1")
    abstract fun observeLatest(): Flow<SnapshotEntity?>

    @Query("SELECT * FROM snapshot WHERE timeMs >= :fromMs ORDER BY id")
    abstract fun observeRange(fromMs: Long): Flow<List<SnapshotEntity>>

    @Query("SELECT * FROM uid_total WHERE snapshotId = :snapshotId ORDER BY uid")
    abstract suspend fun uidTotals(snapshotId: Long): List<UidTotalEntity>

    @Query("SELECT * FROM app_usage WHERE snapshotId = :snapshotId ORDER BY packageName")
    abstract suspend fun appUsage(snapshotId: Long): List<AppUsageEntity>

    @Query("SELECT * FROM system_total WHERE snapshotId = :snapshotId ORDER BY kind, name")
    abstract suspend fun systemTotals(snapshotId: Long): List<SystemTotalEntity>

    /** The same for all snapshots from [first] to [last], in one question for many. */
    @Query("SELECT * FROM uid_total WHERE snapshotId BETWEEN :first AND :last ORDER BY snapshotId, uid")
    abstract suspend fun uidTotalsOf(first: Long, last: Long): List<UidTotalEntity>

    @Query("SELECT * FROM app_usage WHERE snapshotId BETWEEN :first AND :last ORDER BY snapshotId, packageName")
    abstract suspend fun appUsageOf(first: Long, last: Long): List<AppUsageEntity>

    @Query("SELECT * FROM system_total WHERE snapshotId BETWEEN :first AND :last ORDER BY snapshotId, kind, name")
    abstract suspend fun systemTotalsOf(first: Long, last: Long): List<SystemTotalEntity>

    @Upsert
    abstract suspend fun rememberApps(apps: List<KnownAppEntity>)

    /** Changes name and date only: the icon stays as it is. */
    @Update(entity = KnownAppEntity::class)
    abstract suspend fun seenAgain(apps: List<KnownAppSeen>)

    /** The known apps without their icons, which are large and asked for one by one with [knownIcon]. */
    @Query("SELECT uid, packageName, label, lastSeenMs, NULL AS icon FROM known_app")
    abstract suspend fun knownApps(): List<KnownAppEntity>

    @Query("SELECT uid, packageName, icon IS NOT NULL AS hasIcon FROM known_app")
    abstract suspend fun knownAppIcons(): List<KnownAppIcon>

    /** Blocking: never call it on the main thread. */
    @Query("SELECT icon FROM known_app WHERE packageName = :packageName AND icon IS NOT NULL ORDER BY lastSeenMs DESC LIMIT 1")
    abstract fun knownIcon(packageName: String): ByteArray?

    @Query("DELETE FROM known_app WHERE lastSeenMs < :ms")
    abstract suspend fun forgetAppsUnseenSince(ms: Long)

    /** A run already kept stays: it was worked out while all its readings were there. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun keepRuns(runs: List<CapacityRunEntity>)

    @Query("SELECT * FROM capacity_run ORDER BY endMs DESC")
    abstract suspend fun capacityRuns(): List<CapacityRunEntity>

    @Query("DELETE FROM capacity_run WHERE endMs NOT IN (SELECT endMs FROM capacity_run ORDER BY endMs DESC LIMIT :count)")
    abstract suspend fun keepNewestRuns(count: Int)

    @Query("SELECT COUNT(*) FROM snapshot")
    abstract suspend fun count(): Int
}

/**
 * These rows, given in the order they were taken, without those whose time lies after that of a later one: they were
 * taken in an earlier start of the phone under a wrong clock, and nothing tells their true time any more.
 */
fun List<SnapshotEntity>.withoutWrongTimes(): List<SnapshotEntity> {
    var next = Long.MAX_VALUE
    return asReversed().filter { row -> (row.timeMs <= next).also { if (it) next = row.timeMs } }.asReversed()
}

/**
 * These rows without the newest ones whose deep values could not be read, so that the last good ones stay as they
 * were at their time. Not after a charge: then they tell of an earlier period, and what is known since counts.
 */
fun List<SnapshotEntity>.upToLastDeep(): List<SnapshotEntity> {
    val good = indexOfLast { it.windowStartClockMs != null }
    if (good < 0 || drop(good + 1).any { it.checkinFailure == null }) return this
    // One point up can be the gauge correcting itself, as in chargedUnseen.
    val charged = drop(good).zipWithNext().any { (a, b) -> !b.plugged && (a.plugged || b.levelPercent - a.levelPercent > 1) }
    return if (charged) this else take(good + 1)
}

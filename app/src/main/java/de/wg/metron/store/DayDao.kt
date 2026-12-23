// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** How much the daily values hold. */
class DaySize(val days: Int, val appRows: Int, val keyChars: Long, val firstDay: Long?)

/** The newest finished day and the time of the oldest snapshot. */
class DayEdge(val lastDay: Long?, val firstReadingMs: Long?)

/** What one app did in the usage slices of one day. */
class UsageSum(
    val packageName: String,
    val foregroundMs: Long,
    val foregroundServiceMs: Long,
    val mobileBytes: Long,
    val wifiBytes: Long,
    val mobileBackgroundBytes: Long,
)

/** One app summed over one week of days; week 0 is the newest. */
class AppWeekRow(
    val appKey: String,
    val week: Int,
    val powerMah: Double?,
    val onScreenMs: Long,
    val foregroundServiceMs: Long,
    val cpuMs: Long?,
    val partialWakelockMs: Long?,
    val longestWakelockMs: Long?,
    val wakeupAlarms: Long?,
    val jobCount: Long?,
    val gpsMs: Long?,
    val wifiScansBackground: Long?,
    val mobileBytes: Long,
    val wifiBytes: Long,
    val mobileBackgroundBytes: Long,
)

@Dao
abstract class DayDao {
    @Query("SELECT MAX(epochDay) FROM day")
    abstract suspend fun lastDay(): Long?

    @Query("SELECT (SELECT MAX(epochDay) FROM day) AS lastDay, (SELECT MIN(timeMs) FROM snapshot) AS firstReadingMs")
    abstract suspend fun edge(): DayEdge

    @Query("SELECT MAX(epochDay) FROM day")
    abstract fun observeLastDay(): Flow<Long?>

    @Insert
    protected abstract suspend fun insert(day: DayEntity)

    @Insert
    protected abstract suspend fun insertApps(rows: List<AppDayEntity>)

    @Query("DELETE FROM day WHERE epochDay = :epochDay")
    protected abstract suspend fun delete(epochDay: Long)

    /** Writes a day with its apps in one transaction, in place of what was there. */
    @Transaction
    open suspend fun keep(day: DayEntity, apps: List<AppDayEntity>) {
        delete(day.epochDay)
        insert(day)
        if (apps.isNotEmpty()) insertApps(apps)
    }

    @Query("DELETE FROM day WHERE epochDay >= :epochDay")
    abstract suspend fun deleteFrom(epochDay: Long): Int

    @Query("DELETE FROM day WHERE epochDay < :epochDay")
    abstract suspend fun deleteBefore(epochDay: Long): Int

    @Query("SELECT * FROM day WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay")
    abstract suspend fun days(from: Long, to: Long): List<DayEntity>

    @Query("SELECT * FROM app_day WHERE appKey = :appKey AND epochDay BETWEEN :from AND :to ORDER BY epochDay")
    abstract suspend fun appDays(appKey: String, from: Long, to: Long): List<AppDayEntity>

    /** Every app's rows of these days at once. */
    @Query("SELECT * FROM app_day WHERE epochDay BETWEEN :from AND :to")
    abstract suspend fun allAppDays(from: Long, to: Long): List<AppDayEntity>

    @Query(
        "SELECT (SELECT COUNT(*) FROM day) AS days, (SELECT COUNT(*) FROM app_day) AS appRows, " +
            "(SELECT IFNULL(SUM(LENGTH(appKey)), 0) FROM app_day) AS keyChars, (SELECT MIN(epochDay) FROM day) AS firstDay",
    )
    abstract suspend fun size(): DaySize

    /** The ids stay far below what SQLite takes in one statement: a day has some 50 snapshots. */
    @Query(
        "SELECT packageName, SUM(foregroundMs) AS foregroundMs, SUM(foregroundServiceMs) AS foregroundServiceMs, " +
            "SUM(mobileBytes) AS mobileBytes, SUM(wifiBytes) AS wifiBytes, " +
            "SUM(mobileBackgroundBytes) AS mobileBackgroundBytes FROM app_usage WHERE snapshotId IN (:snapshotIds) " +
            "GROUP BY packageName",
    )
    abstract suspend fun usageSums(snapshotIds: List<Long>): List<UsageSum>

    /** Only days of one access level and source are summed, and only those of at least [minLengthMs]. */
    @Query(
        "SELECT app_day.appKey AS appKey, (:to - app_day.epochDay) / 7 AS week, SUM(app_day.powerMah) AS " +
            "powerMah, SUM(app_day.onScreenMs) AS onScreenMs, SUM(app_day.foregroundServiceMs) AS " +
            "foregroundServiceMs, SUM(app_day.cpuMs) AS cpuMs, SUM(app_day.partialWakelockMs) AS " +
            "partialWakelockMs, MAX(app_day.longestWakelockMs) AS longestWakelockMs, SUM(app_day.wakeupAlarms) AS" +
            " wakeupAlarms, SUM(app_day.jobCount) AS jobCount, SUM(app_day.gpsMs) AS gpsMs, " +
            "SUM(app_day.wifiScansBackground) AS wifiScansBackground, SUM(app_day.mobileBytes) AS mobileBytes, " +
            "SUM(app_day.wifiBytes) AS wifiBytes, SUM(app_day.mobileBackgroundBytes) AS mobileBackgroundBytes " +
            "FROM app_day JOIN day USING (epochDay) WHERE epochDay BETWEEN :from AND :to AND day.accessLevel = " +
            ":accessLevel AND day.powerSource IS :powerSource AND day.lengthMs >= :minLengthMs GROUP BY appKey, week",
    )
    abstract suspend fun appWeeks(
        from: Long, to: Long, accessLevel: String, powerSource: String?, minLengthMs: Long,
    ): List<AppWeekRow>

    @Insert
    abstract suspend fun react(reaction: ReactionEntity): Long

    @Query("UPDATE reaction SET endedMs = :ms WHERE id = :id")
    abstract suspend fun endReaction(id: Long, ms: Long)

    @Query("UPDATE reaction SET endedMs = NULL WHERE id = :id")
    abstract suspend fun resumeReaction(id: Long)

    @Query("SELECT * FROM reaction WHERE endedMs IS NULL ORDER BY id")
    abstract fun observeReactions(): Flow<List<ReactionEntity>>
}

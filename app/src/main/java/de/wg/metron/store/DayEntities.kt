// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/** One finished day of the device, by local date. Kept as long as the person chose, longer than the snapshots. */
@Entity(tableName = "day")
data class DayEntity(
    @PrimaryKey val epochDay: Long,
    /** BASIC, USAGE or DEEP: where the values of this day come from. */
    val accessLevel: String,
    /** Name of the PowerSource with DEEP. Days are only compared with days of the same level and source. */
    val powerSource: String?,
    /** The time the counters cover: on battery with DEEP, by the clock below. */
    val lengthMs: Long,
    /** Points the battery level fell while no charger was seen. */
    val levelDrop: Int,
    val screenOnMs: Long?,
    val screenOffMs: Long?,
    val mobileRadioActiveMs: Long?,
    /** The least time the mobile radio was active with the screen off. */
    val radioScreenOffMs: Long?,
    val signalNoneMs: Long?,
    val signalPoorMs: Long?,
    val signalTotalMs: Long?,
    /** What 100 % of the battery use was on this day. */
    val baseMah: Double?,
    val screenMah: Double?,
    val cellMah: Double?,
    val dischargeMah: Long?,
)

/** One app on one finished day; an app without a row did nothing that day. Null: not known at the level of the day. */
@Entity(
    tableName = "app_day",
    primaryKeys = ["epochDay", "appKey"],
    foreignKeys = [ForeignKey(DayEntity::class, ["epochDay"], ["epochDay"], onDelete = ForeignKey.CASCADE)],
)
data class AppDayEntity(
    val epochDay: Long,
    /** As Analysis.keyOf: package name or "uid:N"; "android" for all system UIDs together. */
    val appKey: String,
    val powerMah: Double?,
    val onScreenMs: Long,
    val foregroundServiceMs: Long,
    val cpuMs: Long?,
    val partialWakelockMs: Long?,
    val longestWakelockMs: Long?,
    val wakeupAlarms: Long?,
    /** Jobs and syncs. */
    val jobCount: Long?,
    val gpsMs: Long?,
    val wifiScansBackground: Long?,
    val mobileBytes: Long,
    val wifiBytes: Long,
    val mobileBackgroundBytes: Long,
)

/** What the person did with a recommendation. Rows are kept; [endedMs] says that one no longer counts. */
@Entity(tableName = "reaction")
data class ReactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /**
     * HIDDEN or FOLLOWED. What was called fine stays in the preferences of FindingMarks, for findings and
     * recommendations alike.
     */
    val kind: String,
    /** Names of Span, Rule, FindingKind (null unless the rule is FINDING) and Metric in core/advice. */
    val span: String,
    val rule: String,
    val finding: String?,
    val metric: String,
    val subject: String,
    val atMs: Long,
    val epochDay: Long,
    /** Per hour, or a share: measured when the person reacted, and the normal value then. */
    val measured: Double,
    val normal: Double?,
    val endedMs: Long? = null,
)

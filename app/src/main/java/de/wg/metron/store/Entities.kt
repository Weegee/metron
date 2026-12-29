// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * What a finished charge or discharge says about the full capacity; kept beyond the snapshots, which go after 10 days.
 */
@Entity(tableName = "capacity_run")
data class CapacityRunEntity(@PrimaryKey val endMs: Long, val points: Int, val capacityMah: Int)

/** One snapshot: basic battery values always, checkin values only with deep access. */
@Entity(tableName = "snapshot", indices = [Index("timeMs")])
data class SnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timeMs: Long,
    val levelPercent: Int,
    val chargeCounterUah: Long?,
    val currentAverageUa: Long?,
    val temperatureDeciC: Int?,
    val voltageMv: Int?,
    val plugged: Boolean,
    val screenOn: Boolean,
    val cycleCount: Int?,
    /** BASIC, USAGE or DEEP. */
    val accessLevel: String,
    /** ADB_GRANT or SHIZUKU. */
    val deepSource: String?,
    val windowStartClockMs: Long?,
    val unpluggedMs: Long?,
    val screenOffMs: Long?,
    val screenOnMs: Long?,
    val mobileRadioActiveMs: Long?,
    val dischargeMah: Long?,
    /** Name of the DumpFailure when the dump failed. */
    val checkinFailure: String?,
    /** Name of the PowerSource of the charge values; null in snapshots of 0.1.1, whose values are not used. */
    val powerSource: String? = null,
    /** What the battery really gave out, as `--usage` says. */
    val usageDrainMah: Double? = null,
    /** The full capacity Android has learned (`bt`), in mAh; null until it has learned one. */
    val learnedCapacityMah: Int? = null,
    /** The age of the statistics (`bt` totalRealtime); null without checkin values and before schema 3. */
    val statsAgeMs: Long? = null,
    /** `SystemClock.elapsedRealtime` when the statistics were read; null before schema 3. */
    val elapsedRealtimeMs: Long? = null,
    /**
     * The kernel's random id of this start of the phone; null before schema 3 or when it cannot be read. Not
     * `Settings.Global.BOOT_COUNT`: that also counts restarts of Android's system service alone.
     */
    val bootId: String? = null,
    /** Time on battery by strength of the mobile signal (`sgt`); null without checkin values and before schema 4. */
    val signalNoneMs: Long? = null,
    val signalPoorMs: Long? = null,
    val signalTotalMs: Long? = null,
    /**
     * `SystemClock.elapsedRealtime` of the earlier reading, in the same start of the phone, whose charge values this
     * snapshot carries, [dischargeMah] among them; null when they were read with it.
     */
    val chargeElapsedMs: Long? = null,
)

@Entity(
    tableName = "uid_total",
    primaryKeys = ["snapshotId", "uid"],
    foreignKeys = [ForeignKey(SnapshotEntity::class, ["id"], ["snapshotId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("snapshotId")],
)
data class UidTotalEntity(
    val snapshotId: Long,
    val uid: Int,
    /** Package names separated by a line break. */
    val packages: String,
    val powerMah: Double,
    val screenMah: Double,
    val cpuMs: Long,
    val topMs: Long,
    val backgroundMs: Long,
    val foregroundServiceMs: Long,
    val partialWakelockMs: Long,
    val longestWakelockMs: Long,
    val wakelockCount: Long,
    val wakeupAlarms: Long,
    val jobCount: Long,
    val jobMs: Long,
    val syncCount: Long,
    val gpsMs: Long,
    val wifiScanCountBackground: Long,
    val mobileBytes: Long,
    val wifiBytes: Long,
    val mobileBackgroundBytes: Long,
    val wifiBackgroundBytes: Long,
    /** "component=mAh" lines: the UID's charge on battery without the screen. */
    @ColumnInfo(defaultValue = "") val components: String = "",
)

/** Usage and data of one app in the section since the previous snapshot. */
@Entity(
    tableName = "app_usage",
    primaryKeys = ["snapshotId", "packageName"],
    foreignKeys = [ForeignKey(SnapshotEntity::class, ["id"], ["snapshotId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("snapshotId")],
)
data class AppUsageEntity(
    val snapshotId: Long,
    val packageName: String,
    val foregroundMs: Long,
    val foregroundServiceMs: Long,
    val mobileBytes: Long,
    val wifiBytes: Long,
    val mobileBackgroundBytes: Long,
    val wifiBackgroundBytes: Long,
)

@Entity(
    tableName = "system_total",
    primaryKeys = ["snapshotId", "kind", "name"],
    foreignKeys = [ForeignKey(SnapshotEntity::class, ["id"], ["snapshotId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("snapshotId")],
)
data class SystemTotalEntity(
    val snapshotId: Long,
    /**
     * component, component_apps (the billed part, with `--usage`), kernel_wakelock, wakeup_reason or screen_off
     * ([DRAIN]: what the battery gave out with the screen off, [ESTIMATED]: Android's estimates for that time).
     */
    val kind: String,
    val name: String,
    val value: Double,
) {
    companion object {
        const val COMPONENT = "component"
        const val COMPONENT_APPS = "component_apps"
        const val KERNEL_WAKELOCK = "kernel_wakelock"
        const val WAKEUP_REASON = "wakeup_reason"
        const val SCREEN_OFF = "screen_off"
        const val DRAIN = "drain"
        const val ESTIMATED = "estimated"
    }
}

/**
 * An app Metron saw installed, so that it keeps its name after it is removed. Kept for 60 days after it was last
 * seen. The icon is stored only for apps a person can remove.
 */
@Entity(tableName = "known_app", primaryKeys = ["uid", "packageName"])
class KnownAppEntity(
    val uid: Int,
    val packageName: String,
    val label: String,
    val lastSeenMs: Long,
    /** A small PNG. */
    val icon: ByteArray? = null,
)

/** The part of a [KnownAppEntity] that a new snapshot changes. */
class KnownAppSeen(val uid: Int, val packageName: String, val label: String, val lastSeenMs: Long)

/** Whether the icon of a known app is stored. */
class KnownAppIcon(val uid: Int, val packageName: String, val hasIcon: Boolean)

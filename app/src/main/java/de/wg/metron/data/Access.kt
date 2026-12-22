// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.content.Context
import android.content.pm.PackageManager
import de.wg.metron.data.shell.PrivilegeChecker
import de.wg.metron.data.shell.ShizukuBridge

/** How much Metron can read: basic values always, usage with usage access, deep values with adb or Shizuku. */
enum class AccessLevel { BASIC, USAGE, DEEP }

/** Where deep values come from. The adb grant comes first: it survives restarts and needs no running service. */
enum class DeepSource { ADB_GRANT, SHIZUKU }

data class AccessState(
    val usageAccess: Boolean,          // AppOpsManager OPSTR_GET_USAGE_STATS == MODE_ALLOWED
    val dumpGranted: Boolean,          // checkSelfPermission(DUMP)
    val batteryStatsGranted: Boolean,  // checkSelfPermission(BATTERY_STATS)
    /** checkSelfPermission(INTERACT_ACROSS_USERS); dumpsys batterystats refuses without it (device probe, plan 003). */
    val crossUserGranted: Boolean,
    val shizukuInstalled: Boolean,     // package moe.shizuku.privileged.api installed
    val shizukuRunning: Boolean,       // Shizuku.pingBinder()
    val shizukuPermitted: Boolean,     // Shizuku.checkSelfPermission() == PERMISSION_GRANTED
) {
    val deepSource: DeepSource? get() = when {
        dumpGranted && batteryStatsGranted && crossUserGranted -> DeepSource.ADB_GRANT
        shizukuRunning && shizukuPermitted -> DeepSource.SHIZUKU
        else -> null
    }
    val level: AccessLevel get() = when {
        deepSource != null -> AccessLevel.DEEP
        usageAccess -> AccessLevel.USAGE
        else -> AccessLevel.BASIC
    }
}

/** Reads the current access state; cheap enough to call on every resume. */
open class AccessDetector(
    private val context: Context,
    private val shizuku: ShizukuBridge = ShizukuBridge(context),
) {
    open fun current(): AccessState {
        val running = shizuku.ping()
        return AccessState(
            usageAccess = PrivilegeChecker.hasUsageStats(context),
            dumpGranted = PrivilegeChecker.hasDump(context),
            batteryStatsGranted = PrivilegeChecker.hasBatteryStats(context),
            crossUserGranted = PrivilegeChecker.hasInteractAcrossUsers(context),
            shizukuInstalled = isInstalled(SHIZUKU_PACKAGE),
            shizukuRunning = running,
            shizukuPermitted = running && shizuku.hasPermission(),
        )
    }

    /** The same for a reading: Shizuku gets a moment to reach a process that has just started. */
    suspend fun awaited(): AccessState {
        val now = current()
        if (now.deepSource != null || !now.shizukuInstalled) return now
        shizuku.awaitArrival()
        return current()
    }

    private fun isInstalled(packageName: String): Boolean = try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    }
}

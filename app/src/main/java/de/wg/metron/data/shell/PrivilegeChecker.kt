// SPDX-License-Identifier: GPL-3.0-only
// Adapted from BatStats (https://github.com/mlm-games/batstats), file app/src/main/java/app/batstats/battery/util/PrivilegeChecker.kt at commit 75f9b62,
// licensed GPL-3.0. Changes for Metron: package, root and Koin checks removed, Shizuku checks moved to AccessDetector,
// usage access also counts in MODE_DEFAULT when PACKAGE_USAGE_STATS is granted (as Android's UsageStatsService checks it).
package de.wg.metron.data.shell

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Process

object PrivilegeChecker {
    const val INTERACT_ACROSS_USERS = "android.permission.INTERACT_ACROSS_USERS"

    private fun granted(context: Context, permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun hasDump(context: Context): Boolean = granted(context, Manifest.permission.DUMP)

    fun hasBatteryStats(context: Context): Boolean = granted(context, Manifest.permission.BATTERY_STATS)

    fun hasInteractAcrossUsers(context: Context): Boolean = granted(context, INTERACT_ACROSS_USERS)

    /** All four reading rights, each as a permission: what `pm grant` gives, whatever usage access says. */
    fun hasAllGrants(context: Context): Boolean =
        hasDump(context) && hasBatteryStats(context) && hasInteractAcrossUsers(context) &&
            granted(context, Manifest.permission.PACKAGE_USAGE_STATS)

    fun hasUsageStats(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = try {
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } catch (_: Throwable) {
            return false
        }
        return when (mode) {
            AppOpsManager.MODE_ALLOWED -> true
            // Not set in Settings: Android then asks the permission, which `adb shell pm grant` gives.
            AppOpsManager.MODE_DEFAULT -> granted(context, Manifest.permission.PACKAGE_USAGE_STATS)
            else -> false
        }
    }

    fun describeGrants(context: Context): Map<String, Boolean> = mapOf(
        "DUMP" to hasDump(context),
        "BATTERY_STATS" to hasBatteryStats(context),
        "PACKAGE_USAGE_STATS" to hasUsageStats(context),
        "INTERACT_ACROSS_USERS" to hasInteractAcrossUsers(context),
    )
}

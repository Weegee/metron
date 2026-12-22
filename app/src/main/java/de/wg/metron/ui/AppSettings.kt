// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.net.toUri

/** Which page of the system settings the button in the app detail opens. */
enum class SettingsTarget { BATTERY, APP_INFO, NONE }

/** The settings page of one app: its battery page where the phone has one, else the app info. */
object AppSettings {
    /** Android Settings opens the battery page of one app with this action; the SDK does not list it. */
    const val ACTION_APP_BATTERY = "android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL"

    private fun battery(pkg: String) = Intent(ACTION_APP_BATTERY, "package:$pkg".toUri())
    private fun appInfo(pkg: String) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$pkg".toUri())

    /** NONE for an app that is not installed. */
    fun target(context: Context, pkg: String): SettingsTarget = try {
        context.packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        if (battery(pkg).resolveActivity(context.packageManager) != null) SettingsTarget.BATTERY else SettingsTarget.APP_INFO
    } catch (_: PackageManager.NameNotFoundException) {
        SettingsTarget.NONE
    }

    fun open(context: Context, pkg: String) {
        if (target(context, pkg) == SettingsTarget.BATTERY) {
            try {
                context.startActivity(battery(pkg))
                return
            } catch (_: ActivityNotFoundException) {
                // Fall back to the app info below.
            } catch (_: SecurityException) {
                // A phone may keep the battery page to itself.
            }
        }
        context.startActivity(appInfo(pkg))
    }
}

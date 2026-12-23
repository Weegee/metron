// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.setup

import android.content.ContentResolver
import android.provider.Settings

/** Wireless debugging. The SDK does not list this constant; apps may read the key all the same. */
const val ADB_WIFI = "adb_wifi_enabled"

/**
 * The developer options and both kinds of debugging as the phone has them now.
 *
 * By the reference of `Settings.Global`, Android always answers 0 to third-party apps for the developer options and USB
 * debugging; a Pixel with Android 17 does so for all three keys (seen 2026-12-23), some phones may still tell the truth.
 * So "on" is always believed, "off" only from a phone that admits to its developer options; else it is unknown.
 */
fun readSwitches(resolver: ContentResolver): Switches {
    val options = read(resolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED)
    val honest = options == true
    fun believed(value: Boolean?) = value.takeIf { it == true || honest }
    return Switches(
        options = believed(options),
        usb = believed(read(resolver, Settings.Global.ADB_ENABLED)),
        wifi = believed(read(resolver, ADB_WIFI)),
    )
}

/** A key that was never written is off; null when the phone keeps it to itself. */
private fun read(resolver: ContentResolver, key: String): Boolean? = try {
    Settings.Global.getString(resolver, key) == "1"
} catch (_: SecurityException) {
    null
}

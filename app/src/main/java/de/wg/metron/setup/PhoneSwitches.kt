// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.setup

import android.content.ContentResolver
import android.provider.Settings

/** Wireless debugging. The SDK does not list this constant; apps may read the key all the same. */
const val ADB_WIFI = "adb_wifi_enabled"

/** The developer options and both kinds of debugging as the phone has them now. */
fun readSwitches(resolver: ContentResolver): Switches = Switches(
    options = read(resolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED),
    usb = read(resolver, Settings.Global.ADB_ENABLED),
    wifi = read(resolver, ADB_WIFI),
)

/** A key that was never written is off; null when the phone keeps it to itself. */
private fun read(resolver: ContentResolver, key: String): Boolean? = try {
    Settings.Global.getString(resolver, key) == "1"
} catch (_: SecurityException) {
    null
}

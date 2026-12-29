// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.content.Context
import android.telephony.TelephonyManager

/**
 * The level of the mobile signal as Android reported it last, 0 to 4, without any permission. Null without a modem or
 * a report.
 */
fun signalLevelOf(context: Context): Int? = try {
    context.getSystemService(TelephonyManager::class.java)?.signalStrength?.level
} catch (_: RuntimeException) {
    // SecurityException or UnsupportedOperationException on phones that refuse it: unknown.
    null
}

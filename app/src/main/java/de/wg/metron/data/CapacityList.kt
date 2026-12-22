// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.content.Context
import java.io.IOException

/**
 * The capacities when new that Metron carries, written by tools/build-capacity-table.py: one line per phone with
 * Build.DEVICE, Build.MODEL and mAh. Both names must fit, because the same name can hold another battery elsewhere.
 */
object CapacityList {
    const val ASSET = "capacity_when_new.csv"

    fun of(context: Context, device: String, model: String): Int? = try {
        context.assets.open(ASSET).bufferedReader().useLines { find(it, device, model) }
    } catch (_: IOException) {
        null
    }

    internal fun find(lines: Sequence<String>, device: String, model: String): Int? {
        val start = "$device,$model,"
        return lines.firstOrNull { it.startsWith(start, ignoreCase = true) }?.drop(start.length)?.toIntOrNull()
    }
}

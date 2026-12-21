// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.checkin

/**
 * Splits one checkin line at commas outside double quotes and removes the outer quotes of a field.
 * Names of jobs, syncs, processes and kernel wakelocks are quoted and may contain commas.
 */
internal fun splitCheckinLine(line: String): List<String> {
    val fields = ArrayList<String>()
    val field = StringBuilder()
    var quoted = false
    for (c in line) {
        when {
            c == '"' -> quoted = !quoted
            c == ',' && !quoted -> {
                fields += field.toString()
                field.setLength(0)
            }
            else -> field.append(c)
        }
    }
    fields += field.toString()
    return fields
}

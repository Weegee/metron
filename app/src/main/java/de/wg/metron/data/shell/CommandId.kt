// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data.shell

/**
 * The only commands the Shizuku helper runs. Only the ordinal crosses the binder; the helper never runs
 * text it receives, and there is no `sh -c`.
 */
enum class CommandId(val argv: List<String>) {
    BATTERYSTATS_CHECKIN(listOf("/system/bin/dumpsys", "batterystats", "--checkin")),
    BATTERYSTATS_USAGE(listOf("/system/bin/dumpsys", "batterystats", "--usage"));

    companion object {
        /** The command for a number from the binder, or null for an unknown number. */
        fun fromOrdinal(ordinal: Int): CommandId? = entries.getOrNull(ordinal)
    }
}

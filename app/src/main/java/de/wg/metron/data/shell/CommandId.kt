// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data.shell

import de.wg.metron.BuildConfig

/**
 * The only commands the Shizuku helper runs. Only the ordinal, a package name and a UID cross the binder; the helper
 * never runs text it receives, and there is no `sh -c`. New entries go to the end.
 *
 * The `GRANT_` commands name the package fixed at build time: Metron grants only itself, and only these four.
 */
enum class CommandId(val argv: List<String>) {
    BATTERYSTATS_CHECKIN(listOf("/system/bin/dumpsys", "batterystats", "--checkin")),
    BATTERYSTATS_USAGE(listOf("/system/bin/dumpsys", "batterystats", "--usage")),
    BACKGROUND_OP(listOf("/system/bin/cmd", "appops", "get", "{package}", "RUN_ANY_IN_BACKGROUND")),
    BACKGROUND_OP_IGNORE(listOf("/system/bin/cmd", "appops", "set", "{package}", "RUN_ANY_IN_BACKGROUND", "ignore")),
    // Never "default": Android keeps the app restricted for over an hour then, although appops shows "default".
    BACKGROUND_OP_ALLOW(listOf("/system/bin/cmd", "appops", "set", "{package}", "RUN_ANY_IN_BACKGROUND", "allow")),
    // Without a user Android 17 answers "unknown" for every app. ShellTarget only lets apps of the first user through.
    RESTRICTION_LEVEL(listOf("/system/bin/am", "get-bg-restriction-level", "--user", "0", "{package}")),
    EXEMPT_LIST(listOf("/system/bin/cmd", "deviceidle", "whitelist")),
    EXEMPT_ADD(listOf("/system/bin/cmd", "deviceidle", "whitelist", "+{package}")),
    EXEMPT_REMOVE(listOf("/system/bin/cmd", "deviceidle", "whitelist", "-{package}")),
    DATA_BLOCKED_LIST(listOf("/system/bin/cmd", "netpolicy", "list", "restrict-background-blacklist")),
    DATA_FREE_LIST(listOf("/system/bin/cmd", "netpolicy", "list", "restrict-background-whitelist")),
    DATA_BLOCK(listOf("/system/bin/cmd", "netpolicy", "add", "restrict-background-blacklist", "{uid}")),
    DATA_UNBLOCK(listOf("/system/bin/cmd", "netpolicy", "remove", "restrict-background-blacklist", "{uid}")),
    GRANT_DUMP(listOf("/system/bin/pm", "grant", BuildConfig.APPLICATION_ID, "android.permission.DUMP")),
    GRANT_BATTERY_STATS(listOf("/system/bin/pm", "grant", BuildConfig.APPLICATION_ID, "android.permission.BATTERY_STATS")),
    GRANT_USAGE_STATS(listOf("/system/bin/pm", "grant", BuildConfig.APPLICATION_ID, "android.permission.PACKAGE_USAGE_STATS")),
    GRANT_ACROSS_USERS(listOf("/system/bin/pm", "grant", BuildConfig.APPLICATION_ID, "android.permission.INTERACT_ACROSS_USERS"));

    /** The arguments with [target] filled in; null when the command needs an app and [target] is missing or invalid. */
    fun argvFor(target: ShellTarget?): List<String>? {
        if (argv.none { PACKAGE in it || UID in it }) return argv
        val app = target?.takeIf { it.isValid } ?: return null
        return argv.map { it.replace(PACKAGE, app.packageName).replace(UID, app.uid.toString()) }
    }

    companion object {
        private const val PACKAGE = "{package}"
        private const val UID = "{uid}"

        /** The four reading rights, one command each. */
        val GRANTS = listOf(GRANT_DUMP, GRANT_BATTERY_STATS, GRANT_USAGE_STATS, GRANT_ACROSS_USERS)

        /** The command for a number from the binder, or null for an unknown number. */
        fun fromOrdinal(ordinal: Int): CommandId? = entries.getOrNull(ordinal)
    }
}

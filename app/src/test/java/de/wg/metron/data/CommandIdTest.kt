// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import de.wg.metron.BuildConfig
import de.wg.metron.data.shell.CommandId
import de.wg.metron.data.shell.ShellTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandIdTest {
    private val cmd = "/system/bin/cmd"
    private val pm = "/system/bin/pm"
    private val app = ShellTarget("org.example.app", 10123)

    @Test
    fun onlyTheListedCommandsAreAllowed() {
        assertEquals(
            listOf(
                listOf("/system/bin/dumpsys", "batterystats", "--checkin"),
                listOf("/system/bin/dumpsys", "batterystats", "--usage"),
                listOf(cmd, "appops", "get", "{package}", "RUN_ANY_IN_BACKGROUND"),
                listOf(cmd, "appops", "set", "{package}", "RUN_ANY_IN_BACKGROUND", "ignore"),
                listOf(cmd, "appops", "set", "{package}", "RUN_ANY_IN_BACKGROUND", "allow"),
                listOf("/system/bin/am", "get-bg-restriction-level", "--user", "0", "{package}"),
                listOf(cmd, "deviceidle", "whitelist"),
                listOf(cmd, "deviceidle", "whitelist", "+{package}"),
                listOf(cmd, "deviceidle", "whitelist", "-{package}"),
                listOf(cmd, "netpolicy", "list", "restrict-background-blacklist"),
                listOf(cmd, "netpolicy", "list", "restrict-background-whitelist"),
                listOf(cmd, "netpolicy", "add", "restrict-background-blacklist", "{uid}"),
                listOf(cmd, "netpolicy", "remove", "restrict-background-blacklist", "{uid}"),
                listOf(pm, "grant", "de.wg.metron", "android.permission.DUMP"),
                listOf(pm, "grant", "de.wg.metron", "android.permission.BATTERY_STATS"),
                listOf(pm, "grant", "de.wg.metron", "android.permission.PACKAGE_USAGE_STATS"),
                listOf(pm, "grant", "de.wg.metron", "android.permission.INTERACT_ACROSS_USERS"),
            ),
            CommandId.entries.map { it.argv },
        )
        assertEquals(CommandId.BATTERYSTATS_CHECKIN, CommandId.fromOrdinal(0))
        assertEquals(CommandId.BATTERYSTATS_USAGE, CommandId.fromOrdinal(1))
        assertTrue(CommandId.entries.none { command -> command.argv.any { it == "default" } })
    }

    @Test
    fun theTargetIsOneArgumentAndOnlyWhenItIsValid() {
        assertEquals(
            listOf(cmd, "deviceidle", "whitelist", "+org.example.app"), CommandId.EXEMPT_ADD.argvFor(app),
        )
        assertEquals("10123", CommandId.DATA_BLOCK.argvFor(app)!!.last())
        assertEquals(CommandId.EXEMPT_LIST.argv, CommandId.EXEMPT_LIST.argvFor(null))
        assertNull(CommandId.BACKGROUND_OP.argvFor(null))
        assertNull(CommandId.BACKGROUND_OP.argvFor(ShellTarget("org.example.app;reboot", 10123)))
        assertNull(CommandId.DATA_BLOCK.argvFor(ShellTarget("org.example.app", 1000)))
    }

    @Test
    fun theGrantsNameOnlyMetronAndTakeNoTarget() {
        assertEquals(4, CommandId.GRANTS.size)
        CommandId.GRANTS.forEach { command ->
            assertEquals(command.argv, command.argvFor(null))
            assertEquals(command.argv, command.argvFor(app))
            assertEquals(BuildConfig.APPLICATION_ID, command.argv[2])
            assertTrue(command.argv.none { "{package}" in it || it == app.packageName })
        }
    }

    @Test
    fun unknownNumbersAreRefused() {
        assertNull(CommandId.fromOrdinal(99))
        assertNull(CommandId.fromOrdinal(-1))
    }
}

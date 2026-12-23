// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import de.wg.metron.core.advice.Setting.BACKGROUND_DATA
import de.wg.metron.core.advice.Setting.BACKGROUND_USE
import de.wg.metron.core.advice.SettingState.ALLOWED
import de.wg.metron.core.advice.SettingState.RESTRICTED
import de.wg.metron.core.advice.SettingState.UNRESTRICTED
import de.wg.metron.data.shell.CommandId
import de.wg.metron.data.shell.ShellTarget
import de.wg.metron.data.shell.ShizukuBridge
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** An invented phone that answers like the commands do. */
private class FakePhone : Shell {
    var mode = "allow"
    var listed = false
    var blocked = false
    var free = false
    var shizuku = true
    var accepts = true
    /** How many readings the level lags behind; a large number never follows. */
    var lag = 0
    private var level = "adaptive_bucket"
    private var left = 0
    val writes = mutableListOf<CommandId>()

    override suspend fun run(command: CommandId, target: ShellTarget?): ShizukuBridge.RunResult {
        if (!shizuku) return ShizukuBridge.RunResult.Error("not running", ShizukuBridge.Failure.NOT_RUNNING)
        val app = "org.example.sync"
        val output = when (command) {
            CommandId.BACKGROUND_OP -> "RUN_ANY_IN_BACKGROUND: $mode\n"
            CommandId.EXEMPT_LIST -> "system,org.example.core,10001\n" + if (listed) "user,$app,10123\n" else ""
            CommandId.RESTRICTION_LEVEL -> {
                if (left > 0) left-- else level = if (mode == "ignore") "background_restricted" else "adaptive_bucket"
                level
            }
            CommandId.DATA_BLOCKED_LIST -> "Restrict background blacklisted UIDs: " + if (blocked) "10123 " else "none"
            CommandId.DATA_FREE_LIST -> "Restrict background whitelisted UIDs: " + if (free) "10123 " else "none"
            else -> {
                writes += command
                if (accepts) change(command)
                ""
            }
        }
        return ShizukuBridge.RunResult.Success(output)
    }

    private fun change(command: CommandId) {
        when (command) {
            CommandId.BACKGROUND_OP_IGNORE -> mode = "ignore"
            CommandId.BACKGROUND_OP_ALLOW -> mode = "allow"
            CommandId.EXEMPT_ADD -> listed = true
            CommandId.EXEMPT_REMOVE -> listed = false
            CommandId.DATA_BLOCK -> blocked = true
            CommandId.DATA_UNBLOCK -> blocked = false
            else -> {}
        }
        left = lag
    }
}

class SettingControlTest {
    private val phone = FakePhone()
    private val app = "org.example.sync"
    private var vpn = false
    private val live = object : LiveReader {
        override fun services(fromMs: Long, toMs: Long): Map<String, ServiceState>? = null
        override fun backgroundRestricted(packageName: String): Boolean? = null
        override fun isVpnApp(packageName: String) = vpn
    }
    private val control = SettingControl("de.wg.metron", live, { if (it == app) 10123 else null }, phone) {}

    private fun set(setting: de.wg.metron.core.advice.Setting, wanted: de.wg.metron.core.advice.SettingState) =
        runBlocking { control.set(setting, app, wanted) }

    private fun known(state: de.wg.metron.core.advice.SettingState, settled: Boolean = true) =
        SettingReading.Known(state, settled)

    @Test
    fun restrictingAndTakingItBackRunTheseCommands() {
        assertEquals(known(RESTRICTED), set(BACKGROUND_USE, RESTRICTED))
        assertEquals(known(ALLOWED), set(BACKGROUND_USE, ALLOWED))
        assertEquals(
            listOf(
                CommandId.EXEMPT_REMOVE, CommandId.BACKGROUND_OP_IGNORE,
                CommandId.BACKGROUND_OP_ALLOW, CommandId.EXEMPT_REMOVE,
            ),
            phone.writes,
        )
    }

    @Test
    fun anUnrestrictedAppComesBackUnrestricted() {
        phone.listed = true
        assertEquals(known(UNRESTRICTED), runBlocking { control.read(BACKGROUND_USE, app) })
        assertEquals(known(RESTRICTED), set(BACKGROUND_USE, RESTRICTED))
        assertEquals(known(UNRESTRICTED), set(BACKGROUND_USE, UNRESTRICTED))
    }

    @Test
    fun theLevelMayFollowLate() {
        phone.lag = 2
        assertEquals(known(RESTRICTED), set(BACKGROUND_USE, RESTRICTED))
    }

    @Test
    fun aLevelThatDoesNotFollowIsSaid() {
        phone.lag = 100
        assertEquals(known(RESTRICTED, settled = false), set(BACKGROUND_USE, RESTRICTED))
    }

    @Test
    fun whatTheSystemDoesNotTakeStaysAsRead() {
        phone.accepts = false
        assertEquals(known(ALLOWED), set(BACKGROUND_USE, RESTRICTED))
    }

    @Test
    fun aProtectedAppGetsNoCommandButCanBeFreed() {
        vpn = true
        assertEquals(SettingReading.Unknown(ChangeProblem.PROTECTED), set(BACKGROUND_USE, RESTRICTED))
        assertEquals(emptyList<CommandId>(), phone.writes)
        assertEquals(known(ALLOWED), set(BACKGROUND_USE, ALLOWED))
    }

    @Test
    fun backgroundDataIsBlockedAndAnAppWithUnlimitedDataIsLeftAlone() {
        assertEquals(known(RESTRICTED), set(BACKGROUND_DATA, RESTRICTED))
        assertEquals(known(ALLOWED), set(BACKGROUND_DATA, ALLOWED))
        assertEquals(SettingReading.Unknown(ChangeProblem.UNCLEAR), set(BACKGROUND_DATA, UNRESTRICTED))
        phone.free = true
        assertEquals(SettingReading.Unknown(ChangeProblem.UNCLEAR), runBlocking { control.read(BACKGROUND_DATA, app) })
    }

    @Test
    fun withoutShizukuOrTheAppNothingIsRead() {
        phone.shizuku = false
        assertEquals(SettingReading.Unknown(ChangeProblem.NO_SHIZUKU), runBlocking { control.read(BACKGROUND_USE, app) })
        assertEquals(
            SettingReading.Unknown(ChangeProblem.NOT_INSTALLED),
            runBlocking { control.read(BACKGROUND_USE, "org.example.gone") },
        )
    }
}

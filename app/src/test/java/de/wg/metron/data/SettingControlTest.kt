// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import de.wg.metron.core.advice.Setting.BACKGROUND_DATA
import de.wg.metron.core.advice.Setting.BACKGROUND_USE
import de.wg.metron.core.advice.SettingState.ALLOWED
import de.wg.metron.core.advice.SettingState.RESTRICTED
import de.wg.metron.core.advice.SettingState.UNRESTRICTED
import de.wg.metron.data.shell.CommandId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingControlTest {
    private val phone = InventedPhone()
    private val app = "org.example.sync"
    private var vpn = false
    private var vpnApp: String? = null
    private var shared = listOf(app)
    private val live = object : LiveReader {
        override fun services(fromMs: Long, toMs: Long): Map<String, ServiceState>? = null
        override fun backgroundRestricted(packageName: String): Boolean? = null
        override fun isVpnApp(packageName: String) = vpn || packageName == vpnApp
    }
    private val control = SettingControl(
        "de.wg.metron", live, { if (it == app) 10123 else null }, packagesOf = { shared }, shell = phone,
    ) {}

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
    fun appsSharingTheAppIdAreNamedInOrder() {
        shared = listOf("org.example.zeta", app, "org.example.alpha")
        assertEquals(listOf("org.example.alpha", "org.example.zeta"), control.sharing(app))
        assertEquals(emptyList<String>(), control.sharing("org.example.gone"))
    }

    @Test
    fun aProtectedAppSharingTheAppIdKeepsBackgroundDataOn() {
        shared = listOf(app, "org.example.vpn")
        vpnApp = "org.example.vpn"
        assertEquals(SettingReading.Unknown(ChangeProblem.PROTECTED), set(BACKGROUND_DATA, RESTRICTED))
        assertEquals(emptyList<CommandId>(), phone.writes)
        assertEquals(known(ALLOWED), set(BACKGROUND_DATA, ALLOWED))
        // Battery use is set for the one app.
        assertEquals(known(RESTRICTED), set(BACKGROUND_USE, RESTRICTED))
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

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

import de.wg.metron.core.advice.SettingState.ALLOWED
import de.wg.metron.core.advice.SettingState.RESTRICTED
import de.wg.metron.core.advice.SettingState.UNRESTRICTED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingParserTest {
    private val app = "org.example.sync"
    private val list = "system-excidle,org.example.core,10001\nuser,org.example.music,10124\n"
    private val listed = list + "user,$app,10123\n"
    private val ignore = "RUN_ANY_IN_BACKGROUND: ignore; time=+1h2m ago\n"
    private val none = "No operations.\nDefault mode: allow\n"

    private fun use(op: String, exempt: String = list) = SettingParser.backgroundUse(op, exempt, app)

    @Test
    fun appopsAndTheExemptListSayTheState() {
        assertEquals(RESTRICTED, use(ignore))
        assertNull(use(ignore, listed))
        assertEquals(ALLOWED, use(none))
        assertEquals(ALLOWED, use("RUN_ANY_IN_BACKGROUND: allow\n"))
        assertEquals(UNRESTRICTED, use("RUN_ANY_IN_BACKGROUND: default\n", listed))
    }

    @Test
    fun theModeOfTheUidWins() {
        assertEquals(RESTRICTED, use("Uid mode: RUN_ANY_IN_BACKGROUND: ignore\nRUN_ANY_IN_BACKGROUND: allow\n"))
    }

    @Test
    fun whatIsNotUnderstoodStaysUnknown() {
        assertNull(use("RUN_ANY_IN_BACKGROUND: deny\n"))
        assertNull(use("RUN_ANY_IN_BACKGROUND: foreground\n"))
        assertNull(use("Error: no such app\n"))
        assertNull(use(""))
        assertNull(use(none, ""))
        assertNull(use(none, "Error: no service\n"))
        assertNull(use(none, list + "system,$app,10123\n"))
    }

    private fun data(blocked: String, free: String, uid: Int = 10123) = SettingParser.backgroundData(
        "Restrict background blacklisted UIDs: $blocked", "Restrict background whitelisted UIDs: $free", uid,
    )

    @Test
    fun theTwoListsSayTheStateOfTheData() {
        assertEquals(ALLOWED, data("none", "none"))
        assertEquals(RESTRICTED, data("10124 10123 ", "none"))
        assertEquals(ALLOWED, data("101234 ", "none"))
        assertNull(data("10123 ", "10123 "))
        assertNull(data("x", "none"))
        assertNull(SettingParser.backgroundData("Error", "Restrict background whitelisted UIDs: none", 10123))
        assertNull(SettingParser.backgroundData("Restrict background blacklisted UIDs: none", "", 10123))
    }

    @Test
    fun theLevelFitsOrNot() {
        assertTrue(SettingParser.agrees("background_restricted\n", RESTRICTED))
        assertTrue(SettingParser.agrees("stopped", RESTRICTED))
        assertFalse(SettingParser.agrees("adaptive_bucket", RESTRICTED))
        assertTrue(SettingParser.agrees("adaptive_bucket", ALLOWED))
        assertTrue(SettingParser.agrees("exempted", UNRESTRICTED))
        assertFalse(SettingParser.agrees("background_restricted", ALLOWED))
        assertFalse(SettingParser.agrees("Error: no such app", ALLOWED))
        assertFalse(SettingParser.agrees("", ALLOWED))
    }
}

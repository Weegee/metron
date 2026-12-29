// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageDumpParserTest {
    private val dump = UsageDumpParser.parse(javaClass.getResource("/usage/window.txt")!!.readText())!!

    @Test
    fun onlyTheOnBatterySectionsCount() {
        assertTrue(dump.hasPowerStates)
        assertEquals(200.0, dump.actualDrainMah!!, 0.0)
        assertEquals(mapOf("screen" to 50.0, "cpu" to 30.0, "mobile_radio" to 80.0, "idle" to 10.0), dump.deviceMah)
        assertEquals(70.0, dump.appsMah.getValue("mobile_radio"), 0.0)
        assertEquals(0.0, dump.appsMah.getValue("idle"), 0.0)
        assertEquals(0, dump.droppedLines)
    }

    @Test
    fun theScreenOffSectionIsAlsoAddedUpByItself() {
        assertEquals(100.0, dump.screenOffMah!!, 0.001)
        val none = UsageDumpParser.parse("Estimated power use (mAh):\n Global\n (on battery, screen on)\n cpu: 1 apps: 1\n")!!
        assertNull(none.screenOffMah)
        val moved = UsageDumpParser.parse(
            "Estimated power use (mAh):\n Global\n (on battery, screen off/doze)\n cpu: 3 apps: 1\n reattributed: 2 apps: 2\n",
        )!!
        assertEquals(3.0, moved.screenOffMah!!, 0.001)
    }

    @Test
    fun uidsHaveTheirOwnComponentsWithoutTheSubStates() {
        assertEquals(mapOf("mobile_radio" to 70.0, "cpu" to 10.0), dump.uidMah.getValue(10100))
        assertEquals(mapOf("screen" to 50.0, "cpu" to 15.0), dump.uidMah.getValue(10101))
        assertEquals(mapOf("cpu" to 5.0), dump.uidMah.getValue(1000))
        // Used only on the charger: nothing on battery.
        assertNull(dump.uidMah[10102])
    }

    @Test
    fun everyUidFormIsRead() {
        fun uid(token: String) = UsageDumpParser.parse(
            "Estimated power use (mAh):\n UID $token: 1\n (on battery, screen on) cpu=1\n",
        )!!.uidMah.keys.singleOrNull()
        assertEquals(1000, uid("1000"))
        assertEquals(10188, uid("u0a188"))
        assertEquals(1_010_188, uid("u10a188"))
        assertEquals(99_005, uid("u0i5"))
        assertEquals(90_007, uid("u0ai7"))
        assertEquals(1_001_000, uid("u10s1000"))
        assertNull(uid("x17"))
    }

    @Test
    fun anOutputWithoutPowerStatesSaysSo() {
        val old = UsageDumpParser.parse(
            "  Estimated power use (mAh):\n    Capacity: 4000, Computed drain: 10, actual drain: 10-12\n" +
                "    Global\n      cpu: 10 apps: 10\n    UID u0a1: 10\n      cpu=10\n",
        )!!
        assertFalse(old.hasPowerStates)
        assertEquals(10.0, old.actualDrainMah!!, 0.0)
        assertTrue(old.uidMah.isEmpty())
    }

    @Test
    fun garbageNeverThrows() {
        assertNull(UsageDumpParser.parse(""))
        assertNull(UsageDumpParser.parse("Permission Denial: can't dump BatteryStats"))
        val odd = UsageDumpParser.parse(
            "Estimated power use (mAh):\nactual drain: many\nGlobal\n(on battery, screen on)\n: apps:\ncpu: . apps: 1\n" +
                "UID u9999999a1: 1\nUID : \n(on battery) cpu=NaN x= =3 cpu=1.2.3\nUID u0a5: 2\n(on battery) cpu=1e999 gps=-4\n" +
                "x".repeat(UsageDumpParser.MAX_LINE_CHARS + 1) + "\n",
        )!!
        assertNull(odd.actualDrainMah)
        assertTrue(odd.uidMah.values.all { it.isEmpty() } || odd.uidMah.isEmpty())
        assertTrue(odd.droppedLines > 0)
    }

    @Test
    fun theNumberOfUidsIsCapped() {
        val many = buildString {
            append("Estimated power use (mAh):\n")
            for (i in 0..UsageDumpParser.MAX_UIDS + 10) append("UID u0a$i: 1\n(on battery, screen on) cpu=1\n")
        }
        assertEquals(UsageDumpParser.MAX_UIDS, UsageDumpParser.parse(many)!!.uidMah.size)
    }

    /**
     * "actual drain" counts discharge on battery only, so nothing compared with it may hold time on the charger:
     * whatever Android writes outside the "on battery" sections changes no value.
     */
    @Test
    fun onlyTheOnBatterySectionsCountAgainstTheActualDrain() {
        fun dump(charger: Int) = """
            Estimated power use (mAh):
              Capacity: 4000, Computed drain: 40, actual drain: 40
              Global
                screen: $charger apps: $charger
                cpu: $charger apps: $charger
                (on battery, screen on)
                  screen: 30 apps: 30
                (not on battery, screen on)
                  screen: $charger apps: $charger
                  wifi: $charger apps: $charger
              UID u0a100: $charger fg: $charger
                screen=$charger cpu=$charger
                (on battery, screen on) screen=30
                (not on battery, screen on) screen=$charger cpu=$charger
        """.trimIndent()
        val parsed = UsageDumpParser.parse(dump(10))!!
        assertEquals(parsed, UsageDumpParser.parse(dump(9_000)))
        assertEquals(40.0, parsed.actualDrainMah!!, 0.0)
        assertEquals(mapOf("screen" to 30.0, "cpu" to 0.0, "wifi" to 0.0), parsed.deviceMah)
        assertEquals(mapOf(10_100 to mapOf("screen" to 30.0)), parsed.uidMah)
    }
}

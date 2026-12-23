// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.setup

import de.wg.metron.data.AccessState
import de.wg.metron.setup.SetupStep.DEBUGGING
import de.wg.metron.setup.SetupStep.INSTALL
import de.wg.metron.setup.SetupStep.OPTIONS
import de.wg.metron.setup.SetupStep.PAIR
import de.wg.metron.setup.SetupStep.START
import de.wg.metron.setup.SetupStep.UNLOCK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which step is done follows from what the phone says; only pairing and unreadable switches need the person's word. */
class SetupStepsTest {
    private val nothing = AccessState(
        usageAccess = false,
        dumpGranted = false,
        batteryStatsGranted = false,
        crossUserGranted = false,
        shizukuInstalled = false,
        shizukuRunning = false,
        shizukuPermitted = false,
    )
    private val installed = nothing.copy(shizukuInstalled = true)
    private val running = installed.copy(shizukuRunning = true)
    private val permitted = running.copy(shizukuPermitted = true)
    private val granted = installed.copy(dumpGranted = true, batteryStatsGranted = true, crossUserGranted = true)

    private val off = Switches(options = false, usb = false, wifi = false)
    private val options = off.copy(options = true)
    private val on = Switches(options = true, usb = true, wifi = true)
    private val unknown = Switches(options = null, usb = null, wifi = null)

    private fun phone(access: AccessState = nothing, switches: Switches = off, vararg confirmed: SetupStep) =
        PhoneSetup(access, switches, confirmed.toSet())

    private fun PhoneSetup.done(goal: SetupGoal) = SetupStep.entries.filter { isDone(it, goal) }

    private fun assertNext(expected: SetupStep, setup: PhoneSetup) {
        for (goal in SetupGoal.entries) assertEquals(goal.name, expected, setup.next(goal))
    }

    @Test
    fun aFreshPhoneStartsWithInstalling() {
        assertNext(INSTALL, phone())
        for (goal in SetupGoal.entries) assertEquals(emptyList<SetupStep>(), phone().done(goal))
    }

    @Test
    fun theStepsFollowOneAnother() {
        assertNext(OPTIONS, phone(installed))
        assertNext(DEBUGGING, phone(installed, options))
        assertNext(DEBUGGING, phone(installed, options.copy(usb = true)))
        assertNext(DEBUGGING, phone(installed, options.copy(wifi = true)))
        assertNext(PAIR, phone(installed, on))
        assertNext(START, phone(installed, on, PAIR))
        assertNext(UNLOCK, phone(running, on, PAIR))
        assertNull(phone(permitted, on, PAIR).next(SetupGoal.CHANGE))
        assertNull(phone(granted, on, PAIR).next(SetupGoal.SEE))
    }

    @Test
    fun aRunningShizukuSkipsTheStepsBeforeIt() {
        assertNext(UNLOCK, phone(running))
        for (goal in SetupGoal.entries) {
            assertEquals(listOf(INSTALL, OPTIONS, DEBUGGING, PAIR, START), phone(running).done(goal))
        }
    }

    @Test
    fun wirelessDebuggingSwitchedOffAgainIsTheNextStep() {
        assertNext(DEBUGGING, phone(installed, on.copy(wifi = false), PAIR, DEBUGGING))
    }

    @Test
    fun withoutShizukuItIsInstalledFirstWhateverWasConfirmed() {
        val setup = phone(nothing, on, PAIR)
        assertNext(INSTALL, setup)
        assertFalse(setup.isDone(PAIR, SetupGoal.SEE))
    }

    @Test
    fun readingThroughShizukuIsNotReadingForGood() {
        val setup = phone(permitted)
        assertFalse(setup.reached(SetupGoal.SEE))
        assertEquals(UNLOCK, setup.next(SetupGoal.SEE))
        assertTrue(setup.reached(SetupGoal.CHANGE))
        assertEquals(SetupStep.entries.toList(), setup.done(SetupGoal.CHANGE))
    }

    @Test
    fun theRightsStayWhenShizukuStops() {
        val setup = phone(granted)
        assertTrue(setup.reached(SetupGoal.SEE))
        assertEquals(SetupStep.entries.toList(), setup.done(SetupGoal.SEE))
        assertNull(setup.next(SetupGoal.SEE))
        assertFalse(setup.reached(SetupGoal.CHANGE))
        assertEquals(OPTIONS, setup.next(SetupGoal.CHANGE))
    }

    @Test
    fun whatThePhoneDoesNotTellNeedsTheWord() {
        assertNext(OPTIONS, phone(installed, unknown))
        assertNext(DEBUGGING, phone(installed, unknown, OPTIONS))
        assertNext(PAIR, phone(installed, unknown, OPTIONS, DEBUGGING))
        for (step in listOf(OPTIONS, DEBUGGING, PAIR)) assertTrue(step.name, phone(installed, unknown).needsWord(step))
        for (step in listOf(INSTALL, START, UNLOCK)) assertFalse(step.name, phone(installed, unknown).needsWord(step))
    }

    @Test
    fun whatThePhoneTellsCountsMoreThanTheWord() {
        val setup = phone(installed, on)
        assertTrue(setup.needsWord(PAIR))
        assertFalse(setup.needsWord(OPTIONS))
        assertFalse(setup.needsWord(DEBUGGING))
        assertNext(OPTIONS, phone(installed, off, OPTIONS))
    }

    @Test
    fun oneDebuggingSwitchThatIsOffDecides() {
        for (switches in listOf(Switches(true, false, null), Switches(true, null, false))) {
            val setup = phone(installed, switches, DEBUGGING)
            assertNext(DEBUGGING, setup)
            assertFalse(setup.needsWord(DEBUGGING))
        }
        for (switches in listOf(Switches(true, true, null), Switches(true, null, true))) {
            assertNext(DEBUGGING, phone(installed, switches))
            assertNext(PAIR, phone(installed, switches, DEBUGGING))
            assertTrue(phone(installed, switches).needsWord(DEBUGGING))
        }
    }

    @Test
    fun brandsByTheirMaker() {
        assertEquals(Brand.SAMSUNG, Brand.of("samsung"))
        for (maker in listOf("Xiaomi", "Redmi", "POCO")) assertEquals(maker, Brand.XIAOMI, Brand.of(maker))
        for (maker in listOf("OPPO", "OnePlus", "realme")) assertEquals(maker, Brand.OPPO, Brand.of(maker))
        for (maker in listOf("Google", "")) assertEquals(maker, Brand.OTHER, Brand.of(maker))
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import de.wg.metron.data.GrantResult
import de.wg.metron.setup.Brand
import de.wg.metron.setup.SetupStep
import de.wg.metron.setup.SetupUi
import de.wg.metron.setup.Unlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The setup screens: each button does its own thing, and what only one phone needs shows only there. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h800dp")
class SetupScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val calls = mutableListOf<String>()
    private var browser = true
    private var ui by mutableStateOf(SetupPhones.overview(SetupPhones.nothing))

    private val actions = SetupActions(
        openShizukuPage = { calls += "page"; browser },
        openAboutPhone = { calls += "about" },
        openDeveloperOptions = { calls += "options $it" },
        openShizuku = { calls += "shizuku" },
        openShizukuBattery = { calls += "battery" },
        confirm = { calls += "confirm $it" },
        pairAgain = { calls += "pair again" },
        unlock = { calls += "unlock" },
        confirmUnlock = { calls += "give" },
        dismissUnlock = { calls += "dismiss" },
    )

    private fun text(id: Int, vararg values: Any) = context.getString(id, *values)

    private fun node(id: Int) = compose.onNodeWithText(text(id))

    private fun tap(id: Int) = node(id).performScrollTo().performClick()

    private fun overview() = compose.setContent {
        MetronTheme {
            SetupOverview(ui, { calls += "back" }, { calls += "usage" }, { calls += "see" }, { calls += "change" },
                { calls += "computer" })
        }
    }

    private fun steps(first: SetupUi) {
        ui = first
        compose.setContent { MetronTheme { SetupStepScreen(ui, actions, { calls += "close" }, { calls += "computer" }) } }
    }

    private fun showing(next: SetupUi) {
        ui = next
        calls.clear()
        compose.waitForIdle()
    }

    private fun assertCalls(vararg expected: String) {
        assertEquals(expected.toList(), calls)
        calls.clear()
    }

    @Test
    fun theOverviewOffersTheNextGoal() {
        overview()
        compose.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        tap(R.string.setup_time_allow)
        tap(R.string.setup_do_see)
        tap(R.string.setup_computer)
        assertCalls("back", "usage", "see", "computer")

        showing(SetupPhones.overview(SetupPhones.permitted))
        node(R.string.setup_do_see).assertDoesNotExist()
        tap(R.string.setup_do_keep)
        assertCalls("see")

        showing(SetupPhones.overview(SetupPhones.granted))
        node(R.string.setup_time_allow).assertDoesNotExist()
        node(R.string.setup_do_see).assertDoesNotExist()
        node(R.string.setup_computer).assertDoesNotExist()
        tap(R.string.setup_do_change)
        assertCalls("change")

        showing(SetupPhones.overview(SetupPhones.granted.copy(shizukuRunning = true, shizukuPermitted = true)))
        node(R.string.setup_do_change).assertDoesNotExist()
        node(R.string.setup_do_see).assertDoesNotExist()
    }

    @Test
    fun anotherUserThanTheMainOneGetsNoButton() {
        ui = SetupPhones.overview(SetupPhones.nothing).copy(mainUser = false)
        overview()
        node(R.string.setup_main_user).assertIsDisplayed()
        node(R.string.setup_do_see).assertDoesNotExist()
        node(R.string.setup_computer).assertDoesNotExist()
    }

    @Test
    fun beforeThePhoneIsReadNothingIsClaimed() {
        ui = SetupUi()
        overview()
        node(R.string.setup_basic_state).assertDoesNotExist()
        node(R.string.setup_do_see).assertDoesNotExist()
    }

    @Test
    fun theStepsCallTheirActions() {
        steps(SetupPhones.at(SetupStep.INSTALL))
        compose.onNodeWithContentDescription(text(R.string.setup_close)).performClick()
        tap(R.string.setup_install_open)
        assertCalls("close", "page")
        val noBrowser = text(R.string.access_shizuku_no_browser, "shizuku.rikka.app/download")
        compose.onNodeWithText(noBrowser).assertDoesNotExist()
        browser = false
        tap(R.string.setup_install_open)
        compose.onNodeWithText(noBrowser).assertExists()

        showing(SetupPhones.at(SetupStep.OPTIONS))
        tap(R.string.setup_about)
        assertCalls("about")

        showing(SetupPhones.at(SetupStep.DEBUGGING))
        node(R.string.setup_confirm).assertDoesNotExist()
        tap(R.string.setup_open_options)
        assertCalls("options ${AppSettings.ROW_USB}")

        showing(SetupPhones.at(SetupStep.DEBUGGING, switches = SetupPhones.on.copy(wifi = null)))
        // The switch the phone keeps to itself is named, and its line says so.
        compose.onNodeWithText(text(R.string.setup_you_switch, text(R.string.setup_name_wifi))).assertExists()
        compose.onNodeWithText(text(R.string.setup_wifi_state, text(R.string.setup_switch_unknown))).assertExists()
        tap(R.string.setup_confirm)
        assertCalls("confirm DEBUGGING")

        showing(SetupPhones.at(SetupStep.PAIR))
        tap(R.string.setup_open_shizuku)
        tap(R.string.setup_open_options)
        tap(R.string.setup_paired)
        assertCalls("shizuku", "options ${AppSettings.ROW_WIFI}", "confirm PAIR")

        showing(SetupPhones.at(SetupStep.START))
        tap(R.string.setup_open_shizuku)
        tap(R.string.setup_help)
        tap(R.string.setup_help_pair_again)
        tap(R.string.setup_help_battery)
        assertCalls("shizuku", "pair again", "battery")
        node(R.string.setup_no_help).assertDoesNotExist()
    }

    @Test
    fun theLastStepAsksBeforeItKeepsTheRights() {
        val last = SetupPhones.at(SetupStep.UNLOCK)
        steps(last)
        tap(R.string.setup_unlock)
        assertCalls("unlock")
        tap(R.string.setup_help)
        // With the help open the button stays, and the computer is the way out.
        tap(R.string.setup_unlock)
        tap(R.string.setup_no_help)
        assertCalls("unlock", "computer")

        showing(last.copy(unlocking = Unlocking.CONFIRM))
        node(R.string.setup_keep_title).assertIsDisplayed()
        node(R.string.setup_keep_give).performClick()
        node(R.string.action_cancel).performClick()
        assertCalls("give", "dismiss")

        showing(last.copy(unlocking = Unlocking.WORKING))
        node(R.string.setup_unlocking).assertIsNotEnabled()
    }

    @Test
    fun aFailureSaysWhatHelps() {
        val last = SetupPhones.at(SetupStep.UNLOCK).copy(problem = GrantResult.NOT_ALLOWED)
        steps(last)
        node(R.string.setup_problem_not_allowed).assertExists()
        showing(last.copy(deniedForGood = true))
        compose.onNodeWithText("${text(R.string.setup_problem_not_allowed)} ${text(R.string.setup_problem_denied)}")
            .assertExists()
        // The extra switch is named only where the maker has one, with the way to the page it is on.
        for ((brand, more) in listOf(
            Brand.XIAOMI to text(R.string.setup_problem_switch_xiaomi, text(R.string.setup_name_usb_security)),
            Brand.OPPO to text(R.string.setup_problem_switch_oppo, text(R.string.setup_name_monitoring)),
        )) {
            showing(last.copy(problem = GrantResult.REFUSED, brand = brand))
            compose.onNodeWithText("${text(R.string.setup_problem_refused)} $more").assertExists()
            tap(R.string.setup_open_options)
            assertCalls("options ${AppSettings.ROW_USB}")
        }
        showing(last.copy(problem = GrantResult.REFUSED, brand = Brand.OTHER))
        node(R.string.setup_problem_refused).assertExists()
        node(R.string.setup_open_options).assertDoesNotExist()
    }

    @Test
    fun theXiaomiPointsShowOnlyThere() {
        steps(SetupPhones.at(SetupStep.PAIR))
        tap(R.string.setup_help)
        node(R.string.setup_help_typing).assertDoesNotExist()
        showing(SetupPhones.at(SetupStep.PAIR, Brand.XIAOMI))
        node(R.string.setup_help_typing).assertExists()

        showing(SetupPhones.at(SetupStep.UNLOCK))
        tap(R.string.setup_help)
        node(R.string.setup_help_xiaomi).assertDoesNotExist()
        showing(SetupPhones.at(SetupStep.UNLOCK, Brand.XIAOMI))
        // The help stays open while the step stays the same.
        node(R.string.setup_help_xiaomi).assertExists()

        val extra = text(R.string.setup_debugging_xiaomi, text(R.string.setup_name_usb_security))
        showing(SetupPhones.at(SetupStep.DEBUGGING))
        compose.onNodeWithText(extra).assertDoesNotExist()
        showing(SetupPhones.at(SetupStep.DEBUGGING, Brand.XIAOMI))
        compose.onNodeWithText(extra, substring = true).assertExists()
    }

    @Test
    fun theCrashOfAndroid17IsNamedOnlyThere() {
        steps(SetupPhones.at(SetupStep.START, sdk = 36))
        tap(R.string.setup_help)
        node(R.string.setup_help_closes).assertDoesNotExist()
        showing(SetupPhones.at(SetupStep.START, sdk = 37))
        node(R.string.setup_help_closes).assertExists()
        // The help sends to a computer and takes the person there.
        tap(R.string.setup_no_help)
        assertCalls("computer")
    }

    @Test
    fun closingTheHelpBringsItsButtonBack() {
        steps(SetupPhones.at(SetupStep.OPTIONS))
        tap(R.string.setup_help)
        node(R.string.setup_help_taps).assertIsDisplayed()
        // Only the header of the open help says it now.
        tap(R.string.setup_help)
        node(R.string.setup_help_taps).assertDoesNotExist()
        node(R.string.setup_help).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "de-w360dp-h800dp", fontScale = 2f)
    fun withLargeTextTheMainButtonStaysOnTheScreen() {
        val buttons = mapOf(
            SetupStep.INSTALL to R.string.setup_install_open,
            SetupStep.OPTIONS to R.string.setup_about,
            SetupStep.DEBUGGING to R.string.setup_open_options,
            SetupStep.PAIR to R.string.setup_open_shizuku,
            SetupStep.START to R.string.setup_open_shizuku,
            SetupStep.UNLOCK to R.string.setup_unlock,
        )
        steps(SetupPhones.at(SetupStep.INSTALL))
        for ((step, button) in buttons) {
            showing(SetupPhones.at(step))
            assertOnScreen(button)
        }
    }

    @Test
    @Config(qualifiers = "de-w360dp-h800dp", fontScale = 2f)
    fun withLargeTextTheOverviewKeepsItsButtonOnTheScreen() {
        overview()
        assertOnScreen(R.string.setup_do_see)
    }

    /** All of it, not only an edge: nothing has to be scrolled to reach it. */
    private fun assertOnScreen(button: Int) {
        node(button).assertIsDisplayed()
        val shown = node(button).fetchSemanticsNode()
        val root = compose.onRoot().fetchSemanticsNode()
        assertTrue(text(button), shown.boundsInRoot.height >= shown.size.height - 1)
        assertTrue(text(button), shown.boundsInRoot.bottom <= root.boundsInRoot.bottom)
    }
}

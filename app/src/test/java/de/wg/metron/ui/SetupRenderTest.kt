// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.wg.metron.R
import de.wg.metron.data.AccessState
import de.wg.metron.data.GrantResult
import de.wg.metron.setup.Brand
import de.wg.metron.setup.PhoneSetup
import de.wg.metron.setup.SetupGoal
import de.wg.metron.setup.SetupStep
import de.wg.metron.setup.SetupUi
import de.wg.metron.setup.Switches
import de.wg.metron.setup.Unlocking
import de.wg.metron.setup.next
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Phones on the way through the setup, for the render and the screen test. */
internal object SetupPhones {
    val nothing = AccessState(
        usageAccess = false, dumpGranted = false, batteryStatsGranted = false, crossUserGranted = false,
        shizukuInstalled = false, shizukuRunning = false, shizukuPermitted = false,
    )
    val installed = nothing.copy(shizukuInstalled = true)
    val running = installed.copy(shizukuRunning = true)
    val permitted = running.copy(shizukuPermitted = true)
    val granted = installed.copy(usageAccess = true, dumpGranted = true, batteryStatsGranted = true, crossUserGranted = true)

    val off = Switches(options = false, usb = false, wifi = false)
    val usbOnly = Switches(options = true, usb = true, wifi = false)
    val on = Switches(options = true, usb = true, wifi = true)

    /** What most phones tell an app. */
    val untold = Switches(options = null, usb = null, wifi = null)

    fun overview(access: AccessState) = SetupUi(loading = false, phone = PhoneSetup(access, off, emptySet()), sdk = 36)

    /** The screen on [step] on the way to seeing; fails when this phone would show another one. */
    fun at(
        step: SetupStep,
        brand: Brand = Brand.OTHER,
        sdk: Int = 36,
        switches: Switches? = null,
    ): SetupUi {
        val phone = when (step) {
            SetupStep.INSTALL -> PhoneSetup(nothing, switches ?: off, emptySet())
            SetupStep.OPTIONS -> PhoneSetup(installed, switches ?: off, emptySet())
            SetupStep.DEBUGGING -> PhoneSetup(installed, switches ?: usbOnly, setOf(SetupStep.OPTIONS))
            SetupStep.PAIR -> PhoneSetup(installed, switches ?: on, setOf(SetupStep.OPTIONS, SetupStep.DEBUGGING))
            SetupStep.START -> PhoneSetup(installed, switches ?: on, setOf(SetupStep.PAIR))
            SetupStep.UNLOCK -> PhoneSetup(running, switches ?: on, setOf(SetupStep.PAIR))
        }
        assertEquals(step, phone.next(SetupGoal.SEE))
        return SetupUi(loading = false, phone = phone, step = step, brand = brand, sdk = sdk)
    }

    val noActions = SetupActions({ true }, {}, {}, {}, {}, {}, {}, {}, {}, {})
}

/** Records the setup screens across the render matrix with `make render`. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SetupRenderTest(private val look: Look) {
    @get:Rule
    val compose = createComposeRule()

    private fun overview(name: String, ui: SetupUi) = compose.render(name, look) { SetupOverview(ui, {}, {}, {}, {}, {}) }

    @Composable
    private fun Step(ui: SetupUi) = SetupStepScreen(ui, SetupPhones.noActions, {}, {})

    private fun step(name: String, ui: SetupUi) = compose.render(name, look) { Step(ui) }

    private fun help(name: String, ui: SetupUi) = help(name) { Step(ui) }

    private fun help(name: String, content: @Composable () -> Unit) {
        show(content)
        val context = ApplicationProvider.getApplicationContext<Context>()
        compose.onNodeWithText(context.getString(R.string.setup_help)).performScrollTo().performClick()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name-${look.name}.png")
    }

    private fun show(content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("${look.lang}-w${look.widthDp}dp-h${look.heightDp}dp-${if (look.dark) "night" else "notnight"}")
        RuntimeEnvironment.setFontScale(look.fontScale)
        compose.setContent { MetronTheme(dark = look.dark) { content() } }
    }

    @Test fun nothingYet() = overview("setup-overview", SetupPhones.overview(SetupPhones.nothing))
    @Test fun timeAllowed() =
        overview("setup-overview-time", SetupPhones.overview(SetupPhones.nothing.copy(usageAccess = true)))
    @Test fun shizukuOnly() = overview("setup-overview-shizuku", SetupPhones.overview(SetupPhones.permitted))
    @Test fun rightsKept() = overview("setup-overview-granted", SetupPhones.overview(SetupPhones.granted))
    @Test fun both() = overview(
        "setup-overview-both",
        SetupPhones.overview(SetupPhones.granted.copy(shizukuRunning = true, shizukuPermitted = true)),
    )

    @Test fun install() = step("setup-step-1", SetupPhones.at(SetupStep.INSTALL))
    @Test fun options() = step("setup-step-2", SetupPhones.at(SetupStep.OPTIONS))
    @Test fun optionsUntold() = step("setup-step-2-untold", SetupPhones.at(SetupStep.OPTIONS, switches = SetupPhones.untold))
    @Test fun optionsSamsung() = step("setup-step-2-samsung", SetupPhones.at(SetupStep.OPTIONS, Brand.SAMSUNG))
    @Test fun optionsXiaomi() = step("setup-step-2-xiaomi", SetupPhones.at(SetupStep.OPTIONS, Brand.XIAOMI))
    @Test fun debugging() =
        step("setup-step-3", SetupPhones.at(SetupStep.DEBUGGING).copy(justDone = SetupStep.OPTIONS))
    @Test fun debuggingXiaomi() = step("setup-step-3-xiaomi", SetupPhones.at(SetupStep.DEBUGGING, Brand.XIAOMI))

    /** A phone that keeps the wireless switch to itself: the person confirms. */
    @Test fun debuggingByWord() = step(
        "setup-step-3-you",
        SetupPhones.at(SetupStep.DEBUGGING, Brand.OPPO, switches = SetupPhones.on.copy(wifi = null)),
    )
    @Test fun pair() = step("setup-step-4", SetupPhones.at(SetupStep.PAIR))
    @Test fun start() = step("setup-step-5", SetupPhones.at(SetupStep.START))
    @Test fun unlock() = step("setup-step-6", SetupPhones.at(SetupStep.UNLOCK))

    @Test fun installHelp() = help("setup-step-1-help", SetupPhones.at(SetupStep.INSTALL))
    @Test fun optionsHelp() = help("setup-step-2-help", SetupPhones.at(SetupStep.OPTIONS))
    @Test fun debuggingHelp() = help("setup-step-3-help", SetupPhones.at(SetupStep.DEBUGGING))
    @Test fun pairHelp() = help("setup-step-4-help", SetupPhones.at(SetupStep.PAIR, Brand.XIAOMI))
    @Test fun startHelp() = help("setup-step-5-help", SetupPhones.at(SetupStep.START, sdk = 37))
    @Test fun unlockHelp() = help("setup-step-6-help", SetupPhones.at(SetupStep.UNLOCK, Brand.XIAOMI))

    @Test fun refused() = step(
        "setup-step-6-refused",
        SetupPhones.at(SetupStep.UNLOCK, Brand.XIAOMI).copy(problem = GrantResult.REFUSED),
    )

    @Test fun confirm() {
        show { Step(SetupPhones.at(SetupStep.UNLOCK).copy(unlocking = Unlocking.CONFIRM)) }
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/setup-step-6-confirm-${look.name}.png")
    }

    private fun done(name: String, goal: SetupGoal) = compose.render(name, look) {
        SetupDoneScreen(goal, SetupPhones.granted.copy(shizukuRunning = true, shizukuPermitted = true), {}, {}, {})
    }

    @Test fun doneSee() = done("setup-done-see", SetupGoal.SEE)
    @Test fun doneChange() = done("setup-done-change", SetupGoal.CHANGE)

    @Composable
    private fun Computer(brand: Brand) = SetupComputerScreen(
        SetupPhones.overview(SetupPhones.nothing).copy(brand = brand),
        remember { SnackbarHostState() }, {}, {}, {}, {}, {},
    )

    @Test fun computer() = compose.render("setup-computer", look) { Computer(Brand.OTHER) }
    @Test fun computerHelp() = help("setup-computer-help") { Computer(Brand.SAMSUNG) }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Matrix.map { arrayOf<Any>(it) }
    }
}

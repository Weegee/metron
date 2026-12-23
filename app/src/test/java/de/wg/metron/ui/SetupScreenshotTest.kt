// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import de.wg.metron.setup.SetupGoal
import de.wg.metron.setup.SetupStep
import de.wg.metron.setup.SetupUi
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** The pictures of the setup guide in English and German, 1080 x 2400. `make screenshots` records them. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SetupScreenshotTest(private val lang: String, private val qualifier: String) {
    @get:Rule
    val compose = createComposeRule()

    private fun shoot(name: String, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("$qualifier-w432dp-h960dp-notnight-400dpi")
        compose.setContent { MetronTheme(dark = false) { content() } }
        compose.onRoot().captureRoboImage("build/outputs/screenshots/setup/$lang/$name.png")
    }

    private fun step(name: String, ui: SetupUi) = shoot(name) { SetupStepScreen(ui, SetupPhones.noActions, {}, {}) }

    @Test fun levels() = shoot("1_levels") { SetupOverview(SetupPhones.overview(SetupPhones.nothing), {}, {}, {}, {}, {}) }
    @Test fun options() = step("2_options", SetupPhones.at(SetupStep.OPTIONS, switches = SetupPhones.untold))
    @Test fun debugging() = step("3_debugging", SetupPhones.at(SetupStep.DEBUGGING, switches = SetupPhones.untold))
    @Test fun pairing() = step("4_pairing", SetupPhones.at(SetupStep.PAIR))
    @Test fun unlock() = step("5_unlock", SetupPhones.at(SetupStep.UNLOCK))
    @Test fun done() = shoot("6_done") {
        SetupDoneScreen(SetupGoal.SEE, SetupPhones.granted.copy(shizukuRunning = true, shizukuPermitted = true), {}, {}, {})
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages() = listOf(arrayOf<Any>("en", "en-rUS"), arrayOf<Any>("de", "de-rDE"))
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Records the dialog for the daily values, which lives in a window of its own; here with its warning. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DaysDialogRenderTest(private val look: Look) {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun dialog() {
        RuntimeEnvironment.setQualifiers("${look.lang}-w${look.widthDp}dp-h${look.heightDp}dp-${if (look.dark) "night" else "notnight"}")
        RuntimeEnvironment.setFontScale(look.fontScale)
        compose.setContent {
            MetronTheme(dark = look.dark) {
                DaysDialog(
                    DaysUi(90, 37_000, LocalDate.of(2026, 7, 1)), LocalDate.of(2026, 12, 20), Format(LocalContext.current),
                    {}, {},
                )
            }
        }
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/dialog-days-${look.name}.png")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Matrix.map { arrayOf<Any>(it) }
    }
}

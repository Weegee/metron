// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import de.wg.metron.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Records the dialog for the capacity when new, which lives in a window of its own. The phone is invented. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CapacityDialogRenderTest(private val look: Look) {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun dialog() {
        RuntimeEnvironment.setQualifiers("${look.lang}-w${look.widthDp}dp-h${look.heightDp}dp-${if (look.dark) "night" else "notnight"}")
        RuntimeEnvironment.setFontScale(look.fontScale)
        compose.setContent {
            MetronTheme(dark = look.dark) {
                val term = BrowserSearch.term("Example", "Phone 5", stringResource(R.string.capacity_search_suffix))
                CapacityDialog(null, null, false, Format(LocalContext.current), term, {}, {}, {})
            }
        }
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/dialog-capacity-${look.name}.png")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Matrix.map { arrayOf<Any>(it) }
    }
}

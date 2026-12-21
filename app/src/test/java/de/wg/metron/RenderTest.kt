// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Records the start view light and dark with `make render` (app/build/outputs/roborazzi/). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RenderTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun startLight() {
        compose.setContent { StartPlaceholder(dark = false) }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/start-light.png")
    }

    @Test
    fun startDark() {
        compose.setContent { StartPlaceholder(dark = true) }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/start-dark.png")
    }
}

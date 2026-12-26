// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.TimeZone
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Records every step of the tour over the overview with `make render`. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TourRenderTest(private val look: Look) {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() = TimeZone.setDefault(TimeZone.getTimeZone(UiFixtures.zone))

    @Test
    fun everyStep() {
        RuntimeEnvironment.setQualifiers("${look.lang}-w${look.widthDp}dp-h${look.heightDp}dp-${if (look.dark) "night" else "notnight"}")
        RuntimeEnvironment.setFontScale(look.fontScale)
        val state = UiFixtures.usage
        val shown = TourSteps.shown(state.level)
        val tour = Tour(null)
        tour.again(shown)
        compose.setContent { MetronTheme(dark = look.dark) { Toured(tour, state) } }
        shown.forEachIndexed { index, step ->
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("build/outputs/roborazzi/tour-${index + 1}-${step.id}-${look.name}.png")
            compose.runOnUiThread { tour.move(1, shown) }
        }
    }

    @Test
    fun firstStepWithoutAccess() {
        RuntimeEnvironment.setQualifiers("${look.lang}-w${look.widthDp}dp-h${look.heightDp}dp-${if (look.dark) "night" else "notnight"}")
        RuntimeEnvironment.setFontScale(look.fontScale)
        val tour = Tour(null)
        tour.again(TourSteps.shown(UiFixtures.basic.level))
        compose.setContent { MetronTheme(dark = look.dark) { Toured(tour, UiFixtures.basic) } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/tour-1-apps-basic-${look.name}.png")
    }

    @Test
    fun hardwareStep() {
        RuntimeEnvironment.setQualifiers("${look.lang}-w${look.widthDp}dp-h${look.heightDp}dp-${if (look.dark) "night" else "notnight"}")
        RuntimeEnvironment.setFontScale(look.fontScale)
        val shown = TourSteps.shown(UiFixtures.deep)
        val tour = Tour(null)
        tour.again(shown)
        compose.setContent { MetronTheme(dark = look.dark) { Toured(tour, UiFixtures.deep) } }
        compose.runOnUiThread { tour.move(shown.indexOf(TourSteps.HARDWARE), shown) }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/tour-hardware-${look.name}.png")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = listOf(
            Look("de", 360),
            Look("de", 360, dark = true),
            Look("en", 360),
            Look("en", 360, dark = true),
            Look("de", 360, fontScale = 2f),
        )
    }
}

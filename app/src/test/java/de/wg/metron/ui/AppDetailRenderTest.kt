// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.ui.test.junit4.createComposeRule
import java.util.TimeZone
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Records the app detail with deep values and with usage access only. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppDetailRenderTest(private val look: Look) {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() = TimeZone.setDefault(TimeZone.getTimeZone(UiFixtures.zone))

    @Test fun appDeep() = compose.render("app-deep", look) { AppDetailScreen(UiFixtures.appDeep, {}, {}, {}) }
    @Test fun appUsage() = compose.render("app-usage", look) { AppDetailScreen(UiFixtures.appUsage, {}, {}, {}) }
    @Test fun appEarly() = compose.render("app-deep-early", look) { AppDetailScreen(UiFixtures.appEarly, {}, {}, {}) }
    @Test fun appAdvised() = compose.render("app-advised", look) { AppDetailScreen(UiFixtures.appAdvised, {}, {}, {}) }
    @Test fun appNothing() = compose.render("app-nothing", look) { AppDetailScreen(UiFixtures.appNothing, {}, {}, {}) }
    @Test fun appProtected() = compose.render("app-protected", look) { AppDetailScreen(UiFixtures.appProtected, {}, {}, {}) }
    @Test fun appMeasuring() = compose.render("app-measuring", look) { AppDetailScreen(UiFixtures.appMeasuring, {}, {}, {}) }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Matrix.map { arrayOf<Any>(it) }
    }
}

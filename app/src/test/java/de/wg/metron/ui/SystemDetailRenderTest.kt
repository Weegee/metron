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

/** Records the system detail with deep values and without them. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SystemDetailRenderTest(private val look: Look) {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() = TimeZone.setDefault(TimeZone.getTimeZone(UiFixtures.zone))

    @Test fun systemDeep() = compose.render("system-deep", look) { SystemDetailScreen(UiFixtures.systemDeep, {}, {}) }
    @Test fun systemAndroid() = compose.render("system-android", look) { SystemDetailScreen(UiFixtures.systemAndroid, {}, {}) }
    @Test fun systemCell() = compose.render("system-cell", look) { SystemDetailScreen(UiFixtures.systemCell, {}, {}) }
    @Test fun systemScreen() = compose.render("system-screen", look) { SystemDetailScreen(UiFixtures.systemScreen, {}, {}) }
    @Test fun systemAudio() = compose.render("system-audio", look) { SystemDetailScreen(UiFixtures.systemAudio, {}, {}) }
    @Test fun systemBasic() = compose.render("system-basic", look) { SystemDetailScreen(UiFixtures.systemUsage, {}, {}) }

    @Test fun systemRest() = compose.render("system-rest", look) { SystemDetailScreen(UiFixtures.systemRest, {}, {}) }
    @Test fun systemRestNoCpu() =
        compose.render("system-rest-no-cpu", look) { SystemDetailScreen(UiFixtures.systemRestNoCpu, {}, {}) }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Matrix.map { arrayOf<Any>(it) }
    }
}

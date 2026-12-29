// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import de.wg.metron.R
import de.wg.metron.core.tips.NowHint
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

    /** With a hint for right now, then with the explanation unfolded. */
    @Test
    fun systemNow() {
        compose.render("system-now", look) {
            SystemDetailScreen(UiFixtures.systemScreen, {}, {},
                hints = listOf(NowHint.Bright(90), NowHint.FastRefresh(120)))
        }
        val more = ApplicationProvider.getApplicationContext<Context>().getString(R.string.about_more)
        compose.onNodeWithText(more).performScrollTo().performClick()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/system-open-${look.name}.png")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Matrix.map { arrayOf<Any>(it) }
    }
}

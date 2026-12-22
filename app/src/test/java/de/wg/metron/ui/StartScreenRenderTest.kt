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

/** Records the start view in every state across the render matrix with `make render`. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StartScreenRenderTest(private val look: Look) {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() = TimeZone.setDefault(TimeZone.getTimeZone(UiFixtures.zone))

    private fun start(name: String, state: StartUiState) = compose.render("start-$name", look) {
        StartScreen(state, {}, {}, {}, {}, {}, {})
    }

    @Test fun firstStart() = start("first", UiFixtures.firstStart)
    @Test fun basic() = start("basic", UiFixtures.basic)
    @Test fun usage() = start("usage", UiFixtures.usage)
    @Test fun usageSystem() = start("usage-system", UiFixtures.usageSystem)
    @Test fun deep() = start("deep", UiFixtures.deep)
    @Test fun deepSelected() = start("deep-selected", UiFixtures.deepSelected)
    @Test fun deepSystem() = start("deep-system", UiFixtures.deepSystem)
    @Test fun noCapacityWhenNew() = start("enter-capacity", UiFixtures.noCapacityWhenNew)
    @Test fun charging() = start("charging", UiFixtures.charging)
    @Test fun dumpError() = start("dump-error", UiFixtures.dumpError)
    @Test fun sharesPending() = start("deep-early", UiFixtures.deepEarly)
    @Test fun sharesPendingSystem() = start("deep-early-system", UiFixtures.deepEarlySystem)
    @Test fun noCpu() = start("deep-no-cpu", UiFixtures.deepNoCpu)

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Matrix.map { arrayOf<Any>(it) }
    }
}

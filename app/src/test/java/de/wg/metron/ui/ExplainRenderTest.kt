// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Records the bottom sheets behind the (i) buttons: the longest one and one with a normal range. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExplainRenderTest(private val look: Look) {
    @get:Rule
    val compose = createComposeRule()

    private fun sheet(name: String, explanation: @Composable () -> Explanation) =
        compose.render("explain-$name", look) { Sheet { ExplanationBody(explanation()) } }

    @Test fun share() = sheet("share") { Explanations.share(de.wg.metron.core.analysis.PowerSource.USAGE) }

    @Test fun health() = sheet("health") {
        healthExplanation(UiFixtures.deep.health!!, Format(LocalContext.current)) {}
    }

    /** Without a capacity when new, the sheet offers to enter it. */
    @Test fun healthWithoutCapacityWhenNew() = sheet("health-new") {
        healthExplanation(UiFixtures.noCapacityWhenNew.health!!, Format(LocalContext.current)) {}
    }

    @Test fun healthHalfCounted() = sheet("health-half-counted") {
        healthExplanation(UiFixtures.halfCounted.health!!, Format(LocalContext.current)) {}
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Matrix.map { arrayOf<Any>(it) }
    }
}

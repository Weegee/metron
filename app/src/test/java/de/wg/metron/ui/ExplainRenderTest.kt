// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import de.wg.metron.R
import de.wg.metron.core.analysis.PowerSource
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

    @Test fun share() = sheet("share") { Explanations.share(PowerSource.USAGE) }

    @Test fun health() = sheet("health") {
        Explanation(
            stringResource(R.string.info_health_title), stringResource(R.string.info_health_estimated, "4.342", "5.022"),
            stringResource(R.string.info_health_normal), stringResource(R.string.info_health_term),
        )
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Matrix.map { arrayOf<Any>(it) }
    }
}

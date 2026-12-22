// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import de.wg.metron.data.AccessState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Records the content of the access sheet for each access level across the render matrix. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccessScreenRenderTest(private val look: Look) {
    @get:Rule
    val compose = createComposeRule()

    private fun access(name: String, state: AccessState) = compose.render("access-$name", look) {
        Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
            AccessContent(state, {}, {}, {}, { true }, {})
        }
    }

    @Test fun basic() = access("basic", UiFixtures.accessBasic)
    @Test fun usageShizuku() = access("usage-shizuku", UiFixtures.accessUsageShizuku)
    @Test fun deep() = access("deep", UiFixtures.accessDeep)

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Matrix.map { arrayOf<Any>(it) }
    }
}

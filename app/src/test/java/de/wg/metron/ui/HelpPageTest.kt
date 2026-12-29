// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "de-w360dp-h800dp")
class HelpPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    @Test
    fun aWordOpensItsExplanationAndTheRowAroundItStaysTappable() {
        var rowTaps = 0
        compose.setContent {
            MetronTheme {
                Column(Modifier.fillMaxWidth().clickable { rowTaps++ }.padding(32.dp)) {
                    TermText("WLAN")
                    TermText("Hier folgt nach ein paar Wörtern der Prozessor")
                }
            }
        }
        // Short words still get a target of 48 dp.
        val wifi = compose.onNodeWithContentDescription(text(R.string.glossary_explain, "WLAN"))
        wifi.assertTouchHeightIsEqualTo(48.dp).assertTouchWidthIsEqualTo(48.dp)
        compose.onNodeWithText("Hier folgt", substring = true).performTouchInput { click(topLeft) }
        compose.waitForIdle()
        assertEquals(1, rowTaps)
        wifi.performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.about_wifi)).assertIsDisplayed()
        assertEquals(1, rowTaps)
    }

    @Test
    fun theLockedRowStaysOneTargetThoughItsLineNamesTerms() {
        var opened = 0
        compose.setContent { MetronTheme { LockedRow("WLAN und Prozessor", { opened++ }) } }
        compose.onNodeWithContentDescription(text(R.string.glossary_explain, "WLAN")).assertDoesNotExist()
        compose.onNodeWithText("WLAN und Prozessor").performClick()
        compose.waitForIdle()
        assertEquals(1, opened)
    }

    @Test
    fun theHelpFindsATermByAWordOfItAndStartsTheTour() {
        var tours = 0
        compose.setContent { MetronTheme { HelpPage({}, { tours++ }) } }
        compose.onNode(hasSetTextAction()).performTextInput("Weckalarme")
        compose.onNodeWithText(text(R.string.fact_alarms)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.component_wifi)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.help_tab_guide)).performClick()
        compose.onNodeWithText(text(R.string.guide_pages_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.help_tab_tour)).performClick()
        compose.onNodeWithText(text(R.string.help_tour_start)).performClick()
        assertEquals(1, tours)
    }
}

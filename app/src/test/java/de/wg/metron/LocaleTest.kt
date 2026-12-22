// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import de.wg.metron.ui.MetronTheme
import de.wg.metron.ui.StartScreen
import de.wg.metron.ui.UiFixtures
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The start view speaks the system language: English by default, German with `de`. */
@RunWith(RobolectricTestRunner::class)
class LocaleTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = "en")
    fun englishStartView() {
        compose.setContent { MetronTheme(dark = false) { StartScreen(UiFixtures.firstStart, {}, {}, {}, {}, {}, {}) } }
        compose.onNodeWithText("Metron is collecting the first values.").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "de")
    fun germanStartView() {
        compose.setContent { MetronTheme(dark = false) { StartScreen(UiFixtures.firstStart, {}, {}, {}, {}, {}, {}) } }
        compose.onNodeWithText("Metron sammelt die ersten Werte.").assertIsDisplayed()
    }
}

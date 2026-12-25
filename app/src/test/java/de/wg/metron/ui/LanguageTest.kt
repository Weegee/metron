// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The language row of the settings and the choice Android keeps. */
@RunWith(RobolectricTestRunner::class)
class LanguageTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(LocaleManager::class.java)

    private fun text(id: Int) = context.getString(id)

    private fun show() = compose.setContent { MetronTheme { Settings(UiFixtures.basic) } }

    private fun openDialog() = compose.onNodeWithText(text(R.string.language_title)).performScrollTo().performClick()

    private fun choice(name: String) = compose.onNode(hasText(name) and isSelectable())

    @Test
    fun theListComesFromTheLocaleConfig() {
        assertEquals(listOf("en", "de"), appLanguages(context).map { it.language })
        assertEquals(listOf("English", "Deutsch"), appLanguages(context).map(::ownName))
    }

    @Test
    fun choosingSetsTheLanguageAndTheRowShowsIt() {
        show()
        compose.onNodeWithText(text(R.string.language_system)).assertExists()
        openDialog()
        choice(text(R.string.language_system)).assertIsSelected()
        choice("Deutsch").performClick()
        assertEquals("de", manager.applicationLocales.toLanguageTags())
        compose.onNodeWithText("Deutsch").assertExists()
        openDialog()
        choice("Deutsch").assertIsSelected()
        choice("English").performClick()
        assertEquals("en", manager.applicationLocales.toLanguageTags())
    }

    @Test
    fun theSystemDefaultClearsTheChoice() {
        manager.applicationLocales = LocaleList.forLanguageTags("de-AT")
        show()
        // Android's own settings may name a region: it is still the same language.
        openDialog()
        choice("Deutsch").assertIsSelected()
        choice(text(R.string.language_system)).performClick()
        assertTrue(manager.applicationLocales.isEmpty)
        compose.onNodeWithText(text(R.string.language_system)).assertExists()
    }

    /** A new language draws the activity anew, from what was saved: the open dialog and typed text stay. */
    @Test
    fun whatIsOpenOrTypedSurvivesTheNewDrawing() {
        val restoration = StateRestorationTester(compose)
        var write: (String) -> Unit = {}
        var typed = ""
        restoration.setContent {
            var text by rememberSaveable { mutableStateOf("") }
            write = { text = it }
            typed = text
            MetronTheme { Settings(UiFixtures.basic) }
        }
        compose.runOnIdle { write("4321") }
        openDialog()
        restoration.emulateSavedInstanceStateRestore()
        choice("Deutsch").performClick()
        restoration.emulateSavedInstanceStateRestore()
        assertEquals("de", manager.applicationLocales.toLanguageTags())
        compose.onNodeWithText("Deutsch").assertExists()
        assertEquals("4321", compose.runOnIdle { typed })
    }
}

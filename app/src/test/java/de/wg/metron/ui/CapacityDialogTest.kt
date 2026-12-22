// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.app.SearchManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The capacity when new: what the dialog accepts and what its search sends where. */
@RunWith(RobolectricTestRunner::class)
class CapacityDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun install(activity: String, vararg filters: IntentFilter) {
        val packages = shadowOf(context.packageManager)
        val name = ComponentName("org.example.browser", "org.example.browser.$activity")
        packages.addActivityIfNotPresent(name)
        filters.forEach { packages.addIntentFilterForActivity(name, it) }
    }

    private fun pages() = IntentFilter(Intent.ACTION_VIEW).apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        addCategory(Intent.CATEGORY_BROWSABLE)
        addDataScheme("https")
    }

    @Test
    fun theTermNamesThePhoneOnce() {
        assertEquals("Example Phone 5 battery capacity mAh", BrowserSearch.term("Example", "Phone 5", "battery capacity mAh"))
        assertEquals("EXAMPLE Phone 5 mAh", BrowserSearch.term("Example", "EXAMPLE Phone 5", "mAh"))
    }

    @Test
    fun withoutABrowserThereIsNoSearch() {
        assertNull(BrowserSearch.intent(context, "term"))
    }

    @Test
    fun aBrowserThatTakesAWebSearchGetsTheTerm() {
        install("Pages", pages())
        install("Search", IntentFilter(Intent.ACTION_WEB_SEARCH).apply { addCategory(Intent.CATEGORY_DEFAULT) })
        val intent = BrowserSearch.intent(context, "Example Phone mAh")!!
        assertEquals(Intent.ACTION_WEB_SEARCH, intent.action)
        assertEquals("org.example.browser", intent.`package`)
        assertEquals("Example Phone mAh", intent.getStringExtra(SearchManager.QUERY))
    }

    @Test
    fun elseTheTermGoesIntoAPage() {
        install("Pages", pages())
        val intent = BrowserSearch.intent(context, "Example Phone & mAh")!!
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://duckduckgo.com/?q=Example%20Phone%20%26%20mAh", intent.dataString)
    }

    @Test
    fun theDialogSaysWhatIsWrongAndKeepsTheDraft() {
        val saved = mutableListOf<Int?>()
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            CapacityDialog(null, null, Format(LocalContext.current), "Example Phone mAh", {}, { saved += it }, {})
        }
        compose.onNode(hasSetTextAction()).performTextInput("500")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Enter a number from 1000 to 30000").assertExists()
        // Coming back from the browser may rebuild the screen.
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Enter a number from 1000 to 30000").assertExists()
        compose.onNode(hasSetTextAction()).performTextReplacement("5.000")
        compose.onNodeWithText("Save").performClick()
        assertEquals(listOf<Int?>(5000), saved)
    }
}

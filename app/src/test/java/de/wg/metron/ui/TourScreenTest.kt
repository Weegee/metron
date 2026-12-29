// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/**
 * Every step finds its element with every level of access, and the card covers no part of it, at the standard font
 * and at twice its size.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TourScreenTest(private val look: Look) {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun prepare() {
        TimeZone.setDefault(TimeZone.getTimeZone(UiFixtures.zone))
        RuntimeEnvironment.setQualifiers("${look.lang}-w${look.widthDp}dp-h${look.heightDp}dp")
        RuntimeEnvironment.setFontScale(look.fontScale)
    }

    @Test fun basicAccess() = walk(UiFixtures.basic, 5)
    @Test fun usageAccess() = walk(UiFixtures.usage, 5)
    @Test fun fullAccess() = walk(UiFixtures.deep, 5)
    @Test fun noAppYet() = walk(UiFixtures.deep.copy(apps = emptyList()), 5)
    @Test fun chargingAndNotSaved() = walk(UiFixtures.usage.copy(plugged = true, saveFailed = true), 5)

    @Test
    fun withoutAccessTheFirstStepAsksForNoTap() {
        val tour = Tour(null)
        tour.again(TourSteps.shown(UiFixtures.basic.level))
        var state by mutableStateOf(UiFixtures.basic)
        compose.setContent { MetronTheme { Toured(tour, state) } }
        compose.onNodeWithText(context.getString(R.string.tour_apps_basic_text)).assertExists()
        state = UiFixtures.usage
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.tour_apps_text)).assertExists()
    }

    private fun walk(state: StartUiState, count: Int) {
        val tour = Tour(null)
        val shown = TourSteps.shown(state.level).filterNot { it.newsOnly }
        tour.again(shown)
        compose.setContent { MetronTheme { Toured(tour, state) } }
        assertEquals(count, shown.size)
        shown.forEachIndexed { index, step ->
            compose.waitForIdle()
            // The bar and the gear are outside the lists; their steps are walked through here like the others.
            val title = context.getString(step.title)
            compose.onNodeWithContentDescription(context.getString(R.string.tour_name, index + 1, count, title))
                .assertIsDisplayed()
            val target = compose.onNodeWithTag(TOUR_TARGET)
            target.assertIsDisplayed()
            val name = target.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
            assertTrue("$step has no name", name.isNotBlank())
            val place = tour.placeOf(step)!!
            assertEquals("$step is cut off", place.whole.height, place.seen.height, 1f)
            val element = target.fetchSemanticsNode().boundsInRoot
            val card = compose.onNodeWithTag(TOUR_CARD).fetchSemanticsNode().boundsInRoot
            assertTrue("$step: the card $card covers $element", card.bottom <= element.top || card.top >= element.bottom)
            val next = if (index + 1 == count) R.string.tour_done else R.string.tour_next
            compose.onNode(hasText(context.getString(next)) and hasClickAction()).assertIsDisplayed()
            compose.onNodeWithText(context.getString(R.string.tour_end)).assertIsDisplayed()
            assertTrue("$step: the opening is too small", element.height >= 48 * context.resources.displayMetrics.density - 1)
            compose.onNodeWithText(context.getString(next)).performClick()
        }
        compose.waitForIdle()
        compose.onNodeWithTag(TOUR_CARD).assertDoesNotExist()
    }

    @Test
    fun theNextCardStartsAtItsTop() {
        RuntimeEnvironment.setQualifiers("de-w320dp-h400dp")
        RuntimeEnvironment.setFontScale(2f)
        val tour = Tour(null)
        tour.again(TourSteps.shown(UiFixtures.usage.level))
        compose.setContent { MetronTheme { Toured(tour, UiFixtures.usage) } }
        val scrolls = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and
            hasAnyAncestor(hasTestTag(TOUR_CARD))
        fun scrolled() = compose.onNode(scrolls, useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        compose.onNode(scrolls, useUnmergedTree = true).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 2000f) }
        compose.waitForIdle()
        assertTrue("the text of the card does not scroll here", scrolled() > 0f)
        compose.onNodeWithText(context.getString(R.string.tour_next)).performClick()
        compose.waitForIdle()
        assertEquals(0f, scrolled(), 0f)
    }

    @Test
    fun aNewStepSaysSoAndEndsWithGotIt() {
        val preferences = context.getSharedPreferences("tour", Context.MODE_PRIVATE)
        preferences.edit().putStringSet("seen", setOf("apps", "history", "findings", "access", "debug_log", "help")).commit()
        val tour = Tour(de.wg.metron.store.TourMemory(context))
        tour.offer(TourSteps.shown(UiFixtures.usage.level))
        var state by mutableStateOf(UiFixtures.usage)
        compose.setContent { MetronTheme { Toured(tour, state) } }
        val title = context.getString(R.string.tour_new, context.getString(R.string.settings_title))
        compose.onNodeWithContentDescription(context.getString(R.string.tour_name, 1, 1, title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.action_back)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.tour_got_it)).performClick()
        compose.onNodeWithTag(TOUR_CARD).assertDoesNotExist()
    }

    @Test
    fun anUpdateTellsAboutTheDebugLog() {
        val preferences = context.getSharedPreferences("tour", Context.MODE_PRIVATE)
        preferences.edit().putStringSet("seen", setOf("apps", "history", "findings", "access", "settings", "help")).commit()
        val tour = Tour(de.wg.metron.store.TourMemory(context))
        tour.offer(TourSteps.shown(UiFixtures.usage.level))
        compose.setContent { MetronTheme { Toured(tour, UiFixtures.usage) } }
        val title = context.getString(R.string.tour_new, context.getString(R.string.tour_debug_log_title))
        compose.onNodeWithContentDescription(context.getString(R.string.tour_name, 1, 1, title)).assertIsDisplayed()
    }

    /** The tour of an update from 0.7.0: the new steps show their card, in each look of this class. */
    @Test
    fun anUpdateShowsTheCardOfTheExplanationThenOfTheDebugLog() {
        val preferences = context.getSharedPreferences("tour", Context.MODE_PRIVATE)
        preferences.edit()
            .putStringSet("seen", setOf("apps", "hardware", "history", "findings", "access", "settings")).commit()
        val tour = Tour(de.wg.metron.store.TourMemory(context))
        tour.offer(TourSteps.shown(UiFixtures.deep))
        compose.setContent { MetronTheme { Toured(tour, UiFixtures.deep) } }
        listOf(TourSteps.EXPLAIN, TourSteps.DEBUG_LOG, TourSteps.HELP).forEachIndexed { index, step ->
            compose.waitForIdle()
            val title = context.getString(R.string.tour_new, context.getString(step.title))
            compose.onNodeWithContentDescription(context.getString(R.string.tour_name, index + 1, 3, title))
                .assertIsDisplayed()
            compose.onNodeWithTag(TOUR_TARGET).assertIsDisplayed()
            val place = tour.placeOf(step)!!
            assertEquals("$step is cut off", place.whole.height, place.seen.height, 1f)
            val element = compose.onNodeWithTag(TOUR_TARGET).fetchSemanticsNode().boundsInRoot
            val card = compose.onNodeWithTag(TOUR_CARD).fetchSemanticsNode().boundsInRoot
            assertTrue("$step: the card $card covers $element", card.bottom <= element.top || card.top >= element.bottom)
            compose.onNodeWithText(context.getString(if (index < 2) R.string.tour_next else R.string.tour_got_it))
                .performClick()
        }
        compose.onNodeWithTag(TOUR_CARD).assertDoesNotExist()
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = listOf(
            Look("en", 360),
            Look("de", 360, fontScale = 2f),
            Look("de", 360, fontScale = 2f, heightDp = 640),
            // Held sideways.
            Look("en", 800, heightDp = 360),
        )
    }
}

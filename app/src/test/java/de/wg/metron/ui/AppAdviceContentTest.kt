// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import de.wg.metron.core.analysis.Level
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The recommendations on the page of an app, in both languages. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class AppAdviceContentTest(private val lang: String) {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun language() = RuntimeEnvironment.setQualifiers("$lang-w411dp-h2000dp")

    private fun show(content: @Composable () -> Unit) {
        language()
        compose.setContent { MetronTheme(content = content) }
    }

    private fun page(detail: AppDetailUi, actions: AppPageActions = AppPageActions()) =
        show { AppDetailScreen(detail, {}, {}, {}, actions = actions) }

    private fun exists(value: String, times: Int) =
        compose.onAllNodesWithText(value, substring = true).assertCountEquals(times)

    private fun action(id: Int) = text(id, "LibrePods")

    private fun followedRow() = text(R.string.advice_followed_title, "LibrePods", text(R.string.advice_cause_data))

    private val reasons = listOf(
        R.string.app_advice_none, R.string.app_advice_protected, R.string.app_advice_removed, R.string.app_advice_fine,
        R.string.app_advice_hidden, R.string.app_advice_no_action,
    )

    private fun onlyReason(id: Int) = reasons.forEach { exists(text(it), if (it == id) 1 else 0) }

    @Test
    fun everySpanStandsWithItsNameAboveTheFindingShownOnce() {
        page(UiFixtures.appAdvised)
        exists(text(R.string.app_advice_title), 1)
        exists(action(R.string.advice_action_stop), 1)
        exists(action(R.string.advice_action_data), 1)
        exists(action(R.string.advice_action_restrict), 1)
        for (span in listOf(R.string.advice_today, R.string.advice_week, R.string.advice_long)) exists(text(span), 1)
        exists(text(R.string.advice_unproven_short), 3)
        // The finding the first row shows has no card of its own.
        compose.onAllNodesWithContentDescription(text(R.string.finding_notice)).assertCountEquals(1)
        onlyReason(0)
        compose.onNodeWithText(action(R.string.advice_action_stop)).assertHasClickAction().assertHeightIsAtLeast(48.dp)
        fun top(value: String) = compose.onNodeWithText(value).getUnclippedBoundsInRoot().top
        assertTrue(top(action(R.string.advice_action_stop)) < top(action(R.string.advice_action_data)))
    }

    @Test
    fun aFindingWithoutARowKeepsItsCard() {
        page(UiFixtures.appAdvised.copy(advice = UiFixtures.appAdvised.advice.copy(rows = UiFixtures.appAdvised.advice.rows.drop(1))))
        compose.onAllNodesWithContentDescription(text(R.string.finding_notice)).assertCountEquals(1)
        exists(action(R.string.advice_action_stop), 0)
    }

    @Test
    fun keptActiveAndWakeUpsAreExplainedInPlace() {
        page(UiFixtures.appDeep)
        // Once under the timeline, once under the value.
        exists(text(R.string.fact_wakelocks_note), 2)
        exists(text(R.string.fact_alarms_note), 2)
    }

    @Test
    fun nothingToRecommendSaysWhy() {
        var detail by mutableStateOf(UiFixtures.appNothing)
        show { AppDetailScreen(detail, {}, {}, {}) }
        onlyReason(R.string.app_advice_none)
        detail = UiFixtures.appProtected
        onlyReason(R.string.app_advice_protected)
        detail = UiFixtures.appNothing.copy(nameKind = NameKind.REMOVED)
        onlyReason(R.string.app_advice_removed)
        detail = UiFixtures.appNothing.copy(findings = UiFixtures.appDeep.findings)
        onlyReason(R.string.app_advice_no_action)
        detail = UiFixtures.appNothing.copy(restricted = true)
        onlyReason(0)
        exists(text(R.string.detail_restricted), 1)
        detail = UiFixtures.appNothing.copy(advice = AppAdviceUi(missingDays = 9))
        onlyReason(0)
        exists(context.resources.getQuantityString(R.plurals.advice_missing, 9, 9), 1)
        detail = UiFixtures.appNothing.copy(level = Level.BASIC, app = null)
        onlyReason(0)
        exists(text(R.string.locked_app_values), 1)
    }

    @Test
    fun whatIsMeasuredAndWhatHelpedStandThereWithoutAReason() {
        page(UiFixtures.appMeasuring)
        onlyReason(0)
        exists(text(R.string.change_back), 1)
        exists(followedRow(), 1)
        compose.onAllNodesWithText(text(R.string.advice_followed)).assertCountEquals(1)
    }

    @Test
    fun whatWasCalledFineOrHiddenCanBeBroughtBack() {
        val again = mutableListOf<String>()
        val shown = mutableListOf<Pair<List<FindingUi>, List<Long>>>()
        val actions = AppPageActions(reportAgain = { again += it }, showHidden = { f, ids -> shown += f to ids })
        var detail by mutableStateOf(
            UiFixtures.appNothing.copy(advice = AppAdviceUi(fineId = "app:org.example.pods", missingDays = 0)),
        )
        show { AppDetailScreen(detail, {}, {}, {}, actions = actions) }
        onlyReason(R.string.app_advice_fine)
        compose.onNodeWithText(text(R.string.findings_report_again)).assertHeightIsAtLeast(48.dp).performClick()
        detail = UiFixtures.appNothing.copy(advice = AppAdviceUi(hiddenIds = listOf(7), missingDays = 0))
        onlyReason(R.string.app_advice_hidden)
        compose.onNodeWithText(text(R.string.findings_show)).performClick()
        compose.runOnIdle {
            assertEquals(listOf("app:org.example.pods"), again)
            assertEquals(listOf(emptyList<FindingUi>() to listOf(7L)), shown)
        }
    }

    @Test
    fun theSheetHasTheSameButtonsButNoLinkToThePageItIsOn() {
        val followed = mutableListOf<AdviceUi>()
        val found = mutableListOf<FindingUi>()
        page(UiFixtures.appAdvised, AppPageActions(advice = AdviceActions(follow = { followed += it }), fine = { found += it }))
        compose.onNodeWithText(action(R.string.advice_action_data)).performClick()
        compose.onNodeWithText(text(R.string.advice_done)).assertExists()
        compose.onNodeWithText(text(R.string.findings_fine)).assertExists()
        compose.onNodeWithText(text(R.string.advice_hide_week)).assertExists()
        exists(text(R.string.advice_more), 0)
        compose.onNodeWithText(text(R.string.advice_done)).performScrollTo().performClick()
        compose.waitForIdle()
        exists(text(R.string.advice_done), 0)
        compose.onNodeWithText(action(R.string.advice_action_stop)).performClick()
        compose.onNodeWithText(text(R.string.findings_fine)).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf(UiFixtures.appAdvised.advice.rows[1]), followed)
            assertEquals(listOf(UiFixtures.appAdvised.findings[0]), found)
        }
    }

    @Test
    fun theSheetOfWhatWasFollowedStopsFollowing() {
        val ended = mutableListOf<Long>()
        page(UiFixtures.appMeasuring, AppPageActions(advice = AdviceActions(end = { ended += it.id })))
        compose.onNodeWithText(followedRow(), substring = true).performClick()
        exists(text(R.string.advice_more), 0)
        compose.onNodeWithText(text(R.string.advice_stop)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(1L), ended) }
    }

    @Test
    fun theOpenSheetSurvivesRotation() {
        language()
        val restoration = StateRestorationTester(compose)
        restoration.setContent { MetronTheme { AppDetailScreen(UiFixtures.appAdvised, {}, {}, {}) } }
        compose.onNodeWithText(action(R.string.advice_action_restrict)).performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(text(R.string.advice_hide_long)).assertExists()
    }

    @Test
    fun aSheetWhoseRowWentDoesNotOpenAgain() {
        var detail by mutableStateOf(UiFixtures.appAdvised)
        show { AppDetailScreen(detail, {}, {}, {}) }
        compose.onNodeWithText(action(R.string.advice_action_restrict)).performClick()
        exists(text(R.string.advice_hide_long), 1)
        detail = UiFixtures.appNothing
        exists(text(R.string.advice_hide_long), 0)
        detail = UiFixtures.appAdvised
        exists(text(R.string.advice_hide_long), 0)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages() = listOf(arrayOf<Any>("en"), arrayOf<Any>("de"))
    }
}

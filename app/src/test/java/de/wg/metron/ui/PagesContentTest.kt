// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.advice.Metric
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the pages show in states that a phone test or a first reading tripped over. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp")
class PagesContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val format by lazy { Format(context) }

    private fun show(content: @Composable () -> Unit) = compose.setContent { MetronTheme(content = content) }

    private fun exists(text: String, times: Int) {
        compose.onAllNodesWithText(text, substring = true).assertCountEquals(times)
    }

    private fun drain(value: Double) = context.getString(R.string.start_drain, format.percent(value))

    private fun screenOff(value: Double) = context.getString(R.string.start_drain_screen_off, format.percent(value))

    @Test
    fun aLongListWithoutSharesSaysHowManyAreLeftOut() {
        val report = UiFixtures.usage.apps.first().report.copy(sharePercent = null)
        val rows = List(35) { AppRow(report.copy(key = "org.example.app$it"), "App $it") }
        val listed = listedApps(rows)
        assertEquals(30 to 5, listed.rows.size to listed.rest)
        show { RestLine(listed, format) }
        exists(context.resources.getQuantityString(R.plurals.list_more, 5, 5), 1)
    }

    @Test
    fun anUnclearHealthSaysWhyAndAsksForNothing() {
        show { Battery(UiFixtures.halfCounted) }
        exists(context.getString(R.string.health_unclear), 1)
        exists(context.getString(R.string.health_enter_new), 0)
        exists(context.getString(R.string.health_change_new), 0)
        compose.onNodeWithContentDescription(context.getString(R.string.action_explain, context.getString(R.string.info_health_title)))
            .performClick()
        compose.onNodeWithText(context.getString(R.string.info_health_half_counted), substring = true).assertExists()
    }

    @Test
    fun everyRecommendationNamesTheMeasuredAndTheNormalValue() {
        show { Findings(UiFixtures.advice) }
        for (a in UiFixtures.advice.advice) exists(measuredAndNormal(a), 1)
    }

    private fun measuredAndNormal(a: AdviceUi): String {
        fun value(v: Double) = when (a.advice.metric) {
            Metric.POWER -> context.getString(R.string.format_mah, format.milliampHours(v))
            Metric.CPU -> format.duration(v.toLong())
            else -> format.percent(v * 100)
        }
        if (a.advice.rule == de.wg.metron.core.advice.Rule.FINDING) {
            return context.getString(R.string.advice_normally, value(a.advice.normal!!))
        }
        val text = if (a.advice.workdays == null) R.string.advice_values else R.string.advice_values_weekend
        return context.getString(text, value(a.advice.value), value(a.advice.normal!!))
    }

    @Test
    fun tooLittleDataNamesTheDaysStillMissing() {
        show { Findings(UiFixtures.adviceMissing) }
        exists(context.resources.getQuantityString(R.plurals.advice_missing, 9, 9), 2)
    }

    @Test
    fun ofAWeekThreeStandThereAndOneLineOpensTheRest() {
        val one = UiFixtures.advice.advice[2]
        val week = (1..7).map { one.copy(advice = one.advice.copy(subject = "org.example.app$it"), name = "App no. $it") }
        val state = UiFixtures.noFindings.copy(advice = week)
        val restoration = StateRestorationTester(compose)
        restoration.setContent { MetronTheme { Findings(state) } }
        exists("App no. ", 3)
        assertEquals(7, openCount(state))
        compose.onNodeWithContentDescription(
            context.getString(R.string.advice_show_all_span, 7, context.getString(R.string.advice_week)),
        ).assertExists()
        compose.onNodeWithText(context.getString(R.string.advice_show_all, 7)).assertHeightIsAtLeast(48.dp).performClick()
        exists("App no. 7", 1)
        exists(context.getString(R.string.advice_show_all, 7), 0)
        restoration.emulateSavedInstanceStateRestore()
        exists("App no. 7", 1)
    }

    @Test
    @Config(qualifiers = "de-w411dp-h2000dp")
    fun theLineThatOpensTheRestIsGerman() {
        val one = UiFixtures.advice.advice[3]
        show { Findings(UiFixtures.noFindings.copy(advice = List(4) { one.copy(advice = one.advice.copy(subject = "s$it")) })) }
        exists("Alle 4 zeigen", 1)
    }

    @Test
    fun aSheetOfTheFindingsPageDoesNotOpenAgain() {
        val full = UiFixtures.advice.copy(perApp = PerAppUi(missingDays = 0))
        var state by mutableStateOf(full)
        show { Findings(state) }
        compose.onAllNodesWithText("Browser", substring = true).onFirst().performClick()
        exists(context.getString(R.string.advice_done), 1)
        state = full.copy(advice = emptyList())
        exists(context.getString(R.string.advice_done), 0)
        state = full
        exists(context.getString(R.string.advice_done), 0)
    }

    @Test
    fun whatWasFollowedShowsItsResult() {
        show { Findings(UiFixtures.advice) }
        exists("Provisional, 9 of 28 days: Less than before", 1)
        exists(context.resources.getQuantityString(R.plurals.advice_measuring, 4, 4), 1)
    }

    @Test
    fun rowsWithAndWithoutAWarningSymbolStartAtTheSameEdge() {
        show { Findings(UiFixtures.advice) }
        fun left(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot().left.value
        assertEquals(
            left(context.getString(R.string.advice_action_stop, "LibrePods")),
            left(context.getString(R.string.advice_action_location, "Browser")),
            0.5f,
        )
    }

    /** Metron's own question says what is lost; on the way over Android's settings only the sheet can. */
    @Test
    fun theSheetSaysWhatIsLostWhenThePersonSetsIt() {
        var shown by mutableStateOf(UiFixtures.restrict)
        var canChange by mutableStateOf(false)
        show { AdviceSheetOf(shown, canChange) }
        exists(context.getString(R.string.change_lost_use), 1)
        canChange = true
        exists(context.getString(R.string.change_lost_use), 0)
        canChange = false
        shown = UiFixtures.advice.advice[1]
        exists(context.getString(R.string.advice_lost_airplane), 1)
        shown = UiFixtures.advice.advice[2]
        exists(context.getString(R.string.advice_lost_location), 1)
    }

    @Test
    fun wifiCallingPromisesNoMeasurement() {
        show { AdviceSheetOf(3) }
        exists(context.getString(R.string.advice_calling_unseen), 1)
        exists(context.getString(R.string.advice_done_hide), 1)
        exists(context.getString(R.string.advice_done), 0)
        exists(context.getString(R.string.advice_hide_long), 0)
    }

    @Test
    fun metronOffersToSetItOnlyWithShizuku() {
        var canChange by mutableStateOf(false)
        show { AdviceSheetOf(UiFixtures.restrict, canChange) }
        exists(context.getString(R.string.change_restrict), 0)
        canChange = true
        exists(context.getString(R.string.change_restrict), 1)
        exists(context.getString(R.string.advice_done), 0)
    }

    @Test
    fun whatMetronSetStandsUnderFollowedWithItsResult() {
        show { Findings(UiFixtures.changed.copy(findings = emptyList(), advice = emptyList())) }
        exists(context.getString(R.string.advice_followed), 1)
        exists(context.getString(R.string.change_row_use, "Music"), 1)
        exists(context.getString(R.string.change_row_data, "Store"), 1)
        exists(context.getString(R.string.change_back), 2)
    }

    @Test
    fun hiddenFindingsAreNamedAndCanBeShown() {
        var shows = 0
        val one = UiFixtures.deep.findings.take(1)
        show { Findings(UiFixtures.noFindings.copy(hiddenFindings = one)) { shows++ } }
        exists(context.resources.getQuantityString(R.plurals.findings_hidden_count, 1, 1), 1)
        exists(context.getString(R.string.findings_none), 0)
        val button = compose.onNodeWithText(context.getString(R.string.findings_show))
        button.assertHeightIsAtLeast(48.dp).performClick()
        compose.runOnIdle { assertEquals(1, shows) }
    }

    @Test
    fun severalHiddenFindingsStandBelowTheOpenOnes() {
        show { Findings(UiFixtures.deep.copy(hiddenFindings = UiFixtures.deep.findings)) }
        exists(context.resources.getQuantityString(R.plurals.findings_hidden_count, 2, 2), 1)
    }

    @Test
    fun aReadingThatCouldNotBeSavedIsSaidOnTheOverview() {
        var state by mutableStateOf(UiFixtures.deep.copy(saveFailed = true))
        show { Overview(state) }
        exists(context.getString(R.string.start_save_failed), 1)
        // Also before the first reading, when there is nothing else to show.
        state = UiFixtures.firstStart.copy(saveFailed = true)
        compose.onNodeWithText(context.getString(R.string.start_save_failed)).assertIsDisplayed()
        state = UiFixtures.deep
        exists(context.getString(R.string.start_save_failed), 0)
    }

    @Test
    fun aPickedSectionNamesItsOwnDrain() {
        val section = UiFixtures.deep.report!!.copy(drainPercentPerHour = 9.5, drainScreenOffPercentPerHour = 7.5)
        show { History(UiFixtures.deepSelected.copy(sectionReport = section)) }
        exists(drain(9.5), 1)
        exists(screenOff(7.5), 1)
        exists(drain(3.8), 0)
        exists(screenOff(2.9), 0)
    }

    @Test
    fun aPickedSectionWithoutADrainNamesNone() {
        val section = UiFixtures.deep.report!!.copy(drainPercentPerHour = null, drainScreenOffPercentPerHour = null)
        show { History(UiFixtures.deepSelected.copy(sectionReport = section)) }
        exists(drain(3.8), 0)
        exists(screenOff(2.9), 0)
    }

    @Test
    fun aDragWhereNothingWasMeasuredSaysSo() {
        val timeline = UiFixtures.deep.timeline!!
        // As much again before the first reading: the left half of the axis has nothing.
        val state = UiFixtures.deep.copy(timeline = timeline.copy(startMs = 2 * timeline.startMs - timeline.endMs))
        show { History(state) }
        val chart = compose.onNodeWithContentDescription(context.getString(R.string.timeline_label), substring = true)
        chart.performTouchInput {
            down(Offset(width * 0.2f, 20f))
            for (i in 1..10) moveBy(Offset(width * 0.015f, 0f))
        }
        compose.waitForIdle()
        exists("No measurement there yet", 1)
        chart.performTouchInput { up() }
        compose.waitForIdle()
        exists("No measurement there yet", 1)
        chart.performTouchInput { click(Offset(width * 0.9f, height - 4f)) }
        compose.waitForIdle()
        exists("No measurement there yet", 0)
    }

    @Test
    @Config(qualifiers = "w411dp-h640dp")
    fun aFindingThatComesBackIsScrolledIntoView() {
        val all = (1..8).map {
            FindingUi(FindingKind.BACKGROUND_CPU, "org.example.app$it", "App no. $it", 60_000.0 * it, UiFixtures.since)
        }
        var state by mutableStateOf(UiFixtures.deep.copy(findings = all))
        show { FindingsPage(state, PageActions(), {}, {}, { state = state.copy(findings = all.drop(1)) }, {}, {}, {}) }
        compose.onAllNodesWithText("App no. 1", substring = true).onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.findings_hide)).performClick()
        compose.waitForIdle()
        state = state.copy(findings = all)
        compose.waitForIdle()
        compose.onNodeWithText("App no. 1", substring = true).assertIsDisplayed()
    }

    @Test
    fun onTheChargerThePeriodIsStillNamed() {
        val state = UiFixtures.charging
        show { Overview(state) }
        exists(format.duration(state.report!!.unpluggedMs!!) + " of it on battery", 1)
    }

    @Test
    @Config(qualifiers = "w411dp-h3000dp")
    fun theListAddsUpToTheRing() {
        show { Overview(UiFixtures.deep) }
        // Once in the legend of the ring, once over the rows that make it up.
        for ((name, percent) in listOf(R.string.group_android to 12, R.string.group_hardware to 22, R.string.group_unattributed to 3)) {
            exists(context.getString(R.string.tab_with_share, context.getString(name), format.wholePercent(percent)), 2)
        }
    }

    @Test
    fun everyRowSaysWhatItsPercentageIsOf() {
        show { Overview(UiFixtures.deep) }
        for (row in listOf("LibrePods", context.getString(R.string.export_part_screen))) {
            compose.onAllNodes(hasText(row, substring = true) and hasText("of the total battery use", substring = true) and hasClickAction())
                .assertCountEquals(1)
        }
    }

    @Test
    fun theCapacityStandsBesideTheOneWhenNew() {
        show { Battery(UiFixtures.deep) }
        exists("about 4,360 of 5,022", 1)
    }

    @Test
    fun theCapacityWhenNewCanBeEnteredWithoutAnyAccess() {
        show { Settings(UiFixtures.basic) }
        exists(context.getString(R.string.capacity_dialog_title), 1)
    }

    @Test
    fun theSheetOfTheLevelNamesAndroidServicesApartFromApps() {
        show { LaneSheetContent(UiFixtures.deep, null) {} }
        exists(context.getString(R.string.list_android_services), 1)
    }
}

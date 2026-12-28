// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.PowerSource
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What the pages say when shares cannot be told, or cannot tell everything. */
@RunWith(RobolectricTestRunner::class)
// Tall, so that the lazy list composes its head.
@Config(qualifiers = "w411dp-h2000dp")
class SharesTextTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun overview(state: StartUiState) = compose.setContent { MetronTheme { Overview(state) } }

    private fun history(state: StartUiState) = compose.setContent { MetronTheme { History(state) } }

    private fun count(id: Int) = compose.onAllNodesWithText(context.getString(id)).fetchSemanticsNodes().size

    @Test
    fun withTooLittleTimeOnBatteryOneLineSaysSo() {
        overview(UiFixtures.deepEarly)
        saidOnce()
    }

    @Test
    fun theHistorySaysSoAboveItsList() {
        history(UiFixtures.deepEarly)
        saidOnce()
    }

    private fun saidOnce() {
        compose.onNodeWithText(context.getString(R.string.shares_pending)).assertExists()
        val part = Format(context).duration(9 * 60_000L) + " of it on battery"
        compose.onAllNodesWithText(part, substring = true).assertCountEquals(1)
        assert(count(R.string.list_caption_share) == 0 && count(R.string.list_caption_screen) == 0)
    }

    @Test
    fun withoutProcessorChargeTheListSaysWhereItIs() {
        overview(UiFixtures.deepNoCpu)
        val text = context.getString(R.string.no_cpu) + " " + context.getString(R.string.no_cpu_unattributed)
        compose.onNodeWithText(text).assertExists()
        assert(count(R.string.shares_pending) == 0)
    }

    @Test
    fun theRestSaysHowItComesAbout() {
        compose.setContent { MetronTheme { SystemDetailScreen(UiFixtures.systemRest, {}, {}) } }
        // The sum of the period, with the figures a person can add up.
        for (value in listOf("3,000\u00A0mAh", "\u2212 1,590\u00A0mAh", "= 1,410\u00A0mAh")) {
            compose.onNodeWithText(value, substring = true).assertExists()
        }
        for (id in listOf(R.string.rest_why, R.string.rest_harmless, R.string.rest_compare)) {
            compose.onNodeWithText(context.getString(id)).assertExists()
        }
        assert(count(R.string.rest_why_no_cpu) == 0)
        // Both states add up to the rest.
        for (value in listOf("510\u00A0mAh", "900\u00A0mAh")) compose.onNodeWithText(value, substring = true).assertExists()
        for (id in listOf(R.string.rest_screen_on, R.string.rest_screen_off, R.string.rest_split_note)) {
            compose.onNodeWithText(context.getString(id), substring = true).assertExists()
        }
    }

    @Test
    fun withoutTheScreenOffFiguresTheRestIsNotSplit() {
        compose.setContent { MetronTheme { SystemDetailScreen(UiFixtures.systemRest.copy(restScreenOffMah = null), {}, {}) } }
        compose.onNodeWithText(context.getString(R.string.rest_title)).assertExists()
        assert(count(R.string.rest_split_title) == 0 && count(R.string.rest_screen_off) == 0)
    }

    @Test
    fun withoutAnEstimateForComputingTheRestSaysSoPlainly() {
        compose.setContent { MetronTheme { SystemDetailScreen(UiFixtures.systemRestNoCpu, {}, {}) } }
        compose.onNodeWithText(context.getString(R.string.rest_why_no_cpu)).assertExists()
        compose.onNodeWithText(context.getString(R.string.rest_compare_no_cpu)).assertExists()
        assert(count(R.string.rest_compare) == 0)
    }

    @Test
    fun theRowOfTheRestSaysWhatItIs() {
        history(UiFixtures.deepRestSystem)
        compose.onNodeWithText(context.getString(R.string.row_unattributed)).assertExists()
    }

    @Test
    fun aPickedSectionSpeaksForItself() {
        // The whole period has shares, the picked section too little time on battery for them.
        history(
            UiFixtures.deep.copy(
                selection = UiFixtures.deepSelected.selection,
                sectionApps = UiFixtures.deepEarly.apps,
                sectionReport = UiFixtures.deepEarly.report,
            ),
        )
        compose.onNodeWithText(context.getString(R.string.shares_pending)).assertExists()
        assert(count(R.string.list_caption_share) == 0)
    }

    @Test
    fun sharesOfEstimatesAreNotCalledSharesOfTheCharge() {
        var source by mutableStateOf(PowerSource.USAGE)
        compose.setContent { androidx.compose.material3.Text(Explanations.share(source).meaning) }
        compose.onNodeWithText(context.getString(R.string.info_share_meaning), substring = true).assertExists()
        source = PowerSource.CHECKIN
        compose.onNodeWithText(context.getString(R.string.info_share_meaning_estimates), substring = true).assertExists()
        compose.onNodeWithText(context.getString(R.string.info_share_meaning), substring = true).assertDoesNotExist()
    }

    /** On Android 14 and 15 these estimates count time on battery only, so they make no claim about the charger. */
    @Test
    fun theTextsForEstimatesDoNotSayThatTheChargerCounts() {
        for (language in listOf("en" to "charger", "de" to "Ladegerät")) {
            RuntimeEnvironment.setQualifiers(language.first)
            for (id in listOf(R.string.info_share_meaning_estimates, R.string.export_power_estimates)) {
                assertFalse(language.second in context.getString(id))
            }
        }
    }

    @Test
    fun aServiceTimeFromEventsSaysThatItIncludesTheCharger() {
        fun meaning(counted: Counted) = FactExplanations(context, Level.DEEP)
            .of(R.string.fact_foreground_service, R.string.info_service, counted = counted).meaning
        val with = context.getString(R.string.info_counted_with_charger)
        val without = context.getString(R.string.info_counted_on_battery)
        assert(meaning(Counted.WITH_CHARGER).let { with in it && without !in it })
        assert(meaning(Counted.ON_BATTERY).let { without in it && with !in it })
    }

    @Test
    fun onTheChargerTheTimeIsLeftOutOfAndroidsStatisticsOnly() {
        val both = context.getString(R.string.start_charging) + " " + context.getString(R.string.start_charging_not_counted)
        var state by mutableStateOf(UiFixtures.charging)
        compose.setContent { MetronTheme { Overview(state) } }
        compose.onNodeWithText(both).assertExists()
        // The same with the values of the checkin: they count the time on battery too.
        state = UiFixtures.charging.copy(report = UiFixtures.charging.report!!.copy(powerSource = PowerSource.CHECKIN))
        compose.onNodeWithText(both).assertExists()
        state = UiFixtures.usage.copy(plugged = true)
        compose.onNodeWithText(context.getString(R.string.start_charging)).assertExists()
    }
}

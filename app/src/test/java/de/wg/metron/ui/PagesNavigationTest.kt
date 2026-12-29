// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import de.wg.metron.R
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.AppUsage
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DumpFailure
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.SnapshotRepository
import java.io.File
import kotlinx.coroutines.runBlocking
import android.provider.Settings
import org.robolectric.Shadows.shadowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The bar at the bottom, Back, the gear and the undo of a hidden finding. */
@RunWith(RobolectricTestRunner::class)
class PagesNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    // Never closed: the view model may still read when a test ends, and the exception would fail the next test.
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private var now = 1_766_400_000_000L

    private val repository = SnapshotRepository(
        db = db,
        readBattery = { BatteryReading(now, 64, 3_000_000, -200_000, -180_000, 300, 3900, false, 3, 2, 582, false) },
        readAccess = { UiFixtures.accessUsage },
        readUsage = { _, _ ->
            listOf(AppUsage("org.example.music", 0, 12 * 60 * 60_000L)) +
                (1..25).map { AppUsage("org.example.app%02d".format(it), (30 - it) * 60_000L, 0) }
        },
        readTraffic = { _, _ -> null },
        dumpsys = object : DumpsysRunner {
            override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "test")
            override suspend fun batterystatsUsage() = batterystatsCheckin()
        },
        packagesForUid = { emptyList() },
        lastCheckinFile = File(context.cacheDir, "last-checkin-pages.txt"),
        clock = { now },
    )

    @Before
    fun start() {
        installApps(context, "org.example.music")
        runBlocking {
            repository.takeSnapshot()
            now += 2 * 60 * 60_000L
            repository.takeSnapshot()
        }
        val detector = object : AccessDetector(context) {
            override fun current() = UiFixtures.accessUsage
        }
        val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector) { now }
        compose.setContent { MetronTheme { MetronNavHost(vm) } }
        waitFor(text(R.string.ring_title))
    }

    private fun text(id: Int) = context.getString(id)

    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) = compose.waitUntil(5_000) { shown(text) }

    /** The item of the bar at the bottom. */
    private fun page(id: Int) = compose.onNode(hasText(text(id)) and isSelectable())

    @Test
    fun backLeadsToTheOverviewFirstAndThenOut() {
        page(R.string.page_battery).performClick()
        page(R.string.page_history).performClick()
        Espresso.pressBack()
        compose.waitForIdle()
        page(R.string.page_overview).assertIsSelected()
        compose.onNodeWithText(text(R.string.ring_title)).assertIsDisplayed()
        assertFalse(compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
    }

    @Test
    fun aPageIsFoundAsItWasLeft() {
        val app = "org.example.app20 (removed)"
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(app))
        page(R.string.page_battery).performClick()
        page(R.string.page_overview).performClick()
        compose.onNodeWithText(app).assertIsDisplayed()
    }

    @Test
    fun theHelpButtonOpensTheHelpAndBackReturns() {
        compose.onNodeWithContentDescription(text(R.string.help_title)).performClick()
        compose.onNodeWithText(text(R.string.help_tab_terms)).assertIsDisplayed()
        Espresso.pressBack()
        compose.waitForIdle()
        page(R.string.page_overview).assertIsSelected()
    }

    @Test
    fun theExplanationOfAWordLeadsToAllTerms() {
        page(R.string.page_battery).performClick()
        compose.onAllNodes(hasContentDescription(text(R.string.glossary_explain).substringBefore("%"), substring = true))
            .onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.glossary_all)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.help_tab_terms)).assertIsDisplayed()
    }

    @Test
    fun theGearLeadsToTheSettingsAndBackReturns() {
        for (id in listOf(R.string.page_overview, R.string.page_history, R.string.page_findings, R.string.page_battery)) {
            page(id).performClick()
            compose.onNodeWithContentDescription(text(R.string.settings_title)).performClick()
            compose.onNode(hasText(text(R.string.access_title)) and hasClickAction()).assertIsDisplayed()
            Espresso.pressBack()
            compose.waitForIdle()
            page(id).assertIsSelected()
        }
    }

    @Test
    fun aHiddenFindingLeavesTheCountAndUndoBringsItBack() {
        val one = context.resources.getQuantityString(R.plurals.findings_open, 1, 1)
        compose.onNodeWithContentDescription(one).assertExists()
        page(R.string.page_findings).performClick()
        open()
        compose.onNodeWithText(text(R.string.findings_hide)).performScrollTo().performClick()
        waitFor(context.resources.getQuantityString(R.plurals.findings_hidden_count, 1, 1))
        compose.onNodeWithContentDescription(one).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.action_undo)).performClick()
        waitFor(row())
        compose.onNodeWithContentDescription(one).assertExists()
    }

    @Test
    fun whatWasDoneIsMeasuredAndUndoBringsItBack() {
        page(R.string.page_findings).performClick()
        open()
        compose.onNodeWithText(text(R.string.advice_done)).performClick()
        waitFor(text(R.string.advice_followed))
        compose.onNodeWithText(text(R.string.advice_done_note)).assertExists()
        compose.onNodeWithText(text(R.string.action_undo)).performClick()
        waitFor(row())
    }

    @Test
    fun theSheetOpensTheAppInfoAndStaysForDone() {
        page(R.string.page_findings).performClick()
        open()
        compose.onNodeWithText(context.getString(R.string.fix_open_info, "org.example.music")).performClick()
        compose.waitForIdle()
        assertEquals(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            shadowOf(compose.activity).nextStartedActivity?.action,
        )
        compose.onNodeWithText(text(R.string.advice_done)).assertExists()
    }

    @Test
    fun backClosesTheSheet() {
        page(R.string.page_findings).performClick()
        open()
        Espresso.pressBack()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.findings_hide)).assertDoesNotExist()
        compose.onNodeWithText(row()).assertIsDisplayed()
    }

    @Test
    fun theAppPageAnswersAndUndoesLikeTheFindings() {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("org.example.music"))
        compose.onNodeWithText("org.example.music").performClick()
        waitFor(text(R.string.app_advice_title))
        open()
        compose.onNodeWithText(text(R.string.findings_fine)).performScrollTo().performClick()
        waitFor(text(R.string.app_advice_fine))
        compose.onNodeWithText(text(R.string.action_undo)).performClick()
        waitFor(row())
        open()
        compose.onNodeWithText(text(R.string.advice_done)).performScrollTo().performClick()
        waitFor(text(R.string.advice_done_note))
        compose.onNodeWithText(text(R.string.action_undo)).performClick()
        waitFor(row())
    }

    /** The row of the one finding of this phone, a service that runs for hours. */
    private fun row() = context.getString(R.string.advice_action_service, "org.example.music")

    private fun open() {
        compose.onNodeWithText(row()).performClick()
        compose.waitForIdle()
    }

    @Test
    fun showBringsAHiddenFindingBack() {
        page(R.string.page_findings).performClick()
        open()
        compose.onNodeWithText(text(R.string.findings_hide)).performScrollTo().performClick()
        waitFor(context.resources.getQuantityString(R.plurals.findings_hidden_count, 1, 1))
        compose.onNodeWithText(text(R.string.findings_show)).performClick()
        waitFor(row())
    }

    @Test
    fun fineCanBeTakenBackOnItsPage() {
        page(R.string.page_findings).performClick()
        open()
        compose.onNodeWithText(text(R.string.findings_fine)).performClick()
        waitFor(text(R.string.findings_report_again))
        compose.onNodeWithText(text(R.string.findings_report_again)).performClick()
        waitFor(row())
    }
}

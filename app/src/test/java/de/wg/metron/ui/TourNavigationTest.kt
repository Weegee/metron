// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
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
import de.wg.metron.store.TourMemory
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The tour in the app: when it starts, what gets through it, where Back and the element lead. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class TourNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    // Never closed: the view model may still read when a test ends, and the exception would fail the next test.
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private var now = 1_766_400_000_000L
    private val memory = TourMemory(context)
    private lateinit var model: MainViewModel
    private var granted = UiFixtures.accessUsage
    /** Counts up for a new start of the app. */
    private var start by mutableIntStateOf(0)

    private val repository = SnapshotRepository(
        db = db,
        readBattery = { BatteryReading(now, 64, 3_000_000, -200_000, -180_000, 300, 3900, false, 3, 2, 582, false) },
        readAccess = { granted },
        readUsage = { _, _ -> listOf(AppUsage("org.example.music", 3 * 60_000L, 12 * 60 * 60_000L)) },
        readTraffic = { _, _ -> null },
        dumpsys = object : DumpsysRunner {
            override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "test")
            override suspend fun batterystatsUsage() = batterystatsCheckin()
        },
        packagesForUid = { emptyList() },
        lastCheckinFile = File(context.cacheDir, "last-checkin-tour.txt"),
        clock = { now },
    )

    @Before
    fun readings() {
        installApps(context, "org.example.music")
        runBlocking {
            repository.takeSnapshot()
            now += 2 * 60 * 60_000L
            repository.takeSnapshot()
        }
        val detector = object : AccessDetector(context) {
            override fun current() = granted
        }
        model = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector) { now }
    }

    private fun show(byItself: Boolean = true) = compose.setContent {
        MetronTheme { key(start) { MetronNavHost(model, tourMemory = memory, tourByItself = byItself) } }
    }

    private fun text(id: Int) = context.getString(id)

    private fun step(number: Int, title: Int, count: Int = 6) =
        context.getString(R.string.tour_name, number, count, text(title))

    private val first get() = step(1, R.string.tour_apps_title)
    private val history get() = step(2, R.string.page_history)
    private val findings get() = step(3, R.string.page_findings)
    private val access get() = step(4, R.string.tour_access_title)
    private val debugLog get() = step(5, R.string.tour_debug_log_title)
    private val settings get() = step(6, R.string.settings_title)

    private fun waitFor(name: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasContentDescription(name)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForData() = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(text(R.string.ring_title))).fetchSemanticsNodes().isNotEmpty()
    }

    private fun press(id: Int) {
        compose.onNodeWithText(text(id)).performClick()
        compose.waitForIdle()
    }

    private fun useElement() {
        compose.onNodeWithTag(TOUR_TARGET).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    private fun noCard() = compose.onNodeWithTag(TOUR_CARD).assertDoesNotExist()

    /** The item of the bar at the bottom. */
    private fun page(id: Int) = compose.onNode(hasText(text(id)) and isSelectable())

    /** A tap on the gear at the top right. */
    private fun tapGear() {
        compose.onRoot().performTouchInput { click(Offset(width - 28.dp.toPx(), 32.dp.toPx())) }
        compose.waitForIdle()
    }

    /** A tap where the bar has its History item. */
    private fun tapHistory() {
        compose.onRoot().performTouchInput { click(Offset(width * 3 / 8f, height - 40.dp.toPx())) }
        compose.waitForIdle()
    }

    @Test
    fun itStartsByItselfAndNotAgainOnceDone() {
        show()
        waitFor(first)
        repeat(5) { press(R.string.tour_next) }
        compose.onNodeWithContentDescription(settings).assertIsDisplayed()
        press(R.string.tour_done)
        noCard()
        start++
        waitForData()
        compose.waitForIdle()
        noCard()
    }

    @Test
    fun endedItCountsAsSeen() {
        show()
        waitFor(first)
        press(R.string.tour_end)
        noCard()
        assertEquals(TourSteps.all.map { it.id }.toSet(), memory.read()!!.seen)
        compose.onNodeWithText(text(R.string.ring_title)).assertIsDisplayed()
    }

    @Test
    fun notFromTheNotificationOfTheSetup() {
        show(byItself = false)
        waitForData()
        compose.waitForIdle()
        noCard()
        // It is not counted as seen.
        assertNull(memory.read()!!.seen)
    }

    @Test
    fun closedInTheMiddleItGoesOnThere() {
        show()
        waitFor(first)
        press(R.string.tour_next)
        press(R.string.tour_next)
        start++
        waitFor(findings)
    }

    @Test
    fun theStepStaysAcrossARestore() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { MetronTheme { MetronNavHost(model, tourMemory = memory) } }
        waitFor(first)
        press(R.string.tour_next)
        useElement()
        waitFor(findings)
        press(R.string.action_back)
        waitFor(history)
        restoration.emulateSavedInstanceStateRestore()
        // Still on the page of the history: that is not taken for having just used the element.
        waitFor(history)
    }

    @Test
    fun whatIsNotTheElementIsBlocked() {
        show()
        waitFor(first)
        // Also for a screen reader.
        compose.onNodeWithText(text(R.string.ring_title)).assertDoesNotExist()
        compose.onNodeWithTag(TOUR_CARD).assertIsFocused()
        tapGear()
        compose.onNodeWithContentDescription(first).assertIsDisplayed()
        press(R.string.tour_end)
        compose.onNodeWithText(text(R.string.tour_title)).assertDoesNotExist()
        tapGear()
        compose.onNodeWithText(text(R.string.tour_title)).assertExists()
    }

    @Test
    fun aTapThroughTheOpeningCountsAsNext() {
        show()
        waitFor(first)
        press(R.string.tour_next)
        tapHistory()
        waitFor(findings)
        press(R.string.tour_end)
        page(R.string.page_history).assertIsSelected()
    }

    @Test
    fun backGoesOneStepAndAtTheFirstEndsTheTour() {
        show()
        waitFor(first)
        press(R.string.tour_next)
        Espresso.pressBack()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(first).assertIsDisplayed()
        Espresso.pressBack()
        compose.waitForIdle()
        noCard()
        assertFalse(compose.activity.isFinishing)
        compose.onNodeWithText(text(R.string.ring_title)).assertIsDisplayed()
    }

    @Test
    fun theAppOfTheFirstStepOpensAndTheTourWaits() {
        show()
        waitFor(first)
        useElement()
        waitForNo()
        Espresso.pressBack()
        waitFor(history)
    }

    @Test
    fun theRowToTheSetupAndTheGearCountAsNext() {
        show()
        waitFor(first)
        repeat(3) { press(R.string.tour_next) }
        compose.onNodeWithContentDescription(access).assertIsDisplayed()
        useElement()
        waitForNo()
        Espresso.pressBack()
        waitFor(debugLog)
        press(R.string.tour_next)
        waitFor(settings)
        useElement()
        waitForNo()
        assertEquals(TourSteps.all.map { it.id }.toSet(), memory.read()!!.seen)
        compose.onNodeWithText(text(R.string.tour_title)).assertExists()
    }

    @Test
    fun aButtonLeadsToTheOverviewWhereThePageHasNoElement() {
        show()
        waitFor(first)
        press(R.string.tour_next)
        useElement()
        waitFor(findings)
        press(R.string.tour_next)
        waitFor(access)
        press(R.string.tour_end)
        page(R.string.page_overview).assertIsSelected()
    }

    @Test
    fun theSettingsStartItAgain() {
        memory.finish(TourSteps.all.map { it.id })
        show()
        waitForData()
        noCard()
        compose.onNodeWithContentDescription(text(R.string.settings_title)).performClick()
        compose.onNode(hasText(text(R.string.tour_title)) and hasClickAction()).performScrollTo().performClick()
        waitFor(first)
        page(R.string.page_overview).assertDoesNotExist()
        press(R.string.tour_end)
        page(R.string.page_overview).assertIsSelected()
    }

    @Test
    fun whereTheDeepValuesCannotBeReadTheStepToTheSetupIsLeftOut() {
        // Everything is granted, but reading fails: the row then reports the failure and leads nowhere new.
        granted = UiFixtures.accessDeep
        runBlocking {
            now += 60_000L
            repository.takeSnapshot()
        }
        show()
        waitFor(step(1, R.string.tour_apps_title, 5))
        repeat(4) { press(R.string.tour_next) }
        compose.onNodeWithContentDescription(step(5, R.string.settings_title, 5)).assertIsDisplayed()
        press(R.string.tour_done)
        noCard()
    }

    @Test
    @Config(qualifiers = "w360dp-h500dp")
    fun draggingTheElementDoesNotScrollItAway() {
        show()
        waitFor(first)
        val list = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and
            !hasAnyAncestor(hasTestTag(TOUR_CARD))
        fun scrolled() = compose.onNode(list, useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        fun target() = compose.onNodeWithTag(TOUR_TARGET).fetchSemanticsNode().boundsInRoot
        fun drag(by: Float) {
            compose.onNodeWithTag(TOUR_TARGET).performTouchInput { swipe(center, center + Offset(0f, by), 200) }
            compose.waitForIdle()
        }
        val before = target()
        drag(300f)
        drag(-300f)
        compose.onNodeWithTag(TOUR_CARD).assertIsDisplayed()
        assertEquals(before, target())
        // With the tour over, the list scrolls again.
        press(R.string.tour_end)
        val top = scrolled()
        compose.onRoot().performTouchInput { swipe(center, center + Offset(0f, 150f), 200) }
        compose.waitForIdle()
        assertTrue("the list does not scroll: $top", scrolled() < top)
    }

    private fun waitForNo() = compose.waitUntil(5_000) {
        compose.onAllNodes(hasTestTag(TOUR_CARD)).fetchSemanticsNodes().isEmpty()
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The sheet with the large chart of a lane: what opens it, what does not, and what it lists. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h900dp")
class LaneSheetTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var selection by mutableStateOf<Pair<Long, Long>?>(null)

    private fun show() = compose.setContent {
        MetronTheme { History(UiFixtures.deep.copy(selection = selection)) { selection = it } }
    }

    private fun text(id: Int) = context.getString(id)

    private fun count(id: Int) = compose.onAllNodes(androidx.compose.ui.test.hasText(text(id))).fetchSemanticsNodes().size

    private fun chart() = compose.onNodeWithContentDescription(text(R.string.timeline_label))

    @Test
    fun theNameOfALaneOpensItsChartAndTheAppsAreReachedByScrolling() {
        show()
        compose.onNodeWithText(text(R.string.lane_cell)).performClick()
        compose.onNodeWithText(text(R.string.sheet_cell_height)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.sheet_cell_height)).performTouchInput { swipeUp() }
        compose.onNodeWithText(text(R.string.sheet_apps_cell)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun draggingAndTappingInALanePickASectionAndOpenNothing() {
        show()
        chart().performTouchInput { swipeRight(startX = width * 0.2f, endX = width * 0.8f) }
        // The lowest lane, above the axis and the note about the charger.
        compose.waitForIdle()
        assertNotNull(selection)
        selection = null
        chart().performTouchInput {
            val y = height * 0.75f
            swipe(androidx.compose.ui.geometry.Offset(width * 0.2f, y), androidx.compose.ui.geometry.Offset(width * 0.8f, y))
        }
        compose.waitForIdle()
        assertNotNull(selection)
        selection = null
        chart().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.75f)); up() }
        compose.waitForIdle()
        assertNotNull(selection)
        assertEquals(0, count(R.string.sheet_cell_height) + count(R.string.sheet_cpu_height) + count(R.string.sheet_gps_height) +
            count(R.string.sheet_screen_height) + count(R.string.sheet_level_start))
    }

    @Test
    fun aTapOnTheCurveOpensTheBatteryLevel() {
        show()
        chart().performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.5f, 20f)); up() }
        compose.onNodeWithText(text(R.string.sheet_level_start)).assertExists()
        assertNull(selection)
    }

    @Test
    fun theAppsOfALaneAreThoseWithItsHighestValues() {
        val apps = UiFixtures.deep.apps
        val cell = laneApps(apps, LaneKind.CELL)
        assertEquals(cell.map { it.value }.sortedDescending(), cell.map { it.value })
        assertEquals(apps.maxOf { it.report.mobileBytes }.toDouble(), cell.first().value, 0.0)
        assertTrue(laneApps(apps, LaneKind.ALARMS).isEmpty())
    }

    @Test
    fun aPickedSectionCutsTheChart() {
        val timeline = UiFixtures.deep.timeline!!
        val range = timeline.stepsMs[1] to timeline.stepsMs[3]
        val cut = timeline.within(range)
        assertEquals(range, cut.startMs to cut.endMs)
        assertTrue(cut.lanes.all { lane -> lane.segments.all { it.fromMs >= range.first && it.toMs <= range.second } })
        assertTrue(cut.points.all { it.timeMs in range.first..range.second })
    }
}

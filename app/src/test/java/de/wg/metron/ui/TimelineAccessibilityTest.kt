// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A screen reader picks the sections of the timeline through actions and hears which one is picked. */
@RunWith(RobolectricTestRunner::class)
class TimelineAccessibilityTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val timeline = UiFixtures.deep.timeline!!
    private val steps = timeline.stepsMs
    private var selection by mutableStateOf<Pair<Long, Long>?>(null)

    private fun node() = compose.onNodeWithContentDescription("curve").fetchSemanticsNode().config

    private fun labels() = node()[SemanticsActions.CustomActions].map { it.label }

    private fun act(id: Int) {
        val action = node()[SemanticsActions.CustomActions].single { it.label == context.getString(id) }
        compose.runOnUiThread { action.action() }
        compose.waitForIdle()
    }

    @Test
    fun theSectionsAreSteppedThroughAndSpoken() {
        compose.setContent { MetronTheme { Timeline(timeline, selection, { selection = it }, description = "curve") } }
        val whole = Format(context).let {
            context.getString(R.string.timeline_period, it.time(timeline.startMs, timeline.endMs), it.time(timeline.endMs, timeline.endMs))
        }
        assertEquals(whole, node()[SemanticsProperties.StateDescription])
        act(R.string.timeline_next)
        assertEquals(steps[0] to steps[1], selection)
        val format = Format(context)
        val spoken = context.getString(R.string.timeline_selected, format.time(steps[0], timeline.endMs),
            format.time(steps[1], timeline.endMs), format.duration(steps[1] - steps[0]))
        assertEquals(spoken, node()[SemanticsProperties.StateDescription])
        act(R.string.timeline_next)
        assertEquals(steps[1] to steps[2], selection)
        act(R.string.timeline_previous)
        assertEquals(steps[0] to steps[1], selection)
        // Nothing before the first section.
        assertEquals(listOf(context.getString(R.string.timeline_next), context.getString(R.string.timeline_show_all)), labels())
        act(R.string.timeline_show_all)
        assertNull(selection)
        act(R.string.timeline_previous)
        assertEquals(steps[steps.lastIndex - 1] to steps.last(), selection)
    }

    @Test
    fun chartAndLanesAreOneTargetOfAFingersSize() {
        compose.setContent { MetronTheme { Timeline(timeline, null, {}, description = "curve") } }
        compose.onNodeWithContentDescription("curve").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun nothingButTheTimelineItselfIsReadOut() {
        compose.setContent { MetronTheme { Timeline(timeline, null, {}, description = "curve") } }
        assertEquals(0, compose.onAllNodesWithText(context.getString(R.string.lane_screen)).fetchSemanticsNodes().size)
    }

    @Test
    fun withDetailsTheNamesAreButtonsAndTheBodyStaysOneStop() {
        val opened = ArrayList<LaneKind?>()
        compose.setContent { MetronTheme { Timeline(timeline, selection, { selection = it }, description = "curve", onOpen = { opened += it }) } }
        for (name in listOf(R.string.lane_screen, R.string.lane_cell, R.string.lane_cpu, R.string.lane_gps)) {
            compose.onNodeWithText(context.getString(name)).assertHasClickAction().assertHeightIsAtLeast(48.dp).performClick()
        }
        assertEquals(listOf(LaneKind.SCREEN, LaneKind.CELL, LaneKind.CPU, LaneKind.GPS), opened.toList())
        act(R.string.timeline_next)
        assertEquals(steps[0] to steps[1], selection)
        val open = node()[SemanticsActions.OnClick]
        assertEquals(context.getString(R.string.timeline_open_level), open.label)
        compose.runOnUiThread { open.action!!.invoke() }
        assertNull(opened.last())
        assertEquals(5, opened.size)
    }

    @Test
    @Config(qualifiers = "w411dp-h2000dp")
    fun aRowIsReadAsOne() {
        compose.setContent { MetronTheme { Battery(UiFixtures.deep) } }
        compose.onNode(hasText(context.getString(R.string.health_cycles)) and hasText(UiFixtures.deep.health!!.cycleCount.toString())).assertExists()
    }

    @Test
    @Config(qualifiers = "w411dp-h2000dp")
    fun appsComeBeforeSystem() {
        compose.setContent { MetronTheme { History(UiFixtures.deep) } }
        fun index(id: Int) = compose.onNode(hasText(context.getString(id), substring = true) and isSelectable())
            .fetchSemanticsNode().config[SemanticsProperties.TraversalIndex]
        assertTrue(index(R.string.tab_apps) < index(R.string.tab_system))
    }
}

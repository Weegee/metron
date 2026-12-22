// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A swipe up that starts on the timeline scrolls the page; only a swipe to the side picks a section. */
@RunWith(RobolectricTestRunner::class)
class TimelineGestureTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun swipeUpScrollsAndSwipeSidewaysPicks() {
        val scroll = ScrollState(0)
        var picked = 0
        compose.setContent {
            MetronTheme {
                Column(Modifier.verticalScroll(scroll)) {
                    Timeline(UiFixtures.deep.timeline!!, null, { picked++ }, description = "curve")
                    Spacer(Modifier.height(3000.dp))
                }
            }
        }
        compose.onNodeWithContentDescription("curve").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertTrue(picked > 0)
        assertEquals(0, scroll.value)
        picked = 0
        compose.onNodeWithContentDescription("curve").performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertTrue(scroll.value > 0)
        assertEquals(0, picked)
    }

    @Test
    fun aMovingFingerNamesTheRangeButPicksItOnlyWhenLifted() {
        val timeline = UiFixtures.deep.timeline!!
        val dragged = ArrayList<Pair<Long, Long>?>()
        val picked = ArrayList<Pair<Long, Long>?>()
        compose.setContent { MetronTheme { Timeline(timeline, null, { picked += it }, description = "curve", onDrag = { dragged += it }) } }
        val node = compose.onNodeWithContentDescription("curve")
        node.performTouchInput {
            down(center)
            for (i in 1..40) moveBy(androidx.compose.ui.geometry.Offset(width / 100f, 0f))
        }
        compose.waitForIdle()
        assertEquals(emptyList<Any>(), picked)
        assertTrue(dragged.size > 1)
        // Named once per change, not once per movement.
        assertEquals(dragged.zipWithNext().count { (a, b) -> a != b }, dragged.size - 1)
        val last = dragged.last()
        node.performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(listOf(last), picked)
    }
}

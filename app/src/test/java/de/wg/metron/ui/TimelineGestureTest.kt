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
}

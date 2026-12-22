// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.data.AccessState
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Without an app that opens web pages the link says what helps, instead of crashing. */
@RunWith(RobolectricTestRunner::class)
class ShizukuLinkTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun aPageNobodyCanOpenIsReported() {
        shadowOf(app).checkActivities(true)
        compose.runOnUiThread { assertFalse(openPage(compose.activity, ShizukuUrl)) }
    }

    @Test
    fun theSheetNamesTheAddress() {
        val state = AccessState(false, false, false, false, false, false, false)
        compose.setContent { MetronTheme { AccessContent(state, {}, {}, {}, { false }, {}) } }
        compose.onNodeWithText("Open the Shizuku website").performScrollTo().performClick()
        compose.onNodeWithText("No app here opens web pages. Install a browser, then open shizuku.rikka.app.")
            .performScrollTo().assertExists()
    }
}

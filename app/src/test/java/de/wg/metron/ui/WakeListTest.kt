// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What woke the phone is named by cause; the names Android uses are one tap away. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp")
class WakeListTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun show() = compose.setContent { MetronTheme { SystemDetailScreen(UiFixtures.systemAndroid, {}, {}) } }

    @Test
    fun aCauseIsExplainedWithTheNamesBehindIt() {
        val label = context.getString(R.string.wake_aborted_by, context.getString(R.string.wake_wifi))
        compose.onNodeWithText(label).assertExists()
        compose.onNodeWithText("wlan_rx_wake", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.action_explain, label)).performClick()
        compose.onNodeWithText(context.getString(R.string.info_wake_aborted), substring = true).assertExists()
        compose.onNodeWithText("wlan_rx_wake: 212 times", substring = true).assertExists()
    }

    @Test
    fun aNameWithoutExplanationStaysAsAndroidReportsIt() {
        compose.onNodeWithText("NETLINK").assertExists()
        compose.onNodeWithText("88 times").assertExists()
    }
}

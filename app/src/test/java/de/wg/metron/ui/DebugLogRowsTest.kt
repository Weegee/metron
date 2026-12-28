// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import de.wg.debuglog.DebugLog
import de.wg.metron.R
import de.wg.metron.dropOldSharedDebugLog
import de.wg.metron.sharedDebugLog
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
class DebugLogRowsTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val temp = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun row(id: Int) = compose.onNodeWithText(context.getString(id))

    private fun shown(): DebugLog {
        val log = DebugLog(directory = { temp.root })
        compose.setContent { MetronTheme { SettingsPage(UiFixtures.deep, {}, {}, {}, {}, {}, debugLog = log) } }
        return log
    }

    private fun DebugLog.text() = ByteArrayOutputStream().also { writeTo(it) }.toString("UTF-8")

    @Test
    fun bothSwitchesStartOnAndReachTheLog() {
        val log = shown()
        row(R.string.debug_log_title).performScrollTo().assertIsOn().performClick().assertIsOff()
        row(R.string.debug_log_redact_title).performScrollTo().assertIsOn().performClick().assertIsOff()
        assertFalse(log.enabled)
        assertFalse(log.redact)
    }

    @Test
    fun theCopyForSharingGoesAfterADay() {
        val copy = sharedDebugLog(temp.root)
        copy.parentFile!!.mkdirs()
        copy.writeText("lines")
        val written = copy.lastModified()
        dropOldSharedDebugLog(temp.root, written + 60_000)
        assertTrue(copy.exists())
        dropOldSharedDebugLog(temp.root, written + 25L * 60 * 60 * 1000)
        assertFalse(copy.exists())
    }

    @Test
    fun deletingAsksFirst() {
        val log = shown()
        log.info("test", "kept")
        row(R.string.debug_log_delete_title).performScrollTo().performClick()
        row(R.string.action_cancel).performClick()
        assertTrue("kept" in log.text())
        row(R.string.debug_log_delete_title).performScrollTo().performClick()
        row(R.string.debug_log_delete_confirm).performClick()
        compose.waitForIdle()
        assertFalse("kept" in log.text())
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import de.wg.metron.R
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.AccessState
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DumpFailure
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.SnapshotRepository
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The locked row opens the access, Back closes it, and Copy puts the four grants on the clipboard. */
@RunWith(RobolectricTestRunner::class)
class NavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    // Never closed: the view model may still read when a test ends, and the exception would fail the next test.
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val now = 1_766_400_000_000L
    private val access: AccessState = UiFixtures.accessBasic

    private val repository = SnapshotRepository(
        db = db,
        readBattery = { BatteryReading(now, 64, 3_000_000, -200_000, -180_000, 300, 3900, false, 3, 2, 582, false) },
        readAccess = { access },
        readUsage = { _, _ -> null },
        readTraffic = { _, _ -> null },
        dumpsys = object : DumpsysRunner {
            override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "test")
            override suspend fun batterystatsUsage() = batterystatsCheckin()
        },
        packagesForUid = { emptyList() },
        lastCheckinFile = File(context.cacheDir, "last-checkin-nav.txt"),
        clock = { now },
    )

    @Before
    fun start() {
        runBlocking { repository.takeSnapshot() }
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector) { now }
        compose.setContent { MetronTheme { MetronNavHost(vm) } }
    }

    private fun text(id: Int) = context.getString(id)

    @Test
    fun lockedRowOpensAccessAndBackCloses() {
        compose.onNodeWithText(text(R.string.locked_usage_text)).performClick()
        compose.onNodeWithText(text(R.string.access_adb_title)).assertIsDisplayed()
        Espresso.pressBack()
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodesWithTextCount(text(R.string.access_adb_title)))
        compose.onNodeWithText(text(R.string.locked_usage_text)).assertIsDisplayed()
    }

    @Test
    fun twoQuickTapsOnBackLeaveTheStartPage() {
        compose.onNodeWithContentDescription(text(R.string.settings_title)).performClick()
        compose.waitForIdle()
        val back = compose.onNodeWithContentDescription(text(R.string.action_back))
        compose.mainClock.autoAdvance = false
        back.performClick()
        compose.mainClock.advanceTimeByFrame()
        back.performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.locked_usage_text)).assertIsDisplayed()
    }

    @Test
    fun copyPutsTheFourGrantsOnTheClipboard() {
        compose.onNodeWithText(text(R.string.locked_usage_text)).performClick()
        compose.onNodeWithText(text(R.string.access_copy)).performScrollTo().performClick()
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertEquals(AdbCommands.joinToString("\n"), clip)
        assertEquals(4, clip.lines().size)
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCount(t: String) =
        onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes().size
}

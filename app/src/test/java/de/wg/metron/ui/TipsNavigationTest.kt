// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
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
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DumpFailure
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.SnapshotRepository
import de.wg.metron.store.TipChanges
import de.wg.metron.store.TipMemory
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** From the row of a tip to its sheet, to Android's settings and back, hidden and followed. */
@RunWith(RobolectricTestRunner::class)
class TipsNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    // Never closed: the view model may still read when a test ends, and the exception would fail the next test.
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val now = 1_766_400_000_000L

    /** Only the Wi-Fi scanning is on: a tip that needs no days. */
    @Volatile private var phone =
        UiFixtures.untidyPhone.copy(
            alwaysOn = null, peakRefreshHz = null, brightnessShare = null, brightnessAuto = null, darkTheme = null,
            screenTimeoutMs = null, bluetoothScanAlways = null,
        )

    private val repository = SnapshotRepository(
        db = db,
        readBattery = { BatteryReading(now, 64, 3_000_000, -200_000, -180_000, 300, 3900, false, 3, 2, 582, false) },
        readAccess = { UiFixtures.accessUsage },
        readUsage = { _, _ -> emptyList() },
        readTraffic = { _, _ -> null },
        dumpsys = object : DumpsysRunner {
            override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "test")
            override suspend fun batterystatsUsage() = batterystatsCheckin()
        },
        packagesForUid = { emptyList() },
        lastCheckinFile = File(context.cacheDir, "last-checkin-tips.txt"),
        clock = { now },
        noteTips = { TipChanges(db.tips(), TipMemory(context)).note(phone, it) },
    )

    private lateinit var model: MainViewModel

    @Before
    fun start() {
        runBlocking { repository.takeSnapshot() }
        val detector = object : AccessDetector(context) {
            override fun current() = UiFixtures.accessUsage
        }
        model = MainViewModel(
            context as android.app.Application, SavedStateHandle(), repository, detector, phone = { phone },
        ) { now }
        compose.setContent { MetronTheme { MetronNavHost(model) } }
        waitFor(text(R.string.ring_title))
        compose.onNode(hasText(text(R.string.page_findings)) and isSelectable()).performClick()
        waitFor(row())
    }

    private fun text(id: Int) = context.getString(id)

    private fun row() = text(R.string.tip_action_wifi_scan)

    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) = compose.waitUntil(5_000) { shown(text) }

    private fun open() {
        compose.onNodeWithText(row()).performClick()
        compose.waitForIdle()
    }

    @Test
    fun theSheetOpensThePageAndBackClosesIt() {
        open()
        compose.onNodeWithText(text(R.string.tip_open)).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(AppSettings.ACTION_SCANNING, shadowOf(compose.activity).nextStartedActivity?.action)
        Espresso.pressBack()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.tip_open)).assertDoesNotExist()
        compose.onNodeWithText(row()).assertIsDisplayed()
    }

    @Test
    fun tipsAreNotCountedAtTheBar() {
        val one = context.resources.getQuantityString(R.plurals.findings_open, 1, 1)
        compose.onNodeWithContentDescription(one).assertDoesNotExist()
    }

    @Test
    fun fineAsItIsHidesForGoodAndBothWaysBackBringItBack() {
        open()
        compose.onNodeWithText(text(R.string.tip_fine)).performScrollTo().performClick()
        waitFor(text(R.string.findings_report_again))
        compose.onNodeWithText(text(R.string.tips_title)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.action_undo)).performClick()
        waitFor(text(R.string.tips_title))

        open()
        compose.onNodeWithText(text(R.string.tip_fine)).performScrollTo().performClick()
        waitFor(text(R.string.findings_report_again))
        compose.onNodeWithText(text(R.string.findings_report_again)).performClick()
        waitFor(text(R.string.tips_title))
    }

    @Test
    fun aSwitchedSettingIsFollowedAtOnce() {
        open()
        phone = phone.copy(wifiScanAlways = false)
        model.loadTips()
        waitFor(text(R.string.tip_done_wifi_scan))
        // The sheet goes with its row.
        compose.onNodeWithText(text(R.string.tip_open)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.advice_followed)).assertIsDisplayed()
        compose.onNodeWithText(row()).assertDoesNotExist()
        // No day before the change is known here.
        compose.onNodeWithText(context.getString(R.string.tip_result_too_few, 0, 14)).assertIsDisplayed()
    }
}

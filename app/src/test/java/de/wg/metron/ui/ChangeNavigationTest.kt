// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.data.BatteryReading
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import de.wg.metron.change.SettingChanges
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.DumpFailure
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.data.InventedPhone
import de.wg.metron.data.LiveReader
import de.wg.metron.data.ServiceState
import de.wg.metron.data.SettingControl
import de.wg.metron.data.shell.CommandId
import de.wg.metron.store.AppDayEntity
import de.wg.metron.store.DayEntity
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.SnapshotRepository
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** From the recommendation through the question to "Followed" and back. */
@RunWith(RobolectricTestRunner::class)
class ChangeNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val now = 1_766_400_000_000L
    private val phone = InventedPhone()
    private val app = "org.example.sync"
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
        lastCheckinFile = File(context.cacheDir, "last-checkin-change.txt"),
        clock = { now },
    )

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun shown(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) = compose.waitUntil(5_000) { shown(text) }

    private fun tap(text: String) {
        waitFor(text)
        compose.onNodeWithText(text).assertHeightIsAtLeast(48.dp).performClick()
        compose.waitForIdle()
    }

    private val row = text(R.string.advice_action_data, app)

    /** Far more data in the background this week than before: the recommendation is to block it. */
    @Before
    fun start() {
        installApps(context, app)
        val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        runBlocking {
            for (ago in 1..63) {
                val bytes = if (ago <= 7) 100_000_000L else 10_000_000L
                db.days().keep(
                    DayEntity(today - ago, "USAGE", null, 24 * 60 * 60_000L, 50, null, null, null, null, null, null, null, null, null, null, null),
                    listOf(AppDayEntity(today - ago, app, null, 0, 0, null, null, null, null, null, null, null, 0, 0, bytes)),
                )
            }
            repository.takeSnapshot()
        }
        val access = UiFixtures.accessUsage.copy(shizukuInstalled = true, shizukuRunning = true, shizukuPermitted = true)
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val reader = object : LiveReader {
            override fun services(fromMs: Long, toMs: Long) = emptyMap<String, ServiceState>()
            override fun backgroundRestricted(packageName: String): Boolean? = null
            override fun isVpnApp(packageName: String) = false
        }
        val control = SettingControl("de.wg.metron", reader, { if (it == app) 10123 else null }, shell = phone) {}
        val vm = MainViewModel(
            context as android.app.Application, SavedStateHandle(), repository, detector, reader,
            changes = SettingChanges(repository, control) { now }, clock = { now },
        )
        compose.setContent { MetronTheme { MetronNavHost(vm) } }
        compose.onNode(hasText(text(R.string.page_findings)) and isSelectable()).performClick()
    }

    private fun ask() {
        waitFor(row)
        compose.onNodeWithText(row).performClick()
        compose.waitForIdle()
        tap(text(R.string.change_data_off))
        waitFor(text(R.string.change_do_data))
    }

    /** The same question, asked from the page of the app. */
    private fun askOnAppPage() {
        waitFor(row)
        compose.onNodeWithText(row).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.advice_more)).performScrollTo().performClick()
        waitFor(text(R.string.app_advice_title))
        waitFor(row)
        compose.onNodeWithText(row).performClick()
        compose.waitForIdle()
        tap(text(R.string.change_data_off))
        waitFor(text(R.string.change_do_data))
    }

    @Test
    fun aChangeConfirmedOnTheAppPageStandsThere() {
        askOnAppPage()
        tap(text(R.string.change_do_data))
        waitFor(text(R.string.change_row_data, app))
        assertTrue(phone.blocked)
        compose.onNodeWithText(text(R.string.change_data_off)).assertDoesNotExist()
    }

    @Test
    fun aFailureOnTheAppPageIsSaidAndTheWayStaysOffered() {
        askOnAppPage()
        phone.accepts = false
        tap(text(R.string.change_do_data))
        waitFor(text(R.string.change_problem_not_kept))
        assertFalse(phone.blocked)
        tap(text(R.string.access_close))
        waitFor(text(R.string.advice_done))
        compose.onNodeWithText(text(R.string.change_data_off)).assertExists()
    }

    @Test
    fun cancellingChangesNothing() {
        ask()
        tap(text(R.string.action_cancel))
        assertEquals(emptyList<CommandId>(), phone.writes)
        compose.onNodeWithText(text(R.string.change_data_off)).assertExists()
    }

    @Test
    fun aConfirmedChangeStandsUnderFollowedAndCanBeTakenBack() {
        ask()
        assertEquals(emptyList<CommandId>(), phone.writes)
        tap(text(R.string.change_do_data))
        waitFor(text(R.string.change_row_data, app))
        assertTrue(phone.blocked)
        compose.onNodeWithText(text(R.string.change_data_off)).assertDoesNotExist()

        // On this small screen the message about the change still lies over the button.
        compose.onNodeWithText(text(R.string.change_back)).assertHeightIsAtLeast(48.dp)
            .performSemanticsAction(SemanticsActions.OnClick)
        waitFor(text(R.string.change_back_note))
        compose.onNode(hasText(text(R.string.change_back)) and hasAnyAncestor(isDialog()))
            .performClick()
        waitFor(row)
        compose.onNodeWithText(text(R.string.change_row_data, app)).assertDoesNotExist()
        assertFalse(phone.blocked)
    }

    @Test
    fun whatAndroidDoesNotTakeIsSaidAndTheSettingsPageStaysOffered() {
        ask()
        phone.accepts = false
        tap(text(R.string.change_do_data))
        waitFor(text(R.string.change_problem_not_kept))
        // Robolectric has no data page, so the app info stands in.
        val hint = text(R.string.fix_hint_via_data, text(R.string.fix_label_data))
        // The sheet behind has the same sentence; the message's neighbour is meant.
        compose.onNode(hasText(hint) and hasAnySibling(hasText(text(R.string.change_problem_not_kept)))).assertExists()
        tap(text(R.string.access_close))
        waitFor(text(R.string.advice_done))
        compose.onNodeWithText(text(R.string.change_data_off)).assertExists()
    }

    @Test
    fun theOpenSheetOffersTheChangeAgainAfterAFailure() {
        ask()
        phone.shizuku = false
        tap(text(R.string.change_do_data))
        waitFor(text(R.string.change_problem_shizuku))
        tap(text(R.string.access_close))
        waitFor(text(R.string.advice_done))

        phone.shizuku = true
        tap(text(R.string.change_data_off))
        tap(text(R.string.change_do_data))
        waitFor(text(R.string.change_row_data, app))
        assertTrue(phone.blocked)
    }
}

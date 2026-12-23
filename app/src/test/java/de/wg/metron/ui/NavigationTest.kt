// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.Manifest
import android.app.Application
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
import de.wg.metron.data.SelfGrant
import de.wg.metron.data.shell.ShizukuBridge
import de.wg.metron.setup.Brand
import de.wg.metron.setup.SetupMemory
import de.wg.metron.setup.SetupNotice
import de.wg.metron.setup.SetupShizuku
import de.wg.metron.setup.SetupViewModel
import de.wg.metron.setup.Switches
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.SnapshotRepository
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * The locked row opens the setup: Back leads one level up and the X out of it, Copy puts the four grants on the
 * clipboard, and a reached goal shows the closing screen.
 */
@RunWith(RobolectricTestRunner::class)
class NavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    // Never closed: the view model may still read when a test ends, and the exception would fail the next test.
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val now = 1_766_400_000_000L
    private var access: AccessState = UiFixtures.accessBasic

    @Volatile
    private var switches = Switches(options = false, usb = false, wifi = false)

    private val detector = object : AccessDetector(context) {
        override fun current() = access
    }

    /** A change here makes the setup read the phone again, as Shizuku starting or stopping does. */
    private val running = MutableStateFlow(false)

    private val shizuku = object : SetupShizuku {
        override val running = this@NavigationTest.running
        override fun request() = emptyFlow<Boolean>()
        override fun deniedForGood() = false
    }

    private var notices = 0
    private var cancelled = 0
    private val notice = object : SetupNotice {
        override fun show() {
            notices++
        }

        override fun cancel() {
            cancelled++
        }
    }

    private val setup = viewModelFactory {
        initializer {
            val grant = SelfGrant({ false }, true) { _, _ -> ShizukuBridge.RunResult.Success("") }
            SetupViewModel(detector, shizuku, { switches }, SetupMemory(context), grant, notice, true, Brand.OTHER, 36,
                createSavedStateHandle())
        }
    }

    /** Refuses every permission at once and notes what was asked for. */
    private val asked = mutableListOf<Any?>()
    private val permissions = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                asked += input
                dispatchResult(requestCode, false)
            }
        }
    }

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
        val vm = MainViewModel(context as Application, SavedStateHandle(), repository, detector) { now }
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides permissions) {
                MetronTheme { MetronNavHost(vm, setupFactory = setup) }
            }
        }
    }

    private fun text(id: Int) = context.getString(id)

    private fun count(value: String) = compose.onAllNodes(hasText(value)).fetchSemanticsNodes().size

    /** The setup reads the phone off the main thread. */
    private fun waitFor(value: String) = compose.waitUntil(5_000) { count(value) > 0 }

    private fun tap(id: Int) {
        waitFor(text(id))
        compose.onNodeWithText(text(id)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun openSetup() {
        compose.onNodeWithText(text(R.string.locked_usage_text)).performClick()
        waitFor(text(R.string.setup_heading))
    }

    private fun back() {
        Espresso.pressBack()
        compose.waitForIdle()
    }

    private fun close() {
        compose.onNodeWithContentDescription(text(R.string.setup_close)).performClick()
        compose.waitForIdle()
    }

    private fun readAgain() {
        compose.runOnUiThread { running.value = !running.value }
    }

    private fun step(number: Int) = context.getString(R.string.setup_step_of, number)

    @Test
    fun lockedRowOpensSetupAndBackCloses() {
        openSetup()
        back()
        assertEquals(0, count(text(R.string.setup_heading)))
        compose.onNodeWithText(text(R.string.locked_usage_text)).assertIsDisplayed()
    }

    @Test
    fun backLeadsFromTheStepsToTheSetupAndTheXToWhereItWasOpened() {
        compose.onNodeWithContentDescription(text(R.string.settings_title)).performClick()
        compose.waitForIdle()
        compose.onNode(hasText(text(R.string.access_title)) and hasClickAction()).performClick()
        tap(R.string.setup_do_see)
        waitFor(step(1))
        back()
        waitFor(text(R.string.setup_heading))
        tap(R.string.setup_do_see)
        waitFor(step(1))
        close()
        assertEquals(0, count(text(R.string.setup_heading)))
        compose.onNode(hasText(text(R.string.access_title)) and hasClickAction()).assertIsDisplayed()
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
        openSetup()
        tap(R.string.setup_computer)
        tap(R.string.access_copy)
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertEquals(AdbCommands.joinToString("\n"), clip)
        assertEquals(4, clip.lines().size)
        waitFor(text(R.string.access_copied))
    }

    @Test
    fun aReachedGoalShowsTheClosingScreen() {
        openSetup()
        tap(R.string.setup_do_see)
        waitFor(step(1))
        access = SetupPhones.granted
        readAgain()
        waitFor(text(R.string.setup_done_heading_see))
        back()
        waitFor(text(R.string.setup_heading))
    }

    @Test
    fun theCommandsTakingEffectEndTheWayWithAComputer() {
        openSetup()
        tap(R.string.setup_computer)
        waitFor(text(R.string.setup_computer_show))
        access = SetupPhones.granted
        readAgain()
        waitFor(text(R.string.setup_done_heading_see))
        tap(R.string.setup_done_see)
        assertEquals(0, count(text(R.string.setup_done_heading_see)))
        assertEquals(0, count(text(R.string.setup_heading)))
    }

    @Test
    fun theStepsForAComputerReturnOnceTheSwitchesAreOn() {
        openSetup()
        tap(R.string.setup_computer)
        tap(R.string.setup_computer_show)
        waitFor(step(2))
        switches = SetupPhones.off.copy(options = true)
        readAgain()
        waitFor(step(3))
        switches = SetupPhones.usbOnly
        readAgain()
        waitFor(text(R.string.setup_computer_title))
        compose.waitUntil(5_000) { count(step(3)) == 0 }
        compose.onNodeWithText(text(R.string.setup_open_options)).assertExists()
        back()
        waitFor(text(R.string.setup_heading))
    }

    @Test
    fun theNotificationIsAskedForOnceAndShizukuOpensAnyway() {
        val shizukuApp = ComponentName(AccessDetector.SHIZUKU_PACKAGE, "moe.shizuku.manager.MainActivity")
        val packages = shadowOf(context.packageManager)
        packages.addActivityIfNotPresent(shizukuApp)
        packages.addIntentFilterForActivity(shizukuApp,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        access = SetupPhones.installed
        switches = SetupPhones.on
        openSetup()
        tap(R.string.setup_do_see)
        waitFor(step(4))
        val app = shadowOf(context as Application)
        for (tap in 1..2) {
            tap(R.string.setup_open_shizuku)
            assertEquals(listOf<Any?>(Manifest.permission.POST_NOTIFICATIONS), asked)
            assertEquals(tap, notices)
            assertEquals(AccessDetector.SHIZUKU_PACKAGE, app.nextStartedActivity.component?.packageName)
        }
        val before = cancelled
        close()
        assertTrue(cancelled > before)
    }
}

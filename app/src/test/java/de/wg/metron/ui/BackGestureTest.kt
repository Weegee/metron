// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.width
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.AppUsage
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DumpFailure
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.SnapshotRepository
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** While the back gesture runs, the detail slides to the side at full size; it must not shrink. */
@RunWith(RobolectricTestRunner::class)
class BackGestureTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    // Never closed: the view model may still read when a test ends, and the exception would fail the next test.
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private var now = 1_766_400_000_000L

    private val repository = SnapshotRepository(
        db = db,
        readBattery = { BatteryReading(now, 64, 3_000_000, -200_000, -180_000, 300, 3900, false, 3, 2, 582, false) },
        readAccess = { UiFixtures.accessUsage },
        readUsage = { _, _ -> listOf(AppUsage("org.example.reader", 600_000, 0)) },
        readTraffic = { _, _ -> null },
        dumpsys = object : DumpsysRunner {
            override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "test")
            override suspend fun batterystatsUsage() = batterystatsCheckin()
        },
        packagesForUid = { emptyList() },
        lastCheckinFile = File(context.cacheDir, "last-checkin-back.txt"),
        clock = { now },
    )

    @Test
    fun theDetailSlidesAndKeepsItsSize() {
        runBlocking {
            repository.takeSnapshot()
            now += 30 * 60_000L
            repository.takeSnapshot()
        }
        val detector = object : AccessDetector(context) {
            override fun current() = UiFixtures.accessUsage
        }
        val vm = MainViewModel(context, SavedStateHandle(), repository, detector) { now }
        compose.setContent { MetronTheme { MetronNavHost(vm) } }
        // The values are read beside the main thread, which the rule does not wait for.
        waitFor(hasScrollAction())
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("org.example.reader (removed)"))
        compose.onNodeWithText("org.example.reader (removed)").performClick()
        val back = context.getString(R.string.action_back)
        waitFor(hasContentDescription(back))
        compose.waitForIdle()
        val before = compose.onNodeWithContentDescription(back).getUnclippedBoundsInRoot()

        val dispatcher = compose.activity.onBackPressedDispatcher
        compose.runOnUiThread { dispatcher.dispatchOnBackStarted(BackEventCompat(0f, 100f, 0f, BackEventCompat.EDGE_LEFT)) }
        compose.runOnUiThread { dispatcher.dispatchOnBackProgressed(BackEventCompat(100f, 100f, 0.5f, BackEventCompat.EDGE_LEFT)) }
        compose.waitForIdle()
        val during = compose.onNodeWithContentDescription(back).getUnclippedBoundsInRoot()

        assertEquals("the screen shrank", before.width.value, during.width.value, 0.5f)
        assertTrue("the screen did not move towards the end: $before $during", during.left > before.left)
        assertEquals("the screen moved up or down", before.top.value, during.top.value, 0.5f)
    }

    private fun waitFor(what: SemanticsMatcher) =
        compose.waitUntil(5_000) { compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty() }
}

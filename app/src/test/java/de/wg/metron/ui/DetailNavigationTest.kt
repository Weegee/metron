// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import de.wg.metron.R
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.AppUsage
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DumpFailure
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.export.ExportFormat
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

/** A tap on an app opens its detail and Back returns to the same place; a tap on Report writes Markdown. */
@RunWith(RobolectricTestRunner::class)
class DetailNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    // Never closed: the view model may still read when a test ends, and the exception would fail the next test.
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private var now = 1_766_400_000_000L
    private val written = ArrayList<ExportFormat>()

    private val exporter = object : Exporter {
        override fun rawAvailable() = false
        override fun write(format: ExportFormat): Uri = Uri.parse("content://test/report").also { written += format }
        override fun share(uri: Uri, format: ExportFormat) = Unit
    }

    private val repository = SnapshotRepository(
        db = db,
        readBattery = { BatteryReading(now, 64, 3_000_000, -200_000, -180_000, 300, 3900, false, 3, 2, 582, false) },
        readAccess = { UiFixtures.accessUsage },
        readUsage = { _, _ -> (1..25).map { AppUsage("org.example.app%02d".format(it), (30 - it) * 60_000L, 0) } },
        readTraffic = { _, _ -> null },
        dumpsys = object : DumpsysRunner {
            override suspend fun batterystatsCheckin() = DumpResult.Failure(DumpFailure.NO_ACCESS, "test")
            override suspend fun batterystatsUsage() = batterystatsCheckin()
        },
        packagesForUid = { emptyList() },
        lastCheckinFile = File(context.cacheDir, "last-checkin-detail.txt"),
        clock = { now },
    )

    @Before
    fun start() {
        runBlocking {
            repository.takeSnapshot()
            now += 30 * 60_000L
            repository.takeSnapshot()
        }
        val detector = object : AccessDetector(context) {
            override fun current() = UiFixtures.accessUsage
        }
        val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector) { now }
        compose.setContent { MetronTheme { MetronNavHost(vm, exporter) } }
        // The values are read beside the main thread, which the rule does not wait for.
        compose.waitUntil(5_000) { compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun appOpensDetailAndBackKeepsThePlace() {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("org.example.app20 (removed)"))
        compose.onNodeWithText("org.example.app20 (removed)").performClick()
        val back = hasContentDescription(context.getString(R.string.action_back))
        compose.waitUntil(5_000) { compose.onAllNodes(back).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(back).assertIsDisplayed()
        Espresso.pressBack()
        compose.waitForIdle()
        compose.onNodeWithText("org.example.app20 (removed)").assertIsDisplayed()
    }

    @Test
    fun reportWritesMarkdown() {
        compose.onNodeWithText(context.getString(R.string.page_history)).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.action_export)).performClick()
        compose.onNodeWithText(context.getString(R.string.export_sheet_markdown)).performClick()
        compose.waitForIdle()
        assertEquals(listOf(ExportFormat.MARKDOWN), written)
    }
}

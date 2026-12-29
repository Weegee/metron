// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import de.wg.metron.data.DeepSource
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.export.ExportFormat
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.SnapshotRepository
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** From a piece of the phone to an app that used it, on to what the app is made of, and back step by step. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp")
class SystemNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()
    // Never closed: the view model may still read when a test ends, and the exception would fail the next test.
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()

    private fun dump(name: String) = File("../core/src/test/resources/$name").readText()

    /** Calls are billed to nobody, the processor to apps and Android alone. */
    private val usage = dump("usage/window.txt").replace("        idle: 10.0 apps: 0\n", "        idle: 10.0 apps: 0\n        phone: 9.0 apps: 0\n")
    private val checkin = dump("checkin/usage-window.txt")
    /** When the statistics of the dump began, and how long they have run. */
    private val now = 1_766_300_000_000L + 72_000_000L

    private val repository = SnapshotRepository(
        db = db,
        readBattery = { BatteryReading(now, 64, 3_000_000, -200_000, -180_000, 300, 3900, false, 3, 2, 582, false) },
        readAccess = { UiFixtures.accessDeep },
        readUsage = { _, _ -> emptyList() },
        readTraffic = { _, _ -> null },
        dumpsys = object : DumpsysRunner {
            override suspend fun batterystatsCheckin() = DumpResult.Success(checkin, DeepSource.ADB_GRANT, 0)
            override suspend fun batterystatsUsage() = DumpResult.Success(usage, DeepSource.ADB_GRANT, 0)
        },
        packagesForUid = { emptyList() },
        lastCheckinFile = File(context.cacheDir, "last-checkin-system.txt"),
        clock = { now },
    )

    @Before
    fun start() {
        runBlocking { repository.takeSnapshot() }
        val detector = object : AccessDetector(context) {
            override fun current() = UiFixtures.accessDeep
        }
        val exporter = object : Exporter {
            override fun rawAvailable() = false
            override fun write(format: ExportFormat): Uri = Uri.EMPTY
            override fun share(uri: Uri, format: ExportFormat) = Unit
        }
        val vm = MainViewModel(context as android.app.Application, SavedStateHandle(), repository, detector) { now }
        compose.setContent { MetronTheme { MetronNavHost(vm, exporter) } }
        waitFor(context.getString(R.string.component_phone))
    }

    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    /** The row of a part; an app names the same part as its main cause. */
    private fun tap(id: Int) =
        compose.onNode(hasText(context.getString(id)) and hasClickAction() and !hasText("org.example", substring = true)).performClick()

    @Test
    fun fromAPartToAnAppAndBack() {
        tap(R.string.export_part_cell)
        val users = context.getString(R.string.hardware_users, context.getString(R.string.export_part_cell))
        waitFor(users)
        compose.onNode(hasText("70\u00A0mAh", substring = true) and hasClickAction()).performClick()
        waitFor(context.getString(R.string.detail_components))
        // The processor has no share of its own here, and yet a page: who used it.
        tap(R.string.component_cpu)
        waitFor(context.getString(R.string.hardware_no_share, context.getString(R.string.component_cpu)))
        Espresso.pressBack()
        waitFor(context.getString(R.string.detail_components))
        Espresso.pressBack()
        waitFor(users)
    }

    @Test
    fun aPartWithoutAnAppOpensWithItsShare() {
        tap(R.string.component_phone)
        waitFor(context.getString(R.string.hardware_share_note))
        compose.onNodeWithText("9.0\u00A0mAh", substring = true).assertExists()
    }

    @Test
    fun theExplanationLinksTheTips() {
        tap(R.string.export_part_cell)
        waitFor(context.getString(R.string.about_cell))
        compose.onNodeWithText(context.getString(R.string.about_more)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.about_tips)).performScrollTo().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(context.getString(R.string.about_cell)).fetchSemanticsNodes().isEmpty()
        }
        waitFor(context.getString(R.string.page_findings))
    }
}

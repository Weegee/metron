// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SystemPlace
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A page is about its own part: one share of the whole, and below it nothing that is a share of the whole too. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp")
class SystemDetailContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val apps = ArrayList<String>()
    private val places = ArrayList<SystemPlace>()

    private fun show(detail: SystemDetailUi) = compose.setContent {
        MetronTheme { SystemDetailScreen(detail, {}, {}, { apps += it }, { places += it }) }
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun percentages() = compose.onAllNodesWithText("%", substring = true, useUnmergedTree = true)

    @Test
    fun aPieceOfThePhoneNamesWhoUsedItWithoutASecondShare() {
        show(UiFixtures.systemCell)
        compose.onNodeWithText(text(R.string.fact_share)).assertExists()
        // The share, and the part of the time the radio was busy.
        percentages().assertCountEquals(2)
        compose.onNodeWithText("Tidal", substring = true).performClick()
        assertEquals(listOf("org.example.music"), apps)
        for (id in listOf(R.string.system_kernel_wakelocks, R.string.system_wakeup_reasons)) {
            compose.onNodeWithText(text(id)).assertDoesNotExist()
        }
        compose.onNodeWithText(text(R.string.export_part_screen)).assertDoesNotExist()
    }

    @Test
    fun theRestingPhoneIsNotCalledActive() {
        show(UiFixtures.systemIdle)
        compose.onNodeWithText(text(R.string.fact_idle), substring = true).assertExists()
        compose.onNodeWithText(text(R.string.fact_active), substring = true).assertDoesNotExist()
    }

    @Test
    fun theScreenNamesTheAppsByTheirTime() {
        show(UiFixtures.systemScreen)
        compose.onNodeWithText(text(R.string.hardware_users_screen_note)).assertExists()
        compose.onNodeWithText("48\u00A0min", substring = true).assertExists()
        // Its own components are shares of the screen: 120 of 150 mAh.
        compose.onNodeWithText("80\u00A0% of it", substring = true).assertExists()
    }

    @Test
    fun androidShowsSharesOfItselfAndWhatWokeThePhone() {
        show(UiFixtures.systemAndroid)
        // 70 of 120 mAh.
        compose.onNodeWithText("58\u00A0% of it", substring = true).assertExists()
        compose.onNodeWithText(text(R.string.system_components_note, text(R.string.export_part_android_system))).assertExists()
        compose.onNodeWithText(text(R.string.system_kernel_wakelocks)).assertExists()
        compose.onNode(hasText(text(R.string.component_wifi)) and hasText("17\u00A0% of it", substring = true)).performScrollTo().performClick()
        assertEquals(listOf(SystemPlace(SystemPart.WIFI)), places)
    }

    /** A page shows a charge and the components it is made of: invented figures have to add up as real ones do. */
    @Test
    fun theComponentsOfTheInventedPhoneAddUp() {
        for (part in UiFixtures.deepOthers.system.filter { it.components.isNotEmpty() }) {
            assertEquals(part.part.name, part.powerMah!!, part.components.values.sum(), 1e-6)
        }
        for (app in UiFixtures.deep.apps.map { it.report }.filter { it.components.isNotEmpty() }) {
            assertEquals(app.key, app.powerMah!!, app.components.values.sum(), 1e-6)
        }
    }

    @Test
    fun aPartBilledToAppsAloneSaysWhyItHasNoShare() {
        show(UiFixtures.systemAudio)
        compose.onNodeWithText(text(R.string.hardware_no_share, text(R.string.component_audio))).assertExists()
        compose.onNodeWithText(text(R.string.fact_share)).assertDoesNotExist()
        compose.onNodeWithText("Tidal", substring = true).assertExists()
    }

    @Test
    fun aComponentOfAnAppLeadsToItsPart() {
        compose.setContent { MetronTheme { AppDetailScreen(UiFixtures.appNothing, {}, {}, {}, onOpenSystem = { places += it }) } }
        compose.onNodeWithText("31\u00A0% of the app", substring = true).performScrollTo().performClick()
        assertEquals(listOf(SystemPlace(SystemPart.BLUETOOTH)), places)
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.core.tips.NowHint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp")
class PartExplainedTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    /** Every component that [Format.component] has a name for. */
    private val components = listOf("screen", "display", "ambient_display", "cpu", "gpu", "tpu", "mobile_radio", "modem",
        "wifi", "bluetooth", "gnss", "wakelock", "audio", "video", "camera", "flashlight", "sensors", "memory",
        "system_services", "phone", "idle")

    @Test
    fun everyPartHasAnExplanationOfItsOwn() {
        for (part in SystemPart.entries - SystemPart.UNATTRIBUTED) {
            assertNotEquals("$part", R.string.about_unknown_part, partText(SystemPlace(part))!!.about)
        }
        for (name in components) {
            assertNotEquals(name, R.string.about_unknown_part, partText(SystemPlace(SystemPart.OTHER, name))!!.about)
        }
        assertNull(partText(SystemPlace(SystemPart.UNATTRIBUTED)))
        assertEquals(R.string.about_unknown_part, partText(SystemPlace(SystemPart.OTHER, "vendor_thing"))!!.about)
    }

    @Test
    fun servicesOfAndroidAreNamedAndTheRestSaysWhatIsNotKnown() {
        assertEquals(R.string.about_system_ui, serviceText(listOf("com.android.systemui")).about)
        assertEquals(R.string.about_play_services,
            serviceText(listOf("com.google.android.gsf", "com.google.android.gms")).about)
        assertEquals(R.string.about_android_service, serviceText(listOf("org.example.service")).about)
    }

    @Test
    fun googlePlayServicesAreExplainedAlsoAsAnOrdinaryApp() {
        val play = listOf("com.google.android.gms")
        assertEquals(play, explainedPackages(play) { false })
        assertEquals(listOf("org.example.service"), explainedPackages(listOf("org.example.service")) { true })
        assertEquals(emptyList<String>(), explainedPackages(listOf("org.example.app")) { false })
        assertEquals(emptyList<String>(), explainedPackages(emptyList()) { true })
    }

    @Test
    fun theRestIsShownAfterATap() {
        var tips = 0
        compose.setContent { MetronTheme { Explained(partText(SystemPlace(SystemPart.SCREEN))!!) { tips++ } } }
        compose.onNodeWithText(text(R.string.about_screen)).assertExists()
        compose.onNodeWithText(text(R.string.helps_screen)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.about_more)).performClick()
        compose.onNodeWithText(text(R.string.helps_screen)).assertExists()
        compose.onNodeWithText(text(R.string.about_tips)).performClick()
        assertEquals(1, tips)
        compose.onNodeWithText(text(R.string.about_less)).performClick()
        compose.onNodeWithText(text(R.string.helps_screen)).assertDoesNotExist()
    }

    @Test
    fun aPageShowsTheHintWithItsValueAboveTheExplanation() {
        compose.setContent {
            MetronTheme { SystemDetailScreen(UiFixtures.systemCell, {}, {}, hints = listOf(NowHint.WeakSignal(1))) }
        }
        compose.onNodeWithText(text(R.string.now_signal_title), substring = true).assertExists()
        compose.onNodeWithText(text(R.string.now_signal_value, 1), substring = true).assertExists()
        compose.onNodeWithText(text(R.string.about_cell)).performScrollTo().assertExists()
    }

    @Test
    fun theAppPageOfAServiceOfAndroidSaysWhatItIs() {
        val detail = UiFixtures.appDeep.copy(androidPackages = listOf("com.android.systemui"))
        compose.setContent { MetronTheme { AppDetailScreen(detail, {}, {}, {}) } }
        compose.onNodeWithText(text(R.string.about_system_ui)).assertExists()
        compose.onNodeWithText(text(R.string.about_nothing_more)).assertExists()
    }

    @Test
    fun theAppPageOfAnOrdinaryAppHasNoSuchText() {
        compose.setContent { MetronTheme { AppDetailScreen(UiFixtures.appDeep, {}, {}, {}) } }
        compose.onNodeWithText(text(R.string.about_android_service)).assertDoesNotExist()
    }
}

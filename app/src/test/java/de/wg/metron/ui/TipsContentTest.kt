// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import de.wg.metron.core.tips.Saving
import de.wg.metron.core.tips.Tip
import de.wg.metron.core.tips.TipKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What the tips say on the page and in their sheet, in German, for every kind and every result. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h3000dp")
class TipsContentTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun show(content: @Composable () -> Unit) = compose.setContent { MetronTheme(content = content) }

    /** The texts keep numbers and units together with no-break spaces; a test reads them with plain ones. */
    private fun shows(text: String, times: Int = 1) = compose.onAllNodes(
        SemanticsMatcher("shows $text") { node ->
            node.config.getOrElseNullable(SemanticsProperties.Text) { null }
                .orEmpty().any { it.text.replace('\u00a0', ' ').contains(text) }
        },
    ).assertCountEquals(times)

    @Test
    fun theSectionSaysWhatEachTipIsAboutWithoutASum() {
        show { Findings(UiFixtures.tips) }
        shows("Für dein Handy")
        shows("Prozent vom Akku, jede Schätzung für sich.")
        shows("Always-on-Dis\u00adplay ausschalten")
        shows("Geschätzt 5 bis 9 % am Tag")
        shows("Geschätzt 2 bis 5 % am Tag")
        // A low end that rounds to nothing gives only the upper one.
        shows("Geschätzt bis zu 1,5 % am Tag")
        shows("Jetzt: bis 120 Hz")
        shows("Jetzt: nach 10 Minuten")
        shows("Ersparnis nicht belegt", UiFixtures.advice.advice.size + 1)
        shows("hat geholfen", 0)
    }

    @Test
    fun withoutTipsThereIsNoSection() {
        show { Findings(UiFixtures.advice.copy(tips = TipsUi(UiFixtures.untidyPhone))) }
        shows("Für dein Handy", 0)
        shows("Prozent vom Akku", 0)
    }

    @Test
    fun followedTipsStandWithWhatTheDaysShow() {
        show { Findings(UiFixtures.tipResults) }
        shows("Befolgt")
        shows("Wird gemessen: 3 von 7 Tagen")
        shows("Verbraucht mehr als vorher: 1 bis 3 % am Tag")
        shows("Automatische Helligkeit eingeschaltet")
        shows("Verbraucht weniger als vorher: bis zu 3 % am Tag")
        shows("Nicht eindeutig. Wenn es spart, dann höchstens 3 % am Tag")
        shows("Nicht messbar")
        shows("Zur selben Zeit geändert: Always-on-Display, Bluetooth-Suche")
        shows("Von vorher gibt es nur 4 der 14 nötigen Tage")
        // Measured is only what is a result: more and less here.
        shows("Auf deinem Handy gemessen", 2)
        shows("Es kann auch andere Gründe haben.", 2)
    }

    @Test
    fun aResultBeforeFourWeeksIsProvisional() {
        show { Findings(UiFixtures.tips) }
        shows("Vorläufig, Tag 9 von 28: Verbraucht weniger als vorher: 2 bis 4 % am Tag")
        shows("Kein Unterschied messbar")
        shows("Auf deinem Handy gemessen", 2)
    }

    @Test
    fun aScreenReaderReadsAFollowedRowAsOne() {
        show { Findings(UiFixtures.tips) }
        compose.onNode(hasText("Helligkeit gesenkt") and hasText("Auf deinem Handy gemessen")).assertExists()
    }

    @Test
    fun aProvenSheetNamesWhoMeasuredAndOpensTheSource() {
        show { TipSheetOf(1, TipActions(openSource = { openPage(compose.activity, it) })) }
        shows("Geschätzt 2 bis 5 % vom Akku am Tag")
        shows("Galaxy S23 Ultra, 2026")
        shows("Galaxy S20 Ultra, 2020")
        shows("Nachteil")
        shows("erstes Ergebnis ab 7 Tagen, fertig nach 28")
        shows("Auf der Einstellungsseite „Smooth Display“ ausschalten.")
        compose.onNode(hasText("arxiv.org/html/2604.25587v1") and hasClickAction()).assertHeightIsAtLeast(48.dp)
            .performClick()
        val started = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertEquals("https://arxiv.org/html/2604.25587v1", started.dataString)
    }

    @Test
    fun theSheetOfTheTimeoutSaysThatItCannotBeMeasured() {
        show { TipSheetOf(3) }
        shows("Ersparnis nicht belegt")
        shows("kann Metron nicht messen")
        shows("erstes Ergebnis", 0)
        shows("Geschätzt", 0)
        compose.onNodeWithText(context.getString(R.string.tip_open)).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText(context.getString(R.string.tip_fine)).performScrollTo().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun everyKindHasItsRowAndItsSheetTexts() {
        val offered = TipKind.entries.map { Tip(it, Saving(1.0, 3.0).takeIf { _ -> it.evidence.source != null }) }
        show { Findings(UiFixtures.noFindings.copy(tips = TipsUi(UiFixtures.untidyPhone, offered))) }
        for (kind in TipKind.entries) {
            // The source of a proven tip names at least one link, one for each sentence of the sheet.
            assertEquals(kind.name, kind.evidence.source != null, tipLinks(kind).isNotEmpty())
        }
        shows("Helligkeit senken")
        shows("Jetzt: von Hand, sehr hell")
        shows("Jetzt: hell")
        shows("Jetzt: an", 3)
        shows("Bildschirm nach 2 Minuten ausschalten")
        shows("WLAN-Suche ausschalten")
        shows("Bluetooth-Suche ausschalten")
        shows("Dunkles Design einschalten")
    }

    @Test
    fun eachKindOpensItsPageOrTheGeneralOne() {
        fun opened(kind: TipKind): String? {
            AppSettings.openTip(compose.activity, kind)
            return shadowOf(compose.activity).nextStartedActivity?.action
        }
        assertEquals(AppSettings.ACTION_LOCK_SCREEN, opened(TipKind.ALWAYS_ON_DISPLAY))
        assertEquals(Settings.ACTION_DISPLAY_SETTINGS, opened(TipKind.REFRESH_RATE))
        assertEquals(Settings.ACTION_DISPLAY_SETTINGS, opened(TipKind.BRIGHTNESS))
        assertEquals(AppSettings.ACTION_DARK_THEME, opened(TipKind.DARK_THEME))
        assertEquals(AppSettings.ACTION_SCREEN_TIMEOUT, opened(TipKind.SCREEN_TIMEOUT))
        assertEquals(AppSettings.ACTION_SCANNING, opened(TipKind.WIFI_SCAN))
        assertEquals(AppSettings.ACTION_SCANNING, opened(TipKind.BLUETOOTH_SCAN))
    }
}

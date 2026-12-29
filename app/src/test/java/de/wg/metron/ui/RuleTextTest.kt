// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import de.wg.metron.core.advice.Advice
import de.wg.metron.core.advice.Metric
import de.wg.metron.core.advice.Rule as AdviceRule
import de.wg.metron.core.advice.Span
import de.wg.metron.core.analysis.FindingKind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val HOUR = 60.0 * 60 * 1000

/** What the sheets of the rules of 0.4 say, in German and English. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w411dp-h2000dp")
class RuleTextTest {
    @get:Rule
    val compose = createComposeRule()

    private fun long(rule: AdviceRule, metric: Metric, value: Double, rate: Double) =
        Advice(Span.LONG, rule, "org.example.app", metric, value, null, rate, null, metric, basis = 28)

    private val unused = long(AdviceRule.UNUSED, Metric.POWER_SHARE, 0.03, 0.03)

    private val often = long(AdviceRule.OFTEN_OVER, Metric.CPU, 40 * HOUR, 0.1 * HOUR)
        .copy(finding = FindingKind.BACKGROUND_CPU, basis = 14, overDays = 9)

    private fun show(advice: Advice) = compose.setContent {
        MetronTheme { AdviceSheetOf(AdviceUi(advice, "App", "org.example.app", false, null)) }
    }

    private fun count(text: String, expected: Int = 1) =
        compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).assertCountEquals(expected)

    @Test
    fun anUnusedAppNamesTheCaveatAndWhatIsLost() {
        show(unused)
        count("App deinstallieren, falls du sie nicht brauchst")
        count("App war 4 Wochen nicht auf dem Bildschirm, hat aber trotzdem gearbeitet")
        count("Anteil am Akkuverbrauch: 3,0\u00A0% in 4 Wochen")
        count("Vielleicht dient sie einem Widget, einer Uhr, einem Auto oder einer anderen App.")
        count("Beim Deinstallieren gehen die Daten der App auf diesem Handy verloren.")
        count("auf „Deinstallieren“ tippen")
        count("Erledigt, nachmessen")
        count("Normalwert", 0)
        count("Beenden erzwingen", 0)
    }

    @Test
    fun whereNothingCanBeMeasuredItIsHidden() {
        show(unused.copy(rate = 0.0))
        count("Erledigt, 4 Wochen ausblenden")
        count("nachmessen", 0)
        count("4 Wochen ausblenden")
        count("WLAN-Telefonie", 0)
    }

    @Test
    fun aLimitCrossedOftenNamesTheDaysAndTheLimit() {
        show(often)
        count("App beenden")
        count("App war an 9 von 14 Tagen auffällig")
        count("Auffällig: Prozessor aktiv")
        count("Auffällig ab: Der Prozessor arbeitet 30\u00A0min und 10\u00A0% des Tages")
        count("Beenden erzwingen“ kommen")
        count("Normalwert", 0)
    }

    @Test
    fun anExemptAppSaysWhatTheExemptionAllowsAndWhatComesLater() {
        show(long(AdviceRule.UNRESTRICTED, Metric.POWER_SHARE, 0.02, 0.02))
        count("Akkunutzung von App auf „Optimiert“ stellen")
        count("Android bremst App nicht")
        count("was Android anderen Apps verwehrt")
        count("Nachrichten oder Abgleiche vielleicht später")
        count("auf den Namen „Hintergrundnutzung zulassen“ tippen und „Optimiert“ wählen")
        count("Beenden erzwingen", 0)
    }

    @Test
    @Config(qualifiers = "en-w411dp-h2000dp")
    fun aJumpInTheBackgroundNamesWhatItIs() {
        show(Advice(Span.WEEK, AdviceRule.MORE_BACKGROUND, "org.example.app", Metric.WAKEUPS, 1200.0, 400.0, 12.0, 4.0,
            Metric.WAKEUPS, basis = 3))
        count("Restrict battery use of App")
        count("App works 3 times as much as usual")
        count("Your screen time does not explain it.", 0)
    }
}

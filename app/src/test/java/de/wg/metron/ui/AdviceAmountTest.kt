// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import de.wg.metron.core.advice.Advice
import de.wg.metron.core.advice.FollowResult
import de.wg.metron.core.advice.Metric
import de.wg.metron.core.advice.Rule as AdviceRule
import de.wg.metron.core.advice.Span
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A counter in a recommendation names its unit: a total over the period is shown as a rate. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h800dp")
class AdviceAmountTest {
    @get:Rule
    val compose = createComposeRule()

    /** 420 wake-ups at 17.5 an hour, so over 24 hours. */
    private val wakeups = Advice(
        Span.TODAY, AdviceRule.FINDING, "org.example.pods", Metric.WAKEUPS, 420.0, 40.0, 17.5, 40.0 / 24, Metric.WAKEUPS,
        causeValue = 420.0, causeNormal = 40.0,
    )

    private fun count(text: String, expected: Int) =
        compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).assertCountEquals(expected)

    @Test
    fun theSheetShowsACounterPerHour() {
        compose.setContent { AdviceSheetOf(AdviceUi(wakeups, "LibrePods", "org.example.pods", false, null)) }
        // Each in its bar and in the reason below.
        count("18 per hour", 2)
        count("1.7 per hour", 2)
        count("420", 0)
    }

    @Test
    fun theRowShowsACounterPerHourAndADurationAsItIs() {
        val cpu = Advice(
            Span.TODAY, AdviceRule.MORE_POWER, "org.example.pods", Metric.CPU, 8_520_000.0, 1_260_000.0, 355_000.0, 52_500.0,
            Metric.CPU,
        )
        compose.setContent {
            val format = Format(LocalContext.current)
            Column {
                Text(adviceValues(wakeups.copy(rule = AdviceRule.MORE_POWER), format))
                Text(adviceValues(cpu, format))
            }
        }
        count("18 per hour, normally 1.7 per hour", 1)
        count("2\u00A0h\u00A022\u00A0min, normally 21\u00A0min", 1)
        count("420", 0)
    }

    @Test
    fun whatWasFollowedCountsTimesPerDay() {
        val followed = FollowedUi(
            1, Metric.WAKEUPS, AdviceRule.FINDING, null, "org.example.pods", "LibrePods", "org.example.pods",
            LocalDate.of(2026, 12, 12), FollowResult.Less(17.5, 1.5, 28),
        )
        compose.setContent { Text(followedText(followed, Format(LocalContext.current))) }
        count("420× before, 36× since", 1)
        count("Provisional", 0)
    }
}

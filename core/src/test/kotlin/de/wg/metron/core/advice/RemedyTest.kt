// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

import de.wg.metron.core.analysis.FindingKind
import org.junit.Assert.assertEquals
import org.junit.Test

class RemedyTest {
    private fun advice(cause: Metric) = Advice(
        Span.TODAY, Rule.FINDING, "org.example.sync", cause, 1.0, null, 1.0, null, cause,
    )

    private val pages = mapOf(
        Metric.CPU to FixPage.APP_INFO, Metric.WAKELOCK to FixPage.APP_INFO, Metric.SERVICE to FixPage.APP_INFO,
        Metric.GPS to FixPage.APP_INFO, Metric.BACKGROUND_DATA to FixPage.APP_DATA,
        Metric.WAKEUPS to FixPage.APP_BATTERY, Metric.JOBS to FixPage.APP_BATTERY,
        Metric.WIFI_SCANS to FixPage.APP_BATTERY, Metric.POWER to FixPage.APP_BATTERY,
        Metric.POWER_SHARE to FixPage.APP_BATTERY, Metric.WEAK_SIGNAL to FixPage.WIFI_CALLING,
        Metric.RADIO to FixPage.NETWORK,
    )

    @Test
    fun everyCauseHasItsPage() {
        assertEquals(pages, Metric.entries.associateWith { advice(it).page })
    }

    @Test
    fun onlyBatteryAndDataPagesStandForAChange() {
        for (metric in Metric.entries) {
            val expected = when (pages.getValue(metric)) {
                FixPage.APP_BATTERY -> Setting.BACKGROUND_USE
                FixPage.APP_DATA -> Setting.BACKGROUND_DATA
                else -> null
            }
            assertEquals(metric.name, expected, advice(metric).setting)
        }
    }

    @Test
    fun onlyBusyAppsGetALaterChange() {
        val later = Metric.entries.filter { advice(it).laterSetting != null }
        assertEquals(listOf(Metric.CPU, Metric.WAKELOCK), later)
    }

    @Test
    fun everyFindingHasAPage() {
        assertEquals(FindingKind.entries.size, FindingKind.entries.map { it.page }.size)
    }
}

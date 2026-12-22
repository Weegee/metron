// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisTest {
    private val pods = Fixtures.deepSnapshot("librepods.txt")
    private val report = Analysis.report(listOf(pods), Range.SINCE_CHARGE, pods.timeMs)

    @Test
    fun sharesAddUpToOneHundred() {
        val sum = report.apps.sumOf { it.sharePercent!! } + report.system.sumOf { it.sharePercent!! }
        assertEquals(100.0, sum, 0.5)
    }

    @Test
    fun appsAreSortedByShare() {
        assertEquals("me.kavishdevar.librepods", report.apps.first().key)
        assertEquals(28.7, report.apps.first().sharePercent!!, 0.1)
        assertEquals(report.apps.sortedByDescending { it.sharePercent }, report.apps)
    }

    @Test
    fun systemUidsAreTheAndroidSystemPart() {
        assertTrue(report.apps.none { it.key == "android" || it.packages.contains("android") })
        val android = report.system.single { it.part == SystemPart.ANDROID_SYSTEM }
        assertEquals(475.2, android.powerMah!!, 0.01)
        assertEquals(594.0, report.system.single { it.part == SystemPart.SCREEN }.powerMah!!, 0.01)
    }

    @Test
    fun belowDeepThereAreNoSharesAndNoCpu() {
        val start = 1_766_000_000_000L
        val slice = AppSlice("org.example.player", 60_000, 3_600_000, 0, 0, 0, 0)
        val r = Analysis.report(
            listOf(Fixtures.plain(start, 90, false), Fixtures.plain(start + 2 * Fixtures.HOUR, 80, false, usage = listOf(slice))),
            Range.LAST_24H, start + 2 * Fixtures.HOUR,
        )
        val app = r.apps.single()
        assertNull(app.sharePercent)
        assertNull(app.cpuMs)
        assertTrue(r.system.isEmpty())
        assertEquals(Findings.deepKinds, r.lockedFindingKinds)
    }
}

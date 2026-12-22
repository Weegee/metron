// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.analysis.Fixtures.HOUR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FindingsTest {
    private fun findings(dump: String) =
        Fixtures.deepSnapshot(dump).let { Analysis.report(listOf(it), Range.SINCE_CHARGE, it.timeMs).findings }

    @Test
    fun libRePodsKeepsTheCpuAndAWakelockBusy() {
        val pods = findings("librepods.txt").filter { it.subject == "me.kavishdevar.librepods" }.map { it.kind }
        assertTrue(FindingKind.BACKGROUND_CPU in pods)
        assertTrue(FindingKind.STUCK_WAKELOCK in pods)
    }

    @Test
    fun theModemStaysActiveWithTheScreenOff() {
        val modem = findings("modem.txt").single { it.kind == FindingKind.MODEM_ACTIVE }
        assertEquals("system", modem.subject)
        // 18 648 s active in all, less 3 600 s with the screen on, of 25 200 s with the screen off.
        assertEquals(0.597, modem.value, 0.001)
    }

    @Test
    fun ntfyWakesTheDeviceFourteenTimesAnHour() {
        val wakeups = findings("ntfy.txt").single { it.kind == FindingKind.FREQUENT_WAKEUPS }
        assertEquals("io.heckel.ntfy", wakeups.subject)
        assertEquals(14.0, wakeups.value, 0.001)
    }

    @Test
    fun aQuietDayHasNoFindings() = assertEquals(emptyList<Finding>(), findings("quiet-day.txt"))

    private fun tidal(minutes: Long): Report {
        val start = 1_766_000_000_000L
        val end = start + minutes * 60 * 1000
        val slice = AppSlice("com.example.tidal", 0, 0, 290_000_000, 0, 283_000_000, 0)
        val snaps = listOf(Fixtures.plain(start, 100, plugged = true), Fixtures.plain(end, 40, plugged = false, usage = listOf(slice)))
        return Analysis.report(snaps, Range.SINCE_CHARGE, end)
    }

    @Test
    fun usageLevelFindsBackgroundDataAndLocksTheDeepKinds() {
        val r = tidal(18 * 60 + 30)
        assertEquals(Level.USAGE, r.level)
        val data = r.findings.single()
        assertEquals(FindingKind.BACKGROUND_DATA, data.kind)
        assertEquals("com.example.tidal", data.subject)
        assertTrue(FindingKind.BACKGROUND_CPU in r.lockedFindingKinds)
    }

    @Test
    fun aWindowOfFiftyMinutesHasNoFindings() = assertTrue(tidal(50).findings.isEmpty())

    @Test
    fun findingsAreSortedByHowFarTheyExceedTheLimit() {
        val all = findings("librepods.txt")
        assertEquals(all.sortedByDescending { it.value / it.threshold }, all)
        assertTrue(all.all { it.windowMs == 330 * 60 * 1000L && it.windowMs >= HOUR })
    }
}

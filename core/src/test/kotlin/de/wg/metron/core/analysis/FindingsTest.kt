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

    /** A reading after [unplugged] hours on battery, with the hours of the screen and of the radio. */
    private fun radio(unplugged: Long, screenOn: Long, screenOff: Long, radio: Long): SnapshotData {
        val start = 1_766_000_000_000L
        val device = Fixtures.device(start, unplugged * HOUR, screenOff * HOUR, radio * HOUR).copy(screenOnMs = screenOn * HOUR)
        return Fixtures.plain(start + unplugged * HOUR, 60, plugged = false, level = Level.DEEP).copy(device = device)
    }

    private fun modem(vararg readings: SnapshotData) =
        Analysis.report(readings.toList(), Range.SINCE_CHARGE, readings.last().timeMs).findings
            .filter { it.kind == FindingKind.MODEM_ACTIVE }.map { it.value }

    @Test
    fun theRadioTimeWithTheScreenOffIsCountedReadingByReading() {
        val day = radio(unplugged = 4, screenOn = 4, screenOff = 0, radio = 0)
        val night = radio(unplugged = 10, screenOn = 4, screenOff = 6, radio = 6)
        // All 6 hours lay in a stretch without the screen.
        assertEquals(listOf(1.0), modem(day, night))
        // As one reading the 4 hours of screen time come off: a third, which is no finding.
        assertEquals(emptyList<Double>(), modem(night))
    }

    @Test
    fun theFirstReadingOfThePeriodCountsFromTheStartOfTheStatistics() {
        val first = radio(unplugged = 6, screenOn = 0, screenOff = 6, radio = 6)
        val later = radio(unplugged = 14, screenOn = 8, screenOff = 6, radio = 6)
        assertEquals(listOf(1.0), modem(first, later))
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

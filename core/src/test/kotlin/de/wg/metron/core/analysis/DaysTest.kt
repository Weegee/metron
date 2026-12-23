// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.analysis.Fixtures.HOUR
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DaysTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val date = LocalDate.of(2026, 12, 20)
    private val midnight = date.atStartOfDay(utc).toInstant().toEpochMilli()
    private val half = HOUR / 2

    private fun reading(
        time: Long, windowStart: Long, unplugged: Long, cpu: Long, source: PowerSource = PowerSource.CHECKIN,
        uids: List<UidTotals>? = null,
    ) = SnapshotData(
        time, 80, false, false, Level.DEEP,
        Fixtures.device(windowStart, unplugged, screenOff = unplugged / 2, radio = unplugged / 10).copy(powerSource = source),
        uids ?: listOf(Fixtures.uid(10101, cpu, powerMah = cpu / 1000.0)), emptyList(),
    )

    private fun wholeDay(): List<SnapshotData> = (0..48).map { i ->
        reading(midnight + i * half, midnight - HOUR, HOUR + i * half / 2, 1_000 + i * 700L + i % 3 * 50)
    }

    private fun totalOf(readings: List<SnapshotData>, day: LocalDate = date) =
        Days.total(Days.pairs(readings, utc).getValue(day).map { readings[it.first] to readings[it.second] })!!

    @Test
    fun theEndsOfARunGiveTheSumOfAllSteps() {
        val readings = wholeDay()
        assertEquals(listOf(0 to 48), Days.pairs(readings, utc)[date])
        val (device, uids) = Windows.sumOfDifferences(readings)!!
        val total = totalOf(readings)
        assertEquals(device.unpluggedMs, total.device.unpluggedMs)
        assertEquals(device.screenOffMs, total.device.screenOffMs)
        assertEquals(device.mobileRadioActiveMs, total.device.mobileRadioActiveMs)
        assertEquals(uids.single().cpuMs, total.apps.getValue("org.example.app").cpuMs)
        assertEquals(uids.single().powerMah, total.apps.getValue("org.example.app").powerMah, 1.0)
    }

    @Test
    fun aRestartAtNoonMakesPairsOfItsOwn() {
        val noon = midnight + 12 * HOUR
        val readings = listOf(
            reading(midnight + HOUR, midnight - HOUR, 2 * HOUR, 50_000),
            reading(noon - HOUR, midnight - HOUR, 3 * HOUR, 60_000),
            reading(noon + HOUR, noon, half, 3_000),
            reading(noon + 2 * HOUR, noon, half + HOUR, 7_000),
        )
        val pairs = Days.pairs(readings, utc).getValue(date)
        assertTrue(pairs.size >= 2)
        val app = totalOf(readings).apps.getValue("org.example.app")
        assertEquals(17_000L, app.cpuMs)
        assertTrue(app.powerMah >= 0)
    }

    @Test
    fun aStepBelongsToTheDayOfItsMiddle() {
        fun at(day: LocalDate, hour: Int, minute: Int) = day.atTime(hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()
        val before = date.minusDays(1)
        assertEquals(date, Days.dayOf(at(before, 23, 50), at(date, 0, 20), utc))
        assertEquals(before, Days.dayOf(at(before, 23, 30), at(date, 0, 10), utc))
    }

    @Test
    fun theDayWithoutAnHourIsStillOneDay() {
        val berlin = ZoneId.of("Europe/Berlin")
        val spring = LocalDate.of(2026, 3, 29)
        fun at(time: LocalDateTime) = time.atZone(berlin).toInstant().toEpochMilli()
        val from = at(spring.atStartOfDay())
        val to = at(spring.plusDays(1).atStartOfDay())
        assertEquals(23 * HOUR, to - from)
        assertEquals(spring, Days.dayOf(from, from + half, berlin))
        assertEquals(spring, Days.dayOf(to - half, to, berlin))
        assertEquals(spring.plusDays(1), Days.dayOf(to, to + half, berlin))
    }

    @Test
    fun sourcesAreNotMixed() {
        val readings = listOf(
            reading(midnight + HOUR, midnight, half, 1_000),
            reading(midnight + 2 * HOUR, midnight, HOUR, 2_000),
            reading(midnight + 3 * HOUR, midnight, 2 * HOUR, 90_000, PowerSource.USAGE),
            reading(midnight + 4 * HOUR, midnight, 3 * HOUR, 95_000, PowerSource.USAGE),
        )
        assertEquals(listOf(2 to 3), Days.pairs(readings, utc)[date])
        assertEquals(5_000L, totalOf(readings).apps.getValue("org.example.app").cpuMs)
    }

    @Test
    fun systemUidsStandTogether() {
        fun system(uid: Int, cpu: Long) = Fixtures.uid(uid, cpu, pkg = SYSTEM_PACKAGE)
        val readings = listOf(
            reading(midnight + HOUR, midnight, half, 0, uids = listOf(system(1000, 100), system(1001, 200))),
            reading(midnight + 2 * HOUR, midnight, HOUR, 0, uids = listOf(system(1000, 400), system(1001, 700))),
        )
        val apps = totalOf(readings).apps
        assertEquals(setOf(SYSTEM_PACKAGE), apps.keys)
        assertEquals(800L, apps.getValue(SYSTEM_PACKAGE).cpuMs)
    }

    @Test
    fun theLevelDropCountsOffTheChargerOnly() {
        val readings = listOf(
            Fixtures.plain(midnight, 80, plugged = false),
            Fixtures.plain(midnight + HOUR, 70, plugged = false),
            Fixtures.plain(midnight + 2 * HOUR, 90, plugged = false),
            Fixtures.plain(midnight + 3 * HOUR, 85, plugged = true),
        )
        assertEquals(mapOf(date to 10), Days.levelDrop(readings, utc))
    }
}

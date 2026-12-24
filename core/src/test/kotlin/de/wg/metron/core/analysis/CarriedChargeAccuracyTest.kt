// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What is lost when the background run asks for the charge less often while the screen stays off, on 20 invented phones
 * over 10 days each, against asking for everything with every run. Prints a table; the way Metron reads has limits.
 */
class CarriedChargeAccuracyTest {
    private class Errors {
        val radio = ArrayList<Double>()
        val dayRadio = ArrayList<Double>()
        val share = ArrayList<Double>()
        val shareAtOpening = ArrayList<Double>()
        val dayShare = ArrayList<Double>()
        val drainOff = ArrayList<Double>()
        val dayDischarge = ArrayList<Double>()
        val section = ArrayList<Double>()
        val sectionOverCharge = ArrayList<Double>()
        val sectionAnywhere = ArrayList<Double>()
        var charges = 0
        var runs = 0
    }

    private fun relative(a: Number, b: Number) = if (a.toDouble() == 0.0) abs(b.toDouble()) else abs(b.toDouble() / a.toDouble() - 1) * 100

    /** Largest difference of the share of one app or part, in points. */
    private fun shares(a: Report, b: Report): Double {
        if (a.sharesPending || b.sharesPending) return 0.0
        fun of(r: Report) = r.apps.associate { it.key to (it.sharePercent ?: 0.0) } + r.system.associate { it.part.name to (it.sharePercent ?: 0.0) }
        val x = of(a)
        val y = of(b)
        return (x.keys + y.keys).maxOfOrNull { abs((x[it] ?: 0.0) - (y[it] ?: 0.0)) } ?: 0.0
    }

    private fun days(data: List<SnapshotData>): Map<LocalDate, DayTotals> =
        Days.pairs(data, ZoneOffset.UTC).mapNotNull { (day, pairs) ->
            Days.total(pairs.map { data[it.first] to data[it.second] })?.let { day to it }
        }.toMap()

    private fun compare(errors: Errors, all: List<SnapshotData>, other: List<SnapshotData>, charges: Int) {
        errors.charges += charges
        errors.runs += all.size
        val times = other.associateBy { it.timeMs }
        // Now and then on the way, always where both ways have a reading.
        for (end in all.indices.filter { it > 60 && (it % 7 == 0 || all[it].screenOn) && all[it].timeMs in times }) {
            val now = all[end].timeMs
            val a = all.subList(0, end + 1)
            val b = other.filter { it.timeMs <= now }
            for (range in listOf(Range.SINCE_CHARGE, Range.LAST_24H)) {
                val wa = Windows.window(a, range, now)!!
                val wb = Windows.window(b, range, now)!!
                if (wa.radioScreenOffMs > 10 * InventedPhone.MINUTE) errors.radio += relative(wa.radioScreenOffMs, wb.radioScreenOffMs)
                val ra = Analysis.report(a, range, now, 4950)
                val rb = Analysis.report(b, range, now, 4950)
                val share = shares(ra, rb)
                errors.share += share
                if (all[end].screenOn) errors.shareAtOpening += share
                val drain = ra.drainScreenOffPercentPerHour
                if (drain != null && drain > 0) errors.drainOff += relative(drain, rb.drainScreenOffPercentPerHour ?: 0.0)
            }
        }
        // A section picked in the history, up to about 6 hours long: between readings of the charge, or between any two.
        for ((into, ends) in listOf(errors.section to other.filter { !it.device!!.chargeCarried }, errors.sectionAnywhere to other)) {
            for (i in ends.indices.step(5)) for (length in listOf(1, 3, 12)) {
                val from = ends[i].timeMs
                val to = ends.getOrNull(i + length)?.timeMs ?: continue
                val part = all.filter { it.timeMs in from..to }
                val error = shares(
                    Analysis.report(part, Range.LAST_10_DAYS, to, 4950),
                    Analysis.report(other.filter { it.timeMs in from..to }, Range.LAST_10_DAYS, to, 4950),
                )
                val charged = part.zipWithNext().any { (a, b) -> startsNewStatistics(a, b) }
                if (into === errors.section && charged) errors.sectionOverCharge += error else into += error
            }
        }
        val radioA = Days.radioScreenOffMs(all, ZoneOffset.UTC)
        val radioB = Days.radioScreenOffMs(other, ZoneOffset.UTC)
        val daysA = days(all)
        val daysB = days(other)
        // The first and the last day are cut off.
        for (day in daysA.keys.sorted().drop(1).dropLast(1)) {
            errors.dayRadio += relative(radioA.getValue(day), radioB[day] ?: 0)
            val x = daysA.getValue(day)
            val y = daysB.getValue(day)
            errors.dayDischarge += relative(x.device.dischargeMah!!, y.device.dischargeMah!!)
            errors.dayShare += x.apps.keys.maxOf { abs(x.apps.getValue(it).powerMah / x.baseMah - (y.apps[it]?.powerMah ?: 0.0) / y.baseMah) * 100 }
        }
    }

    private fun List<Double>.text(): String =
        if (isEmpty()) "-" else String.format(Locale.ROOT, "%.1f / %.1f", sorted()[size / 2], max())

    @Test
    fun theRadioTimeStaysAndTheSharesHardlyMove() {
        val ways = LinkedHashMap<String, Errors>()
        for (seed in 1L..20L) {
            val moments = InventedPhone(seed, 10).moments
            val all = moments.map { it.full() }
            for (hours in listOf(1, 2, 4)) {
                val carrying = InventedPhone.carrying(moments, hours * Fixtures.HOUR)
                assertEquals(all.map { it.timeMs }, carrying.map { it.timeMs })
                compare(ways.getOrPut("charge every $hours h") { Errors() }, all, carrying, carrying.count { !it.device!!.chargeCarried })
                val skipping = InventedPhone.skipping(moments, hours * Fixtures.HOUR)
                compare(ways.getOrPut("skip up to $hours h") { Errors() }, all, skipping, skipping.size)
            }
        }
        println("carried-charge: error against reading all, median / worst")
        println("carried-charge: way | charge reads of runs | radio % | radio of a day % | share, points | at opening | of a day | discharge of a day % | of a section | over a charge (n above 5) | between any two | drain screen off %")
        for ((name, e) in ways) println(
            "carried-charge: $name | ${e.charges} of ${e.runs} | ${e.radio.text()} | ${e.dayRadio.text()} | ${e.share.text()} | " +
                "${e.shareAtOpening.text()} | ${e.dayShare.text()} | ${e.dayDischarge.text()} | ${e.section.text()} | ${e.sectionOverCharge.text()} (${e.sectionOverCharge.count { it > 5 }} of ${e.section.size + e.sectionOverCharge.size}) | ${e.sectionAnywhere.text()} | ${e.drainOff.text()}",
        )
        val built = ways.getValue("charge every 1 h")
        assertEquals("radio time", 0.0, built.radio.max(), 0.0)
        assertEquals("radio time of a day", 0.0, built.dayRadio.max(), 0.0)
        assertEquals("drain with the screen off", 0.0, built.drainOff.max(), 0.0)
        assertTrue("shares ${built.share.max()}", built.share.max() <= 5.0)
        // Opening the app reads the charge, so this is what a person sees.
        assertTrue("shares at opening ${built.shareAtOpening.max()}", built.shareAtOpening.max() <= 2.0)
        assertEquals("shares of a section", 0.0, built.section.max(), 1e-6)
        // What was used between the last reading of the charge and the charger is lost when no run fell into the charging.
        assertTrue("sections over a charge ${built.sectionOverCharge.max()}", built.sectionOverCharge.max() <= 10.0)
        assertTrue("shares of a day ${built.dayShare.max()}", built.dayShare.max() <= 1.0)
    }
}

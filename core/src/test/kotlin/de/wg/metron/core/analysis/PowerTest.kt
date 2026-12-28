// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.checkin.CheckinParser
import de.wg.metron.core.usage.UsageDump
import de.wg.metron.core.usage.UsageDumpParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Shares of what the battery gave out, from an invented checkin and its invented `--usage` output. */
class PowerTest {
    private val block = javaClass.getResource("/checkin/usage-window.txt")!!.readText().let { CheckinParser.parse(it).current!! }
    private val usage = UsageDumpParser.parse(javaClass.getResource("/usage/window.txt")!!.readText())!!

    private fun snapshot(of: UsageDump, timeMs: Long = 1_766_340_000_000): SnapshotData {
        val (device, uids) = block.powerTotals(of)!!
        return SnapshotData(timeMs, 60, false, false, Level.DEEP, device, uids, emptyList())
    }

    private fun report(vararg snapshots: SnapshotData, range: Range = Range.SINCE_CHARGE) =
        Analysis.report(snapshots.toList(), range, snapshots.maxOf { it.timeMs })

    private fun shares(r: Report) = r.apps.associate { it.key to it.sharePercent!! } +
        r.system.associate { it.part.name to it.sharePercent!! }

    @Test
    fun everythingAddsUpToOneHundredPercent() {
        val r = report(snapshot(usage))
        // 200 mAh left the battery: 100 billed to UIDs, 70 parts of the system, 30 nobody was billed for.
        val expected = mapOf(
            "org.example.sync" to 40.0, "org.example.reader" to 7.5, "ANDROID_SYSTEM" to 2.5,
            "SCREEN" to 25.0, "CELL" to 5.0, "IDLE" to 5.0, "UNATTRIBUTED" to 15.0,
        )
        val got = shares(r).filterValues { it > 0 }
        assertEquals(expected.keys, got.keys)
        for ((key, share) in expected) assertEquals(key, share, got.getValue(key), 0.001)
        assertEquals(100.0, shares(r).values.sum(), 0.001)
        assertEquals(PowerSource.USAGE, r.powerSource)
    }

    @Test
    fun chargingInBetweenDoesNotRaiseTheShares() {
        val plain = snapshot(usage)
        // 400 mAh left the battery, 200 came back on the charger.
        val r = report(plain.copy(device = plain.device!!.copy(dischargeMah = 400)))
        assertEquals(20.0, shares(r).getValue("org.example.sync"), 0.001)
        assertEquals(57.5, shares(r).getValue("UNATTRIBUTED"), 0.001)
        assertEquals(100.0, shares(r).values.sum(), 0.001)
        // Far the largest, and still last: it is a gap, not a consumer.
        assertEquals(SystemPart.UNATTRIBUTED, r.system.last().part)
        assertEquals(RestSum(400, 170, 230), restSum(r.drainedMah, r.system))
    }

    @Test
    fun theSumBehindTheRestAddsUpAfterRounding() {
        val rest = listOf(SystemReport(SystemPart.UNATTRIBUTED, 40.0, 90.6, null))
        assertEquals(RestSum(300, 209, 91), restSum(300.4, rest))
        assertNull(restSum(null, rest))
        assertNull(restSum(300.0, emptyList()))
    }

    private fun counted(total: Long?, off: Long?) = snapshot(usage).let {
        it.copy(device = it.device!!.copy(dischargeMah = total, dischargeScreenOffMah = off))
    }

    @Test
    fun theRestIsSplitByWhatTheCounterSawWithTheScreenOff() {
        // Android estimates 100 mAh for the time with the screen off; the counter saw 120 then, of 200 in all.
        val r = report(counted(200, 120))
        assertEquals(20.0, r.restScreenOffMah!!, 0.001)
        val sum = restSum(r.drainedMah, r.system, r.restScreenOffMah)!!
        assertEquals(RestSum(200, 170, 30, 20), sum)
        assertEquals(10L, sum.screenOnMah)
    }

    @Test
    fun noSplitWhereAStateWasEstimatedHigherThanMeasured() {
        // Screen off: 90 measured, 100 estimated. Screen on: 140 measured off leaves 60 for 70 estimated.
        assertNull(report(counted(200, 90)).restScreenOffMah)
        assertNull(report(counted(200, 140)).restScreenOffMah)
    }

    @Test
    fun noSplitWithoutTheCounterOrTheEstimates() {
        assertNull(report(counted(200, null)).restScreenOffMah)
        assertNull(report(counted(null, 120)).restScreenOffMah)
        val old = counted(200, 120).let { it.copy(device = it.device!!.copy(screenOffEstimatedMah = null)) }
        assertNull(report(old).restScreenOffMah)
        assertNull(restSum(200.0, report(old).system)!!.screenOnMah)
    }

    @Test
    fun theScreenOffValuesAreSubtractedAndAddedAlongAWindow() {
        val first = counted(100, 60)
        val later = counted(200, 120).let {
            it.copy(timeMs = first.timeMs + 3_600_000, device = it.device!!.copy(screenOffEstimatedMah = 130.0))
        }
        val difference = Windows.deviceStep(first, later, Change.NONE)!!
        assertEquals(60L, difference.dischargeScreenOffMah)
        assertEquals(30.0, difference.screenOffEstimatedMah!!, 0.001)
        val sum = Windows.plus(first.device!!, difference)
        assertEquals(120L, sum.dischargeScreenOffMah)
        assertEquals(130.0, sum.screenOffEstimatedMah!!, 0.001)
    }

    @Test
    fun aPhoneWithoutADischargeCounterUsesTheDrain() {
        val plain = snapshot(usage)
        assertEquals(40.0, shares(report(plain.copy(device = plain.device!!.copy(dischargeMah = 0)))).getValue("org.example.sync"), 0.001)
    }

    @Test
    fun anAppUsedOnTheChargerOnlyIsNotInTheList() {
        assertTrue(report(snapshot(usage)).apps.none { it.key == "org.example.charger" })
    }

    @Test
    fun theScreenIsNotCountedInTheApp() {
        val reader = report(snapshot(usage)).apps.single { it.key == "org.example.reader" }
        assertEquals(15.0, reader.powerMah!!, 0.001)
        assertEquals(mapOf("cpu" to 15.0), reader.components)
    }

    @Test
    fun estimatesAboveTheDrainAreTheWholeAndNothingIsScaledUp() {
        val r = report(snapshot(usage.copy(actualDrainMah = 100.0)))
        assertTrue(r.system.none { it.part == SystemPart.UNATTRIBUTED })
        assertEquals(100.0, shares(r).values.sum(), 0.001)
        assertEquals(50.0 * 100 / 170, r.system.single { it.part == SystemPart.SCREEN }.sharePercent!!, 0.001)
        assertEquals(80.0 * 100 / 170, r.apps.first().sharePercent!!, 0.001)
    }

    @Test
    fun withoutPowerStatesTheCheckinIsUsedWithoutTheDoubleCount() {
        val old = usage.copy(hasPowerStates = false, deviceMah = emptyMap(), appsMah = emptyMap(), uidMah = emptyMap())
        val r = report(snapshot(old))
        assertEquals(PowerSource.CHECKIN, r.powerSource)
        // The screen part of the reader is in the screen row, and the radio in the apps: 480 + 15 + 300.
        assertEquals(15.0, r.apps.single { it.key == "org.example.reader" }.powerMah!!, 0.001)
        assertEquals(listOf(SystemPart.SCREEN), r.system.map { it.part })
        assertEquals(300.0 * 100 / 795, r.system.single().sharePercent!!, 0.001)
        assertEquals(100.0, shares(r).values.sum(), 0.001)
    }

    @Test
    fun valuesWithoutASourceGiveNoShares() {
        val latest = snapshot(usage)
        val old = latest.copy(device = latest.device!!.copy(powerSource = null))
        val r = report(old)
        assertTrue(r.apps.isNotEmpty())
        assertTrue(r.apps.all { it.sharePercent == null && it.powerMah == null })
        assertTrue(r.system.isEmpty())
        assertNull(r.powerSource)
    }

    @Test
    fun aRangeNeverMixesSources() {
        val now = snapshot(usage)
        val earlier = snapshot(usage, now.timeMs - 2 * Fixtures.HOUR)
        val older = earlier.copy(device = earlier.device!!.copy(powerSource = null), timeMs = earlier.timeMs - Fixtures.HOUR)
        val grown = now.copy(
            device = now.device!!.copy(drainMah = 300.0, unpluggedMs = now.device!!.unpluggedMs + 2 * Fixtures.HOUR),
            uids = now.uids.map { if (it.uid == 10100) it.copy(powerMah = it.powerMah + 50, components = it.components + ("cpu" to 60.0)) else it },
        )
        val r = report(older, earlier, grown, range = Range.LAST_24H)
        assertEquals(PowerSource.USAGE, r.powerSource)
        val sync = r.apps.single { it.key == "org.example.sync" }
        assertEquals(50.0, sync.powerMah!!, 0.001)
        assertEquals(mapOf("mobile_radio" to 0.0, "cpu" to 50.0), sync.components)
        assertEquals(100.0, shares(r).values.sum(), 0.001)
    }

    @Test
    fun theSameAppInAnotherProfileStaysApart() {
        val main = Fixtures.uid(10101, 0, pkg = "org.example.app")
        val other = Fixtures.uid(1010101, 0, pkg = "org.example.app")
        assertEquals(listOf("org.example.app", "uid:1010101"), listOf(main, other).map(Analysis::keyOf))
    }
}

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

    private fun usageSnapshot(
        unpluggedMs: Long, apps: Map<String, Double>, start: Long = 1_766_000_000_000L, time: Long = start + 2 * Fixtures.HOUR,
        component: String = "mobile_radio", drainMah: Double = 40.0,
    ): SnapshotData {
        val uids = apps.entries.mapIndexed { i, (pkg, mah) ->
            Fixtures.uid(10_100 + i, 1_000, mah, pkg).copy(components = mapOf(component to mah), topMs = (i + 1) * 60_000L)
        }
        val device = DeviceTotals(
            start, unpluggedMs, 0, 0, 0, mapOf(component to apps.values.sum()), emptyMap(), emptyMap(), null,
            PowerSource.USAGE, mapOf(component to apps.values.sum()), drainMah,
        )
        return SnapshotData(time, 60, false, false, Level.DEEP, device, uids, emptyList())
    }

    private val two = mapOf("org.example.radio" to 10.0, "org.example.idle" to 1.0)

    private fun sinceCharge(s: SnapshotData, capacityMah: Int? = null) = Analysis.report(listOf(s), Range.SINCE_CHARGE, s.timeMs, capacityMah)

    @Test
    fun aTinyBaseGivesTimesAndNoShares() {
        for (r in listOf(sinceCharge(usageSnapshot(10_500, two)), sinceCharge(usageSnapshot(Fixtures.HOUR, two, drainMah = 19.0), 4_000))) {
            assertTrue(r.sharesPending)
            assertNull(r.powerSource)
            assertTrue(r.apps.all { it.sharePercent == null })
            assertTrue(r.system.all { it.sharePercent == null && it.part != SystemPart.UNATTRIBUTED })
            // By time on screen, not by charge.
            assertEquals("org.example.idle", r.apps.first().key)
        }
    }

    @Test
    fun fromFifteenMinutesAndHalfAPercentOfTheCapacityOnThereAreShares() {
        val minimum = 15L * 60 * 1000
        assertEquals("org.example.radio", sinceCharge(usageSnapshot(minimum, two, drainMah = 20.0), 4_000).apps.first().key)
        // Without a capacity only the time counts.
        assertEquals(false, sinceCharge(usageSnapshot(minimum, two, drainMah = 1.0)).sharesPending)
        assertEquals(true, sinceCharge(usageSnapshot(minimum - 1, two), null).sharesPending)
    }

    @Test
    fun withoutAnyProcessorChargeTheReportSaysSo() {
        val named = sinceCharge(usageSnapshot(Fixtures.HOUR, two))
        assertTrue(named.noCpu)
        assertTrue(named.cpuUnattributed)
        assertEquals(false, sinceCharge(usageSnapshot(Fixtures.HOUR, two, component = "cpu")).noCpu)
        // A missing component says the same after a few seconds on battery; there is no "Not attributed" yet then.
        val early = sinceCharge(usageSnapshot(10_500, two))
        assertTrue(early.noCpu)
        assertEquals(false, early.cpuUnattributed)
        assertEquals(false, report.noCpu)
        // Named only for the time on the charger: Android does estimate it here.
        val snapshot = usageSnapshot(Fixtures.HOUR, two)
        val elsewhere = snapshot.copy(device = snapshot.device!!.copy(componentMah = snapshot.device!!.componentMah + ("cpu" to 0.0)))
        assertEquals(false, sinceCharge(elsewhere).noCpu)
    }

    @Test
    fun aWindowStartThatMovesALittleIsTheSameWindow() {
        val start = 1_766_000_000_000L
        val a = usageSnapshot(Fixtures.HOUR, two, start = start, time = start + Fixtures.HOUR)
        val b = usageSnapshot(2 * Fixtures.HOUR, two.mapValues { it.value * 2 }, start = start + 300)
        val r = Analysis.report(listOf(a, b), Range.LAST_24H, b.timeMs)
        assertEquals(Level.DEEP, r.level)
        assertEquals(2, r.apps.size)
        assertEquals(Fixtures.HOUR, r.unpluggedMs)
    }

    @Test
    fun withoutDeepValuesTheTimeOnBatteryIsNamedOnlyWhenItIsKnown() {
        val start = 1_766_000_000_000L
        fun reading(hours: Int, plugged: Boolean) = usageSnapshot(Fixtures.HOUR, two, start = start, time = start + hours * Fixtures.HOUR)
            .copy(level = Level.USAGE, device = null, uids = emptyList(), plugged = plugged)
        fun time(vararg points: SnapshotData) = Analysis.report(points.toList(), Range.SINCE_CHARGE, points.last().timeMs).unpluggedMs
        assertEquals(2 * Fixtures.HOUR, time(reading(0, false), reading(1, false), reading(2, false)))
        // The cable went somewhere in the first hour.
        assertEquals(null, time(reading(0, true), reading(1, false), reading(2, false)))
        assertEquals(0L, time(reading(0, true), reading(1, true)))
    }
}

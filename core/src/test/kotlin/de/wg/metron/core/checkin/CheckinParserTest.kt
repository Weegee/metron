// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.checkin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The dumps in src/test/resources/checkin/ are invented; the expected values are worked out in the comments. */
class CheckinParserTest {
    private fun dump(name: String): CheckinDump {
        val stream = requireNotNull(javaClass.getResourceAsStream("/checkin/$name")) { "missing test dump $name" }
        return stream.reader().use { CheckinParser.parse(it) }
    }

    @Test
    fun quietDay() {
        val d = dump("quiet-day.txt")
        val b = d.current!!
        assertEquals(36, b.checkinVersion)
        // Window of 10 h: 10 * 3600 * 1000 ms.
        assertEquals(36_000_000L, b.battery!!.batteryRealtimeMs)
        assertEquals(listOf("org.example.mail"), b.packagesByAppId[10101])
        assertEquals(listOf("org.example.notes"), b.packagesByAppId[10102])
        assertEquals(setOf(10101, 10102), b.uids.keys)
        assertEquals(0, d.droppedLines)
        assertEquals(420.0, b.componentPowerMah["scrn"]!!, 0.001)
        assertEquals(1, b.uids[10101]!!.jobs.size)
        assertEquals(1_048_576L, b.uids[10101]!!.network!!.mobileBgRxBytes)
    }

    @Test
    fun librePods() {
        val b = dump("librepods.txt").current!!
        val u = b.uids[10150]!!
        // 7 200 000 + 1 320 000 ms = 8 520 000 ms = 2 h 22 min of CPU.
        assertEquals(8_520_000L, u.cpuUserMs + u.cpuSystemMs)
        assertEquals(0L, u.processStateMs!![0])
        val wl = u.wakelocks.single { it.name == "LibrePods:L2cap" }
        assertEquals(9_000_000L, wl.partialMaxMs)
        assertEquals(11_400_000L, wl.partialMs)
        assertEquals(11_400_000L, wl.backgroundPartialMs)
        // 712.8 of 2970 mAh = 24 %.
        assertEquals(0.24, u.powerMah!! / b.powerSummary!!.consumedMah, 0.0001)
        assertEquals(listOf("android", "com.android.settings"), b.packagesByAppId[1000])
        assertTrue(b.uids[1000]!!.isSystemConsumer)
    }

    @Test
    fun modem() {
        val b = dump("modem.txt").current!!
        // Screen off 7 h = 25 200 000 ms; modem active 74 % of it = 18 648 000 ms.
        assertEquals(18_648_000L, b.misc!!.mobileRadioActiveMs)
        assertEquals(25_200_000L, b.battery!!.screenOffRealtimeMs)
        assertEquals("PowerManagerService.WakeLocks", b.kernelWakelocks.single().name)
        assertEquals(120_000L, b.kernelWakelocks.single().maxDurationMs)
        assertEquals(350L, b.wakeupReasons.single().count)
    }

    @Test
    fun ntfy() {
        // 60 + 24 = 84 wake-up alarms in 6 h = 14 per hour.
        val u = dump("ntfy.txt").current!!.uids[10160]!!
        assertEquals(84L, u.wakeupAlarms.sumOf { it.count })
    }

    @Test
    fun twoBlocks() {
        val d = dump("two-blocks.txt")
        assertEquals(2, d.blocks.size)
        assertEquals(1000L, d.blocks[0].uids[10101]!!.cpuUserMs)
        assertEquals(2000L, d.current!!.uids[10101]!!.cpuUserMs)
    }

    @Test
    fun brokenLines() {
        // garbage, a non-numeric UID, a too short cpu line, a line of 70 000 characters, a bad number in st.
        val d = dump("broken-lines.txt")
        assertEquals(5, d.droppedLines)
        val u = d.current!!.uids[10101]!!
        assertEquals(500L, u.cpuUserMs)
        assertEquals(100L, u.cpuSystemMs)
        assertNull(u.processStateMs)
    }

    @Test
    fun jobNameWithCommaStaysWhole() {
        val d = CheckinParser.parse("9,0,i,vers,36\n" + """9,10101,l,jb,"org.example/.Sync,1",3000,2,1000,1""")
        assertEquals(JobStat("org.example/.Sync,1", 3000, 2, 1000, 1), d.current!!.uids[10101]!!.jobs.single())
    }

    @Test
    fun unknownTypeIsIgnoredNotDropped() {
        val d = CheckinParser.parse("9,0,i,vers,36\n9,0,l,zzz,1,2\n")
        assertEquals(0, d.droppedLines)
        assertEquals(1, d.blocks.size)
    }

    @Test
    fun emptyText() {
        val d = CheckinParser.parse("")
        assertTrue(d.blocks.isEmpty())
        assertEquals(0, d.droppedLines)
        assertNull(d.current)
    }

    @Test
    fun linesBeforeTheFirstVersionFormABlockWithoutVersion() {
        val d = CheckinParser.parse("9,10101,l,cpu,5,6,0\n9,0,l,zzz\n")
        assertEquals(1, d.blocks.size)
        assertNull(d.current!!.checkinVersion)
        assertEquals(5L, d.current!!.uids[10101]!!.cpuUserMs)
        assertTrue(CheckinParser.parse("9,0,l,zzz,1\n").blocks.isEmpty())
    }

    @Test
    fun repeatedComponentLabelsAddUp() {
        // The device probe found `???` four times in a real dump; 1.5 + 2.5 = 4.0 mAh.
        val d = CheckinParser.parse("9,0,i,vers,36\n9,0,l,pwi,???,1.5,1,0,0\n9,0,l,pwi,???,2.5,1,0,0\n")
        assertEquals(4.0, d.current!!.componentPowerMah["???"]!!, 0.0001)
    }

    @Test
    fun notAvailableStartCountIsNull() {
        val d = CheckinParser.parse("9,0,i,vers,36\n9,0,l,bt,N/A,10,10,10,10,1,5,5,4950\n")
        val bt = d.current!!.battery
        assertNotNull(bt)
        assertNull(bt!!.startCount)
        assertNull(bt.screenDozeMs)
    }

    @Test
    fun timesPerSignalStrength() {
        val d = CheckinParser.parse("9,0,i,vers,36\n9,0,l,sgt,60000,120000,300000,400000,500000\n")
        val signal = d.current!!.signal!!
        assertEquals(SignalTimes(60_000, 120_000, 1_380_000), signal)
        assertEquals(180_000L, signal.weakMs)
    }

    @Test
    fun brokenSignalLinesAreDropped() {
        val d = CheckinParser.parse("9,0,i,vers,36\n9,0,l,sgt,1,2,3,4\n9,0,l,sgt,1,-2,3,4,5\n")
        assertEquals(2, d.droppedLines)
        assertNull(d.current!!.signal)
    }

    @Test
    fun noSignalLineNoSignalTimes() {
        assertNull(CheckinParser.parse("9,0,i,vers,36\n").current!!.signal)
    }
}

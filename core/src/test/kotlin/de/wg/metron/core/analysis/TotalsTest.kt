// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.checkin.CheckinBlock
import de.wg.metron.core.checkin.CheckinParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TotalsTest {
    private fun block(name: String): CheckinBlock =
        javaClass.getResourceAsStream("/checkin/$name")!!.reader().use { CheckinParser.parse(it) }.current!!

    @Test
    fun libRePods() {
        val u = block("librepods.txt").uidTotals().single { it.uid == 10150 }
        // 7 200 000 user + 1 320 000 system ms.
        assertEquals(8_520_000L, u.cpuMs)
        assertEquals(0L, u.topMs)
        assertEquals(9_000_000L, u.longestWakelockMs)
        assertEquals(19_800_000L, u.backgroundMs)
        assertEquals(listOf("me.kavishdevar.librepods"), u.packages)
        assertEquals(712.8, u.powerMah, 0.001)
    }

    @Test
    fun systemUidsNeverCarryAppNames() {
        // UID 1000 lists android and com.android.settings in the dump; it stays "android".
        val system = block("librepods.txt").uidTotals().single { it.uid == 1000 }
        assertEquals(listOf(SYSTEM_PACKAGE), system.packages)
        assertEquals(true, block("quiet-day.txt").uidTotals().filter { isSystemUid(it.uid) }.all { it.packages == listOf("android") })
    }

    @Test
    fun quietDayBackgroundBytesAndAlarms() {
        val mail = block("quiet-day.txt").uidTotals().single { it.uid == 10101 }
        assertEquals(1_048_576L + 524_288L, mail.mobileBackgroundBytes)
        assertEquals(10L, mail.wakeupAlarms)
        assertEquals(120_000L, mail.partialWakelockMs)
        assertEquals(20L, mail.jobCount)
    }

    @Test
    fun deviceTotalsOfTheModemCase() {
        val d = block("modem.txt").deviceTotals()!!
        assertEquals(25_200_000L, d.screenOffMs)
        assertEquals(18_648_000L, d.mobileRadioActiveMs)
        assertEquals(28_800_000L, d.unpluggedMs)
        assertEquals(350L, d.wakeupReasonCounts["Abort:modem rx"])
        assertEquals(2475L, d.dischargeMah)
    }

    @Test
    fun aDischargeCounterInAnotherUnitIsNotUsed() {
        fun counted(mah: Long) = CheckinParser.parse(
            "9,0,i,vers,36\n9,0,l,bt,0,3600000,0,3600000,0,1766300000000,0,0,4000,0,0,0\n9,0,l,dc,41,42,35,7,$mah,362,0,0\n",
        ).current!!.deviceTotals()!!.dischargeMah
        assertEquals(1_700L, counted(1_700))
        assertNull(counted(1_700_000))
        assertNull(counted(2))
    }

    @Test
    fun aPlaceholderCapacityDoesNotRejectTheCounter() {
        fun counted(mah: Long, estimated: Long, learnedUah: Long = 0) = CheckinParser.parse(
            "9,0,i,vers,36\n9,0,l,bt,0,3600000,0,3600000,0,1766300000000,0,0,$estimated,0,$learnedUah,0\n9,0,l,dc,41,42,35,7,$mah,362,0,0\n",
        ).current!!.deviceTotals()!!.dischargeMah
        // 1000 mAh stands for "unknown": without anything else the counter is taken as it is.
        assertEquals(2_100L, counted(2_100, 1_000))
        // What Android has learned still tells a counter in another unit apart.
        assertEquals(2_100L, counted(2_100, 1_000, 5_000_000))
        assertNull(counted(21_000, 1_000, 5_000_000))
        assertNull(counted(2, 1_000, 5_000_000))
    }

    @Test
    fun withoutBatteryLineThereAreNoDeviceTotals() =
        assertNull(CheckinParser.parse("9,0,i,vers,36\n9,10101,l,cpu,1,2,0\n").current!!.deviceTotals())
}

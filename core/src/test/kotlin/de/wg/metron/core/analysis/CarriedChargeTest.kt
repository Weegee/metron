// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.checkin.CheckinBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** When the charge of the reading before may stand in for `--usage`, on two runs of an invented phone. */
class CarriedChargeTest {
    private val pair = InventedPhone(1, 2).moments.zipWithNext().first { (a, b) ->
        !a.front && !b.front && b.block.carryCharge(a.full(), b.taken) != null && b.block.misc!!.mobileRadioActiveMs > a.block.misc!!.mobileRadioActiveMs
    }
    private val before = pair.first.full()
    private val block = pair.second.block
    private val taken = pair.second.taken

    private fun SnapshotData.device(change: (DeviceTotals) -> DeviceTotals) = copy(device = change(device!!))

    private fun carried(previous: SnapshotData = before, now: SnapshotData = taken, read: CheckinBlock = block) = read.carryCharge(previous, now)

    @Test
    fun theCountersAreNewAndTheChargeIsOld() {
        val (device, uids) = carried()!!
        val full = pair.second.full()
        assertEquals(full.device!!.mobileRadioActiveMs, device.mobileRadioActiveMs)
        assertEquals(full.uids.map { it.cpuMs }, uids.map { it.cpuMs })
        assertEquals(before.uids.map { it.powerMah to it.components }, uids.map { it.powerMah to it.components })
        val old = before.device!!
        assertEquals(old.copy(chargeCarried = true).let { listOf(it.componentMah, it.appsMah, it.drainMah, it.dischargeMah, it.chargeCarried) },
            device.let { listOf(it.componentMah, it.appsMah, it.drainMah, it.dischargeMah, it.chargeCarried) })
    }

    @Test
    fun anAppWithoutCountersKeepsItsCharge() {
        val gone = before.uids.first { it.powerMah > 0 }
        val uids = carried(read = block.copy(uids = block.uids - gone.uid))!!.second
        assertEquals(gone.powerMah, uids.single { it.uid == gone.uid }.powerMah, 0.0)
        assertEquals(0L, uids.single { it.uid == gone.uid }.cpuMs)
    }

    @Test
    fun theChargeHasToBeReadWhen() {
        val cases = mapOf(
            "the screen is on" to carried(now = taken.copy(screenOn = true)),
            "the screen was on" to carried(before.device { it.copy(screenOnMs = it.screenOnMs - 1) }),
            "plugged in" to carried(now = taken.copy(plugged = true)),
            "plugged out" to carried(before.copy(plugged = true)),
            "on the charger in between" to carried(before.device { it.copy(unpluggedMs = it.unpluggedMs + 60_000) }),
            "the level rose" to carried(now = taken.copy(levelPercent = before.levelPercent + 1)),
            "a restart" to carried(now = taken.copy(bootId = "other")),
            "an unknown start" to carried(before.copy(bootId = null), taken.copy(bootId = null)),
            "new statistics" to carried(before.device { it.copy(statsAgeMs = it.statsAgeMs!! * 100, unpluggedMs = it.unpluggedMs * 100) }),
            "much was used" to carried(before.device { it.copy(dischargeMah = (block.dischargeMah() * 0.94).toLong()) }),
            "no discharge counter before" to carried(before.device { it.copy(dischargeMah = null) }),
            "no charge before" to carried(before.device { it.copy(powerSource = null) }),
            "no deep reading before" to carried(before.copy(device = null)),
            "no screen time" to carried(read = block.copy(misc = null)),
        )
        for ((why, result) in cases) assertNull(why, result)
        assertNotNull("a little was used", carried(before.device { it.copy(dischargeMah = (block.dischargeMah() * 0.96).toLong()) }))
    }

    private fun CheckinBlock.dischargeMah() = deviceTotals()!!.dischargeMah!!
}

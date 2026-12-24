// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.checkin.BatteryLine
import de.wg.metron.core.checkin.CheckinBlock
import de.wg.metron.core.checkin.DischargeLine
import de.wg.metron.core.checkin.MiscLine
import de.wg.metron.core.checkin.SignalTimes
import de.wg.metron.core.checkin.UidStats
import de.wg.metron.core.usage.UsageDump
import java.util.Random

/**
 * An invented phone that counts minute by minute, and what the background run would read on it. The random numbers of
 * one [seed] are always the same, so two ways to read see the same phone.
 */
internal class InventedPhone(seed: Long, days: Int) {
    /** One run: what Android would answer now. [front]: the app is open, the screen is on. */
    class Moment(val taken: SnapshotData, val block: CheckinBlock, val usage: UsageDump, val front: Boolean) {
        fun full(): SnapshotData = block.powerTotals(usage)!!.let { (device, uids) -> taken.copy(device = device, uids = uids) }
    }

    val moments = ArrayList<Moment>()

    private val random = Random(seed)
    private var minute = 0L
    private var statsStart = 0L
    private var level = 100.0
    private var plugged = false
    private var screenOn = false
    private var onBattery = 0L
    private var screenOnMs = 0L
    private var radioMs = 0L
    private var screenMah = 0.0
    private var radioMah = 0.0
    private var idleMah = 0.0
    private val cpuMs = LongArray(APPS)
    private val cpuMah = DoubleArray(APPS)

    init {
        var nextRun = 30L
        var screenUntil = 0L
        var busyRadioUntil = 0L
        var chargeUntil = 0L
        while (minute < days * DAY) {
            val hour = minute / 60 % 24
            val night = hour < 7
            if (hour == 7L && minute % 60 == 0L && (level < 45 || random.nextInt(2) == 0)) chargeUntil = minute + 75
            if (level < 8) chargeUntil = maxOf(chargeUntil, minute + 90)
            val wasPlugged = plugged
            plugged = minute < chargeUntil
            if (wasPlugged && !plugged) reset()
            if (minute >= screenUntil && random.nextInt(if (night) 400 else 35) == 0) screenUntil = minute + 1 + random.nextInt(18)
            if (random.nextInt(150) == 0) busyRadioUntil = minute + 5 + random.nextInt(60)
            screenOn = minute < screenUntil
            step(minute < busyRadioUntil)
            minute++
            val front = screenOn && random.nextInt(60) == 0
            if (minute >= nextRun || front) {
                note(front)
                // Doze leaves out runs, mostly at night, and moves the others.
                if (minute >= nextRun) nextRun = minute + 25 + random.nextInt(11) + if (random.nextInt(if (night) 4 else 20) == 0) 30L * (1 + random.nextInt(3)) else 0
            }
        }
    }

    private fun reset() {
        statsStart = minute
        level = 100.0
        onBattery = 0; screenOnMs = 0; radioMs = 0
        screenMah = 0.0; radioMah = 0.0; idleMah = 0.0
        cpuMs.fill(0); cpuMah.fill(0.0)
    }

    private fun step(busyRadio: Boolean) {
        if (plugged) {
            level = (level + 1.2).coerceAtMost(100.0)
            return
        }
        onBattery += MINUTE
        val before = used()
        idleMah += 0.35
        val radio = (if (busyRadio) 20_000L + random.nextInt(40_000) else random.nextInt(6_000).toLong()) + if (screenOn) random.nextInt(20_000) else 0
        radioMs += radio.coerceAtMost(MINUTE)
        radioMah += radio.coerceAtMost(MINUTE) / 60_000.0 * 1.5
        if (screenOn) {
            screenOnMs += MINUTE
            screenMah += 5.0
            // In front one app for a while; the first ones more often.
            run(minOf(random.nextInt(APPS), random.nextInt(APPS)), 20_000L + random.nextInt(40_000))
        }
        for (app in 0 until APPS) if (random.nextInt(25 + 10 * app) == 0) run(app, random.nextInt(20_000).toLong())
        level -= (used() - before) / CAPACITY * 100
    }

    private fun run(app: Int, ms: Long) {
        cpuMs[app] += ms
        cpuMah[app] += ms / 60_000.0 * 4
    }

    private fun used() = screenMah + radioMah + idleMah + cpuMah.sum()

    private fun note(front: Boolean) {
        val now = START + minute * MINUTE
        val age = (minute - statsStart) * MINUTE
        val off = onBattery - screenOnMs
        val battery = BatteryLine(0, onBattery, onBattery, age, age, START + statsStart * MINUTE, off, off, CAPACITY.toLong(), 0, 0, 0)
        val misc = MiscLine(screenOnMs, 0, 0, 0, radioMs, radioMs, screenOnMs, 0, 0, 0, 0, 0, 0)
        val uids = (0 until APPS).associate { (FIRST_UID + it).let { uid -> uid to UidStats(uid, cpuUserMs = cpuMs[uid - FIRST_UID]) } }
        val percent = (used() / CAPACITY * 100).toInt()
        val block = CheckinBlock(
            36, uids.keys.associateWith { listOf("org.example.app$it") }, battery, misc,
            DischargeLine(percent, percent, 0, 0, used().toLong(), 0), null, emptyMap(), null, emptyList(), emptyList(), uids,
            SignalTimes(0, 0, onBattery),
        )
        val parts = mapOf("screen" to screenMah, "mobile_radio" to radioMah, "idle" to idleMah, "cpu" to cpuMah.sum())
        val usage = UsageDump(
            used(), true, parts, mapOf("screen" to screenMah, "cpu" to cpuMah.sum()),
            (0 until APPS).associate { FIRST_UID + it to mapOf("cpu" to cpuMah[it]) }, 0,
        )
        val taken = SnapshotData(
            now, level.toInt().coerceIn(1, 100), plugged, screenOn || front, Level.DEEP, null, emptyList(), emptyList(),
            elapsedMs = 100_000_000L + minute * MINUTE, bootId = "boot",
        )
        moments += Moment(taken, block, usage, front)
    }

    companion object {
        const val MINUTE = 60_000L
        const val DAY = 24L * 60
        const val CAPACITY = 4950.0
        private const val APPS = 12
        private const val FIRST_UID = 10_100
        /** Midnight in UTC. */
        const val START = 1_766_016_000_000L

        /** What the runs store that ask for the charge every [chargeGapMs] at most while the screen stays off. */
        fun carrying(moments: List<Moment>, chargeGapMs: Long): List<SnapshotData> {
            val out = ArrayList<SnapshotData>()
            var chargeAt = Long.MIN_VALUE / 2
            for (m in moments) {
                val previous = out.lastOrNull()
                val carried = if (m.front || previous == null || m.taken.timeMs - chargeAt >= chargeGapMs) null
                else m.block.carryCharge(previous, m.taken)
                if (carried == null) chargeAt = m.taken.timeMs
                out += carried?.let { (device, uids) -> m.taken.copy(device = device, uids = uids) } ?: m.full()
            }
            return out
        }

        /** What the runs store that leave out whole readings instead, for comparison. */
        fun skipping(moments: List<Moment>, gapMs: Long): List<SnapshotData> {
            val out = ArrayList<SnapshotData>()
            for (m in moments) {
                val previous = out.lastOrNull()
                val quiet = previous != null && !m.front && m.block.carryCharge(previous, m.taken) != null
                if (!quiet || m.taken.timeMs - previous!!.timeMs >= gapMs) out += m.full()
            }
            return out
        }
    }
}

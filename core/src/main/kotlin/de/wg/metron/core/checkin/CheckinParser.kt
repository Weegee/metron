// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.checkin

import java.io.BufferedReader
import java.io.Reader
import java.io.StringReader

/**
 * Parser for `dumpsys batterystats --checkin` (line format 9, checkin version 36; see docs/development/checkin-format.md).
 *
 * The text comes from another process and is treated as untrusted: the parser never throws on bad data,
 * caps line length and total size, ignores unknown types and extra fields, and counts the lines it drops.
 */
object CheckinParser {
    const val MAX_LINE_CHARS = 65_536
    const val MAX_TOTAL_CHARS = 33_554_432

    fun parse(text: String): CheckinDump = parse(StringReader(text))

    fun parse(reader: Reader): CheckinDump {
        val state = ParseState()
        val input = if (reader is BufferedReader) reader else BufferedReader(reader)
        var total = 0L
        val line = StringBuilder()
        var tooLong = false
        var sawAny = false
        while (true) {
            val c = input.read()
            if (c >= 0) {
                total++
                if (total > MAX_TOTAL_CHARS) break
            }
            if (c < 0 || c == '\n'.code) {
                if (tooLong) state.dropped++ else if (sawAny || line.isNotEmpty()) state.accept(line.toString().trimEnd('\r'))
                line.setLength(0)
                tooLong = false
                sawAny = false
                if (c < 0) break
                continue
            }
            sawAny = true
            if (tooLong) continue
            if (line.length >= MAX_LINE_CHARS) {
                tooLong = true
                line.setLength(0)
            } else {
                line.append(c.toChar())
            }
        }
        return state.finish()
    }
}

/** A field could not be read; the whole line is dropped. */
private class BadLine : RuntimeException() {
    override fun fillInStackTrace(): Throwable = this
}

private class Fields(private val f: List<String>, private val start: Int) {
    val size: Int get() = f.size - start
    fun has(i: Int) = i < size
    fun str(i: Int): String = if (has(i)) f[start + i] else throw BadLine()
    fun long(i: Int): Long = str(i).trim().toLongOrNull() ?: throw BadLine()
    fun int(i: Int): Int = str(i).trim().toIntOrNull() ?: throw BadLine()
    fun double(i: Int): Double = str(i).trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: throw BadLine()
    fun optLong(i: Int): Long? = if (has(i)) long(i) else null
    fun require(n: Int) {
        if (size < n) throw BadLine()
    }
}

private class UidBuilder(val uid: Int) {
    var stats = UidStats(uid)
    val wakelocks = ArrayList<Wakelock>()
    val alarms = ArrayList<NamedCount>()
    val jobs = ArrayList<JobStat>()
    val syncs = ArrayList<JobStat>()
    val sensors = ArrayList<SensorStat>()
    val processes = ArrayList<ProcessStat>()

    fun build() = stats.copy(
        wakelocks = wakelocks.toList(), wakeupAlarms = alarms.toList(), jobs = jobs.toList(),
        syncs = syncs.toList(), sensors = sensors.toList(), processes = processes.toList(),
    )
}

private class BlockBuilder(val version: Int?) {
    val packages = LinkedHashMap<Int, MutableList<String>>()
    var signal: SignalTimes? = null
    var battery: BatteryLine? = null
    var misc: MiscLine? = null
    var discharge: DischargeLine? = null
    var powerSummary: PowerSummary? = null
    val components = LinkedHashMap<String, Double>()
    var network: GlobalNetwork? = null
    val kernelWakelocks = ArrayList<KernelWakelock>()
    val wakeupReasons = ArrayList<WakeupReason>()
    val uids = LinkedHashMap<Int, UidBuilder>()

    fun uid(id: Int) = uids.getOrPut(id) { UidBuilder(id) }

    fun build() = CheckinBlock(
        checkinVersion = version,
        packagesByAppId = packages.mapValues { it.value.toList() },
        battery = battery, misc = misc, discharge = discharge, powerSummary = powerSummary,
        componentPowerMah = components.toMap(), globalNetwork = network,
        kernelWakelocks = kernelWakelocks.toList(), wakeupReasons = wakeupReasons.toList(),
        uids = uids.mapValues { it.value.build() }, signal = signal,
    )
}

private val KNOWN_TYPES = setOf(
    "vers", "uid", "bt", "gn", "sgt", "m", "dc", "kwl", "wr", "pws", "pwi", "nt", "wfl", "awl", "wl",
    "sy", "jb", "sr", "fg", "fgs", "st", "cpu", "pr", "wua",
)

private class ParseState {
    val blocks = ArrayList<BlockBuilder>()
    var dropped = 0

    fun accept(line: String) {
        if (line.isBlank()) return
        if (!line.startsWith("9,")) {
            dropped++
            return
        }
        // The first four fields are never quoted. Most lines are of no known type and need not be split up.
        val second = line.indexOf(',', 2)
        val third = if (second < 0) -1 else line.indexOf(',', second + 1)
        val uid = if (third < 0) null else line.substring(2, second).trim().toIntOrNull()
        if (uid == null) {
            dropped++
            return
        }
        val end = line.indexOf(',', third + 1).let { if (it < 0) line.length else it }
        val type = line.substring(third + 1, end)
        if (type !in KNOWN_TYPES) return
        val f = Fields(splitCheckinLine(line), 4)
        try {
            if (type == "vers") {
                f.require(1)
                blocks += BlockBuilder(f.int(0))
                return
            }
            // Check all fields before a version-less block is created for a line before the first `vers`.
            val block = blocks.lastOrNull() ?: BlockBuilder(null)
            apply(block, uid, type, f)
            if (blocks.isEmpty()) blocks += block
        } catch (_: BadLine) {
            dropped++
        }
    }

    private fun apply(b: BlockBuilder, uid: Int, type: String, f: Fields) {
        when (type) {
            "uid" -> {
                f.require(2)
                val appId = f.int(0)
                val name = f.str(1)
                b.packages.getOrPut(appId) { ArrayList() }.let { if (name !in it) it += name }
            }
            "bt" -> {
                f.require(9)
                b.battery = BatteryLine(
                    startCount = if (f.str(0).trim() == "N/A") null else f.long(0),
                    batteryRealtimeMs = f.long(1), batteryUptimeMs = f.long(2),
                    totalRealtimeMs = f.long(3), totalUptimeMs = f.long(4), startClockTimeMs = f.long(5),
                    screenOffRealtimeMs = f.long(6), screenOffUptimeMs = f.long(7), estimatedCapacityMah = f.long(8),
                    minLearnedCapacityUah = f.optLong(9), maxLearnedCapacityUah = f.optLong(10), screenDozeMs = f.optLong(11),
                )
            }
            "sgt" -> {
                f.require(5)
                val levels = (0 until f.size).map { f.long(it) }
                if (levels.any { it < 0 }) throw BadLine()
                b.signal = SignalTimes(levels[0], levels[1], levels.sum())
            }
            "gn" -> {
                f.require(4)
                b.network = GlobalNetwork(f.long(0), f.long(1), f.long(2), f.long(3))
            }
            "m" -> {
                f.require(11)
                b.misc = MiscLine(
                    screenOnMs = f.long(0), phoneOnMs = f.long(1), fullWakelockMs = f.long(2), partialWakelockMs = f.long(3),
                    mobileRadioActiveMs = f.long(4), mobileRadioActiveAdjustedMs = f.long(5), interactiveMs = f.long(6),
                    powerSaveModeMs = f.long(7), connectivityChanges = f.long(8), deepIdleMs = f.long(9), deepIdleCount = f.long(10),
                    lightIdleMs = f.optLong(15), lightIdleCount = f.optLong(16),
                )
            }
            "dc" -> {
                f.require(4)
                b.discharge = DischargeLine(f.int(0), f.int(1), f.int(2), f.int(3), f.optLong(4), f.optLong(5))
            }
            "kwl" -> {
                f.require(3)
                b.kernelWakelocks += KernelWakelock(f.str(0), f.long(1), f.long(2), f.optLong(4))
            }
            "wr" -> {
                f.require(3)
                b.wakeupReasons += WakeupReason(f.str(0), f.long(1), f.long(2))
            }
            "pws" -> {
                f.require(4)
                b.powerSummary = PowerSummary(f.double(0), f.double(1), f.double(2), f.double(3))
            }
            "pwi" -> {
                f.require(2)
                val label = f.str(0)
                val mah = f.double(1)
                if (label == "uid") {
                    val isSystem = f.has(2) && f.str(2).trim() == "1"
                    val screen = if (f.has(3)) f.double(3) else null
                    val u = b.uid(uid)
                    u.stats = u.stats.copy(powerMah = mah, isSystemConsumer = isSystem, screenMah = screen)
                } else if (uid == 0) {
                    // A label can repeat (real dumps print `???` several times): add the values up.
                    b.components[label] = (b.components[label] ?: 0.0) + mah
                }
            }
            "nt" -> {
                f.require(10)
                val n = NetworkStat(
                    mobileRxBytes = f.long(0), mobileTxBytes = f.long(1), wifiRxBytes = f.long(2), wifiTxBytes = f.long(3),
                    mobileActiveMs = f.long(8), mobileActiveCount = f.long(9),
                    mobileBgRxBytes = f.optLong(14), mobileBgTxBytes = f.optLong(15),
                    wifiBgRxBytes = f.optLong(16), wifiBgTxBytes = f.optLong(17),
                )
                b.uid(uid).let { it.stats = it.stats.copy(network = n) }
            }
            "wfl" -> {
                f.require(4)
                val w = WifiStat(f.long(0), f.long(1), f.long(2), f.long(3), f.optLong(7))
                b.uid(uid).let { it.stats = it.stats.copy(wifi = w) }
            }
            "awl" -> {
                f.require(2)
                val total = f.long(0)
                val bg = f.long(1)
                b.uid(uid).let { it.stats = it.stats.copy(partialWakelockTotalMs = total, partialWakelockBackgroundMs = bg) }
            }
            "wl" -> b.uid(uid).wakelocks += wakelock(f)
            "sy" -> b.uid(uid).syncs += jobStat(f)
            "jb" -> b.uid(uid).jobs += jobStat(f)
            "sr" -> {
                f.require(4)
                b.uid(uid).sensors += SensorStat(f.int(0), f.long(1), f.long(2), f.long(3))
            }
            "fg" -> {
                f.require(1)
                val t = f.long(0)
                b.uid(uid).let { it.stats = it.stats.copy(foregroundActivityMs = t) }
            }
            "fgs" -> {
                f.require(1)
                val t = f.long(0)
                b.uid(uid).let { it.stats = it.stats.copy(foregroundServiceMs = t) }
            }
            "st" -> {
                f.require(7)
                val states = (0 until 7).map { f.long(it) }
                b.uid(uid).let { it.stats = it.stats.copy(processStateMs = states) }
            }
            "cpu" -> {
                f.require(2)
                val user = f.long(0)
                val system = f.long(1)
                b.uid(uid).let { it.stats = it.stats.copy(cpuUserMs = user, cpuSystemMs = system) }
            }
            "pr" -> {
                f.require(7)
                b.uid(uid).processes += ProcessStat(f.str(0), f.long(1), f.long(2), f.long(3), f.long(4), f.long(5), f.long(6))
            }
            "wua" -> {
                f.require(2)
                b.uid(uid).alarms += NamedCount(f.str(0), f.long(1))
            }
        }
    }

    /** `wl`: name, then groups of six fields `time,TYPE,count,current,max,total` for the types f, p, bp and w. */
    private fun wakelock(f: Fields): Wakelock {
        f.require(7)
        val name = f.str(0)
        var partial: List<Long>? = null
        var backgroundPartial = 0L
        var i = 1
        while (f.has(i + 5)) {
            val kind = f.str(i + 1).trim()
            val group = listOf(f.long(i), f.long(i + 2), f.long(i + 3), f.long(i + 4), f.long(i + 5))
            when (kind) {
                "p" -> partial = group
                "bp" -> backgroundPartial = group[0]
            }
            i += 6
        }
        val p = partial ?: listOf(0L, 0L, 0L, 0L, 0L)
        return Wakelock(name, partialMs = p[0], partialCount = p[1], partialMaxMs = p[3], backgroundPartialMs = backgroundPartial)
    }

    private fun jobStat(f: Fields): JobStat {
        f.require(5)
        return JobStat(f.str(0), f.long(1), f.long(2), f.long(3), f.long(4))
    }

    fun finish() = CheckinDump(blocks.map { it.build() }, dropped)
}

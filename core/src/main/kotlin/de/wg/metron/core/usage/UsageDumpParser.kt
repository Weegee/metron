// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.usage

/**
 * Charge in mAh per power component, as `dumpsys batterystats --usage` names them, counted on battery only:
 * the two "on battery" sections (screen on, screen off) added up. See docs/development/usage-format.md.
 * A component that Global names only for time on the charger stands in [deviceMah] with 0.
 */
data class UsageDump(
    /** What the battery really gave out, the lower end when Android names a range. */
    val actualDrainMah: Double?,
    /** false when nothing is split by power state (older Android): then there is no battery-only value. */
    val hasPowerStates: Boolean,
    /** Whole device per component. */
    val deviceMah: Map<String, Double>,
    /** The part of [deviceMah] that is billed to a UID. */
    val appsMah: Map<String, Double>,
    val uidMah: Map<Int, Map<String, Double>>,
    val droppedLines: Int,
    /** Whole device with the screen off or dozing, all components added up; null without such a section. */
    val screenOffMah: Double? = null,
)

/**
 * The text comes from another process and is treated as untrusted: the parser never throws on bad data, caps
 * line length, total size and the number of entries, and counts the lines it drops.
 */
object UsageDumpParser {
    const val MAX_LINE_CHARS = 65_536
    const val MAX_TOTAL_CHARS = 33_554_432
    const val MAX_UIDS = 5_000
    const val MAX_COMPONENTS = 100
    private const val MAX_MAH = 10_000_000.0

    private const val HEADER = "Estimated power use (mAh):"
    private val DRAIN = Regex("""actual drain: ([0-9]{1,9}(?:\.[0-9]{1,12})?)""")
    private val STATE = Regex("""^\(([^)]{0,80})\)(.*)$""")
    private val GLOBAL_LINE = Regex("""^([^:]{1,64}): ([0-9.]{1,24}) apps: ([0-9.]{1,24})(?: .*)?$""")
    private val UID_LINE = Regex("""^UID ([0-9a-z]{1,20}): .*$""")
    private val UID_NAME = Regex("""^u([0-9]{1,4})(ai|a|i|s)([0-9]{1,6})$""")
    private val COMPONENT = Regex("""(?<![^ ])([^ =()]{1,64})=([0-9.]{1,24})(?![^ ])""")

    private enum class Section { BEFORE, HEAD, GLOBAL, UID, OTHER }

    /** null when the text has no power estimate at all, for example an error message. */
    fun parse(text: String): UsageDump? {
        var section = Section.BEFORE
        var onBattery = false
        var powerStates = false
        var screenOff = false
        var screenOffMah: Double? = null
        var drain: Double? = null
        var uid = 0
        var dropped = 0
        val device = LinkedHashMap<String, Double>()
        val apps = LinkedHashMap<String, Double>()
        val uids = LinkedHashMap<Int, LinkedHashMap<String, Double>>()

        fun add(map: MutableMap<String, Double>, name: String, value: Double) {
            if (name in map || map.size < MAX_COMPONENTS) map[name] = (map[name] ?: 0.0) + value
        }

        for (raw in text.take(MAX_TOTAL_CHARS).lineSequence()) {
            if (raw.length > MAX_LINE_CHARS) {
                dropped++
                continue
            }
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (section == Section.BEFORE) {
                if (line == HEADER) section = Section.HEAD
                continue
            }
            val state = STATE.matchEntire(line)
            when {
                line == "Global" -> {
                    section = Section.GLOBAL
                    onBattery = false
                    screenOff = false
                }
                line.startsWith("UID ") -> {
                    val parsed = UID_LINE.matchEntire(line)?.let { uidOf(it.groupValues[1]) }
                    if (parsed == null || (parsed !in uids && uids.size >= MAX_UIDS)) {
                        dropped++
                        section = Section.OTHER
                    } else {
                        uid = parsed
                        uids.getOrPut(uid) { LinkedHashMap() }
                        section = Section.UID
                    }
                }
                line.startsWith("User ") -> section = Section.OTHER
                section == Section.HEAD -> DRAIN.find(line)?.let { drain = number(it.groupValues[1]) }
                state != null -> {
                    val label = state.groupValues[1]
                    if ("on battery" in label) powerStates = true
                    onBattery = "on battery" in label && "not on battery" !in label
                    screenOff = onBattery && "screen off" in label
                    if (screenOff && section == Section.GLOBAL && screenOffMah == null) screenOffMah = 0.0
                    if (onBattery && section == Section.UID) {
                        for (m in COMPONENT.findAll(state.groupValues[2])) {
                            val name = m.groupValues[1]
                            // "name:state" is a part of "name": adding both would count it twice.
                            if (':' in name) continue
                            val value = number(m.groupValues[2]) ?: continue
                            add(uids.getValue(uid), name, value)
                        }
                    }
                }
                section == Section.GLOBAL && !onBattery -> {
                    // Not counted, but named: Android leaves out only what it estimates as 0 mAh in every state.
                    GLOBAL_LINE.matchEntire(line)?.let { add(device, it.groupValues[1], 0.0) }
                }
                section == Section.GLOBAL -> {
                    val m = GLOBAL_LINE.matchEntire(line)
                    val total = m?.let { number(it.groupValues[2]) }
                    val billed = m?.let { number(it.groupValues[3]) }
                    if (m == null || total == null || billed == null) {
                        dropped++
                    } else {
                        add(device, m.groupValues[1], total)
                        add(apps, m.groupValues[1], billed)
                        // "reattributed" only moves charge from one consumer to another.
                        if (screenOff && m.groupValues[1] != "reattributed") screenOffMah = (screenOffMah ?: 0.0) + total
                    }
                }
            }
        }
        if (section == Section.BEFORE) return null
        return UsageDump(drain, powerStates, device, apps, uids.filterValues { it.isNotEmpty() }, dropped, screenOffMah)
    }

    private fun number(text: String): Double? = text.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 && it <= MAX_MAH }

    /** The UID behind `1000`, `u0a188`, `u10a188`, `u0i5` or `u10s1000` (UserHandle.formatUid). */
    private fun uidOf(token: String): Int? {
        if (token.all { it.isDigit() }) return token.toIntOrNull()?.takeIf { it >= 0 }
        val m = UID_NAME.matchEntire(token) ?: return null
        val number = m.groupValues[3].toInt()
        val appId = number + when (m.groupValues[2]) {
            "a" -> 10_000
            "ai" -> 90_000
            "i" -> 99_000
            else -> 0
        }
        if (appId >= 100_000) return null
        return m.groupValues[1].toInt() * 100_000 + appId
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

/** What stands behind the name of a kernel wakelock or a wakeup reason. */
enum class WakeCause { APPS, SCREEN, ANDROID, SLEEP_DELAY, TIMER, MODEM, WIFI, BLUETOOTH, POWER_BUTTON, BATTERY_GAUGE }

/**
 * Names with the same [causes]. No causes and not [aborted] means that Metron cannot explain the name; such a name
 * stands alone. [aborted]: the phone did not get to sleep in the first place.
 */
data class WakeGroup(val causes: List<WakeCause>, val aborted: Boolean, val value: Long, val names: List<Pair<String, Long>>) {
    val known get() = causes.isNotEmpty() || aborted
}

/**
 * There is no public catalogue of these names; drivers choose them. Every rule here was read in the source that
 * creates the name: Android's PowerManagerService and SystemSuspend, the Linux alarm timer and RTC, Google's modem
 * (cpif), Wi-Fi (bcmdhd) and battery drivers, and the table of Battery Historian for Qualcomm phones. A name that
 * no source explains gets no rule.
 */
object WakeNames {
    private val rules = listOf(
        "PowerManagerService.WakeLocks" to WakeCause.APPS,
        "PowerManagerService.Display" to WakeCause.SCREEN,
        "PowerManagerService.(?!WakeLocks|Display)" to WakeCause.ANDROID,
        ":system_server" to WakeCause.ANDROID,
        "SuspendControl\\.\\w+SuspendDelay" to WakeCause.SLEEP_DELAY,
        "rtc[-_]alarm|\\balarmtimer\\b|\\brtc\\d+\\b" to WakeCause.TIMER,
        "\\bs5100_|\\bcp2ap_wakeup\\b|\\bumts_|\\boem_ipc\\d|\\brmnet|qcom,sm(d|sm)-modem|\\bmdm (status|errfatal|pbl)" to WakeCause.MODEM,
        "\\bwlan_\\w*wake\\b|\\bdhdpcie_host_wake\\b|\\bbcmsdh_sdmmc\\b|\\bmsm_pcie_host_wake\\b" to WakeCause.WIFI,
        "\\bbluetooth hostwake\\b" to WakeCause.BLUETOOTH,
        "\\bKEY_POWER\\b|\\bqpnp_kpdpwr_status\\b" to WakeCause.POWER_BUTTON,
        "\\bmax_fg_irq\\b|\\bmax170xx_battery\\b|\\bMAX17048_Alert\\b" to WakeCause.BATTERY_GAUGE,
    ).map { (pattern, cause) -> Regex(pattern) to cause }

    /** The causes in the order in which [name] mentions them; one reason can join several with a colon. */
    fun causes(name: String): List<WakeCause> =
        rules.mapNotNull { (rule, cause) -> rule.find(name)?.let { it.range.first to cause } }
            .sortedBy { it.first }.map { it.second }.distinct()

    /** Wakeups are counted once each, so the counts of a group add up. */
    fun reasons(counts: Map<String, Long>): List<WakeGroup> = group(counts) { it.sum() }

    /** Wakelocks are held at the same time, so of a group only the longest is certain. */
    fun wakelocks(durations: Map<String, Long>): List<WakeGroup> = group(durations) { it.max() }

    private fun group(all: Map<String, Long>, value: (List<Long>) -> Long): List<WakeGroup> =
        all.entries.filter { it.value > 0 }
            .groupBy { (name, _) ->
                val causes = causes(name)
                val aborted = name.startsWith("Abort:")
                Triple(causes, aborted, name.takeIf { causes.isEmpty() && !aborted })
            }
            .map { (key, names) ->
                WakeGroup(key.first, key.second, value(names.map { it.value }),
                    names.sortedByDescending { it.value }.map { it.key to it.value })
            }
            .sortedByDescending { it.value }
}

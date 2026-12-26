// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

/** What a part of the system is: software, a piece of the phone, or a rest nobody can name. */
enum class SystemGroup { ANDROID, HARDWARE, UNATTRIBUTED }

/** A part of the system; with [SystemPart.OTHER] the [component] says which one of the others. */
data class SystemPlace(val part: SystemPart, val component: String? = null)

/** Components of `--usage` that are a piece of the phone. Calls are here: they are the radio while talking. */
private val HARDWARE_COMPONENTS = setOf(
    COMPONENT_SCREEN, "display", "ambient_display", "cpu", "gpu", "tpu", "mobile_radio", "modem", "wifi", "bluetooth",
    "gnss", "audio", "video", "camera", "flashlight", "sensors", "memory", "phone",
)

/** Components that are the work of Android itself. */
private val ANDROID_COMPONENTS = setOf("wakelock", "system_services", "idle")

val SystemPlace.group: SystemGroup
    get() = when (part) {
        SystemPart.ANDROID_SYSTEM, SystemPart.IDLE -> SystemGroup.ANDROID
        SystemPart.UNATTRIBUTED -> SystemGroup.UNATTRIBUTED
        SystemPart.OTHER -> when (component?.lowercase()) {
            null, in HARDWARE_COMPONENTS -> SystemGroup.HARDWARE
            in ANDROID_COMPONENTS -> SystemGroup.ANDROID
            // A name only this phone's Android knows: guessing a group would claim more than is known.
            else -> SystemGroup.UNATTRIBUTED
        }
        else -> SystemGroup.HARDWARE
    }

val SystemReport.place: SystemPlace get() = SystemPlace(part, component)

/** Where the charge of the component [name] goes that no app was billed for. */
fun placeOf(name: String): SystemPlace =
    Analysis.USAGE_PARTS[name]?.let { SystemPlace(it) } ?: SystemPlace(SystemPart.OTHER, name)

/** The charge in [components] of an app that was used on the piece of the phone at [place]. */
fun usedOn(place: SystemPlace, components: Map<String, Double>): Double =
    components.entries.sumOf { (name, mah) -> if (placeOf(name) == place) mah else 0.0 }

/**
 * The parts with one row per component in place of [SystemPart.OTHER], by share; the shares add up to the same sum.
 * "Not attributed" stays last.
 */
fun systemRows(system: List<SystemReport>): List<SystemReport> = system.flatMap { report ->
    if (report.part != SystemPart.OTHER || report.components.isEmpty()) return@flatMap listOf(report)
    val whole = report.components.values.sum()
    report.components.map { (name, mah) ->
        SystemReport(SystemPart.OTHER, report.sharePercent?.takeIf { whole > 0 }?.let { it * mah / whole }, mah, null, component = name)
    }
}.sortedWith(
    compareBy<SystemReport> { it.part == SystemPart.UNATTRIBUTED }
        .thenByDescending { it.sharePercent ?: 0.0 }.thenByDescending { it.activeMs ?: 0L },
)

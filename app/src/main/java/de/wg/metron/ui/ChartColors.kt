// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import de.wg.metron.core.analysis.SystemPart

/**
 * The colours with a meaning: the same thing has the same colour in the lanes, the list symbols and the details.
 * Each is at least 3:1 against the surface and the lane track, and neighbouring lanes stay apart for people who
 * do not tell red from green (`ChartColorsTest`). Colour never stands alone: a label or symbol says the same.
 */
data class ChartColors(
    val screen: Color,
    /** Mobile radio, Wi-Fi, Bluetooth and data. */
    val data: Color,
    val cpu: Color,
    val gps: Color,
    val wakelock: Color,
    val alarms: Color,
    /** The battery level curve. */
    val battery: Color,
    /** The level curve while on the charger. */
    val charging: Color,
    /** The apps in the ring of where the power went; the bars of the app list have the same colour. */
    val apps: Color,
    /** Android itself in the ring. */
    val android: Color,
    /** What the ring does not name by itself. */
    val other: Color,
)

val LightChartColors = ChartColors(
    screen = Color(0xFF8A5A00), data = Color(0xFF0B57D0), cpu = Color(0xFFA83800), gps = Color(0xFF00796B),
    wakelock = Color(0xFFA0408A), alarms = Color(0xFFA5315F), battery = Color(0xFF3B6D11), charging = Color(0xFF00677D),
    apps = Color(0xFF8E4962), android = Color(0xFF4F5B6E), other = Color(0xFF7A7174),
)

val DarkChartColors = ChartColors(
    screen = Color(0xFFF2C14E), data = Color(0xFF90CAF9), cpu = Color(0xFFFF8A75), gps = Color(0xFF80CBC4),
    wakelock = Color(0xFFBA85F0), alarms = Color(0xFFF48FB1), battery = Color(0xFF8BD98B), charging = Color(0xFF4DD0E1),
    apps = Color(0xFFFFB1C8), android = Color(0xFFAFC0D9), other = Color(0xFF9E9194),
)

val LocalChartColors = staticCompositionLocalOf { LightChartColors }

fun ChartColors.of(lane: LaneKind): Color = when (lane) {
    LaneKind.SCREEN -> screen
    LaneKind.CELL, LaneKind.NETWORK -> data
    LaneKind.CPU -> cpu
    LaneKind.GPS -> gps
    LaneKind.WAKELOCK -> wakelock
    LaneKind.ALARMS -> alarms
}

/** Null for the parts without a meaning colour; they keep the neutral one. */
fun ChartColors.of(part: SystemPart): Color? = when (part) {
    SystemPart.SCREEN -> screen
    SystemPart.CELL, SystemPart.WIFI, SystemPart.BLUETOOTH -> data
    SystemPart.GNSS -> gps
    // A gap between measurement and estimates: grey, so that it does not look like the largest consumer.
    SystemPart.UNATTRIBUTED -> other
    else -> null
}

/** The colour of a power component of `--usage`, by the same meanings. */
fun ChartColors.ofComponent(name: String): Color? = when (name.lowercase()) {
    "screen", "display", "ambient_display" -> screen
    "mobile_radio", "modem", "wifi", "bluetooth" -> data
    "cpu" -> cpu
    "gnss" -> gps
    "wakelock" -> wakelock
    else -> null
}

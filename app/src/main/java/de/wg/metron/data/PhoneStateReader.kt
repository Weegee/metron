// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.hardware.display.DisplayManager
import android.provider.Settings
import android.view.Display
import de.wg.metron.core.tips.PhoneState
import de.wg.metron.core.tips.TipLimits

/** The three tables of Android's settings. */
enum class SettingsTable { SYSTEM, SECURE, GLOBAL }

/** The rate of the display mode in use, and the highest one at the same resolution. */
data class DisplayRates(val currentHz: Double?, val maxHz: Double?)

/**
 * The settings the tips look at, readable without any permission: Android marks each of these keys as readable for
 * every app. A value that cannot be told is null, never a guess. Android's Settings.java names no value that a missing
 * key means on every phone, so a missing key is null too.
 */
class PhoneStateReader(
    private val context: Context,
    private val setting: (SettingsTable, String) -> String? = { table, key -> read(context, table, key) },
    private val displayRates: () -> DisplayRates? = { rates(context) },
    private val alwaysOnAvailable: () -> Boolean? = ::alwaysOnDisplayAvailable,
) {
    fun read(): PhoneState = reading().first

    /**
     * For noting changes. Without a chosen peak rate, the rate of the display mode stands in for it, and a low one may
     * be no setting at all: the display slows down with the screen off or to save power. So only a high rate counts
     * then.
     */
    fun readForChanges(): PhoneState {
        val (state, fromMode) = reading()
        val low = state.peakRefreshHz?.let { it < TipLimits.REFRESH_FROM_HZ } == true
        return if (fromMode && low) state.copy(peakRefreshHz = null) else state
    }

    /** The state, and whether its peak rate is that of the display mode. */
    private fun reading(): Pair<PhoneState, Boolean> {
        val available = alwaysOnAvailable()
        val rates = displayRates()
        val peak = value(SettingsTable.SYSTEM, "peak_refresh_rate")
        val state = PhoneState(
            alwaysOn = if (available == true) flag(SettingsTable.SECURE, "doze_always_on") else null,
            // Only a missing key lets the mode stand in; one that cannot be read or understood stays unknown.
            peakRefreshHz = if (peak.missing) rates?.currentHz else chosenPeak(peak.text, rates?.maxHz),
            maxRefreshHz = rates?.maxHz,
            brightnessShare = value(SettingsTable.SYSTEM, "screen_brightness").text?.toIntOrNull()
                // Some makers count further than Android's 255: what such a value means is not known.
                ?.takeIf { it in 0..BRIGHTEST }?.let { it.toDouble() / BRIGHTEST },
            brightnessAuto = flag(SettingsTable.SYSTEM, "screen_brightness_mode"),
            darkTheme = darkTheme(),
            // Only an OLED panel can show an always-on display; without one it may or may not be OLED.
            oled = if (available == true) true else null,
            screenTimeoutMs = value(SettingsTable.SYSTEM, "screen_off_timeout").text?.toLongOrNull()?.takeIf { it > 0 },
            wifiScanAlways = flag(SettingsTable.GLOBAL, "wifi_scan_always_enabled"),
            bluetoothScanAlways = flag(SettingsTable.GLOBAL, "ble_scan_always_enabled"),
        )
        return state to peak.missing
    }

    /** [missing]: the key is not set, as opposed to one that could not be read. */
    private class Value(val text: String?, val missing: Boolean)

    private fun value(table: SettingsTable, key: String): Value = try {
        setting(table, key).let { Value(it, it == null) }
    } catch (_: SecurityException) {
        Value(null, false)
    }

    private fun flag(table: SettingsTable, key: String): Boolean? = when (value(table, key).text) {
        "0" -> false
        "1" -> true
        else -> null
    }

    /** As Settings.java says of the key: infinite means the highest rate the display can do. */
    private fun chosenPeak(text: String?, maxHz: Double?): Double? {
        val hz = text?.toDoubleOrNull()?.takeIf { it > 0 } ?: return null
        return if (hz.isInfinite()) maxHz else hz
    }

    /**
     * Null on a schedule, where the theme of the moment says nothing about the choice, and when the theme is not the one
     * chosen, as with the power saver, which makes it dark.
     */
    private fun darkTheme(): Boolean? {
        val shown = when (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
            Configuration.UI_MODE_NIGHT_YES -> true
            Configuration.UI_MODE_NIGHT_NO -> false
            else -> return null
        }
        return when (context.getSystemService(UiModeManager::class.java)?.nightMode) {
            UiModeManager.MODE_NIGHT_YES -> true.takeIf { shown }
            UiModeManager.MODE_NIGHT_NO -> false.takeUnless { shown }
            else -> null
        }
    }

    private companion object {
        const val BRIGHTEST = 255

        fun read(context: Context, table: SettingsTable, key: String): String? {
            val resolver = context.contentResolver
            return when (table) {
                SettingsTable.SYSTEM -> Settings.System.getString(resolver, key)
                SettingsTable.SECURE -> Settings.Secure.getString(resolver, key)
                SettingsTable.GLOBAL -> Settings.Global.getString(resolver, key)
            }
        }

        fun rates(context: Context): DisplayRates? {
            val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
                ?: return null
            val mode = display.mode
            val highest = display.supportedModes
                .filter { it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight }
                .maxOfOrNull { it.refreshRate }
            fun hz(rate: Float?) = rate?.takeIf { it > 0 && it.isFinite() }?.toDouble()
            return DisplayRates(hz(mode.refreshRate), hz(highest))
        }
    }
}

/** What the maker of the phone set for Android itself; null when this Android has no such resource. */
private fun alwaysOnDisplayAvailable(): Boolean? {
    val system = Resources.getSystem()
    val id = system.getIdentifier("config_dozeAlwaysOnDisplayAvailable", "bool", "android")
    return if (id == 0) null else system.getBoolean(id)
}

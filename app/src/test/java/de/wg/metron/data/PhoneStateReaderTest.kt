// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.app.UiModeManager
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.core.tips.PhoneState
import de.wg.metron.data.SettingsTable.GLOBAL
import de.wg.metron.data.SettingsTable.SECURE
import de.wg.metron.data.SettingsTable.SYSTEM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PhoneStateReaderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val present = mapOf(
        (SECURE to "doze_always_on") to "1",
        (SYSTEM to "peak_refresh_rate") to "90.0",
        (SYSTEM to "screen_brightness") to "51",
        (SYSTEM to "screen_brightness_mode") to "0",
        (SYSTEM to "screen_off_timeout") to "30000",
        (GLOBAL to "wifi_scan_always_enabled") to "1",
        (GLOBAL to "ble_scan_always_enabled") to "0",
    )
    private val reads = ArrayList<String>()

    private fun reader(
        values: Map<Pair<SettingsTable, String>, String> = present,
        rates: DisplayRates? = DisplayRates(60.0, 120.0),
        available: Boolean? = true,
        unreadable: Boolean = false,
    ) = PhoneStateReader(
        context,
        setting = { table, key ->
            reads += key
            if (unreadable) throw SecurityException("invented")
            values[table to key]
        },
        displayRates = { rates },
        alwaysOnAvailable = { available },
    )

    private fun night(shown: Boolean, chosen: Int) {
        context.getSystemService(UiModeManager::class.java).nightMode = chosen
        RuntimeEnvironment.setQualifiers(if (shown) "+night" else "+notnight")
    }

    @Test
    fun everyKeyPresent() {
        night(shown = false, chosen = UiModeManager.MODE_NIGHT_NO)
        val expected = PhoneState(
            alwaysOn = true, peakRefreshHz = 90.0, maxRefreshHz = 120.0, brightnessShare = 0.2,
            brightnessAuto = false, darkTheme = false, oled = true, screenTimeoutMs = 30_000,
            wifiScanAlways = true, bluetoothScanAlways = false,
        )
        assertEquals(expected, reader().read())
        assertEquals("one read per key", reads.distinct(), reads)
    }

    @Test
    fun theSettingsOfAndroidAreRead() {
        val resolver = context.contentResolver
        Settings.Secure.putString(resolver, "doze_always_on", "0")
        Settings.System.putString(resolver, "peak_refresh_rate", "60.0")
        Settings.System.putString(resolver, "screen_brightness", "255")
        Settings.System.putString(resolver, "screen_brightness_mode", "1")
        Settings.System.putString(resolver, "screen_off_timeout", "600000")
        Settings.Global.putString(resolver, "wifi_scan_always_enabled", "0")
        Settings.Global.putString(resolver, "ble_scan_always_enabled", "1")
        val state = PhoneStateReader(context, alwaysOnAvailable = { true }).read()
        assertEquals(false, state.alwaysOn)
        assertEquals(60.0, state.peakRefreshHz!!, 0.0)
        assertEquals(1.0, state.brightnessShare!!, 0.0)
        assertEquals(true, state.brightnessAuto)
        assertEquals(600_000L, state.screenTimeoutMs)
        assertEquals(false, state.wifiScanAlways)
        assertEquals(true, state.bluetoothScanAlways)
    }

    @Test
    fun aMissingKeyIsUnknownAndThePeakIsThatOfTheMode() {
        val state = reader(values = emptyMap()).read()
        assertNull(state.alwaysOn)
        assertEquals(60.0, state.peakRefreshHz!!, 0.0)
        assertNull(state.brightnessShare)
        assertNull(state.brightnessAuto)
        assertNull(state.screenTimeoutMs)
        assertNull(state.wifiScanAlways)
        assertNull(state.bluetoothScanAlways)
    }

    @Test
    fun anUnreadableKeyIsUnknown() {
        val state = reader(unreadable = true).read()
        assertNull(state.alwaysOn)
        assertNull(state.peakRefreshHz)
        assertNull(state.brightnessShare)
        assertNull(state.brightnessAuto)
        assertNull(state.screenTimeoutMs)
        assertNull(state.wifiScanAlways)
        assertNull(state.bluetoothScanAlways)
    }

    @Test
    fun garbageIsUnknown() {
        for (garbage in listOf("", "on", "-1", "NaN")) {
            val state = reader(values = present.mapValues { garbage }).read()
            assertNull(garbage, state.alwaysOn)
            assertNull(garbage, state.peakRefreshHz)
            assertNull(garbage, state.brightnessShare)
            assertNull(garbage, state.brightnessAuto)
            assertNull(garbage, state.screenTimeoutMs)
            assertNull(garbage, state.wifiScanAlways)
            assertNull(garbage, state.bluetoothScanAlways)
        }
        // A maker that counts the brightness further than 255.
        assertNull(reader(values = mapOf((SYSTEM to "screen_brightness") to "2047")).read().brightnessShare)
    }

    @Test
    fun anInfinitePeakIsTheHighestRate() {
        val values = mapOf((SYSTEM to "peak_refresh_rate") to "Infinity")
        assertEquals(120.0, reader(values).read().peakRefreshHz!!, 0.0)
        assertNull(reader(values, rates = null).read().peakRefreshHz)
    }

    @Test
    fun alwaysOnAndOledNeedTheDisplay() {
        for (available in listOf(false, null)) {
            val state = reader(available = available).read()
            assertNull(state.alwaysOn)
            assertNull(state.oled)
        }
        assertEquals(false, "doze_always_on" in reads)
    }

    @Test
    fun aLowRateOfTheModeIsNoChange() {
        assertNull(reader(values = emptyMap()).readForChanges().peakRefreshHz)
        val high = reader(values = emptyMap(), rates = DisplayRates(120.0, 120.0)).readForChanges()
        assertEquals(120.0, high.peakRefreshHz!!, 0.0)
        val chosen = mapOf((SYSTEM to "peak_refresh_rate") to "60")
        assertEquals(60.0, reader(chosen).readForChanges().peakRefreshHz!!, 0.0)
    }

    @Test
    fun theDarkThemeIsUnknownOnAScheduleOrWhenForced() {
        night(shown = true, chosen = UiModeManager.MODE_NIGHT_YES)
        assertEquals(true, reader().read().darkTheme)
        night(shown = true, chosen = UiModeManager.MODE_NIGHT_NO)
        assertNull(reader().read().darkTheme)
        night(shown = true, chosen = UiModeManager.MODE_NIGHT_AUTO)
        assertNull(reader().read().darkTheme)
        night(shown = false, chosen = UiModeManager.MODE_NIGHT_CUSTOM)
        assertNull(reader().read().darkTheme)
    }

    @Test
    fun thePhonesOwnDisplayAndResourcesAreRead() {
        val state = PhoneStateReader(context).read()
        assertEquals(state.maxRefreshHz, state.peakRefreshHz)
        assertNull(state.oled)
    }
}

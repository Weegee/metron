// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.setup

import android.app.Application
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The three switches are read from the global settings. */
@RunWith(RobolectricTestRunner::class)
class PhoneSwitchesTest {
    private val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver

    private fun put(key: String, value: Int) = Settings.Global.putInt(resolver, key, value)

    @Test
    fun offIsUnknownWhileThePhoneHidesItsDeveloperOptions() {
        for (key in listOf(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, Settings.Global.ADB_ENABLED, ADB_WIFI)) {
            Settings.Global.putString(resolver, key, null)
        }
        assertEquals(Switches(options = null, usb = null, wifi = null), readSwitches(resolver))
        for (key in listOf(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, Settings.Global.ADB_ENABLED, ADB_WIFI)) put(key, 0)
        assertEquals(Switches(options = null, usb = null, wifi = null), readSwitches(resolver))
    }

    @Test
    fun eachSwitchIsReadOnItsOwn() {
        put(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1)
        put(Settings.Global.ADB_ENABLED, 0)
        put(ADB_WIFI, 0)
        assertEquals(Switches(options = true, usb = false, wifi = false), readSwitches(resolver))
        put(Settings.Global.ADB_ENABLED, 1)
        assertEquals(Switches(options = true, usb = true, wifi = false), readSwitches(resolver))
        put(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0)
        put(ADB_WIFI, 1)
        assertEquals(Switches(options = null, usb = true, wifi = true), readSwitches(resolver))
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CapacityListTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aPhoneIsFoundByDeviceAndModel() {
        assertEquals(5050, CapacityList.of(context, "husky", "Pixel 8 Pro"))
        assertEquals(5000, CapacityList.of(context, "e3q", "SM-S928B"))
        assertNull(CapacityList.of(context, "husky", "Pixel 8"))
        assertNull(CapacityList.of(context, "emu64xa", "sdk_gphone64_x86_64"))
    }

    @Test
    fun aBatteryNotProvenForTwoRegionsIsLeftOut() {
        assertEquals(4610, CapacityList.of(context, "houji", "23127PN0CG"))
        // The Xiaomi 17: the Chinese one has another battery than the one sold elsewhere.
        assertNull(CapacityList.of(context, "pudding", "25113PN0EG"))
        assertNull(CapacityList.of(context, "pudding", "25113PN0EC"))
    }

    @Test
    fun everyLineIsAPhoneBattery() {
        val lines = context.assets.open(CapacityList.ASSET).bufferedReader().readLines()
        assertTrue(lines.size > 850)
        assertEquals(lines.size, lines.map { it.substringBeforeLast(',').lowercase() }.toSet().size)
        assertTrue(lines.filterNot { it.substringAfterLast(',').toIntOrNull() in 2000..12_000 }.isEmpty())
    }
}

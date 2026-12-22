// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.util.Xml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.StringReader

@RunWith(RobolectricTestRunner::class)
class DesignCapacityTest {
    private fun capacity(items: String) = AndroidLiveReader.designCapacity(
        Xml.newPullParser().apply { setInput(StringReader("<device name=\"Android\">$items</device>")) },
    )

    @Test
    fun readsTheCapacityOfTheProfile() {
        assertEquals(5022, capacity("<item name=\"screen.on\">80</item><item name=\"battery.capacity\">5022</item>"))
    }

    @Test
    fun placeholdersAndMissingItemsCountAsUnknown() {
        assertNull(capacity("<item name=\"battery.capacity\">1000</item>"))
        assertNull(capacity("<item name=\"battery.capacity\">many</item>"))
        assertNull(capacity("<item name=\"screen.on\">80</item>"))
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class SystemGroupsTest {
    private val other = SystemReport(SystemPart.OTHER, 20.0, 200.0, null,
        mapOf("phone" to 150.0, "system_services" to 30.0, "vendor_rail" to 20.0))
    private val system = listOf(
        SystemReport(SystemPart.UNATTRIBUTED, 40.0, 400.0, null), other, SystemReport(SystemPart.SCREEN, 10.0, 100.0, 60_000),
    )

    @Test
    fun everyOtherPartGetsItsOwnRowAndTheSumStays() {
        val rows = systemRows(system)
        assertEquals(listOf("phone", null, "system_services", "vendor_rail", null), rows.map { it.component })
        assertEquals(listOf(15.0, 10.0, 3.0, 2.0, 40.0), rows.map { it.sharePercent!! })
        assertEquals(system.sumOf { it.sharePercent!! }, rows.sumOf { it.sharePercent!! }, 1e-9)
        assertEquals(SystemPart.UNATTRIBUTED, rows.last().part)
    }

    @Test
    fun aRowStandsInOneGroup() {
        val groups = systemRows(system).associate { (it.component ?: it.part.name) to it.place.group }
        assertEquals(SystemGroup.HARDWARE, groups["phone"])
        assertEquals(SystemGroup.HARDWARE, groups["SCREEN"])
        assertEquals(SystemGroup.ANDROID, groups["system_services"])
        assertEquals(SystemGroup.UNATTRIBUTED, groups["vendor_rail"])
        assertEquals(SystemGroup.ANDROID, SystemPlace(SystemPart.IDLE).group)
    }

    @Test
    fun withoutSharesTheRowsHaveNone() {
        assertEquals(listOf(null, null, null), systemRows(listOf(other.copy(sharePercent = null))).map { it.sharePercent })
    }

    @Test
    fun whatAnAppUsedIsFoundUnderThePartItBelongsTo() {
        val app = mapOf("mobile_radio" to 5.0, "camera" to 7.0, "cpu" to 1.0)
        assertEquals(5.0, usedOn(SystemPlace(SystemPart.CELL), app), 0.0)
        assertEquals(7.0, usedOn(placeOf("camera"), app), 0.0)
        assertEquals(0.0, usedOn(SystemPlace(SystemPart.WIFI), app), 0.0)
    }
}

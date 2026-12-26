// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.analysis.SystemPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RingTest {
    private val apps = UiFixtures.deep.apps
    private val system = UiFixtures.deep.system

    @Test
    fun thePartsAddUpToTheSharesAndTheAppsMatchTheSwitchOfTheHistory() {
        val segments = ringSegments(apps, system)!!
        val shares = apps.sumOf { it.report.sharePercent ?: 0.0 } + system.sumOf { it.sharePercent ?: 0.0 }
        assertEquals(Math.round(shares).toInt(), segments.sumOf { it.percent })
        assertEquals(listSums(UiFixtures.deep)!!.first, segments.single { it.kind == RingKind.APPS }.percent)
        assertEquals(segments.map { it.kind }, segments.map { it.kind }.sorted())
    }

    @Test
    fun androidTheHardwareAndTheRestAreOnePartEach() {
        val segments = ringSegments(apps, system)!!.associate { it.kind to it.percent }
        val android = apps.filter { it.androidService }.sumOf { it.report.sharePercent ?: 0.0 } +
            system.filter { it.part == SystemPart.ANDROID_SYSTEM || it.part == SystemPart.IDLE }.sumOf { it.sharePercent ?: 0.0 }
        assertEquals(android, segments.getValue(RingKind.ANDROID).toDouble(), 1.0)
        assertEquals(22, segments[RingKind.HARDWARE])
        assertEquals(3, segments[RingKind.UNATTRIBUTED])
    }

    @Test
    fun theOtherPartsStandInTheirGroupsAndAddUpToTheRing() {
        val state = UiFixtures.deepOthers
        val sections = systemSections(state.apps, state.system).associateBy { it.kind }
        assertEquals(listOf("SCREEN", "CELL", "phone", "cpu", "WIFI").sorted(),
            sections.getValue(RingKind.HARDWARE).parts.map { it.component ?: it.part.name }.sorted())
        assertEquals(listOf("vendor_rail", null), sections.getValue(RingKind.UNATTRIBUTED).parts.map { it.component })
        val segments = ringSegments(state.apps, state.system)!!.associate { it.kind to it.percent }
        for ((kind, section) in sections) {
            val listed = (section.parts.mapNotNull { it.sharePercent } + section.services.mapNotNull { it.report.sharePercent }).sum()
            assertEquals(listed, segments.getValue(kind).toDouble(), 1.0)
        }
        assertEquals(100, segments.values.sum())
    }

    @Test
    fun withoutSharesThereIsNoRing() {
        assertNull(ringSegments(UiFixtures.usage.apps, emptyList()))
    }
}

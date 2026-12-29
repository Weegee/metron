// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.tips

import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SystemPlace
import org.junit.Assert.assertEquals
import org.junit.Test

class NowHintsTest {
    private val nothing = PhoneState(null, null, null, null, null, null, null, null, null, null)

    private fun screen(state: PhoneState) = NowHints.of(SystemPlace(SystemPart.SCREEN), state) { null }
    private fun cell(level: Int?) = NowHints.of(SystemPlace(SystemPart.CELL), nothing) { level }
    private fun ambient(on: Boolean?) =
        NowHints.of(SystemPlace(SystemPart.OTHER, "ambient_display"), nothing.copy(alwaysOn = on)) { null }

    @Test
    fun weakSignal() {
        assertEquals(listOf(NowHint.WeakSignal(1)), cell(1))
        assertEquals(emptyList<NowHint>(), cell(2))
        // No signal and unknown share this level.
        assertEquals(emptyList<NowHint>(), cell(0))
        assertEquals(emptyList<NowHint>(), cell(null))
    }

    @Test
    fun brightScreen() {
        val manual = nothing.copy(brightnessAuto = false)
        assertEquals(listOf(NowHint.Bright(75)), screen(manual.copy(brightnessShare = 0.75)))
        assertEquals(emptyList<NowHint>(), screen(manual.copy(brightnessShare = 0.74)))
        assertEquals(emptyList<NowHint>(), screen(manual))
        assertEquals(emptyList<NowHint>(), screen(manual.copy(brightnessShare = 1.0, brightnessAuto = true)))
        assertEquals(emptyList<NowHint>(), screen(manual.copy(brightnessShare = 1.0, brightnessAuto = null)))
    }

    @Test
    fun fastRefresh() {
        assertEquals(listOf(NowHint.FastRefresh(120)), screen(nothing.copy(peakRefreshHz = 120.0)))
        assertEquals(emptyList<NowHint>(), screen(nothing.copy(peakRefreshHz = 90.0)))
        assertEquals(emptyList<NowHint>(), screen(nothing.copy(peakRefreshHz = 120.0, maxRefreshHz = 60.0)))
        assertEquals(emptyList<NowHint>(), screen(nothing))
    }

    @Test
    fun alwaysOnDisplay() {
        assertEquals(listOf(NowHint.AlwaysOn), ambient(true))
        assertEquals(emptyList<NowHint>(), ambient(false))
        assertEquals(emptyList<NowHint>(), ambient(null))
    }
}

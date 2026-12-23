// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.tips

import de.wg.metron.core.advice.Proof
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TipTest {
    @Test
    fun everyKindStatesItsEvidence() {
        val proven = TipKind.entries.filter { it.evidence.proof == Proof.PROVEN }
        assertEquals(
            listOf(TipKind.ALWAYS_ON_DISPLAY, TipKind.REFRESH_RATE, TipKind.BRIGHTNESS, TipKind.DARK_THEME),
            proven,
        )
        proven.forEach { assertTrue(it.name, it.evidence.source.orEmpty().contains("https://")) }
    }

    @Test
    fun aTipWithoutProofNeverCarriesASaving() {
        TipKind.entries.filter { it.evidence.proof == Proof.NOT_PROVEN }.forEach {
            assertThrows(IllegalArgumentException::class.java) { Tip(it, Saving(1.0, 2.0)) }
        }
    }
}

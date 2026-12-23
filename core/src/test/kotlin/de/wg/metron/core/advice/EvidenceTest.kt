// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EvidenceTest {
    /** The constructor makes a kind state its evidence; this holds what it states. */
    @Test
    fun everyKindOfAdviceStatesItsEvidence() {
        AdviceKind.entries.forEach { kind ->
            val evidence = kind.evidence
            assertTrue(kind.name, evidence.proof != Proof.PROVEN || !evidence.source.isNullOrBlank())
        }
        assertEquals(AdviceKind.entries.toSet(), Metric.entries.map(::kindOf).toSet())
    }

    @Test
    fun aProvenSavingNeedsItsSource() {
        assertThrows(IllegalArgumentException::class.java) { Evidence(Proof.PROVEN) }
        assertThrows(IllegalArgumentException::class.java) { Evidence(Proof.PROVEN, " ") }
        assertEquals("https://example.org/study", Evidence(Proof.PROVEN, "https://example.org/study").source)
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

import de.wg.metron.core.analysis.FindingKind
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
        // Uninstalling and optimising follow from the rule, not from what was measured.
        val byRule = setOf(AdviceKind.UNINSTALL, AdviceKind.OPTIMISE)
        assertEquals(AdviceKind.entries.toSet(), Metric.entries.map(::kindOf).toSet() + byRule)
    }

    /** What was answered is told from the rule and the metric that are kept; a cause that decided is not. */
    @Test
    fun theActionOfAnAnsweredRecommendationIsTold() {
        assertEquals(AdviceKind.END_SERVICE, kindOf(Rule.FINDING, Metric.SERVICE))
        assertEquals(AdviceKind.END_SERVICE, kindOf(Rule.OFTEN_OVER, Metric.SERVICE))
        assertEquals(AdviceKind.UNINSTALL, kindOf(Rule.UNUSED, Metric.CPU))
        assertEquals(AdviceKind.OPTIMISE, kindOf(Rule.UNRESTRICTED, Metric.POWER_SHARE))
        assertEquals(null, kindOf(Rule.MORE_POWER, Metric.POWER))
        assertEquals(AdviceKind.DATA_OFF, FindingKind.BACKGROUND_DATA.action)
    }

    @Test
    fun aProvenSavingNeedsItsSource() {
        assertThrows(IllegalArgumentException::class.java) { Evidence(Proof.PROVEN) }
        assertThrows(IllegalArgumentException::class.java) { Evidence(Proof.PROVEN, " ") }
        assertEquals("https://example.org/study", Evidence(Proof.PROVEN, "https://example.org/study").source)
    }
}

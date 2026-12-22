// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PackageMemoryTest {
    /** As the package service counts: null when nothing changed since the given number. */
    private var changes = 0
    private var language = "en"
    private var asked = 0
    private val memory = PackageMemory({ since -> changes.takeIf { it > since } }, { language })

    private fun label(): String {
        memory.refresh()
        return memory.of("label:org.example.app") { "Name ${++asked}" }
    }

    @Test
    fun anAnswerIsAskedForAgainOnlyAfterAChange() {
        assertEquals("Name 1", label())
        assertEquals("Name 1", label())
        changes = 3
        assertEquals("Name 2", label())
        assertEquals("Name 2", label())
        language = "de"
        assertEquals("Name 3", label())
        assertEquals("Name 3", label())
    }

    @Test
    fun noAnswerIsAnAnswerToo() {
        var questions = 0
        repeat(2) { assertNull(memory.of<String?>("gone") { questions++; null }) }
        assertEquals(1, questions)
    }
}

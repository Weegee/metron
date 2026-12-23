// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PackageMemoryTest {
    /** As the package service counts: null when nothing changed since the given number. */
    private var changes = 0
    private var changed = setOf("org.example.app")
    private var language = "en"
    private var asked = 0
    private val memory = PackageMemory({ since -> changes.takeIf { it > since }?.let { PackageMemory.Changed(it, changed) } }, { language })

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

    /** An app that switches one of its parts on or off does so often; the names of all others stay. */
    @Test
    fun aChangeEndsOnlyTheAnswersItCanMakeWrong() {
        assertEquals("Name 1", label())
        memory.of("uid:10123") { "org.example.app" }
        memory.of("installed") { listOf("org.example.app") }
        memory.of("push:org.example.app") { true }
        changes = 1
        changed = setOf("org.example.other")
        assertEquals("Name 1", label())
        assertEquals(true, memory.of("push:org.example.app") { false })
        // Which package a number belongs to, and what is installed, any change may touch.
        assertEquals("org.example.new", memory.of("uid:10123") { "org.example.new" })
        assertEquals(emptyList<String>(), memory.of("installed") { emptyList<String>() })
    }

    @Test
    fun noAnswerIsAnAnswerToo() {
        var questions = 0
        repeat(2) { assertNull(memory.of<String?>("gone") { questions++; null }) }
        assertEquals(1, questions)
    }
}

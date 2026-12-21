// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.checkin

import java.io.File
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Reads a real dump from the phone when tools/probe.sh passes -Dmetron.liveDump=FILE; skipped otherwise.
 * Prints numbers only, never package names.
 */
class LiveDumpTest {
    @Test
    fun parsesThePhonesDump() {
        val path = System.getProperty("metron.liveDump").orEmpty()
        assumeTrue("no live dump given", path.isNotEmpty())
        val file = File(path)
        val lines = file.readLines().count { it.isNotBlank() }
        val dump = file.reader().use { CheckinParser.parse(it) }
        val current = dump.current
        assertNotNull(current)
        println("live dump: lines=$lines blocks=${dump.blocks.size} uids=${current!!.uids.size} dropped=${dump.droppedLines}")
        assertTrue(current.uids.isNotEmpty())
        assertTrue("dropped ${dump.droppedLines} of $lines lines", dump.droppedLines * 100 < lines)
    }
}

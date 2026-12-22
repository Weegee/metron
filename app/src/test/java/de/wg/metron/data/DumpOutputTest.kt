// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import de.wg.metron.data.shell.DumpOutput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DumpOutputTest {
    @Test
    fun refusalsAreRecognised() {
        for (line in listOf(
            "Permission Denial: can't dump BatteryStats from pid=1",
            "java.lang.SecurityException: nope",
            "Security exception: MATCH_ANY_USER flag requires INTERACT_ACROSS_USERS permission",
        )) assertEquals(line, DumpFailure.REFUSED, DumpOutput.failure("9,0,i,vers,36\n$line\n"))
    }

    @Test
    fun serviceErrorsAreRecognised() {
        for (line in listOf(
            "Can't find service: batterystats",
            "Error with service 'batterystats' while dumping: FAILED_TRANSACTION",
            "Failed to create pipe to dump service info for batterystats",
            "Error in poll while dumping service batterystats",
            "Failed to read while dumping service batterystats",
            "Failed to write while dumping service batterystats",
            "Error dumping service info: (Broken pipe) batterystats",
            "*** SERVICE 'batterystats' DUMP TIMEOUT (10000ms) EXPIRED ***",
        )) assertEquals(line, DumpFailure.SERVICE_ERROR, DumpOutput.failure(line))
    }

    @Test
    fun normalDumpPasses() {
        val text = javaClass.getResourceAsStream("/checkin/sample.txt")!!.reader().readText()
        assertNull(DumpOutput.failure(text))
    }
}

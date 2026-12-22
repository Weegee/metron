// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import de.wg.metron.data.shell.CommandId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandIdTest {
    @Test
    fun onlyTheTwoBatteryCommandsAreAllowed() {
        assertEquals(
            listOf(
                listOf("/system/bin/dumpsys", "batterystats", "--checkin"),
                listOf("/system/bin/dumpsys", "batterystats", "--usage"),
            ),
            CommandId.entries.map { it.argv },
        )
        assertEquals(CommandId.BATTERYSTATS_CHECKIN, CommandId.fromOrdinal(0))
        assertEquals(CommandId.BATTERYSTATS_USAGE, CommandId.fromOrdinal(1))
    }

    @Test
    fun unknownNumbersAreRefused() {
        assertNull(CommandId.fromOrdinal(99))
        assertNull(CommandId.fromOrdinal(-1))
    }
}

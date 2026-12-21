// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.checkin

import org.junit.Assert.assertEquals
import org.junit.Test

class CheckinLineTest {
    @Test
    fun quotedFieldKeepsItsComma() =
        assertEquals(listOf("9", "0", "l", "jb", "a,b", "5", "1", "0", "0"), splitCheckinLine("""9,0,l,jb,"a,b",5,1,0,0"""))

    @Test
    fun emptyFieldStays() = assertEquals(listOf("9", "0", "l", "x", "", "1"), splitCheckinLine("9,0,l,x,,1"))
}

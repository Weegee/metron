// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AccessStateTest {
    private fun state(
        usage: Boolean = false, dump: Boolean = false, stats: Boolean = false, users: Boolean = false,
        running: Boolean = false, permitted: Boolean = false,
    ) = AccessState(usage, dump, stats, users, shizukuInstalled = running, shizukuRunning = running, shizukuPermitted = permitted)

    @Test
    fun nothingGrantedIsBasic() {
        assertEquals(AccessLevel.BASIC, state().level)
        assertEquals(null, state().deepSource)
    }

    @Test
    fun usageAccessIsUsage() = assertEquals(AccessLevel.USAGE, state(usage = true).level)

    @Test
    fun allFourAdbGrantsAreDeep() {
        val s = state(dump = true, stats = true, users = true)
        assertEquals(AccessLevel.DEEP, s.level)
        assertEquals(DeepSource.ADB_GRANT, s.deepSource)
    }

    @Test
    fun partialAdbGrantsAreNotDeep() {
        assertEquals(AccessLevel.BASIC, state(dump = true, stats = true).level)
        assertEquals(AccessLevel.USAGE, state(usage = true, dump = true, users = true).level)
        assertEquals(AccessLevel.BASIC, state(stats = true, users = true).level)
    }

    @Test
    fun shizukuNeedsRunningAndPermission() {
        assertEquals(DeepSource.SHIZUKU, state(running = true, permitted = true).deepSource)
        assertEquals(AccessLevel.BASIC, state(running = true).level)
        assertEquals(AccessLevel.BASIC, state(permitted = true).level)
    }

    @Test
    fun adbComesBeforeShizuku() =
        assertEquals(DeepSource.ADB_GRANT, state(dump = true, stats = true, users = true, running = true, permitted = true).deepSource)

    @Test
    fun everyCombinationFollowsTheTable() {
        for (bits in 0 until 64) {
            val b = BooleanArray(6) { bits and (1 shl it) != 0 }
            val s = state(b[0], b[1], b[2], b[3], b[4], b[5])
            val adb = b[1] && b[2] && b[3]
            val shizuku = b[4] && b[5]
            val expected = when {
                adb || shizuku -> AccessLevel.DEEP
                b[0] -> AccessLevel.USAGE
                else -> AccessLevel.BASIC
            }
            assertEquals("bits $bits", expected, s.level)
        }
    }
}

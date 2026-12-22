// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WakeNamesTest {
    @Test
    fun namesOfDriversAndAndroidAreExplained() {
        val expected = mapOf(
            "PowerManagerService.WakeLocks" to listOf(WakeCause.APPS),
            "PowerManagerService.Display" to listOf(WakeCause.SCREEN),
            "PowerManagerService.Broadcasts" to listOf(WakeCause.ANDROID),
            "epolld36:system_server.[timerfd41:system_server]" to listOf(WakeCause.ANDROID),
            "SuspendControl.TotalSuspendDelay" to listOf(WakeCause.SLEEP_DELAY),
            "300 rtc-alarm0" to listOf(WakeCause.TIMER),
            "Abort: Device alarmtimer.1.auto failed to suspend: error -16" to listOf(WakeCause.TIMER),
            "400 cp2ap_wakeup" to listOf(WakeCause.MODEM),
            "Abort: Pending Wakeup Sources: rmnet2 s5100_wake_lock" to listOf(WakeCause.MODEM),
            "57 qcom,smd-modem" to listOf(WakeCause.MODEM),
            "479 dhdpcie_host_wake" to listOf(WakeCause.WIFI),
            "wlan_txfl_wake" to listOf(WakeCause.WIFI),
            "129 gpio-keys: KEY_POWER" to listOf(WakeCause.POWER_BUTTON),
            "300 rtc-alarm0:400 cp2ap_wakeup" to listOf(WakeCause.TIMER, WakeCause.MODEM),
            "-1 MAILBOX_AOCA322APx100" to emptyList(),
            "unknown" to emptyList(),
        )
        assertEquals(expected, expected.mapValues { (name, _) -> WakeNames.causes(name) })
    }

    @Test
    fun countsAddUpAndAbortedAttemptsStandApart() {
        val groups = WakeNames.reasons(
            mapOf("400 cp2ap_wakeup" to 300, "57 qcom,smd-modem" to 20, "Abort: Pending Wakeup Sources: s5100_wake_lock" to 23,
                "Abort: Last active Wakeup Source: NETLINK" to 5, "unknown" to 40, "rtc9x" to 2, "wlan_wake" to 0),
        )
        assertEquals(listOf(320L, 40L, 23L, 5L, 2L), groups.map { it.value })
        assertEquals(listOf(false, false, true, true, false), groups.map { it.aborted })
        assertEquals(listOf("400 cp2ap_wakeup" to 300L, "57 qcom,smd-modem" to 20L), groups[0].names)
        // Two names nobody explains are not the same thing.
        assertEquals(listOf("unknown", "rtc9x"), groups.filterNot { it.known }.map { it.names.single().first })
    }

    @Test
    fun wakelocksHeldAtTheSameTimeAreNotAddedUp() {
        val group = WakeNames.wakelocks(mapOf("wlan_rx_wake" to 70_000, "wlan_wake" to 90_000)).single()
        assertEquals(90_000L, group.value)
        assertFalse(group.aborted)
    }
}

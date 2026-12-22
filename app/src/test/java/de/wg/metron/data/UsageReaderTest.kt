// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowUsageStatsManager

@RunWith(RobolectricTestRunner::class)
class UsageReaderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun usageAccessMode(mode: Int) {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        shadowOf(appOps).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName, mode)
    }

    private fun allowUsageAccess() = usageAccessMode(AppOpsManager.MODE_ALLOWED)

    private fun event(type: Int, pkg: String, cls: String, time: Long) =
        ShadowUsageStatsManager.EventBuilder.buildEvent()
            .setEventType(type).setPackage(pkg).setClass(cls).setTimeStamp(time).build()

    @Test
    fun withoutUsageAccessItIsNull() {
        usageAccessMode(AppOpsManager.MODE_IGNORED)
        assertNull(UsageReader(context).appUsage(0, 1000))
        assertNull(NetworkReader(context).traffic(0, 1000))
    }

    @Test
    fun defaultModeFollowsThePermission() {
        usageAccessMode(AppOpsManager.MODE_DEFAULT)
        shadowOf(context as android.app.Application).denyPermissions(android.Manifest.permission.PACKAGE_USAGE_STATS)
        assertNull(UsageReader(context).appUsage(0, 1000))
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.PACKAGE_USAGE_STATS)
        assertEquals(true, UsageReader(context).appUsage(0, 1000) != null)
    }

    @Test
    fun foregroundServiceTimeAddsUpStartsAndStops() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        val start = UsageEvents.Event.FOREGROUND_SERVICE_START
        val stop = UsageEvents.Event.FOREGROUND_SERVICE_STOP
        // org.example.player: 1 000 to 4 000 and 6 000 to 7 000 = 4 000 ms.
        manager.addEvent(event(start, "org.example.player", "Svc", 1_000))
        manager.addEvent(event(stop, "org.example.player", "Svc", 4_000))
        manager.addEvent(event(start, "org.example.player", "Svc", 6_000))
        manager.addEvent(event(stop, "org.example.player", "Svc", 7_000))
        // org.example.sync: started at 8 000 and still running at 10 000 = 2 000 ms.
        manager.addEvent(event(start, "org.example.sync", "Svc", 8_000))
        val usage = UsageReader(context).appUsage(0, 10_000)!!.associateBy { it.packageName }
        assertEquals(4_000L, usage["org.example.player"]!!.foregroundServiceMs)
        assertEquals(2_000L, usage["org.example.sync"]!!.foregroundServiceMs)
    }
}

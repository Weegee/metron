// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class InstalledAppsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val apps = InstalledApps(context)

    private fun install(updatedMs: Long) = shadowOf(context.packageManager).installPackage(
        PackageInfo().apply {
            packageName = "org.example.notes"
            lastUpdateTime = updatedMs
            applicationInfo = ApplicationInfo().apply { packageName = "org.example.notes" }
        },
    )

    @Test
    fun theStateChangesWithWhatIsInstalled() {
        val before = apps.state()
        install(1_000)
        val installed = apps.state()
        assertNotEquals(before, installed)
        assertEquals(installed, apps.state())
        install(2_000)
        assertNotEquals(installed, apps.state())
        shadowOf(context.packageManager).deletePackage("org.example.notes")
        assertEquals(before, apps.state())
    }

    @Test
    fun aComponentSwitchedOffIsNoChange() {
        install(1_000)
        val before = apps.state()
        context.packageManager.setComponentEnabledSetting(
            ComponentName("org.example.notes", "org.example.notes.Receiver"),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
        )
        assertEquals(before, apps.state())
    }
}

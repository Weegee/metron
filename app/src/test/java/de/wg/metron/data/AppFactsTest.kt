// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** What the rules about unused and exempt apps ask Android about an app. */
@RunWith(RobolectricTestRunner::class)
class AppFactsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val live = AndroidLiveReader(context)

    private fun install(name: String, flagged: Int = 0) = shadowOf(context.packageManager).installPackage(
        PackageInfo().apply {
            packageName = name
            applicationInfo = ApplicationInfo().apply { packageName = name; flags = flagged }
        },
    )

    @Test
    fun systemAppsAreToldApartAndAnUnknownOneCountsAsOne() {
        install("org.example.own")
        install("org.example.android", ApplicationInfo.FLAG_SYSTEM)
        assertFalse(live.isSystemApp("org.example.own"))
        assertTrue(live.isSystemApp("org.example.android"))
        assertTrue(live.isSystemApp("uid:10001"))
    }

    @Test
    fun onlyAnAppWithAnEntryInTheLauncherHasAnIcon() {
        install("org.example.own")
        assertFalse(live.hasLauncherIcon("org.example.own"))
        val activity = ComponentName("org.example.own", "org.example.own.Main")
        val shadow = shadowOf(context.packageManager)
        shadow.addOrUpdateActivity(ActivityInfo().apply { packageName = activity.packageName; name = activity.className })
        shadow.addIntentFilterForActivity(activity, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        assertTrue(live.hasLauncherIcon("org.example.own"))
    }

    @Test
    fun theExemptionFromBatteryOptimisationIsRead() {
        val power = shadowOf(context.getSystemService(PowerManager::class.java))
        power.setIgnoringBatteryOptimizations("org.example.own", true)
        assertEquals(true, live.batteryExempt("org.example.own"))
        assertEquals(false, live.batteryExempt("org.example.other"))
    }

    @Test
    fun withoutAnyUsageNothingWasOnScreen() {
        assertEquals(emptySet<String>(), live.shownSince(0))
    }
}

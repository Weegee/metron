// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The battery page of an app is used where the phone has one, else the app info. */
@RunWith(RobolectricTestRunner::class)
class AppSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val pkg = context.packageName

    private fun addBatteryPage() {
        val page = ComponentName("com.android.settings", "com.android.settings.BatteryPage")
        val pm = shadowOf(context.packageManager)
        pm.addActivityIfNotPresent(page)
        pm.addIntentFilterForActivity(
            page,
            IntentFilter(AppSettings.ACTION_APP_BATTERY).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme("package")
            },
        )
    }

    private fun opened(open: (Activity) -> Unit = { AppSettings.open(it, pkg) }): String? {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        open(activity)
        return shadowOf(activity).nextStartedActivity?.action
    }

    private fun addSettings() {
        val page = ComponentName("com.android.settings", "com.android.settings.Settings")
        val pm = shadowOf(context.packageManager)
        pm.addActivityIfNotPresent(page)
        pm.addIntentFilterForActivity(page, IntentFilter(Settings.ACTION_SETTINGS).apply { addCategory(Intent.CATEGORY_DEFAULT) })
    }

    @Test
    fun aMissingPageOpensTheSettings() {
        shadowOf(context).checkActivities(true)
        addSettings()
        assertEquals(Settings.ACTION_SETTINGS, opened())
        assertEquals(Settings.ACTION_SETTINGS, opened { AppSettings.openUsageAccess(it) })
    }

    @Test
    fun withoutAnySettingsPageNothingHappens() {
        shadowOf(context).checkActivities(true)
        assertEquals(null, opened())
        assertEquals(null, opened { AppSettings.openUsageAccess(it) })
    }

    @Test
    fun withoutABatteryPageTheAppInfoOpens() {
        assertEquals(SettingsTarget.APP_INFO, AppSettings.target(context, pkg))
        assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", opened())
    }

    @Test
    fun withABatteryPageItOpens() {
        addBatteryPage()
        assertEquals(SettingsTarget.BATTERY, AppSettings.target(context, pkg))
        assertEquals(AppSettings.ACTION_APP_BATTERY, opened())
    }

    @Test
    fun anAppThatIsNotInstalledHasNoPage() {
        assertEquals(SettingsTarget.NONE, AppSettings.target(context, "org.example.gone"))
    }
}

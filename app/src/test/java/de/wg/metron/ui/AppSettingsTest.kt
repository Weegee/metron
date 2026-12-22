// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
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

    private fun opened(): String? {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        AppSettings.open(activity, pkg)
        return shadowOf(activity).nextStartedActivity.action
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

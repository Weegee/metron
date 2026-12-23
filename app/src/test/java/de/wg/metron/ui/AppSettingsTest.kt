// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import de.wg.metron.core.advice.FixPage
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Each page opens where the phone has it, else the next best one. */
@RunWith(RobolectricTestRunner::class)
class AppSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val pkg = context.packageName

    private fun add(action: String, data: Boolean = true, name: String = action) {
        val page = ComponentName("com.android.settings", "com.android.settings.$name")
        val pm = shadowOf(context.packageManager)
        pm.addActivityIfNotPresent(page)
        pm.addIntentFilterForActivity(
            page,
            IntentFilter(action).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                if (data) addDataScheme("package")
            },
        )
    }

    private fun opened(wanted: FixPage = FixPage.APP_BATTERY, pkg: String? = this.pkg): String? =
        started { AppSettings.open(it, wanted, pkg) }

    private fun started(open: (Activity) -> Unit): String? = startedIntent(open)?.action

    private fun startedIntent(open: (Activity) -> Unit): Intent? {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        open(activity)
        return shadowOf(activity).nextStartedActivity
    }

    private fun addSettings() = add(Settings.ACTION_SETTINGS, data = false)

    /** With [present] added, [wanted] opens [action] and names [page]; without it, [standIn] and [other]. */
    private fun check(wanted: FixPage, action: String, data: Boolean, standIn: FixPage, other: String) {
        shadowOf(context).checkActivities(true)
        add(other, data = standIn == FixPage.APP_INFO, name = "StandIn")
        assertEquals(standIn, AppSettings.page(context, wanted, pkg))
        assertEquals(other, opened(wanted))
        add(action, data)
        assertEquals(wanted, AppSettings.page(context, wanted, pkg))
        assertEquals(action, opened(wanted))
    }

    @Test
    fun theBatteryPageElseTheAppInfo() = check(
        FixPage.APP_BATTERY, AppSettings.ACTION_APP_BATTERY, true, FixPage.APP_INFO, Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    )

    @Test
    fun theDataPageElseTheAppInfo() = check(
        FixPage.APP_DATA, Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS, true, FixPage.APP_INFO,
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    )

    @Test
    fun wifiCallingElseTheNetworkPage() = check(
        FixPage.WIFI_CALLING, AppSettings.ACTION_WIFI_CALLING, false, FixPage.NETWORK, Settings.ACTION_WIRELESS_SETTINGS,
    )

    @Test
    fun theNetworkPageElseTheOperatorPage() {
        shadowOf(context).checkActivities(true)
        add(Settings.ACTION_NETWORK_OPERATOR_SETTINGS, data = false)
        assertEquals(Settings.ACTION_NETWORK_OPERATOR_SETTINGS, opened(FixPage.NETWORK, null))
        add(Settings.ACTION_WIRELESS_SETTINGS, data = false)
        assertEquals(Settings.ACTION_WIRELESS_SETTINGS, opened(FixPage.NETWORK, null))
    }

    @Test
    fun aMissingPageOpensTheSettings() {
        shadowOf(context).checkActivities(true)
        addSettings()
        for (wanted in FixPage.entries) assertEquals(wanted.name, Settings.ACTION_SETTINGS, opened(wanted))
        assertEquals(Settings.ACTION_SETTINGS, started { AppSettings.openUsageAccess(it) })
    }

    @Test
    fun withoutAnySettingsPageNothingHappens() {
        shadowOf(context).checkActivities(true)
        for (wanted in FixPage.entries) assertEquals(wanted.name, null, opened(wanted))
        assertEquals(null, started { AppSettings.openUsageAccess(it) })
    }

    @Test
    fun thePagesOfTheSetup() {
        shadowOf(context).checkActivities(true)
        add(Settings.ACTION_DEVICE_INFO_SETTINGS, data = false)
        add(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, data = false)
        assertEquals(Settings.ACTION_DEVICE_INFO_SETTINGS, started { AppSettings.openAboutPhone(it) })
        assertEquals(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, started { AppSettings.openDeveloperOptions(it) })
    }

    @Test
    fun theDeveloperOptionsMarkTheRow() {
        for (row in listOf(AppSettings.ROW_USB, AppSettings.ROW_WIFI)) {
            val page = startedIntent { AppSettings.openDeveloperOptions(it, row) }
            assertEquals(row, page?.getStringExtra(":settings:fragment_args_key"))
        }
        assertEquals(null, startedIntent { AppSettings.openDeveloperOptions(it) }?.extras)
    }

    @Test
    fun aMissingSetupPageOpensTheSettings() {
        shadowOf(context).checkActivities(true)
        addSettings()
        assertEquals(Settings.ACTION_SETTINGS, started { AppSettings.openAboutPhone(it) })
        assertEquals(Settings.ACTION_SETTINGS, started { AppSettings.openDeveloperOptions(it, AppSettings.ROW_USB) })
    }

    @Test
    fun withoutShizukuThereIsNothingToOpen() {
        val opened = started { assertFalse(AppSettings.openShizuku(it)) }
        assertEquals(null, opened)
    }

    @Test
    fun anAppThatIsNotInstalledHasNoPage() {
        for (wanted in listOf(FixPage.APP_BATTERY, FixPage.APP_DATA, FixPage.APP_INFO)) {
            assertEquals(null, AppSettings.page(context, wanted, "org.example.gone"))
            assertEquals(null, AppSettings.page(context, wanted, null))
        }
    }
}

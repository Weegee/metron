// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.setup

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** One quiet notice that goes away by itself; without the permission nothing happens. */
@RunWith(RobolectricTestRunner::class)
class SetupNoticeTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val notice = AndroidSetupNotice(app)

    @Test
    fun withThePermissionOneNoticeWithATimeLimit() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notice.show()
        notice.show()
        val shown = shadowOf(manager).allNotifications.single()
        assertEquals(15 * 60_000L, shown.timeoutAfter)
        assertEquals(app.getString(R.string.setup_notice_steps), shown.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString())
        assertEquals(NotificationManager.IMPORTANCE_LOW, manager.getNotificationChannel(shown.channelId).importance)
        // The app opened from here does not start its introduction.
        assertTrue(shadowOf(shown.contentIntent).savedIntent.getBooleanExtra(FROM_SETUP_NOTICE, false))
        notice.cancel()
        assertEquals(0, shadowOf(manager).allNotifications.size)
    }

    @Test
    fun aNoticeLeftByAnOlderVersionDoesNotKeepItsIntent() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // What 0.4.0 made: the same request code and launch intent, without the extra.
        val old = app.packageManager.getLaunchIntentForPackage(app.packageName)!!
        PendingIntent.getActivity(app, 0, old, PendingIntent.FLAG_IMMUTABLE)
        notice.show()
        val shown = shadowOf(manager).allNotifications.single()
        assertTrue(shadowOf(shown.contentIntent).savedIntent.getBooleanExtra(FROM_SETUP_NOTICE, false))
    }

    @Test
    fun withoutThePermissionNothing() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notice.show()
        notice.cancel()
        assertEquals(0, shadowOf(manager).allNotifications.size)
    }
}

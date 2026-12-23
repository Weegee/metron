// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.setup

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import de.wg.metron.R

/** The pairing steps in the notification drawer, readable while Shizuku and the developer options are open. */
interface SetupNotice {
    fun show()

    fun cancel()
}

/** Marks the start of the app from the notification of the setup. */
const val FROM_SETUP_NOTICE = "de.wg.metron.FROM_SETUP_NOTICE"

class AndroidSetupNotice(private val context: Context) : SetupNotice {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** Does nothing without the permission to post; the step works without the notice. */
    override fun show() {
        val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        if (permission != PackageManager.PERMISSION_GRANTED) return
        // Low importance: no sound and nothing that covers the screen.
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.setup_notice_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.putExtra(FROM_SETUP_NOTICE, true)
            // Updates the intent of a notice an older version left behind, which lacks the extra.
            ?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.setup_notice_title))
            .setContentText(context.getString(R.string.setup_notice_short))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.setup_notice_steps)))
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setTimeoutAfter(SHOWN_MS)
            .build()
        manager.notify(ID, notification)
    }

    override fun cancel() = manager.cancel(ID)

    private companion object {
        const val CHANNEL = "setup"
        const val ID = 1
        const val SHOWN_MS = 15 * 60_000L
    }
}

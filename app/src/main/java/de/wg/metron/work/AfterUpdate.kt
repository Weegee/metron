// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Runs once after each update of Metron. Up to 0.2 the job belonged to WorkManager, whose service is gone: without this
 * no background run would happen until the person opens the app.
 */
class AfterUpdate : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) Scheduling.ensureScheduled(context)
    }
}

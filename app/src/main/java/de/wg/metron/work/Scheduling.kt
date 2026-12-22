// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * One snapshot every 30 minutes through WorkManager: no alarms, no foreground service, no wakelocks of our own,
 * so that Metron itself stays out of the battery statistics (BatStats issue #10).
 */
object Scheduling {
    const val WORK_NAME = "metron-snapshot"
    const val INTERVAL_MINUTES = 30L

    fun ensureScheduled(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SnapshotWorker>(INTERVAL_MINUTES, TimeUnit.MINUTES).build(),
        )
    }
}

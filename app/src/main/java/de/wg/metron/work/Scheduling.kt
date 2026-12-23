// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.work

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * One background run every 30 minutes through Android's JobScheduler: no alarms, no foreground service, no wakelocks of
 * our own. Android moves the runs into its own maintenance windows while the phone sleeps. WorkManager would do the
 * same through the same service, but opens a database of its own and checks itself in every new process, which cost
 * about as much as the reading.
 */
object Scheduling {
    const val JOB_ID = 1
    const val INTERVAL_MINUTES = 30L
    /** WorkManager's database, there until the first start after the update from 0.2. */
    private const val OLD_DATABASE = "androidx.work.workdb"
    /** Where WorkManager keeps its jobs since Android 14. */
    private const val OLD_NAMESPACE = "androidx.work.systemjobscheduler"

    /** Costs one question to Android when the job is there already. */
    fun ensureScheduled(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        dropWorkManager(context, scheduler)
        val wanted = JobInfo.Builder(JOB_ID, ComponentName(context, SnapshotJob::class.java))
            .setPeriodic(TimeUnit.MINUTES.toMillis(INTERVAL_MINUTES))
            .setPersisted(true)
            .build()
        // Scheduling anew would begin a new period, and end the job when it is the one that started this process.
        val there = scheduler.getPendingJob(JOB_ID)
        if (there != null && there.service == wanted.service && there.intervalMillis == wanted.intervalMillis && there.isPersisted) return
        scheduler.schedule(wanted)
    }

    /** Once after the update from 0.2: its job names a service that is gone. */
    private fun dropWorkManager(context: Context, scheduler: JobScheduler) {
        val old = File(context.noBackupFilesDir, OLD_DATABASE)
        if (!old.exists()) return
        scheduler.cancelAll()
        scheduler.forNamespace(OLD_NAMESPACE).cancelAll()
        SQLiteDatabase.deleteDatabase(old)
    }
}

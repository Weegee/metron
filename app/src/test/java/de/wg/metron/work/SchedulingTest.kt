// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.work

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SchedulingTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val scheduler = context.getSystemService(JobScheduler::class.java)

    /** The app itself has scheduled the job when the test begins. */
    @Before
    fun nothingScheduled() = scheduler.cancelAll()

    private fun other(id: Int) = JobInfo.Builder(id, ComponentName(context, "androidx.work.impl.background.systemjob.SystemJobService"))
        .setOverrideDeadline(1_000).build()

    @Test
    fun oneRunEveryThirtyMinutesThatSurvivesARestart() {
        Scheduling.ensureScheduled(context)
        Scheduling.ensureScheduled(context)
        val job = scheduler.allPendingJobs.single()
        assertEquals(SnapshotJob::class.java.name, job.service.className)
        assertEquals(TimeUnit.MINUTES.toMillis(30), job.intervalMillis)
        assertTrue(job.isPersisted)
    }

    @Test
    fun aJobThatIsThereIsLeftAlone() {
        Scheduling.ensureScheduled(context)
        val first = scheduler.getPendingJob(Scheduling.JOB_ID)
        Scheduling.ensureScheduled(context)
        assertTrue(first === scheduler.getPendingJob(Scheduling.JOB_ID))
    }

    /** The job of 0.2 ends with the update, and nobody may open the app for weeks. */
    @Test
    fun anUpdateSchedulesTheRunWithoutOpeningTheApp() {
        val replaced = Intent(Intent.ACTION_MY_PACKAGE_REPLACED).setPackage(context.packageName)
        val receivers = context.packageManager.queryBroadcastReceivers(replaced, PackageManager.ResolveInfoFlags.of(0))
        assertTrue(receivers.any { it.activityInfo.name == AfterUpdate::class.java.name })
        AfterUpdate().onReceive(context, replaced)
        assertEquals(Scheduling.JOB_ID, scheduler.allPendingJobs.single().id)
    }

    @Test
    fun theJobAndTheDatabaseOfWorkManagerGoOnce() {
        val old = File(context.noBackupFilesDir, "androidx.work.workdb").also { it.parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(old, null).close()
        scheduler.schedule(other(7))
        Scheduling.ensureScheduled(context)
        assertFalse(old.exists())
        assertEquals(listOf(Scheduling.JOB_ID), scheduler.allPendingJobs.map { it.id })
        // Without the old database nothing else is touched.
        scheduler.schedule(other(8))
        Scheduling.ensureScheduled(context)
        assertEquals(setOf(Scheduling.JOB_ID, 8), scheduler.allPendingJobs.map { it.id }.toSet())
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.work

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SchedulingTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun oneSnapshotWorkEveryThirtyMinutes() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setMinimumLoggingLevel(Log.DEBUG).setExecutor(SynchronousExecutor()).build(),
        )
        Scheduling.ensureScheduled(context)
        Scheduling.ensureScheduled(context)
        val infos = WorkManager.getInstance(context).getWorkInfosForUniqueWork(Scheduling.WORK_NAME).get()
        assertEquals(1, infos.size)
        assertEquals(WorkInfo.State.ENQUEUED, infos.single().state)
        assertEquals(TimeUnit.MINUTES.toMillis(30), infos.single().periodicityInfo!!.repeatIntervalMillis)
    }
}

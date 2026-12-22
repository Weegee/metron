// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.work

import android.content.Context
import android.os.Looper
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
import org.robolectric.Shadows.shadowOf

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
        fun read() = WorkManager.getInstance(context).getWorkInfosForUniqueWork(Scheduling.WORK_NAME).get()
        // The test driver starts the first run at once, on another thread: wait until it is back in the queue.
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
        while (read().any { it.state == WorkInfo.State.RUNNING } && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        val infos = read()
        assertEquals(1, infos.size)
        assertEquals(WorkInfo.State.ENQUEUED, infos.single().state)
        assertEquals(TimeUnit.MINUTES.toMillis(30), infos.single().periodicityInfo!!.repeatIntervalMillis)
    }
}

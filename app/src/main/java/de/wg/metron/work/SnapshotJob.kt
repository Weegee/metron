// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.work

import android.app.job.JobParameters
import android.app.job.JobService
import android.content.Context
import android.util.Log
import de.wg.metron.MetronApp
import de.wg.metron.store.DayRetention
import de.wg.metron.store.SnapshotRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** The background run, started by Android; see [Scheduling]. */
class SnapshotJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        running = scope.launch {
            try {
                run(applicationContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Most likely full storage. The next run tries again; an app that ends would show a message.
                Log.w(TAG, "background run failed: ${e.javaClass.simpleName}")
            }
            jobFinished(params, false)
        }
        return true
    }

    /** Android ends the run early; the next period brings a new one. */
    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "Metron"

        /** Replaceable in tests. */
        var repositoryFor: (Context) -> SnapshotRepository = { (it.applicationContext as MetronApp).repository }

        /**
         * Takes one snapshot, turns finished days into daily values and drops snapshots older than 10 days. Missing
         * access is no error.
         */
        suspend fun run(context: Context) {
            val repository = repositoryFor(context)
            repository.takeSnapshot(restOnCharger = true)
            repository.keepDays(DayRetention(context).days.value)
            repository.deleteOlderThan(System.currentTimeMillis() - SnapshotRepository.RETENTION_MS)
        }
    }
}

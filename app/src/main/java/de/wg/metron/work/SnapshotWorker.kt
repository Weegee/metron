// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import de.wg.metron.MetronApp
import de.wg.metron.store.SnapshotRepository

/** Takes one snapshot and drops snapshots older than 10 days. Missing access is no error. */
class SnapshotWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repository = repositoryFor(applicationContext)
        repository.takeSnapshot()
        repository.deleteOlderThan(System.currentTimeMillis() - SnapshotRepository.RETENTION_MS)
        return Result.success()
    }

    companion object {
        /** Replaceable in tests. */
        var repositoryFor: (Context) -> SnapshotRepository = { (it.applicationContext as MetronApp).repository }
    }
}

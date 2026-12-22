// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron

import android.app.Application
import de.wg.metron.store.SnapshotRepository
import de.wg.metron.work.Scheduling

/** Holds the one repository and schedules the snapshot every 30 minutes. */
open class MetronApp : Application() {
    val repository: SnapshotRepository by lazy { SnapshotRepository.create(this) }

    override fun onCreate() {
        super.onCreate()
        SnapshotRepository.dropOldCheckin(filesDir, cacheDir)
        Scheduling.ensureScheduled(this)
    }
}

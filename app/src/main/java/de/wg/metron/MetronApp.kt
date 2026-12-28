// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron

import android.app.Application
import android.os.SystemClock
import de.wg.debuglog.DebugLog
import de.wg.debuglog.DebugLogAndroid
import de.wg.metron.export.ExportWriter
import de.wg.metron.store.SnapshotRepository
import de.wg.metron.work.Scheduling
import java.io.File

/** The debug log of this process; writes nothing until [MetronApp] has started it. */
object Debug {
    @Volatile
    var log = DebugLog(directory = { null })

    /** Fields that never hold private data: names of this code, figures and states. No app or package names. */
    val FIELDS = setOf(
        "dur_ms", "result", "cmd", "via", "chars", "level", "failure", "source", "background", "format", "setting",
        "stop_reason", "restored",
    )
}

private const val SHARED_LOG_MS = 24L * 60 * 60 * 1000

/** The copy of the debug log made for sharing lies next to the exports and goes a day after. */
fun sharedDebugLog(cacheDir: File) = File(File(cacheDir, ExportWriter.DIRECTORY), "metron-debug.jsonl")

fun dropOldSharedDebugLog(cacheDir: File, now: Long = System.currentTimeMillis()) {
    val copy = sharedDebugLog(cacheDir)
    if (copy.isFile && now - copy.lastModified() > SHARED_LOG_MS) copy.delete()
}

/** Holds the one repository and schedules the snapshot every 30 minutes. */
class MetronApp : Application() {
    val repository: SnapshotRepository by lazy { SnapshotRepository.create(this) }

    override fun onCreate() {
        super.onCreate()
        val started = SystemClock.elapsedRealtime()
        Debug.log = DebugLogAndroid.create(this, Debug.FIELDS)
        DebugLogAndroid.start(this, Debug.log)
        SnapshotRepository.dropOldCheckin(filesDir, cacheDir)
        dropOldSharedDebugLog(cacheDir)
        Scheduling.ensureScheduled(this)
        Debug.log.info("app", "app.start", "dur_ms" to SystemClock.elapsedRealtime() - started)
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import de.wg.metron.data.shell.PrivilegeChecker

data class AppUsage(val packageName: String, val foregroundMs: Long, val foregroundServiceMs: Long)

/** Time on screen and foreground service time per app, from the usage events; needs usage access. */
class UsageReader(private val context: Context) {
    /** null without usage access. */
    fun appUsage(fromMs: Long, toMs: Long): List<AppUsage>? {
        val walk = walk(fromMs, toMs) ?: return null
        return (walk.onScreen.keys + walk.services.keys).sorted().mapNotNull { pkg ->
            val screen = walk.onScreen[pkg]?.totalMs ?: 0L
            val service = walk.services[pkg]?.totalMs ?: 0L
            if (screen + service > 0) AppUsage(pkg, screen, service) else null
        }
    }

    /** The events of the range and of the day before it, which says what was already open at its start. */
    fun walk(fromMs: Long, toMs: Long): UsageWalk? {
        if (!PrivilegeChecker.hasUsageStats(context)) return null
        val manager = context.getSystemService(UsageStatsManager::class.java) ?: return null
        return try {
            val events = manager.queryEvents(fromMs - LOOKBACK_MS, toMs) ?: return UsageWalk.of(emptySequence(), fromMs, toMs)
            val event = UsageEvents.Event()
            UsageWalk.of(
                generateSequence {
                    if (!events.hasNextEvent()) return@generateSequence null
                    events.getNextEvent(event)
                    UseEvent(event.eventType, event.packageName.orEmpty(), event.className, event.timeStamp)
                },
                fromMs, toMs,
            )
        } catch (_: SecurityException) {
            null
        }
    }

    companion object {
        const val LOOKBACK_MS = 24L * 60 * 60 * 1000
    }
}

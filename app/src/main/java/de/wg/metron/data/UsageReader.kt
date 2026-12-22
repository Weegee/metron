// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import de.wg.metron.data.shell.PrivilegeChecker

data class AppUsage(val packageName: String, val foregroundMs: Long, val foregroundServiceMs: Long)

/** Time on screen and foreground service time per app; needs usage access. */
class UsageReader(private val context: Context) {
    /** null without usage access. */
    fun appUsage(fromMs: Long, toMs: Long): List<AppUsage>? {
        if (!PrivilegeChecker.hasUsageStats(context)) return null
        val manager = context.getSystemService(UsageStatsManager::class.java) ?: return null
        return try {
            val foreground = manager.queryAndAggregateUsageStats(fromMs, toMs)
                .mapValues { it.value.totalTimeInForeground }
            val services = foregroundServiceTime(manager, fromMs, toMs)
            (foreground.keys + services.keys).sorted().map { pkg ->
                AppUsage(pkg, foreground[pkg] ?: 0L, services[pkg] ?: 0L)
            }
        } catch (_: SecurityException) {
            null
        }
    }

    /** Sums FOREGROUND_SERVICE_START to STOP per package; a start without a stop runs until [toMs]. */
    private fun foregroundServiceTime(manager: UsageStatsManager, fromMs: Long, toMs: Long): Map<String, Long> {
        val events = manager.queryEvents(fromMs, toMs) ?: return emptyMap()
        val open = HashMap<String, MutableMap<String?, Long>>()
        val total = HashMap<String, Long>()
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val service = event.className
            when (event.eventType) {
                UsageEvents.Event.FOREGROUND_SERVICE_START ->
                    open.getOrPut(pkg) { HashMap() }.putIfAbsent(service, event.timeStamp)
                UsageEvents.Event.FOREGROUND_SERVICE_STOP -> {
                    val started = open[pkg]?.remove(service) ?: continue
                    total[pkg] = (total[pkg] ?: 0L) + (event.timeStamp - started).coerceAtLeast(0L)
                }
            }
        }
        for ((pkg, starts) in open) {
            for (started in starts.values) total[pkg] = (total[pkg] ?: 0L) + (toMs - started).coerceAtLeast(0L)
        }
        return total
    }
}

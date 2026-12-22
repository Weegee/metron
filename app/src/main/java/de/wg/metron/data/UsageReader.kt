// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import de.wg.metron.data.shell.PrivilegeChecker
import kotlin.math.abs

data class AppUsage(val packageName: String, val foregroundMs: Long, val foregroundServiceMs: Long)

/** Time on screen and foreground service time per app, from the usage events; needs usage access. */
class UsageReader(
    private val context: Context,
    /** When the phone started, by the wall clock. It moves when the clock is set, and Android then moves its history. */
    private val bootClockMs: () -> Long = { System.currentTimeMillis() - SystemClock.elapsedRealtime() },
) {
    /** null without usage access. */
    fun appUsage(fromMs: Long, toMs: Long): List<AppUsage>? {
        val walk = walk(fromMs, toMs) ?: return null
        return (walk.onScreen.keys + walk.services.keys).sorted().mapNotNull { pkg ->
            val screen = walk.onScreen[pkg]?.totalMs ?: 0L
            val service = walk.services[pkg]?.totalMs ?: 0L
            if (screen + service > 0) AppUsage(pkg, screen, service) else null
        }
    }

    /**
     * The events of the range and of the day before it, which says what was already open at its start; for
     * foreground services those of the week before it, so that one which has run for days is not missed.
     */
    fun walk(fromMs: Long, toMs: Long): UsageWalk? {
        if (!PrivilegeChecker.hasUsageStats(context)) return null
        val manager = context.getSystemService(UsageStatsManager::class.java) ?: return null
        return try {
            val before = earlierServices(manager, fromMs - SERVICE_LOOKBACK_MS, fromMs - LOOKBACK_MS)
            val events = manager.queryEvents(fromMs - LOOKBACK_MS, toMs) ?: return UsageWalk.of(emptySequence(), fromMs, toMs)
            UsageWalk.of(before.asSequence() + events.asSequence(), fromMs, toMs)
        } catch (_: SecurityException) {
            null
        }
    }

    /**
     * Service starts and stops read before. They lie a day or more back, so they stay as they are until the clock
     * is set; only what is new is read again.
     */
    private class Earlier(val fromMs: Long, val toMs: Long, val bootMs: Long, val events: List<UseEvent>)

    @Volatile private var earlier: Earlier? = null

    private fun earlierServices(manager: UsageStatsManager, fromMs: Long, toMs: Long): List<UseEvent> {
        val boot = bootClockMs()
        val kept = earlier?.takeIf {
            abs(boot - it.bootMs) < CLOCK_SET_MS && fromMs >= it.fromMs && fromMs <= it.toMs && toMs >= it.toMs
        }
        val known = kept?.events.orEmpty().filter { it.timeMs >= fromMs }
        val start = (kept?.toMs ?: fromMs).coerceAtLeast(0L)
        if (start >= toMs) return known
        return (known + serviceEvents(manager, start, toMs)).also { earlier = Earlier(fromMs, toMs, boot, it) }
    }

    private fun serviceEvents(manager: UsageStatsManager, fromMs: Long, toMs: Long): List<UseEvent> {
        val events = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            manager.queryEvents(UsageEventsQuery.Builder(fromMs, toMs).setEventTypes(*SERVICE_TYPES).build())
        } else {
            manager.queryEvents(fromMs, toMs)
        }
        return events?.asSequence()?.filter { it.type in SERVICE_TYPES }?.toList().orEmpty()
    }

    private fun UsageEvents.asSequence(): Sequence<UseEvent> {
        val event = UsageEvents.Event()
        return generateSequence {
            if (!hasNextEvent()) return@generateSequence null
            getNextEvent(event)
            UseEvent(event.eventType, event.packageName.orEmpty(), event.className, event.timeStamp)
        }
    }

    companion object {
        const val LOOKBACK_MS = 24L * 60 * 60 * 1000
        const val SERVICE_LOOKBACK_MS = 7 * LOOKBACK_MS
        /** Android moves its stored history when the clock is set by more than 2 s. */
        private const val CLOCK_SET_MS = 1_000L

        private val SERVICE_TYPES = intArrayOf(
            UsageEvents.Event.FOREGROUND_SERVICE_START, UsageEvents.Event.FOREGROUND_SERVICE_STOP,
            UsageEvents.Event.DEVICE_SHUTDOWN, UsageEvents.Event.DEVICE_STARTUP,
        )
    }
}

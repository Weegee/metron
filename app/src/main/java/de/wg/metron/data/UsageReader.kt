// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.annotation.SuppressLint
import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import de.wg.metron.data.shell.PrivilegeChecker
import java.io.File
import kotlin.math.abs

data class AppUsage(val packageName: String, val foregroundMs: Long, val foregroundServiceMs: Long)

/**
 * Time on screen and foreground service time per app, from the usage events; needs usage access.
 *
 * With [memory], what was read of the days before is kept in that file: a background run is often a new process, and
 * Android would read a week of its history from the storage again for each of them.
 */
class UsageReader(
    private val context: Context,
    private val memory: File? = null,
    /** When the phone started, by the wall clock. It moves when the clock is set, and Android then moves its history. */
    private val bootClockMs: () -> Long = { System.currentTimeMillis() - SystemClock.elapsedRealtime() },
) {
    /** null without usage access. */
    fun appUsage(fromMs: Long, toMs: Long): List<AppUsage>? {
        val walk = walk(fromMs, toMs, WALK_TYPES) ?: return null
        return (walk.onScreen.keys + walk.services.keys).sorted().mapNotNull { pkg ->
            val screen = walk.onScreen[pkg]?.totalMs ?: 0L
            val service = walk.services[pkg]?.totalMs ?: 0L
            if (screen + service > 0) AppUsage(pkg, screen, service) else null
        }
    }

    /** The foreground services of the range alone, which needs far fewer events. null without usage access. */
    fun services(fromMs: Long, toMs: Long): Map<String, Spans>? = walk(fromMs, toMs, SERVICE_TYPES)?.services

    /** The events of the range and of the time before it, which says what was already open at its start. */
    fun walk(fromMs: Long, toMs: Long): UsageWalk? = walk(fromMs, toMs, WALK_TYPES)

    /**
     * For the screen the day before the range is looked at; for foreground services the week before it, so that one
     * which has run for days is not missed.
     */
    private fun walk(fromMs: Long, toMs: Long, types: IntArray): UsageWalk? {
        if (!PrivilegeChecker.hasUsageStats(context)) {
            // What was read must not outlive the access.
            earlier = null
            memory?.delete()
            return null
        }
        val manager = context.getSystemService(UsageStatsManager::class.java) ?: return null
        return try {
            val weekBefore = (fromMs - SERVICE_LOOKBACK_MS).coerceAtLeast(0L)
            val dayBefore = (fromMs - LOOKBACK_MS).coerceAtLeast(0L)
            val boot = bootClockMs()
            val kept = kept(weekBefore, dayBefore, boot)
                ?: Earlier(weekBefore, dayBefore, boot, lastServices(events(manager, weekBefore, dayBefore, SERVICE_TYPES))).also(::keep)
            val known = kept.events.filter { it.timeMs >= weekBefore }
            // One question to Android for the days since what is kept and for the range.
            val since = events(manager, kept.toMs, toMs, types).filter { it.timeMs >= dayBefore || it.type in SERVICE_TYPES }
            if (dayBefore - kept.toMs >= KEEP_AGAIN_MS) {
                val services = since.filter { it.timeMs < dayBefore && it.type in SERVICE_TYPES }
                keep(Earlier(weekBefore, dayBefore, boot, lastServices(known + services)))
            }
            UsageWalk.of(known.asSequence() + since, fromMs, toMs)
        } catch (_: SecurityException) {
            null
        }
    }

    /**
     * Service starts and stops read before, up to [toMs]. They lie a day or more back, so they stay as they are until
     * the clock is set; only what is new is read again.
     */
    private class Earlier(val fromMs: Long, val toMs: Long, val bootMs: Long, val events: List<UseEvent>)

    @Volatile private var earlier: Earlier? = null

    /** What is kept, when it covers the time from [fromMs] and does not reach beyond [toMs]. */
    private fun kept(fromMs: Long, toMs: Long, bootMs: Long): Earlier? = (earlier ?: read()?.also { earlier = it })?.takeIf {
        abs(bootMs - it.bootMs) < CLOCK_SET_MS && fromMs >= it.fromMs && fromMs <= it.toMs && toMs >= it.toMs
    }

    private fun keep(new: Earlier) {
        earlier = new
        val file = memory ?: return
        // Only spares reading again: whatever goes wrong here costs nothing else.
        runCatching {
            val head = "$VERSION\t${new.fromMs}\t${new.toMs}\t${new.bootMs}"
            file.writeText((listOf(head) + new.events.map { "${it.type}\t${it.timeMs}\t${it.packageName}\t${it.className.orEmpty()}" } + END)
                .joinToString("\n"))
        }.onFailure { file.delete() }
    }

    private fun read(): Earlier? = runCatching {
        val lines = memory?.takeIf { it.exists() }?.readLines() ?: return null
        val head = lines.first().split('\t')
        if (head[0] != VERSION || lines.last() != END) return null
        Earlier(head[1].toLong(), head[2].toLong(), head[3].toLong(), lines.subList(1, lines.lastIndex).map { line ->
            val (type, time, pkg, cls) = line.split('\t')
            UseEvent(type.toInt(), pkg, cls.ifEmpty { null }, time.toLong())
        })
    }.getOrNull()

    /** The events of these types from [fromMs] until before [toMs]. */
    @SuppressLint("WrongConstant") // Lint cannot look into an array.
    private fun events(manager: UsageStatsManager, fromMs: Long, toMs: Long, types: IntArray): List<UseEvent> {
        if (fromMs >= toMs) return emptyList()
        // Since Android 15 the phone leaves the others out itself, instead of handing over every event of the time.
        val events = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            manager.queryEvents(UsageEventsQuery.Builder(fromMs, toMs).setEventTypes(*types).build())
        } else {
            manager.queryEvents(fromMs, toMs)
        }
        return events?.asSequence()?.filter { it.type in types }?.toList().orEmpty()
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
        /** What is kept is brought up to date when it lags this much, not with every run. */
        const val KEEP_AGAIN_MS = 6L * 60 * 60 * 1000
        const val MEMORY_FILE = "services-before.txt"
        /** Android moves its stored history when the clock is set by more than 2 s. */
        private const val CLOCK_SET_MS = 1_000L
        private const val VERSION = "1"
        /** The last line: a file without it was not written to its end. */
        private const val END = "end"

        private val SERVICE_TYPES = intArrayOf(
            UsageEvents.Event.FOREGROUND_SERVICE_START, UsageEvents.Event.FOREGROUND_SERVICE_STOP,
            UsageEvents.Event.DEVICE_SHUTDOWN, UsageEvents.Event.DEVICE_STARTUP,
        )

        /** What [UsageWalk] looks at. The screen coming on only marks that the phone still ran, for a start without a shutdown. */
        private val WALK_TYPES = SERVICE_TYPES + intArrayOf(
            UsageEvents.Event.ACTIVITY_RESUMED, UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED,
            UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.SCREEN_INTERACTIVE,
        )
    }
}

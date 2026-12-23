// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.app.usage.UsageEvents.Event

/** One event of the usage event stream, reduced to what the sums need. */
data class UseEvent(val type: Int, val packageName: String, val className: String?, val timeMs: Long)

/** How long something of one app ran inside a range, and since when it still runs at its end. */
data class Spans(val totalMs: Long, val openSinceMs: Long?, val lastEndMs: Long?)

/**
 * Walks the usage events once and keeps, per app, the time an activity was on screen and the time a foreground
 * service ran, both clipped to the range. Events from before the range are needed too: they tell what was already
 * open at its start. UsageStatsManager's own totals cannot be used for this: they come in whole stored buckets
 * (a day or more) and are not clipped to the asked range.
 */
class UsageWalk private constructor(val onScreen: Map<String, Spans>, val services: Map<String, Spans>) {
    private class Track(private val fromMs: Long, private val toMs: Long) {
        private class State {
            val open = HashSet<String?>()
            var since = 0L
            var total = 0L
            var lastEnd: Long? = null
            var started = false
        }

        private val states = HashMap<String, State>()

        fun start(pkg: String, cls: String?, at: Long) {
            val s = states.getOrPut(pkg) { State() }
            s.started = true
            if (s.open.isEmpty()) s.since = at
            s.open += cls
        }

        /** [unseenStart]: a stop without any start in the stream means it ran since before the stream began. */
        fun stop(pkg: String, cls: String?, at: Long, unseenStart: Boolean) {
            val s = states[pkg]
            if (s == null || !s.started) {
                if (unseenStart) {
                    val first = states.getOrPut(pkg) { State() }
                    first.started = true
                    close(first, fromMs, at)
                }
                return
            }
            if (s.open.remove(cls) && s.open.isEmpty()) close(s, s.since, at)
        }

        fun stopAll(at: Long) {
            for (s in states.values) if (s.open.isNotEmpty()) {
                s.open.clear()
                close(s, s.since, at)
            }
        }

        private fun close(s: State, from: Long, to: Long) {
            s.total += (minOf(to, toMs) - maxOf(from, fromMs)).coerceAtLeast(0L)
            s.lastEnd = to
        }

        fun result(): Map<String, Spans> = states.mapValues { (_, s) ->
            val running = s.open.isNotEmpty()
            val rest = if (running) (toMs - maxOf(s.since, fromMs)).coerceAtLeast(0L) else 0L
            Spans(s.total + rest, if (running) s.since else null, s.lastEnd)
        }
    }

    companion object {
        /** [events] in time order; [fromMs] to [toMs] is the range the totals are clipped to. */
        fun of(events: Sequence<UseEvent>, fromMs: Long, toMs: Long): UsageWalk {
            val screen = Track(fromMs, toMs)
            val services = Track(fromMs, toMs)
            var previous = 0L
            for (e in events) {
                when (e.type) {
                    Event.ACTIVITY_RESUMED -> screen.start(e.packageName, e.className, e.timeMs)
                    // STOPPED follows PAUSED, so a stop for something not open is normal and ignored.
                    Event.ACTIVITY_PAUSED, Event.ACTIVITY_STOPPED -> screen.stop(e.packageName, e.className, e.timeMs, false)
                    Event.SCREEN_NON_INTERACTIVE -> screen.stopAll(e.timeMs)
                    Event.FOREGROUND_SERVICE_START -> services.start(e.packageName, e.className, e.timeMs)
                    Event.FOREGROUND_SERVICE_STOP -> services.stop(e.packageName, e.className, e.timeMs, true)
                    Event.DEVICE_SHUTDOWN -> {
                        screen.stopAll(e.timeMs)
                        services.stopAll(e.timeMs)
                    }
                    // Android adds the shutdown at the next start, at the time it last saved the events; what came after
                    // that is lost when the phone loses power. Should the event be missing, the last one seen ends all.
                    Event.DEVICE_STARTUP -> {
                        screen.stopAll(previous)
                        services.stopAll(previous)
                    }
                }
                previous = e.timeMs
            }
            return UsageWalk(screen.result(), services.result())
        }
    }
}

/**
 * Foreground service events cut down to what later ones still need: per app the services that run at the end, or the
 * last time one ran. Walking these and then what follows gives the same as walking all of them, for every range that
 * begins after them.
 */
internal fun lastServices(events: List<UseEvent>): List<UseEvent> {
    class State {
        val open = HashSet<String?>()
        /** The events since the first of the open services started. */
        val running = ArrayList<UseEvent>()
        var last: List<UseEvent> = emptyList()

        fun close(at: Long) {
            val first = running.first()
            last = listOf(first, UseEvent(Event.FOREGROUND_SERVICE_STOP, first.packageName, first.className, at))
            running.clear()
            open.clear()
        }
    }
    val states = LinkedHashMap<String, State>()
    fun closeAll(at: Long) = states.values.forEach { if (it.open.isNotEmpty()) it.close(at) }
    var previous = 0L
    for (e in events) {
        when (e.type) {
            Event.FOREGROUND_SERVICE_START -> {
                val s = states.getOrPut(e.packageName) { State() }
                if (s.open.add(e.className)) s.running += e
            }
            Event.FOREGROUND_SERVICE_STOP -> {
                val s = states[e.packageName]
                if (s == null) {
                    // It ran since before these events.
                    states[e.packageName] = State().also { it.last = listOf(e) }
                } else if (s.open.remove(e.className)) {
                    if (s.open.isEmpty()) s.close(e.timeMs) else s.running += e
                }
            }
            Event.DEVICE_SHUTDOWN -> closeAll(e.timeMs)
            Event.DEVICE_STARTUP -> closeAll(previous)
        }
        previous = e.timeMs
    }
    val needed = states.values.flatMap { it.last + it.running }.sortedBy { it.timeMs }
    // A start of the phone without a shutdown ends what ran at the last event before it, whatever that was.
    val end = events.lastOrNull() ?: return needed
    return if (needed.lastOrNull()?.timeMs == end.timeMs) needed else needed + end
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

import de.wg.metron.core.analysis.Thresholds as T

/** The values of one app that the findings read; syncs count with jobs. */
internal data class AppValues(
    val key: String,
    val onScreenMs: Long,
    val cpuMs: Long?,
    val longestWakelockMs: Long?,
    val partialWakelockMs: Long?,
    val wakeupAlarms: Long?,
    val wifiScansBackground: Long?,
    val jobsAndSyncs: Long?,
    val gpsMs: Long?,
    val foregroundServiceMs: Long,
    val mobileBackgroundBytes: Long,
)

internal object Findings {
    val deepKinds: Set<FindingKind> = setOf(
        FindingKind.BACKGROUND_CPU, FindingKind.STUCK_WAKELOCK, FindingKind.LONG_WAKELOCKS, FindingKind.FREQUENT_WAKEUPS,
        FindingKind.WIFI_SCANS, FindingKind.FREQUENT_JOBS, FindingKind.BACKGROUND_GPS, FindingKind.MODEM_ACTIVE,
    )

    fun locked(level: Level): Set<FindingKind> = if (level == Level.DEEP) emptySet() else deepKinds

    /** Calls [add] for each limit of an app that [app] is above in [windowMs], with the value and the limit. */
    fun over(app: AppValues, level: Level, windowMs: Long, add: (FindingKind, Double, Double) -> Unit) {
        val hours = windowMs.toDouble() / T.HOUR_MS
        val perDay = windowMs.toDouble() / T.DAY_MS
        val screen = app.onScreenMs.toDouble()
        if (level == Level.DEEP) {
            app.cpuMs?.let { cpu ->
                val limit = maxOf(T.BACKGROUND_CPU_MIN_MS.toDouble(), T.BACKGROUND_CPU_WINDOW_SHARE * windowMs)
                if (cpu >= limit && cpu > T.SCREEN_FACTOR * screen) add(FindingKind.BACKGROUND_CPU, cpu.toDouble(), limit)
            }
            app.longestWakelockMs?.let {
                if (it >= T.STUCK_WAKELOCK_MS) add(FindingKind.STUCK_WAKELOCK, it.toDouble(), T.STUCK_WAKELOCK_MS.toDouble())
            }
            app.partialWakelockMs?.let {
                val limit = T.LONG_WAKELOCKS_MS_PER_DAY * perDay
                if (it >= limit) add(FindingKind.LONG_WAKELOCKS, it.toDouble(), limit)
            }
            app.wakeupAlarms?.let {
                val rate = it / hours
                if (rate > T.WAKEUPS_PER_HOUR) add(FindingKind.FREQUENT_WAKEUPS, rate, T.WAKEUPS_PER_HOUR)
            }
            app.wifiScansBackground?.let {
                val rate = it / hours
                if (rate > T.WIFI_SCANS_PER_HOUR) add(FindingKind.WIFI_SCANS, rate, T.WIFI_SCANS_PER_HOUR)
            }
            app.jobsAndSyncs?.let {
                val rate = it / hours
                if (rate >= T.JOBS_PER_HOUR) add(FindingKind.FREQUENT_JOBS, rate, T.JOBS_PER_HOUR)
            }
            app.gpsMs?.let {
                if (it >= T.BACKGROUND_GPS_MIN_MS && it > T.SCREEN_FACTOR * screen) {
                    add(FindingKind.BACKGROUND_GPS, it.toDouble(), T.BACKGROUND_GPS_MIN_MS.toDouble())
                }
            }
        }
        val fgsLimit = T.FOREGROUND_SERVICE_MS_PER_DAY * perDay
        if (app.foregroundServiceMs >= fgsLimit && app.foregroundServiceMs > T.SCREEN_FACTOR * screen) {
            add(FindingKind.LONG_FOREGROUND_SERVICE, app.foregroundServiceMs.toDouble(), fgsLimit)
        }
        val dataLimit = T.BACKGROUND_DATA_BYTES_PER_DAY * perDay
        if (app.mobileBackgroundBytes >= dataLimit) {
            add(FindingKind.BACKGROUND_DATA, app.mobileBackgroundBytes.toDouble(), dataLimit)
        }
    }

    /** [radioScreenOffMs] is the radio time with the screen off as the readings between show it. */
    fun evaluate(
        apps: List<AppValues>, device: DeviceTotals?, level: Level, windowMs: Long, since: Long, radioScreenOffMs: Long = 0,
    ): List<Finding> {
        if (level == Level.BASIC || windowMs < T.MIN_WINDOW_MS) return emptyList()
        val out = ArrayList<Finding>()
        fun add(kind: FindingKind, subject: String, value: Double, threshold: Double) {
            out += Finding(kind, subject, value, threshold, windowMs, since)
        }
        for (app in apps) {
            over(app, level, windowMs) { kind, value, threshold -> add(kind, app.key, value, threshold) }
        }
        if (level == Level.DEEP && device != null && device.screenOffMs >= T.MODEM_MIN_SCREEN_OFF_MS) {
            // Android counts the radio's time as a whole. What does not fit into the time with the screen on was with
            // the screen off, so this is the least it can have been: step by step, and never less than over the whole.
            val least = maxOf(radioScreenOffMs, Windows.radioWithoutScreen(device)).coerceAtMost(device.screenOffMs)
            val share = least.toDouble() / device.screenOffMs
            if (share >= T.MODEM_ACTIVE_SHARE) add(FindingKind.MODEM_ACTIVE, SYSTEM_SUBJECT, share, T.MODEM_ACTIVE_SHARE)
        }
        return out.sortedByDescending { it.value / it.threshold }
    }

    const val SYSTEM_SUBJECT = "system"
}

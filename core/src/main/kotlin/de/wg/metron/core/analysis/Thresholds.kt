// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

/**
 * Limits of the findings. A finding is a measurement above one of these limits, not a judgement.
 * Each constant names its source in the line above it.
 */
object Thresholds {
    // Basis for all per-day limits: one day in ms.
    const val DAY_MS: Long = 24L * 60 * 60 * 1000

    // Basis for all per-hour rates: one hour in ms.
    const val HOUR_MS: Long = 60L * 60 * 1000

    // Audit of 0.1.2 (B3): shares need this much time on battery, a tiny base says nothing about the apps.
    const val SHARES_MIN_ON_BATTERY_MS: Long = 15L * 60 * 1000

    // Audit of 0.1.2 (B3): and this much charge, as a part of the capacity, when the capacity is known.
    const val SHARES_MIN_CAPACITY_SHARE: Double = 0.005

    // Audit of 0.1.2 (B11): window starts this close count as the same window, not as a new start in between.
    const val WINDOW_START_TOLERANCE_MS: Long = 5_000L

    // Plan 006: no finding at all in a window shorter than 60 min, the rates would be noise.
    const val MIN_WINDOW_MS: Long = 60L * 60 * 1000

    // Derived from the LibrePods case (librepods-org/librepods#911): 142 min CPU in 330 min, 0 min screen.
    const val BACKGROUND_CPU_MIN_MS: Long = 30L * 60 * 1000

    // Derived from the LibrePods case (librepods-org/librepods#911): CPU took 43 % of the window there.
    const val BACKGROUND_CPU_WINDOW_SHARE: Double = 0.10

    // Derived: CPU, GPS and foreground service count as background only above twice the time on screen.
    const val SCREEN_FACTOR: Double = 2.0

    // Android vitals, stuck partial wake lock: https://developer.android.com/topic/performance/vitals/wakelock
    const val STUCK_WAKELOCK_MS: Long = 60L * 60 * 1000

    // Android vitals, excessive partial wake locks (2 h per day): https://developer.android.com/topic/performance/vitals/wakelock
    const val LONG_WAKELOCKS_MS_PER_DAY: Long = 2L * 60 * 60 * 1000

    // Android vitals, excessive wakeups (over 10 per hour): https://developer.android.com/topic/performance/vitals/wakeup
    const val WAKEUPS_PER_HOUR: Double = 10.0

    // Android vitals, excessive background Wi-Fi scans (over 4 per hour): https://developer.android.com/topic/performance/vitals/bg-wifi
    const val WIFI_SCANS_PER_HOUR: Double = 4.0

    // Battery Historian, frequent jobs and syncs: https://developer.android.com/topic/performance/power/battery-historian
    const val JOBS_PER_HOUR: Double = 120.0

    // Derived: GPS for 30 min or more, mostly without the app on screen.
    const val BACKGROUND_GPS_MIN_MS: Long = 30L * 60 * 1000

    // Derived from the case of 2026-11-24 (Cellular Rx 70 to 95 % of the screen-off time).
    const val MODEM_ACTIVE_SHARE: Double = 0.5

    // Derived from the case of 2026-11-24: the modem share only counts after 60 min with the screen off.
    const val MODEM_MIN_SCREEN_OFF_MS: Long = 60L * 60 * 1000

    // Derived: a foreground service for 2 h per day or more, mostly without the app on screen.
    const val FOREGROUND_SERVICE_MS_PER_DAY: Long = 2L * 60 * 60 * 1000

    // Derived from the Tidal case (283 MB mobile data in the background): 200 MB per day.
    const val BACKGROUND_DATA_BYTES_PER_DAY: Long = 200L * 1000 * 1000
}

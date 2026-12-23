// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

/** The limits of the rules; every value names where it comes from. */
object AdviceLimits {
    private const val HOUR_MS = 60L * 60 * 1000
    private const val MEGABYTE = 1_000_000L

    // Derived by Metron: a shorter day says too little about its rate.
    const val MIN_DAY_MS = 4 * HOUR_MS

    // Apple Vitals: a personal range needs at least 7 days (support.apple.com/en-us/120142, read 2026-12-23).
    const val MIN_DAYS_TODAY = 7

    // Derived by Metron: the normal value of today is that of the last four weeks.
    const val TODAY_DAYS = 28

    // Derived by Metron: a week with fewer valid days or less time is no week.
    const val MIN_DAYS_PER_WEEK = 5
    const val MIN_WEEK_MS = 48 * HOUR_MS

    // Garmin HRV status: a weekly comparison needs three weeks; eight keep the normal value current.
    const val MIN_WEEKS = 3
    const val MAX_WEEKS = 8

    // Derived by Metron: at least twice as much, and enough extra to matter.
    const val FACTOR = 2.0
    const val MIN_EXTRA_SHARE = 0.05
    const val MIN_EXTRA_DATA_PER_WEEK = 350 * MEGABYTE

    // Derived by Metron: screen time grown by at least this part of the use explains the use.
    const val SCREEN_EXPLAINS = 0.7

    // Derived by Metron: four weeks, of which twenty days need a value.
    const val LONG_DAYS = 28
    const val MIN_LONG_DAYS = 20

    // Derived by Metron: an app that always needs this much without being used.
    const val ALWAYS_SHARE = 0.05
    const val ALWAYS_SHARE_EACH_WEEK = 0.03
    const val ALWAYS_SCREEN_MS_PER_DAY = 10L * 60 * 1000

    // Derived by Metron: a limit of the findings crossed on half of the days, and on five, is the rule for this app.
    const val OFTEN_SHARE = 0.5
    const val MIN_OFTEN_DAYS = 5

    // Apple Vitals: a personal range needs at least 7 days (support.apple.com/en-us/120142, read 2026-12-23).
    const val MIN_VALID_DAYS_OFTEN = 7

    // Derived by Metron: an app nobody opened is named from one percent of the battery use of four weeks.
    const val UNUSED_SHARE = 0.01

    // Derived by Metron: or from this much mobile data in the background in a week, half of CAUSE_MINIMUM.
    const val UNUSED_DATA_PER_WEEK = 100 * MEGABYTE

    // Derived by Metron: an exemption from battery optimisation matters from one percent of the battery use.
    const val UNRESTRICTED_SHARE = 0.01

    // Apple Vitals: at least 7 days, as above.
    const val MIN_DAYS_UNRESTRICTED = 7

    // Derived by Metron: weak reception from a quarter of the time, on days with enough signal time.
    const val WEAK_SHARE = 0.25
    const val MIN_SIGNAL_MS = 4 * HOUR_MS
    const val MIN_DAYS_PER_GROUP = 4

    // Derived by Metron: 30 % less counts as helped, judged over 7 valid days.
    const val HELPED = 0.7
    const val FOLLOW_DAYS = 7

    // Derived by Metron: four weeks, as for a normal value; until then the result of a step is provisional.
    const val FOLLOW_FULL_DAYS = 28

    // Derived by Metron: more than three at once are not read.
    const val TOP = 3

    // Derived by Metron: a cause stands out from half as much again.
    const val CAUSE_FACTOR = 1.5

    /** Derived by Metron: below these weekly amounts a cause is not worth naming. */
    val CAUSE_MINIMUM: Map<Metric, Double> = mapOf(
        Metric.CPU to 1.0 * HOUR_MS,
        Metric.WAKELOCK to 2.0 * HOUR_MS,
        Metric.GPS to 1.0 * HOUR_MS,
        Metric.SERVICE to 7.0 * HOUR_MS,
        Metric.BACKGROUND_DATA to 200.0 * MEGABYTE,
        Metric.WAKEUPS to 500.0,
        Metric.JOBS to 5000.0,
        Metric.WIFI_SCANS to 300.0,
    )
}

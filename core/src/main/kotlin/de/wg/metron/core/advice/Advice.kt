// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.Level
import java.time.LocalDate

/** How far back a recommendation looks: today's findings, the last week, or the last four weeks. */
enum class Span { TODAY, WEEK, LONG }

enum class Rule {
    FINDING, MORE_POWER, MORE_DATA, ALWAYS_BACKGROUND, WEAK_SIGNAL, OFTEN_OVER, MORE_BACKGROUND, UNUSED, UNRESTRICTED,
}

/**
 * Units: POWER mAh; CPU, WAKELOCK, GPS, SERVICE ms; WAKEUPS, WIFI_SCANS, JOBS count; BACKGROUND_DATA bytes;
 * POWER_SHARE, RADIO, WEAK_SIGNAL a share from 0 to 1.
 */
enum class Metric(val isShare: Boolean = false) {
    POWER, CPU, WAKELOCK, WAKEUPS, WIFI_SCANS, JOBS, GPS, SERVICE, BACKGROUND_DATA,
    POWER_SHARE(true), RADIO(true), WEAK_SIGNAL(true),
}

/** One valid or invalid day of the device. */
data class DayFacts(
    val day: LocalDate, val lengthMs: Long, val baseMah: Double?, val cellMah: Double?,
    val radioScreenOffMs: Long?, val screenOffMs: Long?, val signalWeakMs: Long?, val signalTotalMs: Long?,
)

/** The values of one app on one day, by metric, and what only the limits of the findings read. */
data class AppDay(
    val day: LocalDate, val values: Map<Metric, Double>, val screenMs: Long = 0, val longestWakelockMs: Long? = null,
)

/** The valid days of the last four weeks, all of one [level] and power source, and the days of each app on them. */
data class Recent(val level: Level, val days: List<DayFacts>, val apps: Map<String, List<AppDay>>)

/** Sums of one block of 7 days, all of one access level and power source. */
data class Week(val lengthMs: Long, val days: Int, val baseMah: Double?, val apps: Map<String, AppWeek>)

data class AppWeek(val screenMs: Long, val values: Map<Metric, Double>)

data class Advice(
    val span: Span, val rule: Rule, val subject: String, val metric: Metric,
    /**
     * Over the period, in the unit of [metric]; [normal] scaled to the same length. Null when not known yet, and for
     * the rules that compare with a limit instead: OFTEN_OVER, UNUSED, UNRESTRICTED.
     */
    val value: Double, val normal: Double?,
    /** The same per hour (a share stays a share); what a follow-up compares with. */
    val rate: Double, val normalRate: Double?,
    /** What the action answers; the metric itself when nothing stands out. */
    val cause: Metric, val causeValue: Double? = null, val causeNormal: Double? = null,
    /** The finding of today (FINDING) or the limit that was crossed on many days (OFTEN_OVER). */
    val finding: FindingKind? = null,
    /** WEAK_SIGNAL: true on workdays, false at the weekend, null on all days. */
    val workdays: Boolean? = null,
    /** WEAK_SIGNAL: share of the mobile network in the battery use on those days and on the others. */
    val cellShare: Double? = null, val cellShareOther: Double? = null,
    /** Weeks (WEEK) or days (TODAY, LONG) the result rests on. */
    val basis: Int = 0,
    /** OFTEN_OVER: the days of [basis] above the limit. */
    val overDays: Int = 0,
)

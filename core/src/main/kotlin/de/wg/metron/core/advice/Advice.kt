// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

import de.wg.metron.core.analysis.FindingKind
import java.time.LocalDate

/** How far back a recommendation looks: today's findings, the last week, or the last four weeks. */
enum class Span { TODAY, WEEK, LONG }

enum class Rule { FINDING, MORE_POWER, MORE_DATA, ALWAYS_BACKGROUND, WEAK_SIGNAL }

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

/** The values of one app on one day, by metric. */
data class AppDay(val day: LocalDate, val values: Map<Metric, Double>)

/** Sums of one block of 7 days, all of one access level and power source. */
data class Week(val lengthMs: Long, val days: Int, val baseMah: Double?, val apps: Map<String, AppWeek>)

data class AppWeek(val screenMs: Long, val values: Map<Metric, Double>)

data class Advice(
    val span: Span, val rule: Rule, val subject: String, val metric: Metric,
    /** Over the period, in the unit of [metric]; [normal] scaled to the same length, null when not known yet. */
    val value: Double, val normal: Double?,
    /** The same per hour (a share stays a share); what a follow-up compares with. */
    val rate: Double, val normalRate: Double?,
    /** What the action answers; the metric itself when nothing stands out. */
    val cause: Metric, val causeValue: Double? = null, val causeNormal: Double? = null,
    val finding: FindingKind? = null,
    /** WEAK_SIGNAL: true on workdays, false at the weekend, null on all days. */
    val workdays: Boolean? = null,
    /** WEAK_SIGNAL: share of the mobile network in the battery use on those days and on the others. */
    val cellShare: Double? = null, val cellShareOther: Double? = null,
    /** Weeks (WEEK) or days (TODAY, LONG) behind the normal value. */
    val basis: Int = 0,
)

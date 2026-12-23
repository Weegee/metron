// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import de.wg.metron.core.advice.Advice
import de.wg.metron.core.advice.AdviceLimits
import de.wg.metron.core.advice.AdviceRules
import de.wg.metron.core.advice.AppDay
import de.wg.metron.core.advice.AppWeek
import de.wg.metron.core.advice.DayFacts
import de.wg.metron.core.advice.Metric
import de.wg.metron.core.advice.Week
import de.wg.metron.core.analysis.Level
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs

/** What the rules read from the daily values. */
class AdviceSource(private val dao: DayDao) {
    /** The rules of a week and longer, and the days they rest on, all of [accessLevel] and [powerSource]. */
    data class Longer(
        val advice: List<Advice>, val missingDays: Int, val days: List<DayFacts>,
        val accessLevel: String, val powerSource: String?,
    )

    /** Compared are days of the level and source of the newest one; null without any day. */
    suspend fun longer(today: LocalDate): Longer? {
        val to = today.toEpochDay() - 1
        val from = to - WEEKS * 7 + 1
        val all = dao.days(from, to)
        val newest = all.lastOrNull { it.lengthMs > 0 } ?: return null
        val same = all.filter { it.accessLevel == newest.accessLevel && it.powerSource == newest.powerSource }
        val apps = dao.appWeeks(from, to, newest.accessLevel, newest.powerSource, AdviceLimits.MIN_DAY_MS)
            .groupBy { it.week }
        val valid = same.filter { it.lengthMs >= AdviceLimits.MIN_DAY_MS }.groupBy { ((to - it.epochDay) / 7).toInt() }
        val weeks = (0 until WEEKS).map { index ->
            val block = valid[index] ?: return@map null
            Week(
                block.sumOf { it.lengthMs }, block.size,
                block.mapNotNull { it.baseMah }.takeIf { it.isNotEmpty() }?.sum(),
                apps[index].orEmpty().associate { it.appKey to AppWeek(it.onScreenMs, it.values()) },
            )
        }
        val days = same.map { it.facts() }
        return Longer(
            AdviceRules.week(weeks) + AdviceRules.long(days, weeks), AdviceRules.missingDays(days, today), days,
            newest.accessLevel, newest.powerSource,
        )
    }

    /** The last four weeks of one app. */
    suspend fun own(subject: String, today: LocalDate): List<AppDay> =
        dao.appDays(subject, today.toEpochDay() - AdviceLimits.TODAY_DAYS, today.toEpochDay() - 1)
            .map { AppDay(LocalDate.ofEpochDay(it.epochDay), it.values()) }

    /** The daily rates of the reaction's metric on the valid days after it, at most four weeks. */
    suspend fun after(reaction: ReactionEntity, today: LocalDate): List<Double> {
        val metric = Metric.entries.firstOrNull { it.name == reaction.metric } ?: return emptyList()
        val from = reaction.epochDay + 1
        val to = minOf(today.toEpochDay() - 1, reaction.epochDay + AFTER_DAYS)
        // Only these two are known without deep access.
        val withoutDeep = metric == Metric.SERVICE || metric == Metric.BACKGROUND_DATA
        var days = dao.days(from, to).filter {
            it.lengthMs >= AdviceLimits.MIN_DAY_MS && (it.accessLevel == Level.DEEP.name ||
                withoutDeep && it.accessLevel == Level.USAGE.name)
        }
        if (metric == Metric.WEAK_SIGNAL) {
            val group = weekendOf(reaction)
            if (group != null) days = days.filter { isWeekend(it.epochDay) == group }
        }
        return when (metric) {
            Metric.RADIO -> days.mapNotNull { share(it.radioScreenOffMs, it.screenOffMs) }
            Metric.WEAK_SIGNAL -> days.mapNotNull { it.weakShare() }
            else -> {
                val byDay = dao.appDays(reaction.subject, from, to).associateBy { it.epochDay }
                days.mapNotNull { day ->
                    val row = byDay[day.epochDay]
                    if (metric == Metric.POWER_SHARE) {
                        day.baseMah?.takeIf { it > 0 }?.let { (row?.powerMah ?: 0.0) / it }
                    } else {
                        (row?.values()?.get(metric) ?: 0.0) / (day.lengthMs / HOUR_MS)
                    }
                }
            }
        }
    }

    /**
     * True when the reception advice was about weekends, false about workdays, null about all days: its value is the
     * median of its group over the four weeks before.
     */
    private suspend fun weekendOf(reaction: ReactionEntity): Boolean? {
        val before = dao.days(reaction.epochDay - WEEKS * 7, reaction.epochDay - 1)
            .filter { (it.signalTotalMs ?: 0) >= AdviceLimits.MIN_SIGNAL_MS }
            .takeLast(AdviceLimits.LONG_DAYS)
        val matching = listOf(true, false).filter { weekend ->
            val shares = before.filter { isWeekend(it.epochDay) == weekend }.mapNotNull { it.weakShare() }
            shares.isNotEmpty() && abs(AdviceRules.median(shares) - reaction.measured) < SAME
        }
        return matching.singleOrNull()
    }

    private fun isWeekend(epochDay: Long) =
        LocalDate.ofEpochDay(epochDay).dayOfWeek.let { it == DayOfWeek.SATURDAY || it == DayOfWeek.SUNDAY }

    private fun share(part: Long?, whole: Long?): Double? =
        if (part == null || whole == null || whole <= 0) null else part.toDouble() / whole

    private fun DayEntity.weakMs(): Long? = signalNoneMs?.let { none -> signalPoorMs?.let { none + it } }

    private fun DayEntity.weakShare(): Double? = share(weakMs(), signalTotalMs)

    private fun DayEntity.facts() = DayFacts(
        LocalDate.ofEpochDay(epochDay), lengthMs, baseMah, cellMah, radioScreenOffMs, screenOffMs, weakMs(), signalTotalMs,
    )

    private fun values(vararg values: Pair<Metric, Number?>): Map<Metric, Double> =
        values.mapNotNull { (metric, value) -> value?.let { metric to it.toDouble() } }.toMap()

    private fun AppDayEntity.values() = values(
        Metric.POWER to powerMah, Metric.CPU to cpuMs, Metric.WAKELOCK to partialWakelockMs, Metric.GPS to gpsMs,
        Metric.SERVICE to foregroundServiceMs, Metric.BACKGROUND_DATA to mobileBackgroundBytes,
        Metric.WAKEUPS to wakeupAlarms, Metric.JOBS to jobCount, Metric.WIFI_SCANS to wifiScansBackground,
    )

    private fun AppWeekRow.values() = values(
        Metric.POWER to powerMah, Metric.CPU to cpuMs, Metric.WAKELOCK to partialWakelockMs, Metric.GPS to gpsMs,
        Metric.SERVICE to foregroundServiceMs, Metric.BACKGROUND_DATA to mobileBackgroundBytes,
        Metric.WAKEUPS to wakeupAlarms, Metric.JOBS to jobCount, Metric.WIFI_SCANS to wifiScansBackground,
    )

    private companion object {
        /** The week looked at and the eight before. */
        const val WEEKS = AdviceLimits.MAX_WEEKS + 1
        const val AFTER_DAYS = 28L
        const val HOUR_MS = 60.0 * 60 * 1000
        const val SAME = 1e-9
    }
}

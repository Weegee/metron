// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import de.wg.metron.core.advice.Advice
import de.wg.metron.core.advice.AdviceLimits
import de.wg.metron.core.advice.AdviceRules
import de.wg.metron.core.advice.AppDay
import de.wg.metron.core.advice.AppWeek
import de.wg.metron.core.advice.DayFacts
import de.wg.metron.core.advice.Metric
import de.wg.metron.core.advice.Recent
import de.wg.metron.core.advice.Rule
import de.wg.metron.core.advice.Week
import de.wg.metron.core.analysis.Level
import java.time.LocalDate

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
        val same = comparable(today)
        val newest = same.lastOrNull() ?: return null
        val apps = dao.appWeeks(to - WEEKS * 7 + 1, to, newest.accessLevel, newest.powerSource, AdviceLimits.MIN_DAY_MS)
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
            AdviceRules.week(weeks) + AdviceRules.long(days, weeks, recent(same, to, newest.accessLevel)),
            AdviceRules.missingDays(days, today), days,
            newest.accessLevel, newest.powerSource,
        )
    }

    /** The valid days of the last four weeks up to [to] with every app's values on them, in one query. */
    private suspend fun recent(same: List<DayEntity>, to: Long, accessLevel: String): Recent? {
        val level = Level.entries.firstOrNull { it.name == accessLevel } ?: return null
        val from = to - AdviceLimits.LONG_DAYS + 1
        val days = same.filter { it.epochDay >= from && it.lengthMs >= AdviceLimits.MIN_DAY_MS }
        val kept = days.mapTo(HashSet()) { it.epochDay }
        val apps = dao.allAppDays(from, to).filter { it.epochDay in kept }.groupBy { it.appKey }
            .mapValues { (_, rows) -> rows.map { it.day() } }
        return Recent(level, days.map { it.facts() }, apps)
    }

    /** The days of the nine weeks before [today] that have the level and source of the newest one; empty without any. */
    internal suspend fun comparable(today: LocalDate): List<DayEntity> {
        val to = today.toEpochDay() - 1
        val all = dao.days(to - WEEKS * 7 + 1, to)
        val newest = all.lastOrNull { it.lengthMs > 0 } ?: return emptyList()
        return all.filter { it.accessLevel == newest.accessLevel && it.powerSource == newest.powerSource }
    }

    /** The last four weeks of one app. */
    suspend fun own(subject: String, today: LocalDate): List<AppDay> =
        dao.appDays(subject, today.toEpochDay() - AdviceLimits.TODAY_DAYS, today.toEpochDay() - 1)
            .map { it.day() }

    /**
     * The daily rates of the reaction's metric on the first [AdviceLimits.FOLLOW_FULL_DAYS] valid days after it,
     * however long they take: a weekend has only two, and days are missing while the phone is off or has less access.
     * Charge is only compared with days of the source it was measured with.
     */
    suspend fun after(reaction: ReactionEntity, today: LocalDate): List<Double> {
        val metric = Metric.entries.firstOrNull { it.name == reaction.metric } ?: return emptyList()
        // Only these two are known without deep access.
        val withoutDeep = metric == Metric.SERVICE || metric == Metric.BACKGROUND_DATA
        var days = dao.days(reaction.epochDay + 1, today.toEpochDay() - 1).filter {
            it.lengthMs >= AdviceLimits.MIN_DAY_MS && (it.accessLevel == Level.DEEP.name ||
                withoutDeep && it.accessLevel == Level.USAGE.name)
        }
        if (metric == Metric.POWER || metric == Metric.POWER_SHARE) {
            val source = comparable(LocalDate.ofEpochDay(reaction.epochDay)).lastOrNull()?.powerSource
            if (source != null) days = days.filter { it.powerSource == source }
        }
        return when (metric) {
            Metric.RADIO -> days.mapNotNull { share(it.radioScreenOffMs, it.screenOffMs) }.take(AdviceLimits.FOLLOW_FULL_DAYS)
            // Nothing a person does about reception shows in it.
            Metric.WEAK_SIGNAL -> emptyList()
            else -> {
                if (metric == Metric.POWER_SHARE) days = days.filter { (it.baseMah ?: 0.0) > 0 }
                days = days.take(AdviceLimits.FOLLOW_FULL_DAYS)
                if (days.isEmpty()) return emptyList()
                val byDay = dao.appDays(reaction.subject, days.first().epochDay, days.last().epochDay).associateBy { it.epochDay }
                days.map { day ->
                    val row = byDay[day.epochDay]
                    if (metric == Metric.POWER_SHARE) {
                        (row?.powerMah ?: 0.0) / day.baseMah!!
                    } else {
                        (row?.values()?.get(metric) ?: 0.0) / (day.lengthMs / HOUR_MS)
                    }
                }
            }
        }
    }

    private fun share(part: Long?, whole: Long?): Double? =
        if (part == null || whole == null || whole <= 0) null else part.toDouble() / whole

    private fun DayEntity.weakMs(): Long? = signalNoneMs?.let { none -> signalPoorMs?.let { none + it } }

    private fun DayEntity.facts() = DayFacts(
        LocalDate.ofEpochDay(epochDay), lengthMs, baseMah, cellMah, radioScreenOffMs, screenOffMs, weakMs(), signalTotalMs,
    )

    private fun values(vararg values: Pair<Metric, Number?>): Map<Metric, Double> =
        values.mapNotNull { (metric, value) -> value?.let { metric to it.toDouble() } }.toMap()

    private fun AppDayEntity.day() = AppDay(LocalDate.ofEpochDay(epochDay), values(), onScreenMs, longestWakelockMs)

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
        const val HOUR_MS = 60.0 * 60 * 1000
    }
}

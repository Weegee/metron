// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

import de.wg.metron.core.advice.AdviceLimits as L
import de.wg.metron.core.analysis.AppReport
import de.wg.metron.core.analysis.AppValues
import de.wg.metron.core.analysis.Finding
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.Findings
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.SYSTEM_PACKAGE
import de.wg.metron.core.analysis.Thresholds
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.EnumMap
import kotlin.math.ceil

/** Fixed rules that compare what a phone does now with what it normally does. */
object AdviceRules {
    private const val HOUR_MS = 60.0 * 60 * 1000
    private const val SYSTEM_SUBJECT = "system"

    /** What MORE_BACKGROUND looks at; battery use and mobile data have rules of their own. */
    private val BUSY = listOf(Metric.CPU, Metric.WAKELOCK, Metric.GPS, Metric.WAKEUPS, Metric.WIFI_SCANS, Metric.JOBS)

    fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val half = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[half] else (sorted[half - 1] + sorted[half]) / 2
    }

    private fun valid(days: List<DayFacts>) = days.filter { it.lengthMs >= L.MIN_DAY_MS }.sortedBy { it.day }

    internal fun metricOf(kind: FindingKind): Metric = when (kind) {
        FindingKind.BACKGROUND_CPU -> Metric.CPU
        FindingKind.STUCK_WAKELOCK, FindingKind.LONG_WAKELOCKS -> Metric.WAKELOCK
        FindingKind.FREQUENT_WAKEUPS -> Metric.WAKEUPS
        FindingKind.WIFI_SCANS -> Metric.WIFI_SCANS
        FindingKind.FREQUENT_JOBS -> Metric.JOBS
        FindingKind.BACKGROUND_GPS -> Metric.GPS
        FindingKind.LONG_FOREGROUND_SERVICE -> Metric.SERVICE
        FindingKind.BACKGROUND_DATA -> Metric.BACKGROUND_DATA
        FindingKind.MODEM_ACTIVE -> Metric.RADIO
    }

    private fun AppReport.amount(metric: Metric): Double? = when (metric) {
        Metric.CPU -> cpuMs
        Metric.WAKELOCK -> partialWakelockMs
        Metric.WAKEUPS -> wakeupAlarms
        Metric.WIFI_SCANS -> wifiScansBackground
        Metric.JOBS -> jobCount
        Metric.GPS -> gpsMs
        Metric.SERVICE -> foregroundServiceMs
        Metric.BACKGROUND_DATA -> mobileBackgroundBytes
        else -> null
    }?.toDouble()

    /**
     * One recommendation per finding, in their order. [own] gives the days of an app; a valid day without an entry
     * counts as nothing. [days] and those of [own] are of the access level of the findings.
     */
    fun today(
        findings: List<Finding>, apps: List<AppReport>, lengthMs: Long, own: (String) -> List<AppDay>, days: List<DayFacts>,
    ): List<Advice> {
        val recent = valid(days).takeLast(L.TODAY_DAYS)
        val hours = lengthMs / HOUR_MS
        return findings.mapNotNull { finding ->
            val metric = metricOf(finding.kind)
            if (metric == Metric.RADIO) {
                val shares = recent.mapNotNull { d ->
                    val off = d.screenOffMs ?: return@mapNotNull null
                    val radio = d.radioScreenOffMs ?: return@mapNotNull null
                    if (off > 0) radio.toDouble() / off else null
                }
                val normal = if (shares.size >= L.MIN_DAYS_TODAY) median(shares) else null
                return@mapNotNull Advice(
                    Span.TODAY, Rule.FINDING, finding.subject, metric, finding.value, normal, finding.value, normal, metric,
                    finding = finding.kind, basis = if (normal != null) shares.size else 0,
                )
            }
            val value = apps.firstOrNull { it.key == finding.subject }?.amount(metric) ?: return@mapNotNull null
            if (hours <= 0) return@mapNotNull null
            val byDay = own(finding.subject).associateBy { it.day }
            val rates = recent.map { d -> (byDay[d.day]?.values?.get(metric) ?: 0.0) / (d.lengthMs / HOUR_MS) }
            val normalRate = if (rates.size >= L.MIN_DAYS_TODAY) median(rates) else null
            Advice(
                Span.TODAY, Rule.FINDING, finding.subject, metric, value, normalRate?.let { it * hours },
                value / hours, normalRate, metric, finding = finding.kind, basis = if (normalRate != null) rates.size else 0,
            )
        }
    }

    private fun Week?.counts() = this != null && days >= L.MIN_DAYS_PER_WEEK && lengthMs >= L.MIN_WEEK_MS

    private fun Week.rate(key: String, metric: Metric) = (apps[key]?.values?.get(metric) ?: 0.0) / (lengthMs / HOUR_MS)

    /** [weeks]: index 0 is the last 7 days, 1 the 7 before, and so on. */
    fun week(weeks: List<Week?>): List<Advice> {
        val current = weeks.firstOrNull()?.takeIf { it.counts() } ?: return emptyList()
        val earlier = weeks.drop(1).take(L.MAX_WEEKS).filter { it.counts() }.filterNotNull()
        if (earlier.size < L.MIN_WEEKS) return emptyList()
        val hours = current.lengthMs / HOUR_MS

        fun advice(rule: Rule, key: String, metric: Metric, rate: Double, normalRate: Double): Advice {
            val cause = L.CAUSE_MINIMUM.mapNotNull { (candidate, minimum) ->
                val amount = current.apps.getValue(key).values[candidate] ?: return@mapNotNull null
                if (amount < minimum) return@mapNotNull null
                val usual = median(earlier.map { it.rate(key, candidate) })
                val ratio = if (usual > 0) amount / hours / usual else Double.POSITIVE_INFINITY
                if (ratio >= L.CAUSE_FACTOR) Triple(candidate, amount to usual * hours, ratio) else null
            }.maxByOrNull { it.third }
            return Advice(
                Span.WEEK, rule, key, metric, rate * hours, normalRate * hours, rate, normalRate,
                cause?.first ?: metric, cause?.second?.first, cause?.second?.second, basis = earlier.size,
            )
        }

        /** The rate and its median when the app needs at least [L.FACTOR] as much and more than in any week before. */
        fun jump(key: String, metric: Metric): Pair<Double, Double>? {
            val rate = current.rate(key, metric)
            val before = earlier.map { it.rate(key, metric) }
            val usual = median(before)
            val jumped = usual > 0 && rate >= L.FACTOR * usual && rate > before.max()
            return if (jumped) rate to usual else null
        }

        fun screenExplains(key: String, ratio: Double): Boolean {
            val screen = current.apps.getValue(key).screenMs / hours
            val usualScreen = median(earlier.map { (it.apps[key]?.screenMs ?: 0L) / (it.lengthMs / HOUR_MS) })
            val screenRatio = when {
                usualScreen > 0 -> screen / usualScreen
                screen > 0 -> Double.POSITIVE_INFINITY
                else -> 1.0
            }
            return screenRatio >= L.SCREEN_EXPLAINS * ratio
        }

        // All system UIDs together are no app that could be stopped or restricted.
        val keys = current.apps.keys - SYSTEM_PACKAGE
        val base = current.baseMah
        val power = keys.mapNotNull { key ->
            val (rate, usual) = jump(key, Metric.POWER) ?: return@mapNotNull null
            val extra = (rate - usual) * hours
            if (base == null || base <= 0 || extra < L.MIN_EXTRA_SHARE * base) return@mapNotNull null
            if (screenExplains(key, rate / usual)) return@mapNotNull null
            advice(Rule.MORE_POWER, key, Metric.POWER, rate, usual) to extra / base
        }.sortedByDescending { it.second }.map { it.first }

        val more = power.mapTo(HashSet()) { it.subject }
        val data = keys.filterNot { it in more }.mapNotNull { key ->
            val (rate, usual) = jump(key, Metric.BACKGROUND_DATA) ?: return@mapNotNull null
            val extra = (rate - usual) * hours
            if (extra < L.MIN_EXTRA_DATA_PER_WEEK) return@mapNotNull null
            advice(Rule.MORE_DATA, key, Metric.BACKGROUND_DATA, rate, usual) to extra
        }.sortedByDescending { it.second }.map { it.first }

        val named = more + data.map { it.subject }
        val busy = keys.filterNot { it in named }.mapNotNull { key ->
            BUSY.mapNotNull { metric ->
                val (rate, usual) = jump(key, metric) ?: return@mapNotNull null
                if ((rate - usual) * hours < L.CAUSE_MINIMUM.getValue(metric)) return@mapNotNull null
                // Only these two grow with the time on screen.
                if ((metric == Metric.CPU || metric == Metric.GPS) && screenExplains(key, rate / usual)) return@mapNotNull null
                Advice(
                    Span.WEEK, Rule.MORE_BACKGROUND, key, metric, rate * hours, usual * hours, rate, usual, metric,
                    basis = earlier.size,
                ) to rate / usual
            }.maxByOrNull { it.second }
        }.sortedByDescending { it.second }.map { it.first }

        return power + data + busy
    }

    /**
     * What holds for four weeks: weak reception, apps that always run in the background, and with [recent] apps that
     * are not used, are often above a limit or are exempt from battery optimisation. [UNUSED][Rule.UNUSED] and
     * [UNRESTRICTED][Rule.UNRESTRICTED] are only candidates: what Android says about the app now decides.
     */
    fun long(days: List<DayFacts>, weeks: List<Week?>, recent: Recent? = null): List<Advice> =
        listOfNotNull(weakSignal(days)) + recent?.let(::unused).orEmpty() + alwaysBackground(weeks) +
            recent?.let(::oftenOver).orEmpty() + recent?.let(::unrestricted).orEmpty()

    private fun rates(metric: Metric, days: List<DayFacts>, own: Map<LocalDate, AppDay>) =
        days.map { (own[it.day]?.values?.get(metric) ?: 0.0) / (it.lengthMs / HOUR_MS) }

    private fun shares(days: List<DayFacts>, own: Map<LocalDate, AppDay>) =
        days.filter { (it.baseMah ?: 0.0) > 0 }.map { (own[it.day]?.values?.get(Metric.POWER) ?: 0.0) / it.baseMah!! }

    /** The part of the battery use of [days], 0 when it is not known. */
    private fun share(days: List<DayFacts>, own: Map<LocalDate, AppDay>): Double {
        val known = days.filter { (it.baseMah ?: 0.0) > 0 }
        val base = known.sumOf { it.baseMah!! }
        return if (base > 0) known.sumOf { own[it.day]?.values?.get(Metric.POWER) ?: 0.0 } / base else 0.0
    }

    /** A recommendation over [days] without a normal value; what a follow-up compares with is the middle day. */
    private fun total(
        rule: Rule, key: String, metric: Metric, days: List<DayFacts>, own: Map<LocalDate, AppDay>,
    ): Advice {
        val isShare = metric == Metric.POWER_SHARE
        val value = if (isShare) share(days, own) else days.sumOf { own[it.day]?.values?.get(metric) ?: 0.0 }
        val daily = if (isShare) shares(days, own) else rates(metric, days, own)
        return Advice(
            Span.LONG, rule, key, metric, value, null, if (daily.isEmpty()) 0.0 else median(daily), null, metric,
            basis = days.size,
        )
    }

    private fun Recent.byDay(): List<Pair<String, Map<LocalDate, AppDay>>> =
        (apps - SYSTEM_PACKAGE).map { (key, own) -> key to own.associateBy { it.day } }

    private fun unused(recent: Recent): List<Advice> {
        val days = recent.days
        if (days.size < L.MIN_LONG_DAYS) return emptyList()
        val weeks = days.size / 7.0
        return recent.byDay().mapNotNull { (key, own) ->
            if (days.any { (own[it.day]?.screenMs ?: 0) > 0 }) return@mapNotNull null
            fun weekly(metric: Metric) = days.sumOf { own[it.day]?.values?.get(metric) ?: 0.0 } / weeks
            val metric = when {
                share(days, own) >= L.UNUSED_SHARE -> Metric.POWER_SHARE
                weekly(Metric.BACKGROUND_DATA) >= L.UNUSED_DATA_PER_WEEK -> Metric.BACKGROUND_DATA
                weekly(Metric.CPU) > L.CAUSE_MINIMUM.getValue(Metric.CPU) -> Metric.CPU
                weekly(Metric.WAKELOCK) > L.CAUSE_MINIMUM.getValue(Metric.WAKELOCK) -> Metric.WAKELOCK
                else -> return@mapNotNull null
            }
            total(Rule.UNUSED, key, metric, days, own) to share(days, own)
        }.sortedByDescending { it.second }.map { it.first }
    }

    /** Per app and action the limit that was crossed on the most days. */
    private fun oftenOver(recent: Recent): List<Advice> {
        val days = recent.days
        if (recent.level == Level.BASIC || days.size < L.MIN_VALID_DAYS_OFTEN) return emptyList()
        val needed = maxOf(L.MIN_OFTEN_DAYS, ceil(L.OFTEN_SHARE * days.size).toInt())
        return recent.byDay().flatMap { (key, own) ->
            val counts = EnumMap<FindingKind, Int>(FindingKind::class.java)
            for (day in days) {
                val values = own[day.day]?.findingValues(key) ?: continue
                Findings.over(values, recent.level, day.lengthMs) { kind, _, _ -> counts[kind] = (counts[kind] ?: 0) + 1 }
            }
            counts.entries.filter { it.value >= needed }.sortedByDescending { it.value }
                .distinctBy { kindOf(metricOf(it.key)) }
                .map { (kind, over) ->
                    total(Rule.OFTEN_OVER, key, metricOf(kind), days, own).copy(finding = kind, overDays = over)
                }
        }.sortedByDescending { it.overDays }
    }

    private fun AppDay.findingValues(key: String): AppValues {
        fun long(metric: Metric) = values[metric]?.toLong()
        return AppValues(
            key, screenMs, long(Metric.CPU), longestWakelockMs, long(Metric.WAKELOCK), long(Metric.WAKEUPS),
            long(Metric.WIFI_SCANS), long(Metric.JOBS), long(Metric.GPS), long(Metric.SERVICE) ?: 0,
            long(Metric.BACKGROUND_DATA) ?: 0,
        )
    }

    private fun unrestricted(recent: Recent): List<Advice> {
        val days = recent.days
        if (days.size < L.MIN_DAYS_UNRESTRICTED) return emptyList()
        return recent.byDay().mapNotNull { (key, own) ->
            fun sum(metric: Metric) = days.sumOf { own[it.day]?.values?.get(metric) ?: 0.0 }
            val screen = days.sumOf { own[it.day]?.screenMs ?: 0L }
            if (share(days, own) < L.UNRESTRICTED_SHARE) return@mapNotNull null
            if (maxOf(sum(Metric.CPU), sum(Metric.SERVICE)) <= Thresholds.SCREEN_FACTOR * screen) return@mapNotNull null
            total(Rule.UNRESTRICTED, key, Metric.POWER_SHARE, days, own)
        }.sortedByDescending { it.value }
    }

    private fun alwaysBackground(weeks: List<Week?>): List<Advice> {
        val four = weeks.take(L.LONG_DAYS / 7)
        if (four.size < L.LONG_DAYS / 7 || !four.all { it.counts() }) return emptyList()
        val blocks = four.filterNotNull()
        if (blocks.any { (it.baseMah ?: 0.0) <= 0 }) return emptyList()
        val base = blocks.sumOf { it.baseMah!! }
        val days = blocks.sumOf { it.days }
        val keys = blocks.flatMapTo(LinkedHashSet()) { it.apps.keys } - SYSTEM_PACKAGE
        fun sum(key: String, metric: Metric) = blocks.sumOf { it.apps[key]?.values?.get(metric) ?: 0.0 }
        val shares = keys.associateWith { sum(it, Metric.POWER) / base }.filterValues { it > 0 }
        return shares.entries.sortedByDescending { it.value }.mapNotNull { (key, share) ->
            if (share < L.ALWAYS_SHARE) return@mapNotNull null
            val everyWeek = blocks.all { (it.apps[key]?.values?.get(Metric.POWER) ?: 0.0) >= L.ALWAYS_SHARE_EACH_WEEK * it.baseMah!! }
            val screen = blocks.sumOf { it.apps[key]?.screenMs ?: 0L }
            val runs = maxOf(sum(key, Metric.CPU), sum(key, Metric.SERVICE)) > Thresholds.SCREEN_FACTOR * screen
            if (!everyWeek || screen > L.ALWAYS_SCREEN_MS_PER_DAY * days || !runs) return@mapNotNull null
            val others = shares.filterKeys { it != key }.values.toList()
            if (others.isEmpty()) return@mapNotNull null
            val normal = median(others)
            Advice(
                Span.LONG, Rule.ALWAYS_BACKGROUND, key, Metric.POWER_SHARE, share, normal, share, normal,
                Metric.POWER_SHARE, basis = days,
            )
        }
    }

    private fun weakSignal(days: List<DayFacts>): Advice? {
        val measured = days.sortedBy { it.day }.takeLast(L.LONG_DAYS)
            .filter { (it.signalTotalMs ?: 0) >= L.MIN_SIGNAL_MS && it.signalWeakMs != null }
        if (measured.size < L.MIN_LONG_DAYS) return null
        // A phone without a SIM counts all its time as no signal.
        if (measured.sumOf { it.signalTotalMs!! } <= measured.sumOf { it.signalWeakMs!! }) return null
        fun share(d: DayFacts) = d.signalWeakMs!!.toDouble() / d.signalTotalMs!!
        fun cellShare(group: List<DayFacts>): Double? {
            val known = group.filter { it.cellMah != null && it.baseMah != null }
            val base = known.sumOf { it.baseMah!! }
            return if (base > 0) known.sumOf { it.cellMah!! } / base else null
        }
        fun advice(value: Double, normal: Double, workdays: Boolean?, on: List<DayFacts>, off: List<DayFacts>) = Advice(
            Span.LONG, Rule.WEAK_SIGNAL, SYSTEM_SUBJECT, Metric.WEAK_SIGNAL, value, normal, value, normal,
            Metric.WEAK_SIGNAL, workdays = workdays, cellShare = cellShare(on),
            cellShareOther = if (off.isEmpty()) null else cellShare(off), basis = measured.size,
        )

        val (weekend, work) = measured.partition { it.day.dayOfWeek == DayOfWeek.SATURDAY || it.day.dayOfWeek == DayOfWeek.SUNDAY }
        if (work.size >= L.MIN_DAYS_PER_GROUP && weekend.size >= L.MIN_DAYS_PER_GROUP) {
            val onWork = median(work.map(::share))
            val onWeekend = median(weekend.map(::share))
            val high = maxOf(onWork, onWeekend)
            val low = minOf(onWork, onWeekend)
            if (high >= L.WEAK_SHARE && high >= L.FACTOR * low) {
                val workdays = onWork >= onWeekend
                return advice(high, low, workdays, if (workdays) work else weekend, if (workdays) weekend else work)
            }
        }
        val all = measured.map(::share).sorted()
        val middle = median(all)
        if (middle < L.WEAK_SHARE) return null
        return advice(middle, all[(all.size - 1) / 4], null, measured, emptyList())
    }

    /**
     * Each action once per subject, from the shortest span, in the order of [all]. An app that is not used is not also
     * named for running all the time. To be called after what does not apply was taken out.
     */
    fun distinct(all: List<Advice>): List<Advice> {
        val unused = all.filter { it.rule == Rule.UNUSED }.mapTo(HashSet()) { it.subject }
        val kept = all.filterNot { it.rule == Rule.ALWAYS_BACKGROUND && it.subject in unused }
        val first = kept.sortedBy { it.span }.distinctBy { it.subject to it.kind }.toHashSet()
        return kept.filter { it in first }
    }

    /**
     * At most [L.TOP] of a week and of four weeks each, in their order. To be called last: what was put away must not
     * take the place of the next one.
     */
    fun top(all: List<Advice>): List<Advice> {
        val longer = all.filter { it.span != Span.TODAY }.groupBy { it.span }.flatMap { (_, list) -> list.take(L.TOP) }
        return all.filter { it.span == Span.TODAY } + longer
    }

    /** Days still to come until four weeks have passed since the first valid day. */
    fun missingDays(days: List<DayFacts>, today: LocalDate): Int {
        val first = valid(days).firstOrNull()?.day ?: return L.LONG_DAYS
        return (L.LONG_DAYS - ChronoUnit.DAYS.between(first, today)).coerceIn(0L, L.LONG_DAYS.toLong()).toInt()
    }
}

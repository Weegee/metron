// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

import de.wg.metron.core.advice.AdviceLimits as L
import de.wg.metron.core.analysis.AppReport
import de.wg.metron.core.analysis.Finding
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.SYSTEM_PACKAGE
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Fixed rules that compare what a phone does now with what it normally does. */
object AdviceRules {
    private const val HOUR_MS = 60.0 * 60 * 1000
    private const val SYSTEM_SUBJECT = "system"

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

        // All system UIDs together are no app that could be stopped or restricted.
        val keys = current.apps.keys - SYSTEM_PACKAGE
        val base = current.baseMah
        val power = keys.mapNotNull { key ->
            val (rate, usual) = jump(key, Metric.POWER) ?: return@mapNotNull null
            val extra = (rate - usual) * hours
            if (base == null || base <= 0 || extra < L.MIN_EXTRA_SHARE * base) return@mapNotNull null
            val screen = current.apps.getValue(key).screenMs / hours
            val usualScreen = median(earlier.map { (it.apps[key]?.screenMs ?: 0L) / (it.lengthMs / HOUR_MS) })
            val screenRatio = when {
                usualScreen > 0 -> screen / usualScreen
                screen > 0 -> Double.POSITIVE_INFINITY
                else -> 1.0
            }
            if (screenRatio >= L.SCREEN_EXPLAINS * (rate / usual)) return@mapNotNull null
            advice(Rule.MORE_POWER, key, Metric.POWER, rate, usual) to extra / base
        }.sortedByDescending { it.second }.map { it.first }

        val more = power.mapTo(HashSet()) { it.subject }
        val data = keys.filterNot { it in more }.mapNotNull { key ->
            val (rate, usual) = jump(key, Metric.BACKGROUND_DATA) ?: return@mapNotNull null
            val extra = (rate - usual) * hours
            if (extra < L.MIN_EXTRA_DATA_PER_WEEK) return@mapNotNull null
            advice(Rule.MORE_DATA, key, Metric.BACKGROUND_DATA, rate, usual) to extra
        }.sortedByDescending { it.second }.map { it.first }

        return power + data
    }

    /** What holds for four weeks: weak reception and apps that always run in the background. */
    fun long(days: List<DayFacts>, weeks: List<Week?>): List<Advice> =
        listOfNotNull(weakSignal(days)) + alwaysBackground(weeks)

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
            val runs = maxOf(sum(key, Metric.CPU), sum(key, Metric.SERVICE)) > 2.0 * screen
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

    /** Per subject only the shortest span; reception and radio findings share the subject "system". */
    fun distinct(all: List<Advice>): List<Advice> {
        val shortest = all.groupBy { it.subject }.mapValues { (_, list) -> list.minOf { it.span } }
        return all.filter { it.span == shortest[it.subject] }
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

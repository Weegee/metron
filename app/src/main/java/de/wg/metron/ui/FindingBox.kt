// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.pluralStringResource
import de.wg.metron.core.advice.Advice
import de.wg.metron.core.advice.AdviceKind
import de.wg.metron.core.advice.measurable
import de.wg.metron.core.analysis.Thresholds
import de.wg.metron.core.advice.AdviceLimits
import de.wg.metron.core.advice.Proof
import de.wg.metron.core.advice.kind
import de.wg.metron.core.advice.FollowResult
import de.wg.metron.core.advice.Metric
import de.wg.metron.core.advice.Rule
import de.wg.metron.core.advice.Span
import java.time.format.DateTimeFormatter
import de.wg.metron.R
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.SystemPart

/**
 * One finding as a card: a tap opens what it is about. [actions] stand below the text, outside the tap target.
 */
@Composable
fun FindingBox(
    finding: FindingUi, format: Format, nowMs: Long, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (finding.strong) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = if (finding.strong) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Column {
            Row(
                (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FindingLead(finding)
                val line = findingText(finding, format, nowMs)
                // A term on the line of a tappable row would take the tap that opens it.
                if (onClick != null) Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                else TermText(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                if (onClick != null) Icon(painterResource(R.drawable.ic_chevron), contentDescription = null)
            }
            if (actions != null) Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) { actions() }
        }
    }
}

/** The icon of the app the finding is about, with the warning symbol at its corner. */
@Composable
internal fun FindingLead(finding: FindingUi) {
    // As wide as an app icon alone, so that the text beside it starts at the same edge in every row.
    Box(Modifier.size(32.dp)) {
        if (finding.kind == FindingKind.MODEM_ACTIVE) PartSymbol(SystemPart.CELL, 32.dp) else AppIcon(finding.packageName, finding.name, 32.dp)
        // Weight by symbol as well as by the colour of the card.
        Icon(painterResource(if (finding.strong) R.drawable.ic_warning else R.drawable.ic_alert),
            contentDescription = stringResource(if (finding.strong) R.string.finding_strong else R.string.finding_notice),
            modifier = Modifier.align(Alignment.BottomEnd).offset(6.dp, 6.dp).size(18.dp))
    }
}

@Composable
fun findingText(f: FindingUi, format: Format, nowMs: Long): String {
    val since = format.dateTime(f.sinceMs)
    val ms = f.value.toLong()
    return when (f.kind) {
        FindingKind.BACKGROUND_CPU -> stringResource(R.string.finding_background_cpu, f.name, format.duration(ms), since)
        FindingKind.STUCK_WAKELOCK -> stringResource(R.string.finding_stuck_wakelock, f.name, format.duration(ms))
        FindingKind.LONG_WAKELOCKS -> stringResource(R.string.finding_long_wakelocks, f.name, format.duration(ms), since)
        FindingKind.FREQUENT_WAKEUPS -> stringResource(R.string.finding_frequent_wakeups, f.name, format.number(f.value, 0))
        FindingKind.WIFI_SCANS -> stringResource(R.string.finding_wifi_scans, f.name, format.number(f.value, 0))
        FindingKind.FREQUENT_JOBS -> stringResource(R.string.finding_frequent_jobs, f.name, format.number(f.value, 0))
        FindingKind.BACKGROUND_GPS -> stringResource(R.string.finding_background_gps, f.name, format.duration(ms), since)
        FindingKind.MODEM_ACTIVE -> stringResource(R.string.finding_modem_active, f.name, format.percent(f.value * 100))
        FindingKind.LONG_FOREGROUND_SERVICE -> stringResource(R.string.finding_long_foreground_service, f.name, format.duration(ms), since)
        FindingKind.BACKGROUND_DATA -> stringResource(R.string.finding_background_data, f.name, format.megabytes(f.value.toLong()), since)
    }
}

/** A row of the Findings page and of an app's page: what to do or what it is about, one tap away from the rest. */
@Composable
internal fun AdviceRow(
    title: String, text: String, values: String?, strong: Boolean, modifier: Modifier,
    /** Null: the row opens nothing and says all there is. */
    onClick: (() -> Unit)?,
    /** A dimmed last line, such as that the saving is not proven. */
    note: String? = null,
    /** A small first line, such as how far back the row looks. */
    above: String? = null,
    lead: @Composable () -> Unit,
) {
    val color = if (strong) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerLow
    val content = if (strong) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(16.dp)
    val body: @Composable () -> Unit = {
        Row(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            lead()
            Column(Modifier.weight(1f)) {
                if (above != null) Text(above, style = MaterialTheme.typography.labelMedium,
                    color = LocalContentColor.current.copy(alpha = 0.75f))
                Text(title, style = MaterialTheme.typography.titleMedium.splitByRule())
                // The row's own line stays plain: a term on it would take the tap that opens the row.
                Text(text, style = MaterialTheme.typography.bodyMedium)
                if (values != null) TermText(values, style = MaterialTheme.typography.bodyMedium)
                if (note != null) TermText(note, style = MaterialTheme.typography.bodySmall,
                    color = LocalContentColor.current.copy(alpha = 0.75f))
            }
            if (onClick != null) Icon(painterResource(R.drawable.ic_chevron), contentDescription = null)
        }
    }
    if (onClick != null) {
        Surface(onClick, modifier.fillMaxWidth(), shape = shape, color = color, contentColor = content, content = body)
    } else {
        // Read as one by a screen reader, like the rows that open something.
        Surface(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, shape, color, content, content = body)
    }
}

/** The app behind [subject], or the mobile network where there is none. */
@Composable
internal fun SubjectIcon(subject: String, packageName: String?, name: String) {
    if (subject == SYSTEM_SUBJECT) PartSymbol(SystemPart.CELL, 32.dp) else AppIcon(packageName, name, 32.dp)
}

internal const val SYSTEM_SUBJECT = "system"

/** A value or normal value of [metric] as people read it. */
@Composable
internal fun metricValue(metric: Metric, value: Double, format: Format): String = when (metric) {
    Metric.POWER -> stringResource(R.string.format_mah, format.milliampHours(value))
    Metric.CPU, Metric.WAKELOCK, Metric.GPS, Metric.SERVICE -> format.duration(value.toLong())
    Metric.BACKGROUND_DATA -> format.megabytes(value.toLong())
    Metric.WAKEUPS, Metric.WIFI_SCANS, Metric.JOBS -> stringResource(R.string.format_times, format.number(value, 0))
    Metric.POWER_SHARE, Metric.RADIO, Metric.WEAK_SIGNAL -> format.percent(value * 100)
}

/**
 * A value of [advice] in [metric]: a counter becomes a rate per hour, as the finding's sentence names it. All values of
 * an advice are over the same period, which is as many hours as its value holds its rate.
 */
@Composable
internal fun adviceAmount(advice: Advice, metric: Metric, value: Double, format: Format): String {
    val counter = metric == Metric.WAKEUPS || metric == Metric.WIFI_SCANS || metric == Metric.JOBS
    if (!counter || advice.rate <= 0 || advice.value <= 0) return metricValue(metric, value, format)
    val perHour = value / (advice.value / advice.rate)
    return stringResource(R.string.format_per_hour, format.number(perHour, if (perHour < 10) 1 else 0))
}

/** What to do about it, naming the app. */
@Composable
internal fun adviceAction(advice: Advice, name: String): String {
    val id = when (advice.kind) {
        AdviceKind.STOP -> R.string.advice_action_stop
        AdviceKind.END_SERVICE -> R.string.advice_action_service
        AdviceKind.LOCATION -> R.string.advice_action_location
        AdviceKind.DATA_OFF -> R.string.advice_action_data
        AdviceKind.RESTRICT -> R.string.advice_action_restrict
        AdviceKind.WIFI_CALLING -> R.string.advice_action_wifi_calling
        AdviceKind.NETWORK -> R.string.advice_action_radio
        AdviceKind.UNINSTALL -> R.string.advice_action_uninstall
        AdviceKind.OPTIMISE -> R.string.advice_action_optimise
    }
    return stringResource(id, name)
}

/** The line about what is known of the saving; null where it is proven. */
@Composable
internal fun adviceEvidence(advice: Advice): String? {
    if (advice.kind.evidence.proof == Proof.PROVEN) return null
    // Where the days after it can show nothing, as after Wi-Fi calling, Metron does not say that it checks.
    return stringResource(if (advice.measurable) R.string.advice_unproven else R.string.advice_unproven_unchecked)
}

/** The same in two words, for a row of the list. */
@Composable
internal fun adviceEvidenceShort(advice: Advice): String? =
    if (advice.kind.evidence.proof == Proof.PROVEN) null else stringResource(R.string.advice_unproven_short)

/** What a value of [metric] measures. */
internal fun metricName(metric: Metric): Int = when (metric) {
    Metric.POWER -> R.string.advice_cause_power
    Metric.CPU -> R.string.advice_cause_cpu
    Metric.WAKELOCK -> R.string.advice_cause_wakelock
    Metric.GPS -> R.string.advice_cause_gps
    Metric.SERVICE -> R.string.advice_cause_service
    Metric.BACKGROUND_DATA -> R.string.advice_cause_data
    Metric.WAKEUPS -> R.string.advice_cause_wakeups
    Metric.JOBS -> R.string.advice_cause_jobs
    Metric.WIFI_SCANS -> R.string.advice_cause_scans
    Metric.POWER_SHARE -> R.string.advice_cause_share
    Metric.RADIO -> R.string.advice_cause_radio
    Metric.WEAK_SIGNAL -> R.string.advice_cause_weak
}

/** What was found, in one sentence. */
@Composable
internal fun adviceFinding(a: AdviceUi, format: Format, nowMs: Long): String {
    val advice = a.advice
    val finding = a.finding
    if (finding != null) return findingText(finding, format, nowMs)
    fun times(): String {
        val ratio = advice.normal?.takeIf { it > 0 }?.let { advice.value / it } ?: 0.0
        val tenths = kotlin.math.round(ratio * 10) / 10
        return format.number(tenths, if (tenths % 1.0 == 0.0) 0 else 1)
    }
    return when (advice.rule) {
        Rule.MORE_DATA -> stringResource(R.string.advice_more_data, a.name, times())
        Rule.ALWAYS_BACKGROUND -> stringResource(R.string.advice_always_background, a.name)
        Rule.WEAK_SIGNAL -> stringResource(
            when (advice.workdays) {
                true -> R.string.advice_weak_workdays
                false -> R.string.advice_weak_weekend
                null -> R.string.advice_weak_all
            },
        )
        Rule.MORE_POWER, Rule.FINDING -> stringResource(R.string.advice_more_power, a.name, times())
        Rule.MORE_BACKGROUND -> stringResource(R.string.advice_more_background, a.name, times())
        Rule.OFTEN_OVER -> stringResource(R.string.advice_often_over, a.name, advice.overDays, advice.basis)
        Rule.UNUSED -> stringResource(R.string.advice_unused, a.name)
        Rule.UNRESTRICTED -> stringResource(R.string.advice_unrestricted, a.name)
    }
}

/** Measured and normal value in one line; only the normal one where the finding's sentence names the other. */
@Composable
internal fun adviceValues(advice: Advice, format: Format): String {
    val name = stringResource(metricName(advice.metric))
    when (advice.rule) {
        Rule.OFTEN_OVER -> return stringResource(R.string.advice_over_limit, name)
        Rule.UNUSED, Rule.UNRESTRICTED ->
            return stringResource(R.string.advice_total, name, adviceAmount(advice, advice.metric, advice.value, format))
        else -> Unit
    }
    val normal = advice.normal ?: return stringResource(R.string.advice_normal_unknown)
    if (advice.rule == Rule.FINDING) {
        return stringResource(R.string.advice_normally, adviceAmount(advice, advice.metric, normal, format))
    }
    val text = when (advice.workdays) {
        true -> R.string.advice_values_weekend
        false -> R.string.advice_values_workdays
        null -> R.string.advice_values
    }
    val values = stringResource(text, adviceAmount(advice, advice.metric, advice.value, format),
        adviceAmount(advice, advice.metric, normal, format))
    // The sentence above does not say what is measured.
    return if (advice.rule == Rule.MORE_BACKGROUND) stringResource(R.string.advice_named, name, values) else values
}

/** The limit of the findings that [kind] stands for, as a sentence. */
@Composable
private fun limitText(kind: FindingKind, format: Format): String {
    fun per(value: Double) = format.number(value, 0)
    return when (kind) {
        FindingKind.BACKGROUND_CPU -> stringResource(R.string.advice_limit_cpu, format.duration(Thresholds.BACKGROUND_CPU_MIN_MS),
            format.percent(Thresholds.BACKGROUND_CPU_WINDOW_SHARE * 100))
        FindingKind.STUCK_WAKELOCK -> stringResource(R.string.advice_limit_stuck, format.duration(Thresholds.STUCK_WAKELOCK_MS))
        FindingKind.LONG_WAKELOCKS ->
            stringResource(R.string.advice_limit_awake, format.duration(Thresholds.LONG_WAKELOCKS_MS_PER_DAY))
        FindingKind.FREQUENT_WAKEUPS -> stringResource(R.string.advice_limit_wakeups, per(Thresholds.WAKEUPS_PER_HOUR))
        FindingKind.WIFI_SCANS -> stringResource(R.string.advice_limit_scans, per(Thresholds.WIFI_SCANS_PER_HOUR))
        FindingKind.FREQUENT_JOBS -> stringResource(R.string.advice_limit_jobs, per(Thresholds.JOBS_PER_HOUR))
        FindingKind.BACKGROUND_GPS -> stringResource(R.string.advice_limit_gps, format.duration(Thresholds.BACKGROUND_GPS_MIN_MS))
        FindingKind.LONG_FOREGROUND_SERVICE ->
            stringResource(R.string.advice_limit_service, format.duration(Thresholds.FOREGROUND_SERVICE_MS_PER_DAY))
        FindingKind.BACKGROUND_DATA ->
            stringResource(R.string.advice_limit_data, format.megabytes(Thresholds.BACKGROUND_DATA_BYTES_PER_DAY))
        // No app has this one.
        FindingKind.MODEM_ACTIVE -> ""
    }
}

/** Why the action is this one, one sentence per reason; empty when the finding says it all. */
@Composable
internal fun adviceReasons(advice: Advice, format: Format): List<String> {
    val reasons = mutableListOf<String>()
    val causeValue = advice.causeValue
    val causeNormal = advice.causeNormal
    if (causeValue != null && causeNormal != null) {
        reasons += stringResource(R.string.advice_cause, stringResource(metricName(advice.cause)),
            adviceAmount(advice, advice.cause, causeValue, format), adviceAmount(advice, advice.cause, causeNormal, format))
    }
    val screenRuledOut = advice.rule == Rule.MORE_POWER ||
        advice.rule == Rule.MORE_BACKGROUND && (advice.cause == Metric.CPU || advice.cause == Metric.GPS)
    if (screenRuledOut) reasons += stringResource(R.string.advice_not_screen)
    if (advice.rule == Rule.OFTEN_OVER) advice.finding?.let { reasons += limitText(it, format) }
    if (advice.rule == Rule.UNUSED) reasons += stringResource(R.string.advice_unused_caveat)
    if (advice.rule == Rule.UNRESTRICTED) reasons += stringResource(R.string.advice_unrestricted_reason)
    if (advice.rule == Rule.WEAK_SIGNAL) reasons += stringResource(R.string.advice_weak_share)
    val cell = advice.cellShare
    val other = advice.cellShareOther
    if (cell != null && other != null) {
        reasons += stringResource(R.string.advice_weak_cost, format.percent(cell * 100), format.percent(other * 100))
    }
    return reasons
}

/** What the normal value is, where it is one of the person's own earlier values. */
@Composable
internal fun adviceBasis(advice: Advice): String? {
    if (advice.normal == null || advice.basis <= 0) return null
    val plural = when (advice.span) {
        Span.WEEK -> R.plurals.advice_basis_weeks
        Span.TODAY -> R.plurals.advice_basis_days
        Span.LONG -> return null
    }
    return pluralStringResource(plural, advice.basis, advice.basis)
}

/** [result] on [days] valid days: provisional, with the count, until four weeks of them are there. */
@Composable
private fun counted(result: String, days: Int): String =
    if (days >= AdviceLimits.FOLLOW_FULL_DAYS) result
    else stringResource(R.string.advice_provisional, days, AdviceLimits.FOLLOW_FULL_DAYS, result)

/** What the days since the action show. */
@Composable
internal fun followedText(f: FollowedUi, format: Format): String {
    val since = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(format.locale, "dMMM"), format.locale).format(f.since)
    // Rates are per hour; a day of them is easier to picture. A share stays a share.
    val perDay = if (f.metric.isShare) 1.0 else 24.0

    @Composable
    fun judged(before: Double, after: Double, rate: Int, share: Int) = stringResource(
        if (f.metric.isShare) share else rate,
        metricValue(f.metric, before * perDay, format), metricValue(f.metric, after * perDay, format), since,
    )
    return when (val result = f.result) {
        is FollowResult.Measuring -> (result.needed - result.days).let { pluralStringResource(R.plurals.advice_measuring, it, it) }
        is FollowResult.Less -> counted(
            judged(result.before, result.after, R.string.advice_less, R.string.advice_less_share), result.days,
        )
        is FollowResult.Same -> counted(
            judged(result.before, result.after, R.string.advice_same, R.string.advice_same_share), result.days,
        )
    }
}

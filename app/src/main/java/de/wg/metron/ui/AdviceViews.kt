// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.advice.Advice
import de.wg.metron.core.advice.AdviceKind
import de.wg.metron.core.advice.kind
import de.wg.metron.core.advice.measurable
import de.wg.metron.core.advice.FixPage
import de.wg.metron.core.advice.FollowResult
import de.wg.metron.core.advice.Metric
import de.wg.metron.core.advice.Rule
import de.wg.metron.core.advice.Setting
import de.wg.metron.core.advice.Span
import de.wg.metron.core.advice.laterSetting
import de.wg.metron.core.advice.page
import de.wg.metron.core.advice.setting
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// What the Findings page and an app's own page share: the rows of the recommendations, their sheets and what was set.

/** What the person can do with a recommendation besides what they can do with a finding. */
class AdviceActions(
    val follow: (AdviceUi) -> Unit = {},
    val hide: (AdviceUi) -> Unit = {},
    val fine: (AdviceUi) -> Unit = {},
    val end: (FollowedUi) -> Unit = {},
    /** Opens the app behind a subject, or the mobile network. */
    val more: (String) -> Unit = {},
    /** Asks before Metron sets this itself. */
    val change: (AdviceUi, Setting) -> Unit = { _, _ -> },
    val takeBack: (ChangedUi) -> Unit = {},
)

@Composable
internal fun subjectName(subject: String, name: String) =
    if (subject == SYSTEM_SUBJECT) stringResource(R.string.component_mobile_radio) else name

/** Who it is about and what is measured again. */
@Composable
internal fun followedTitle(f: FollowedUi) =
    stringResource(R.string.advice_followed_title, subjectName(f.subject, f.name), stringResource(metricName(f.metric)))

/** The body of a sheet: it scrolls when a large font or a small screen needs more. */
@Composable
internal fun SheetBody(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
)

@Composable
internal fun SheetHead(above: String?, title: String, lead: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        lead()
        Column(Modifier.weight(1f)) {
            if (above != null) Text(above, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(title, style = MaterialTheme.typography.headlineSmall.splitByRule(), modifier = Modifier.semantics { heading() })
        }
    }
}

/** One bar of the comparison: name and value in words, the bar only shows their proportion. */
@Composable
private fun Bar(name: String, value: String, part: Float, color: Color) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.titleSmall)
        }
        Box(Modifier.fillMaxWidth(part.coerceIn(0.02f, 1f)).height(10.dp).background(color, CircleShape))
    }
}

@Composable
internal fun AdviceSheet(
    a: AdviceUi, format: Format, nowMs: Long, onDone: () -> Unit, onFine: () -> Unit, onHide: () -> Unit,
    /** Null on the page of the app: it has no link to itself. */
    onMore: (() -> Unit)?,
    page: FixPage?, onOpenPage: () -> Unit, onChange: ((Setting) -> Unit)? = null,
    /** A change failed: the settings page is shown besides the button. */
    withPage: Boolean = false,
) {
    val advice = a.advice
    // With Shizuku Metron sets it itself; where the app is to be stopped, the restriction is the step after.
    val now = advice.setting.takeIf { onChange != null }
    val later = advice.laterSetting.takeIf { onChange != null && now == null }
    SheetBody {
        SheetHead(adviceFinding(a, format, nowMs), adviceAction(advice, a.name)) {
            if (a.finding != null) FindingLead(a.finding) else SubjectIcon(advice.subject, a.packageName, a.name)
        }
        val normal = advice.normal
        if (normal == null) {
            // Only today's finding waits for a normal value; the others compare with a limit.
            val text = if (advice.rule == Rule.FINDING) stringResource(R.string.advice_normal_unknown) else adviceValues(advice, format)
            TermText(text, style = MaterialTheme.typography.bodyMedium)
        } else {
            val most = maxOf(advice.value, normal).takeIf { it > 0 } ?: 1.0
            val other = when {
                advice.rule == Rule.ALWAYS_BACKGROUND -> R.string.advice_other_apps
                advice.workdays == true -> R.string.advice_weekend
                advice.workdays == false -> R.string.advice_workdays
                advice.rule == Rule.WEAK_SIGNAL -> R.string.advice_better_days
                else -> R.string.advice_normal
            }
            val measured = when (advice.workdays) {
                true -> R.string.advice_workdays
                false -> R.string.advice_weekend
                null -> R.string.advice_measured
            }
            Bar(stringResource(measured), adviceAmount(advice, advice.metric, advice.value, format),
                (advice.value / most).toFloat(), MaterialTheme.colorScheme.onSurface)
            Bar(stringResource(other), adviceAmount(advice, advice.metric, normal, format),
                (normal / most).toFloat(), MaterialTheme.colorScheme.outline)
        }
        val reasons = adviceReasons(advice, format)
        if (reasons.isNotEmpty()) TermText(reasons.joinToString(" "), style = MaterialTheme.typography.bodyMedium)
        // A running service is ended in the app first, and stopped by force where that does not help.
        if (advice.kind == AdviceKind.STOP || advice.kind == AdviceKind.END_SERVICE) {
            TermText(stringResource(R.string.advice_stop_effect), style = MaterialTheme.typography.bodyMedium)
        }
        if (advice.kind == AdviceKind.STOP) {
            TermText(stringResource(R.string.advice_then_restrict), style = MaterialTheme.typography.bodyMedium)
        }
        adviceBasis(advice)?.let {
            TermText(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        adviceEvidence(advice)?.let {
            TermText(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // The question before a change names what is lost; who does it on the settings page reads it here.
        if (page != null && (now == null || withPage)) lostText(advice)?.let {
            TermText(stringResource(it), style = MaterialTheme.typography.bodyMedium)
        }
        val unseen = !advice.measurable
        if (advice.rule == Rule.WEAK_SIGNAL) TermText(stringResource(R.string.advice_calling_unseen), style = MaterialTheme.typography.bodyMedium)
        if (page != null && now == null) TermText(fixHint(advice, page), style = MaterialTheme.typography.bodyMedium)
        Column {
            if (now != null) {
                Button(onClick = { onChange?.invoke(now) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    val text = if (now == Setting.BACKGROUND_DATA) R.string.change_data_off else R.string.change_restrict
                    Text(stringResource(text))
                }
                if (withPage && page != null) {
                    TermText(fixHint(advice, page), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onOpenPage, modifier = Modifier.heightIn(min = 48.dp)) { Text(fixButton(page, a.name)) }
                    SheetButton(R.string.advice_done, onDone)
                }
            } else if (page != null) {
                Button(onClick = onOpenPage, modifier = Modifier.heightIn(min = 48.dp)) { Text(fixButton(page, a.name)) }
                // Wi-Fi calling does not change the reception, so there is nothing to measure again.
                if (unseen) SheetButton(R.string.advice_done_hide, onHide) else SheetButton(R.string.advice_done, onDone)
            } else {
                Button(onClick = onDone, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.advice_done)) }
                TermText(stringResource(R.string.advice_done_note), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (later != null) SheetButton(R.string.change_restrict_later) { onChange?.invoke(later) }
            SheetButton(R.string.findings_fine, onFine)
            if (!unseen) SheetButton(
                when (advice.span) {
                    Span.TODAY -> R.string.findings_hide
                    Span.WEEK -> R.string.advice_hide_week
                    Span.LONG -> R.string.advice_hide_long
                },
                onHide,
            )
            if (onMore != null) {
                SheetButton(if (advice.subject == SYSTEM_SUBJECT) R.string.advice_more_radio else R.string.advice_more, onMore)
            }
        }
    }
}

/** What stops working when the person follows [advice] in Android's settings; null where nothing is lost. */
private fun lostText(advice: Advice): Int? = when {
    advice.kind == AdviceKind.UNINSTALL -> R.string.advice_lost_uninstall
    advice.setting == Setting.BACKGROUND_USE -> R.string.change_lost_use
    advice.setting == Setting.BACKGROUND_DATA -> R.string.change_lost_data
    advice.cause == Metric.GPS -> R.string.advice_lost_location
    advice.cause == Metric.RADIO -> R.string.advice_lost_airplane
    else -> null
}

@Composable
internal fun FollowedSheet(f: FollowedUi, format: Format, onClose: () -> Unit, onMore: (() -> Unit)?) {
    SheetBody {
        SheetHead(null, followedTitle(f)) { SubjectIcon(f.subject, f.packageName, f.name) }
        TermText(followedText(f, format), style = MaterialTheme.typography.bodyLarge)
        if (f.result is FollowResult.Less) {
            TermText(stringResource(R.string.advice_less_note), style = MaterialTheme.typography.bodyMedium)
        }
        Column {
            SheetButton(R.string.advice_stop, onClose)
            if (onMore != null) {
                SheetButton(if (f.subject == SYSTEM_SUBJECT) R.string.advice_more_radio else R.string.advice_more, onMore)
            }
        }
    }
}

@Composable
internal fun SheetButton(text: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(text)) }
}

/** What Metron has set, newest first, each with how it went and the way back. */
@Composable
internal fun ChangeCard(changes: List<ChangedUi>, format: Format, nowMs: Long, onTakeBack: (ChangedUi) -> Unit, modifier: Modifier) {
    PageCard(modifier) {
        changes.forEachIndexed { i, c ->
            if (i > 0) HorizontalDivider()
            // One group for a screen reader, so that the button has a subject.
            Row(Modifier.fillMaxWidth().semantics { isTraversalGroup = true }, Arrangement.spacedBy(12.dp)) {
                SubjectIcon(c.subject, c.packageName, c.name)
                Column(Modifier.weight(1f)) {
                    val title = if (c.setting == Setting.BACKGROUND_DATA) R.string.change_row_data else R.string.change_row_use
                    Text(stringResource(title, c.name), style = MaterialTheme.typography.titleMedium)
                    TermText(
                        stringResource(R.string.change_row_when, changeTime(c, format, nowMs), stateName(c.setting, c.before)),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    changeResult(c, format, nowMs)?.let { TermText(it, style = MaterialTheme.typography.bodyMedium) }
                    TextButton(
                        onClick = { onTakeBack(c) }, modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(end = 12.dp),
                    ) { Text(stringResource(R.string.change_back)) }
                }
            }
        }
    }
}

/** When it was set; today is named, as a time alone could be read as any day. */
@Composable
private fun changeTime(c: ChangedUi, format: Format, nowMs: Long): String {
    fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    val time = format.time(c.atMs, nowMs)
    return if (day(c.atMs) == day(nowMs)) stringResource(R.string.change_row_today, time) else time
}

/** What the days since show; while they are measured, the date of the result. */
@Composable
private fun changeResult(c: ChangedUi, format: Format, nowMs: Long): String? {
    if (!c.certain) return stringResource(R.string.change_row_unclear)
    val follow = c.follow ?: return null
    val measuring = follow.result as? FollowResult.Measuring ?: return followedText(follow, format)
    val day = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault()).toLocalDate()
        .plusDays((measuring.needed - measuring.days).toLong())
    val date = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(format.locale, "dMMM"), format.locale)
    return stringResource(R.string.change_row_measuring, date.format(day))
}

/** Names a recommendation on a page, also across a rotation. */
internal fun adviceKey(a: AdviceUi): String =
    a.finding?.let(::findingKey) ?: "a:${a.advice.span}:${a.advice.rule}:${a.advice.kind}:${a.advice.subject}"

internal fun findingKey(finding: FindingUi) = "f:${finding.kind}:${finding.key}"

internal fun followedKey(f: FollowedUi) = "d:${f.id}"

/** How far back a recommendation looks, in the words that head the parts of the Findings page. */
internal fun spanName(span: Span): Int = when (span) {
    Span.TODAY -> R.string.advice_today
    Span.WEEK -> R.string.advice_week
    Span.LONG -> R.string.advice_long
}

/** The row of one recommendation; [span] stands above it where no heading says how far back it looks. */
@Composable
internal fun AdvisedRow(
    a: AdviceUi, format: Format, nowMs: Long, modifier: Modifier, onClick: () -> Unit, span: String? = null,
) {
    AdviceRow(
        adviceAction(a.advice, a.name), adviceFinding(a, format, nowMs), adviceValues(a.advice, format), a.strong, modifier,
        onClick, note = adviceEvidenceShort(a.advice), above = span,
    ) {
        if (a.finding != null) FindingLead(a.finding) else SubjectIcon(a.advice.subject, a.packageName, a.name)
    }
}

/** What was followed, with how it went. */
@Composable
internal fun FollowedRow(f: FollowedUi, format: Format, modifier: Modifier, onClick: () -> Unit) {
    AdviceRow(followedTitle(f), followedText(f, format), null, false, modifier, onClick) {
        SubjectIcon(f.subject, f.packageName, f.name)
    }
}

/** Which sheet of a page is open; it survives rotation. */
internal class OpenSheet(private val key: MutableState<String?>, private val failed: MutableState<String?>) {
    var opened: String? by key

    /** A change failed: the open sheet also shows the way over the settings page. */
    val withPage: Boolean get() = opened != null && failed.value == opened
}

/**
 * [problem]: a question about a change shows what failed. [closeSheet]: a change was made or found made, so the open
 * sheet goes, which [onClosed] confirms.
 */
@Composable
internal fun rememberOpenSheet(problem: Boolean, closeSheet: Boolean, onClosed: () -> Unit): OpenSheet {
    val opened = rememberSaveable { mutableStateOf<String?>(null) }
    val failed = rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(problem) { if (problem) failed.value = opened.value }
    // Only for as long as this sheet is open.
    LaunchedEffect(opened.value) { if (opened.value == null) failed.value = null }
    LaunchedEffect(closeSheet) {
        if (!closeSheet) return@LaunchedEffect
        opened.value = null
        onClosed()
    }
    return remember(opened, failed) { OpenSheet(opened, failed) }
}

/**
 * The sheet of one recommendation with what its buttons do. [close] closes it and then acts; [away] does the same for
 * an answer that takes the row away. [linked] is false on the page of the app it is about.
 */
@Composable
internal fun AdvisedSheet(
    a: AdviceUi, format: Format, nowMs: Long, canChange: Boolean, withPage: Boolean, actions: AdviceActions,
    onFine: (FindingUi) -> Unit, onHide: (FindingUi) -> Unit, close: (() -> Unit) -> Unit, away: (() -> Unit) -> Unit,
    linked: Boolean = true,
) {
    val context = LocalContext.current
    val finding = a.finding
    val pkg = a.advice.subject.takeIf { it != SYSTEM_SUBJECT && !it.startsWith("uid:") }
    val page = remember(a) { AppSettings.page(context, a.advice.page, pkg) }
    AdviceSheet(
        a, format, nowMs,
        onDone = { away { actions.follow(a) } },
        onFine = { away { if (finding != null) onFine(finding) else actions.fine(a) } },
        onHide = { away { if (finding != null) onHide(finding) else actions.hide(a) } },
        onMore = if (linked) ({ close { actions.more(a.advice.subject) } }) else null,
        page = page,
        onOpenPage = { AppSettings.open(context, a.advice.page, pkg) },
        onChange = if (canChange && pkg != null) {
            { actions.change(a, it) }
        } else null,
        withPage = withPage,
    )
}

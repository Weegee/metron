// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.time.Instant
import de.wg.metron.core.advice.setting
import de.wg.metron.core.advice.laterSetting
import de.wg.metron.core.advice.Setting
import de.wg.metron.core.tips.Tip
import de.wg.metron.core.tips.TipKind
import de.wg.metron.store.FollowedTip
import androidx.compose.material3.HorizontalDivider
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import de.wg.metron.core.advice.FollowResult
import de.wg.metron.core.advice.Metric
import de.wg.metron.core.advice.Advice
import de.wg.metron.core.advice.AdviceKind
import de.wg.metron.core.advice.kind
import de.wg.metron.core.advice.measurable
import de.wg.metron.core.advice.FixPage
import de.wg.metron.core.advice.page
import de.wg.metron.core.advice.Rule
import de.wg.metron.core.advice.Span
import de.wg.metron.R
import de.wg.metron.core.analysis.Level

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

/**
 * What helps, by how far back it looks, then what was followed, one line each; a tap opens a sheet with the
 * comparison, the reason and what can be done. Below: how many are hidden and what was called fine. The locked row is
 * no finding and is not counted.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FindingsPage(
    state: StartUiState,
    actions: PageActions,
    onOpenAccess: () -> Unit,
    onOpen: (FindingUi) -> Unit,
    onHide: (FindingUi) -> Unit,
    onFine: (FindingUi) -> Unit,
    onShowHidden: () -> Unit,
    onReportAgain: (FineUi) -> Unit,
    advice: AdviceActions = AdviceActions(),
    /** A question about a change shows what failed. */
    problem: Boolean = false,
    /** A change was made or found made: the open sheet goes. */
    closeSheet: Boolean = false,
    onSheetClosed: () -> Unit = {},
    tips: TipActions = TipActions(),
) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    val list = rememberLazyListState()
    val entries = entries(state)
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    // The row last put away: when "Undo" brings it back, it may be above the screen, so it is scrolled to.
    var putAway by rememberSaveable { mutableStateOf<String?>(null) }
    var gone by rememberSaveable { mutableStateOf(false) }
    // After a change that failed, the sheet also shows the way over the settings page.
    var failed by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(problem) { if (problem) failed = opened }
    // Only for as long as this sheet is open.
    LaunchedEffect(opened) { if (opened == null) failed = null }
    LaunchedEffect(closeSheet) {
        if (!closeSheet) return@LaunchedEffect
        opened = null
        onSheetClosed()
    }
    // A tip whose setting was changed meanwhile is gone, and its sheet with it, also should the tip return.
    LaunchedEffect(state.tips) {
        val keys = state.tips?.offered?.map { Entry.Offered(it).key } ?: return@LaunchedEffect
        if (opened?.startsWith(TIP_KEY) == true && opened !in keys) opened = null
    }
    // Without any access no rule is looked at, so nothing is not the same as nothing to report.
    val nothing = entries.none { it is Entry.Advised || it is Entry.Bare } && state.hiddenFindings.isEmpty() &&
        state.level != Level.BASIC
    val at = entries.indexOfFirst { it.key == putAway }
    LaunchedEffect(putAway, at) {
        if (putAway == null) return@LaunchedEffect
        if (at < 0) {
            gone = true
        } else if (gone) {
            list.animateScrollToItem(at + (if (hasAccessNotice(state)) 1 else 0) + (if (nothing) 1 else 0))
            putAway = null
            gone = false
        }
    }
    TabPage(Page.FINDINGS, state, actions) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (hasAccessNotice(state)) item(key = "locked") { AccessNotice(state, onOpenAccess, PageWidth) }
            if (nothing) item(key = "none") {
                Text(stringResource(R.string.findings_none), style = MaterialTheme.typography.bodyLarge,
                    modifier = PageWidth.padding(vertical = 12.dp))
            }
            items(entries, key = { it.key }) { entry ->
                val open = { opened = entry.key }
                when (entry) {
                    is Entry.Section -> SectionTitle(stringResource(entry.title), PageWidth)
                    is Entry.Missing -> Text(pluralStringResource(R.plurals.advice_missing, entry.days, entry.days),
                        style = MaterialTheme.typography.bodyMedium, modifier = PageWidth)
                    is Entry.Advised -> entry.a.let { a ->
                        AdviceRow(adviceAction(a.advice, a.name), adviceFinding(a, format, state.nowMs), adviceValues(a.advice, format),
                            a.strong, PageWidth, open, note = adviceEvidenceShort(a.advice)) {
                            if (a.finding != null) FindingLead(a.finding) else SubjectIcon(a.advice.subject, a.packageName, a.name)
                        }
                    }
                    is Entry.Bare -> AdviceRow(subjectName(entry.f.key, entry.f.name), findingText(entry.f, format, state.nowMs), null, entry.f.strong,
                        PageWidth, open) { FindingLead(entry.f) }
                    is Entry.Changes -> ChangeCard(entry.rows, format, state.nowMs, advice.takeBack, PageWidth)
                    is Entry.EachAlone -> Text(stringResource(R.string.tips_each),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = PageWidth)
                    is Entry.Offered -> TipRow(entry.tip, state.tips!!.phone, format, PageWidth, open)
                    is Entry.Result -> FollowedTipRow(entry.f, state.tips!!.phone, format, PageWidth)
                    is Entry.Followed -> entry.f.let { f ->
                        AdviceRow(followedTitle(f), followedText(f, format), null, false, PageWidth, open) {
                            SubjectIcon(f.subject, f.packageName, f.name)
                        }
                    }
                }
            }
            if (state.hiddenFindings.isNotEmpty()) item(key = "hidden") {
                HiddenLine(state.hiddenFindings.size, onShowHidden, PageWidth)
            }
            val hidden = state.tips?.hidden.orEmpty().sorted()
            if (state.fine.isNotEmpty() || hidden.isNotEmpty()) item(key = "fine") {
                FineCard(state.fine, onReportAgain, hidden, tips.show, PageWidth)
            }
        }
    }
    val shown = entries.firstOrNull { it.key == opened } ?: return
    fun close(then: () -> Unit) {
        opened = null
        then()
    }
    // A row that goes is remembered, so that "Undo" scrolls back to it.
    fun away(then: () -> Unit) = close {
        putAway = shown.key
        gone = false
        then()
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = { opened = null }, sheetState = sheet) {
        when (shown) {
            is Entry.Advised -> shown.a.let { a ->
                val finding = a.finding
                val pkg = a.advice.subject.takeIf { it != SYSTEM_SUBJECT && !it.startsWith("uid:") }
                val page = remember(a) { AppSettings.page(context, a.advice.page, pkg) }
                AdviceSheet(
                    a, format, state.nowMs,
                    onDone = { away { advice.follow(a) } },
                    onFine = { away { if (finding != null) onFine(finding) else advice.fine(a) } },
                    onHide = { away { if (finding != null) onHide(finding) else advice.hide(a) } },
                    onMore = { close { advice.more(a.advice.subject) } },
                    page = page,
                    onOpenPage = { AppSettings.open(context, a.advice.page, pkg) },
                    onChange = if (state.canChange && pkg != null) {
                        { advice.change(a, it) }
                    } else null,
                    withPage = failed == shown.key,
                )
            }
            is Entry.Bare -> FindingSheet(
                shown.f, format, state.nowMs,
                onFine = { away { onFine(shown.f) } },
                onHide = { away { onHide(shown.f) } },
                onMore = { close { onOpen(shown.f) } },
            )
            is Entry.Followed -> FollowedSheet(
                shown.f, format,
                onClose = { close { advice.end(shown.f) } },
                onMore = { close { advice.more(shown.f.subject) } },
            )
            is Entry.Offered -> TipSheet(shown.tip, state.tips!!.phone, format, tips) { away { tips.hide(shown.tip.kind) } }
            is Entry.Section, is Entry.Missing, is Entry.Changes, is Entry.EachAlone, is Entry.Result -> {}
        }
    }
}

/** A line of the page. */
private sealed class Entry(val key: String) {
    class Section(val title: Int) : Entry("s:$title")
    class Missing(val span: Span, val days: Int) : Entry("m:$span")
    class Advised(val a: AdviceUi) : Entry(
        a.finding?.let { itemKey(it) } ?: "a:${a.advice.span}:${a.advice.rule}:${a.advice.kind}:${a.advice.subject}",
    )
    class Bare(val f: FindingUi) : Entry(itemKey(f))
    class Changes(val rows: List<ChangedUi>) : Entry("changes")
    class Followed(val f: FollowedUi) : Entry("d:${f.id}")
    data object EachAlone : Entry("each")
    class Offered(val tip: Tip) : Entry(TIP_KEY + tip.kind)
    class Result(val f: FollowedTip) : Entry("r:${f.kind}")
}

private const val TIP_KEY = "t:"

private fun itemKey(finding: FindingUi) = "f:${finding.kind}:${finding.key}"

/** The findings nothing is recommended for stand with those of today. */
private fun bare(state: StartUiState): List<FindingUi> {
    val advised = state.advice.mapNotNullTo(HashSet()) { a -> a.finding?.let(::itemKey) }
    return state.findings.filterNot { itemKey(it) in advised }
}

/** What the number at the page counts. */
internal fun openCount(state: StartUiState): Int = state.advice.size + bare(state).size

private fun entries(state: StartUiState): List<Entry> = buildList {
    fun section(title: Int, rows: List<Entry>) {
        if (rows.isEmpty()) return
        add(Entry.Section(title))
        addAll(rows)
    }
    fun of(span: Span): List<Entry> = state.advice.filter { it.advice.span == span }.map { Entry.Advised(it) }
    // Without any access nothing is compared.
    val missing = state.adviceMissingDays?.takeIf { it > 0 && state.level != Level.BASIC }
    fun longer(span: Span) = of(span) + listOfNotNull(missing?.let { Entry.Missing(span, it) })
    section(R.string.advice_today, of(Span.TODAY) + bare(state).map { Entry.Bare(it) })
    section(R.string.advice_week, longer(Span.WEEK))
    section(R.string.advice_long, longer(Span.LONG))
    val offered = state.tips?.offered.orEmpty()
    // Only with an estimate is there something the line is about.
    section(
        R.string.tips_title,
        listOfNotNull(Entry.EachAlone.takeIf { offered.any { it.saving != null } }) + offered.map { Entry.Offered(it) },
    )
    val changes = state.changes.sortedByDescending { it.atMs }
    section(
        R.string.advice_followed,
        listOfNotNull(changes.takeIf { it.isNotEmpty() }?.let { Entry.Changes(it) }) + state.followed.map { Entry.Followed(it) } +
            state.tips?.followed.orEmpty().map { Entry.Result(it) },
    )
}

@Composable
private fun subjectName(subject: String, name: String) =
    if (subject == SYSTEM_SUBJECT) stringResource(R.string.component_mobile_radio) else name

/** Who it is about and what is measured again. */
@Composable
private fun followedTitle(f: FollowedUi) =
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
    a: AdviceUi, format: Format, nowMs: Long, onDone: () -> Unit, onFine: () -> Unit, onHide: () -> Unit, onMore: () -> Unit,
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
            Text(text, style = MaterialTheme.typography.bodyMedium)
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
        if (reasons.isNotEmpty()) Text(reasons.joinToString(" "), style = MaterialTheme.typography.bodyMedium)
        // A running service is ended in the app first, and stopped by force where that does not help.
        if (advice.kind == AdviceKind.STOP || advice.kind == AdviceKind.END_SERVICE) {
            Text(stringResource(R.string.advice_stop_effect), style = MaterialTheme.typography.bodyMedium)
        }
        if (advice.kind == AdviceKind.STOP) {
            Text(stringResource(R.string.advice_then_restrict), style = MaterialTheme.typography.bodyMedium)
        }
        adviceBasis(advice)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        adviceEvidence(advice)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // The question before a change names what is lost; who does it on the settings page reads it here.
        if (page != null && (now == null || withPage)) lostText(advice)?.let {
            Text(stringResource(it), style = MaterialTheme.typography.bodyMedium)
        }
        val unseen = !advice.measurable
        if (advice.rule == Rule.WEAK_SIGNAL) Text(stringResource(R.string.advice_calling_unseen), style = MaterialTheme.typography.bodyMedium)
        if (page != null && now == null) Text(fixHint(advice, page), style = MaterialTheme.typography.bodyMedium)
        Column {
            if (now != null) {
                Button(onClick = { onChange?.invoke(now) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    val text = if (now == Setting.BACKGROUND_DATA) R.string.change_data_off else R.string.change_restrict
                    Text(stringResource(text))
                }
                if (withPage && page != null) {
                    Text(fixHint(advice, page), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onOpenPage, modifier = Modifier.heightIn(min = 48.dp)) { Text(fixButton(page, a.name)) }
                    SheetButton(R.string.advice_done, onDone)
                }
            } else if (page != null) {
                Button(onClick = onOpenPage, modifier = Modifier.heightIn(min = 48.dp)) { Text(fixButton(page, a.name)) }
                // Wi-Fi calling does not change the reception, so there is nothing to measure again.
                if (unseen) SheetButton(R.string.advice_done_hide, onHide) else SheetButton(R.string.advice_done, onDone)
            } else {
                Button(onClick = onDone, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.advice_done)) }
                Text(stringResource(R.string.advice_done_note), style = MaterialTheme.typography.bodySmall,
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
            SheetButton(if (advice.subject == SYSTEM_SUBJECT) R.string.advice_more_radio else R.string.advice_more, onMore)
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

/** A finding nothing can be compared for. */
@Composable
private fun FindingSheet(f: FindingUi, format: Format, nowMs: Long, onFine: () -> Unit, onHide: () -> Unit, onMore: () -> Unit) {
    SheetBody {
        SheetHead(null, subjectName(f.key, f.name)) { FindingLead(f) }
        Text(findingText(f, format, nowMs), style = MaterialTheme.typography.bodyLarge)
        Column {
            SheetButton(R.string.findings_fine, onFine)
            SheetButton(R.string.findings_hide, onHide)
            SheetButton(if (f.key == SYSTEM_SUBJECT) R.string.advice_more_radio else R.string.advice_more, onMore)
        }
    }
}

@Composable
internal fun FollowedSheet(f: FollowedUi, format: Format, onClose: () -> Unit, onMore: () -> Unit) {
    SheetBody {
        SheetHead(null, followedTitle(f)) { SubjectIcon(f.subject, f.packageName, f.name) }
        Text(followedText(f, format), style = MaterialTheme.typography.bodyLarge)
        if (f.result is FollowResult.Less) {
            Text(stringResource(R.string.advice_less_note), style = MaterialTheme.typography.bodyMedium)
        }
        Column {
            SheetButton(R.string.advice_stop, onClose)
            SheetButton(if (f.subject == SYSTEM_SUBJECT) R.string.advice_more_radio else R.string.advice_more, onMore)
        }
    }
}

@Composable
internal fun SheetButton(text: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(text)) }
}

/** What Metron has set, newest first, each with how it went and the way back. */
@Composable
private fun ChangeCard(changes: List<ChangedUi>, format: Format, nowMs: Long, onTakeBack: (ChangedUi) -> Unit, modifier: Modifier) {
    PageCard(modifier) {
        changes.forEachIndexed { i, c ->
            if (i > 0) HorizontalDivider()
            // One group for a screen reader, so that the button has a subject.
            Row(Modifier.fillMaxWidth().semantics { isTraversalGroup = true }, Arrangement.spacedBy(12.dp)) {
                SubjectIcon(c.subject, c.packageName, c.name)
                Column(Modifier.weight(1f)) {
                    val title = if (c.setting == Setting.BACKGROUND_DATA) R.string.change_row_data else R.string.change_row_use
                    Text(stringResource(title, c.name), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.change_row_when, changeTime(c, format, nowMs), stateName(c.setting, c.before)),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    changeResult(c, format, nowMs)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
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

/** One group for a screen reader, so that the button has a subject; the button as in [FineCard]. */
@Composable
private fun HiddenLine(count: Int, onShow: () -> Unit, modifier: Modifier) {
    Column(modifier.semantics { isTraversalGroup = true }) {
        Text(pluralStringResource(R.plurals.findings_hidden_count, count, count), style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onShow, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)) {
            Text(stringResource(R.string.findings_show))
        }
    }
}

@Composable
private fun FineCard(
    fine: List<FineUi>, onReportAgain: (FineUi) -> Unit, tips: List<TipKind>, onTipAgain: (TipKind) -> Unit,
    modifier: Modifier,
) {
    PageCard(modifier) {
        SectionTitle(stringResource(R.string.findings_fine_title))
        Text(stringResource(R.string.findings_fine_text), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        fine.forEach { entry ->
            val name = if (entry.rule != null) stringResource(R.string.findings_rule_modem) else entry.name
            FineLine(name) { onReportAgain(entry) }
        }
        tips.forEach { FineLine(tipAction(it)) { onTipAgain(it) } }
    }
}

/**
 * The name and its button are one group for a screen reader, so that the button has a subject. The button has a line of
 * its own, so that it is in the same place under a short name, a long one and a large font.
 */
@Composable
private fun FineLine(name: String, onReportAgain: () -> Unit) {
    Column(Modifier.fillMaxWidth().semantics { isTraversalGroup = true }) {
        Text(name, style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onReportAgain, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.findings_report_again))
        }
    }
}

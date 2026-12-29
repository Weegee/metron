// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.tips.Tip
import de.wg.metron.core.tips.TipKind
import de.wg.metron.store.FollowedTip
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import de.wg.metron.core.advice.AdviceRules
import de.wg.metron.core.advice.Span
import de.wg.metron.R
import de.wg.metron.core.analysis.Level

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
    val sheetState = rememberOpenSheet(problem, closeSheet, onSheetClosed)
    var opened by sheetState::opened
    // The spans whose recommendations beyond the first few were asked for.
    var allOf by rememberSaveable { mutableStateOf(emptyList<String>()) }
    // The row last put away: when "Undo" brings it back, it may be above the screen, so it is scrolled to.
    var putAway by rememberSaveable { mutableStateOf<String?>(null) }
    var gone by rememberSaveable { mutableStateOf(false) }
    // A tip whose setting was changed meanwhile is gone, and its sheet with it, also should the tip return.
    LaunchedEffect(state.tips) {
        val keys = state.tips?.offered?.map { Entry.Offered(it).key } ?: return@LaunchedEffect
        if (opened?.startsWith(TIP_KEY) == true && opened !in keys) opened = null
    }
    val entries = entries(state, allOf)
    // A sheet whose row went is forgotten, so that it does not open by itself when the row returns. The tips have
    // their own rule above, since they are read later than the rest.
    val lost = opened?.startsWith(TIP_KEY) == false && entries.none { it.key == opened }
    val read = !state.loading && state.perApp.missingDays != null
    LaunchedEffect(lost, read) { if (lost && read) opened = null }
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
        LazyColumn(Modifier.fillMaxSize().tourScroll(list, mapOf(TourSteps.ACCESS to 0)), list, contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (hasAccessNotice(state)) item(key = "locked") { AccessNotice(state, onOpenAccess, PageWidth) }
            if (nothing) item(key = "none") {
                TermText(stringResource(R.string.findings_none), style = MaterialTheme.typography.bodyLarge,
                    modifier = PageWidth.padding(vertical = 12.dp))
            }
            items(entries, key = { it.key }) { entry ->
                val open = { opened = entry.key }
                when (entry) {
                    is Entry.Section -> SectionTitle(stringResource(entry.title), PageWidth)
                    is Entry.Missing -> TermText(pluralStringResource(R.plurals.advice_missing, entry.days, entry.days),
                        style = MaterialTheme.typography.bodyMedium, modifier = PageWidth)
                    is Entry.Advised -> AdvisedRow(entry.a, format, state.nowMs, PageWidth, open)
                    is Entry.More -> {
                        // Read aloud, the line says which time span it opens.
                        val name = stringResource(R.string.advice_show_all_span, entry.total, stringResource(spanName(entry.span)))
                        Box(PageWidth, Alignment.CenterEnd) {
                            TextButton(
                                onClick = { allOf = allOf + entry.span.name },
                                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = name },
                            ) { Text(stringResource(R.string.advice_show_all, entry.total)) }
                        }
                    }
                    is Entry.Bare -> AdviceRow(subjectName(entry.f.key, entry.f.name), findingText(entry.f, format, state.nowMs), null, entry.f.strong,
                        PageWidth, open) { FindingLead(entry.f) }
                    is Entry.Changes -> ChangeCard(entry.rows, format, state.nowMs, advice.takeBack, PageWidth)
                    is Entry.EachAlone -> TermText(stringResource(R.string.tips_each),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = PageWidth)
                    is Entry.Offered -> TipRow(entry.tip, state.tips!!.phone, format, PageWidth, open)
                    is Entry.Result -> FollowedTipRow(entry.f, state.tips!!.phone, format, PageWidth)
                    is Entry.Followed -> FollowedRow(entry.f, format, PageWidth, open)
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
            is Entry.Advised -> AdvisedSheet(
                shown.a, format, state.nowMs, state.canChange, sheetState.withPage, advice, onFine, onHide,
                close = ::close, away = ::away,
            )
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
            is Entry.Section, is Entry.Missing, is Entry.More, is Entry.Changes, is Entry.EachAlone, is Entry.Result -> {}
        }
    }
}

/** A line of the page. */
private sealed class Entry(val key: String) {
    class Section(val title: Int) : Entry("s:$title")
    class Missing(val span: Span, val days: Int) : Entry("m:$span")
    class More(val span: Span, val total: Int) : Entry("all:$span")
    class Advised(val a: AdviceUi) : Entry(adviceKey(a))
    class Bare(val f: FindingUi) : Entry(findingKey(f))
    class Changes(val rows: List<ChangedUi>) : Entry("changes")
    class Followed(val f: FollowedUi) : Entry(followedKey(f))
    data object EachAlone : Entry("each")
    class Offered(val tip: Tip) : Entry(TIP_KEY + tip.kind)
    class Result(val f: FollowedTip) : Entry("r:${f.kind}")
}

private const val TIP_KEY = "t:"

/** The findings nothing is recommended for stand with those of today. */
private fun bare(state: StartUiState): List<FindingUi> {
    val advised = state.advice.mapNotNullTo(HashSet()) { a -> a.finding?.let(::findingKey) }
    return state.findings.filterNot { findingKey(it) in advised }
}

/** What the number at the page counts. */
internal fun openCount(state: StartUiState): Int = state.advice.size + bare(state).size

private fun entries(state: StartUiState, allOf: List<String>): List<Entry> = buildList {
    fun section(title: Int, rows: List<Entry>) {
        if (rows.isEmpty()) return
        add(Entry.Section(title))
        addAll(rows)
    }
    // Without any access nothing is compared.
    val missing = state.adviceMissingDays?.takeIf { it > 0 && state.level != Level.BASIC }
    /** A week and four weeks show a few, then a line that opens the rest. */
    fun longer(span: Span): List<Entry> {
        val all = state.advice.filter { it.advice.span == span }
        val few = AdviceRules.top(all.map { it.advice }).size
        val open = span.name in allOf || few == all.size
        return (if (open) all else all.take(few)).map { Entry.Advised(it) } +
            listOfNotNull(Entry.More(span, all.size).takeUnless { open }, missing?.let { Entry.Missing(span, it) })
    }
    val today = state.advice.filter { it.advice.span == Span.TODAY }.map { Entry.Advised(it) }
    section(R.string.advice_today, today + bare(state).map { Entry.Bare(it) })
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

/** A finding nothing can be compared for. */
@Composable
private fun FindingSheet(f: FindingUi, format: Format, nowMs: Long, onFine: () -> Unit, onHide: () -> Unit, onMore: () -> Unit) {
    SheetBody {
        SheetHead(null, subjectName(f.key, f.name)) { FindingLead(f) }
        TermText(findingText(f, format, nowMs), style = MaterialTheme.typography.bodyLarge)
        Column {
            SheetButton(R.string.findings_fine, onFine)
            SheetButton(R.string.findings_hide, onHide)
            SheetButton(if (f.key == SYSTEM_SUBJECT) R.string.advice_more_radio else R.string.advice_more, onMore)
        }
    }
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
        TermText(stringResource(R.string.findings_fine_text), style = MaterialTheme.typography.bodyMedium,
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

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.advice.FollowResult
import de.wg.metron.core.advice.kind
import de.wg.metron.core.analysis.Level

/** What the person can do on the page of an app. */
class AppPageActions(
    val advice: AdviceActions = AdviceActions(),
    val hide: (FindingUi) -> Unit = {},
    val fine: (FindingUi) -> Unit = {},
    /** Takes back that the app was called fine. */
    val reportAgain: (String) -> Unit = {},
    /** Brings back what was hidden of this app: findings, and the ids of what hides for a while. */
    val showHidden: (List<FindingUi>, List<Long>) -> Unit = { _, _ -> },
)

/** What the page of the app [key] shows of [s]: its recommendations of every span, and what explains their absence. */
internal fun appAdvice(s: StartUiState, key: String) = AppAdviceUi(
    // Sorted by span and stable, so today's keep the order of their findings.
    rows = s.advice.filter { it.advice.subject == key }.sortedBy { it.advice.span },
    followed = s.followed.filter { it.subject == key },
    changes = s.changes.filter { it.subject == key },
    fineId = s.fine.firstOrNull { FindingMarks.appOf(it.id) == key }?.id,
    hiddenFindings = s.hiddenFindings.filter { it.key == key },
    hiddenIds = s.perApp.hidden[key].orEmpty(),
    missingDays = s.perApp.missingDays,
    canChange = s.canChange,
)

/** Why the page of an app recommends nothing. */
internal enum class NoAdvice {
    REMOVED, PROTECTED, FINE, HIDDEN,
    /** The line about the restriction, or the row of what is being measured, has said it. */
    SAID,
    LOCKED, UNREAD, TOO_FEW_DAYS, NOTHING_FOR_FINDINGS, NOTHING,
}

/** Null when there is something to recommend; of several reasons the first counts. */
internal fun noAdvice(detail: AppDetailUi): NoAdvice? {
    val advice = detail.advice
    val measuring = advice.followed.any { it.result is FollowResult.Measuring } ||
        advice.changes.any { !it.certain || it.follow?.result is FollowResult.Measuring }
    return when {
        advice.rows.isNotEmpty() -> null
        detail.nameKind == NameKind.REMOVED -> NoAdvice.REMOVED
        detail.isProtected -> NoAdvice.PROTECTED
        advice.fineId != null -> NoAdvice.FINE
        advice.hiddenFindings.isNotEmpty() || advice.hiddenIds.isNotEmpty() -> NoAdvice.HIDDEN
        detail.restricted || measuring -> NoAdvice.SAID
        detail.level == Level.BASIC -> NoAdvice.LOCKED
        advice.missingDays == null -> NoAdvice.UNREAD
        advice.missingDays > 0 -> NoAdvice.TOO_FEW_DAYS
        detail.findings.isNotEmpty() -> NoAdvice.NOTHING_FOR_FINDINGS
        else -> NoAdvice.NOTHING
    }
}

/** The findings that no row of a recommendation shows already. */
internal fun findingsWithoutRow(detail: AppDetailUi): List<FindingUi> {
    val shown = detail.advice.rows.mapNotNullTo(HashSet()) { it.finding?.let(::findingKey) }
    return detail.findings.filterNot { findingKey(it) in shown }
}

/**
 * What is recommended for this app, from every span, then what was set or followed; with nothing to recommend, one
 * line says why. A tap on a row names it to [onOpen].
 */
@Composable
internal fun AppRecommendations(
    detail: AppDetailUi, format: Format, actions: AppPageActions, onOpenAccess: () -> Unit, onOpen: (String) -> Unit,
) {
    val advice = detail.advice
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.app_advice_title))
        if (detail.restricted) Line(stringResource(R.string.detail_restricted))
        advice.rows.forEach { a ->
            AdvisedRow(a, format, detail.nowMs, Modifier, { onOpen(adviceKey(a)) }, stringResource(spanName(a.advice.span)))
        }
        when (noAdvice(detail)) {
            null, NoAdvice.SAID, NoAdvice.UNREAD -> {}
            NoAdvice.REMOVED -> Line(stringResource(R.string.app_advice_removed))
            NoAdvice.PROTECTED -> Line(stringResource(R.string.app_advice_protected))
            NoAdvice.FINE -> LineWithButton(R.string.app_advice_fine, R.string.findings_report_again) {
                advice.fineId?.let(actions.reportAgain)
            }
            NoAdvice.HIDDEN -> LineWithButton(R.string.app_advice_hidden, R.string.findings_show) {
                actions.showHidden(advice.hiddenFindings, advice.hiddenIds)
            }
            NoAdvice.LOCKED -> LockedRow(stringResource(R.string.locked_app_values), onOpenAccess)
            NoAdvice.TOO_FEW_DAYS -> (advice.missingDays ?: 0).let {
                Line(pluralStringResource(R.plurals.advice_missing, it, it))
            }
            NoAdvice.NOTHING_FOR_FINDINGS -> Line(stringResource(R.string.app_advice_no_action))
            NoAdvice.NOTHING -> Line(stringResource(R.string.app_advice_none))
        }
        if (advice.changes.isNotEmpty() || advice.followed.isNotEmpty()) SectionTitle(stringResource(R.string.advice_followed))
        if (advice.changes.isNotEmpty()) {
            ChangeCard(advice.changes.sortedByDescending { it.atMs }, format, detail.nowMs, actions.advice.takeBack,
                Modifier.fillMaxWidth())
        }
        advice.followed.forEach { f -> FollowedRow(f, format, Modifier) { onOpen(followedKey(f)) } }
    }
}

@Composable
private fun Line(text: String) = TermText(text, style = MaterialTheme.typography.bodyLarge)

/** One group for a screen reader, so that the button has a subject. */
@Composable
private fun LineWithButton(text: Int, button: Int, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().semantics { isTraversalGroup = true }) {
        Line(stringResource(text))
        TextButton(onClick = onClick, modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)) {
            Text(stringResource(button))
        }
    }
}

/** The sheet of the row that is open; it goes with its row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppSheet(detail: AppDetailUi, format: Format, actions: AppPageActions, sheetState: OpenSheet) {
    val row = detail.advice.rows.firstOrNull { adviceKey(it) == sheetState.opened }
    val followed = detail.advice.followed.firstOrNull { followedKey(it) == sheetState.opened }
    // A sheet whose row went is forgotten, so that it does not open by itself when the row returns.
    val lost = sheetState.opened != null && row == null && followed == null
    val read = detail.advice.missingDays != null
    LaunchedEffect(lost, read) { if (lost && read) sheetState.opened = null }
    if (row == null && followed == null) return
    fun close(then: () -> Unit) {
        sheetState.opened = null
        then()
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = { sheetState.opened = null }, sheetState = sheet) {
        if (row != null) {
            AdvisedSheet(
                row, format, detail.nowMs, detail.advice.canChange, sheetState.withPage, actions.advice, actions.fine,
                actions.hide, close = ::close, away = ::close, linked = false,
            )
        } else if (followed != null) {
            FollowedSheet(followed, format, onClose = { close { actions.advice.end(followed) } }, onMore = null)
        }
    }
}

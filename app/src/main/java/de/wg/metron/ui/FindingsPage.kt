// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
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
import de.wg.metron.R
import de.wg.metron.core.analysis.Level

/**
 * The open findings, each with the two ways to put it away, then how many are hidden, and below them what was called
 * fine. The locked row is no finding and is not counted.
 */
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
) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    val list = rememberLazyListState()
    // The card last put away: when "Undo" brings it back, it may be above the screen, so it is scrolled to.
    var putAway by rememberSaveable { mutableStateOf<String?>(null) }
    var gone by rememberSaveable { mutableStateOf(false) }
    val at = state.findings.indexOfFirst { itemKey(it) == putAway }
    LaunchedEffect(putAway, at) {
        if (putAway == null) return@LaunchedEffect
        if (at < 0) {
            gone = true
        } else if (gone) {
            list.animateScrollToItem(at + if (hasAccessNotice(state)) 1 else 0)
            putAway = null
            gone = false
        }
    }
    fun away(finding: FindingUi, how: (FindingUi) -> Unit) {
        putAway = itemKey(finding)
        gone = false
        how(finding)
    }
    TabPage(Page.FINDINGS, state, actions) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (hasAccessNotice(state)) item(key = "locked") { AccessNotice(state, onOpenAccess, PageWidth) }
            items(state.findings, key = ::itemKey) { finding ->
                FindingBox(finding, format, state.nowMs, PageWidth, onClick = { onOpen(finding) }) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { away(finding, onHide) }) { Text(stringResource(R.string.findings_hide)) }
                        // In the colour of the card's text, which stands out on both kinds of card.
                        TextButton(onClick = { away(finding, onFine) },
                            colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) {
                            Text(stringResource(R.string.findings_fine))
                        }
                    }
                }
            }
            // Without any access no rule is looked at, so nothing is not the same as nothing to report.
            if (state.findings.isEmpty() && state.hiddenFindings.isEmpty() && state.level != Level.BASIC) item(key = "none") {
                Text(stringResource(R.string.findings_none), style = MaterialTheme.typography.bodyLarge,
                    modifier = PageWidth.padding(vertical = 12.dp))
            }
            if (state.hiddenFindings.isNotEmpty()) item(key = "hidden") {
                HiddenLine(state.hiddenFindings.size, onShowHidden, PageWidth)
            }
            if (state.fine.isNotEmpty()) item(key = "fine") { FineCard(state.fine, onReportAgain, PageWidth) }
        }
    }
}

private fun itemKey(finding: FindingUi) = "f:${finding.kind}:${finding.key}"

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
private fun FineCard(fine: List<FineUi>, onReportAgain: (FineUi) -> Unit, modifier: Modifier) {
    PageCard(modifier) {
        SectionTitle(stringResource(R.string.findings_fine_title))
        Text(stringResource(R.string.findings_fine_text), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        fine.forEach { entry ->
            // The name and its button are one group for a screen reader, so that the button has a subject. The button
            // has a line of its own, so that it is in the same place under a short name, a long one and a large font.
            Column(Modifier.fillMaxWidth().semantics { isTraversalGroup = true }) {
                Text(
                    if (entry.rule != null) stringResource(R.string.findings_rule_modem) else entry.name,
                    style = MaterialTheme.typography.bodyLarge,
                )
                TextButton(onClick = { onReportAgain(entry) }, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.findings_report_again))
                }
            }
        }
    }
}

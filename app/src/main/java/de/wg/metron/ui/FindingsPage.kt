// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.Level

/**
 * The open findings, each with the two ways to put it away, and below them what was called fine. The locked row is
 * no finding and is not counted.
 */
@Composable
fun FindingsPage(
    state: StartUiState,
    actions: PageActions,
    onOpenAccess: () -> Unit,
    onOpen: (FindingUi) -> Unit,
    onHide: (FindingUi) -> Unit,
    onFine: (FindingUi) -> Unit,
    onReportAgain: (FineUi) -> Unit,
) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    TabPage(Page.FINDINGS, state, actions) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (hasAccessNotice(state)) item(key = "locked") { AccessNotice(state, onOpenAccess, PageWidth) }
            items(state.findings, key = { "f:${it.kind}:${it.key}" }) { finding ->
                FindingBox(finding, format, state.nowMs, PageWidth, onClick = { onOpen(finding) }) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { onHide(finding) }) { Text(stringResource(R.string.findings_hide)) }
                        // In the colour of the card's text, which stands out on both kinds of card.
                        TextButton(onClick = { onFine(finding) },
                            colors = ButtonDefaults.textButtonColors(contentColor = LocalContentColor.current)) {
                            Text(stringResource(R.string.findings_fine))
                        }
                    }
                }
            }
            // Without any access no rule is looked at, so nothing is not the same as nothing to report.
            if (state.findings.isEmpty() && state.level != Level.BASIC) item(key = "none") {
                Text(stringResource(R.string.findings_none), style = MaterialTheme.typography.bodyLarge,
                    modifier = PageWidth.padding(vertical = 12.dp))
            }
            if (state.fine.isNotEmpty()) item(key = "fine") { FineCard(state.fine, onReportAgain, PageWidth) }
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
            // The name and its button are one group for a screen reader, so that the button has a subject.
            FlowRow(Modifier.fillMaxWidth().semantics { isTraversalGroup = true },
                horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (entry.rule != null) stringResource(R.string.findings_rule_modem) else entry.name,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(end = 12.dp),
                )
                TextButton(onClick = { onReportAgain(entry) }) { Text(stringResource(R.string.findings_report_again)) }
            }
        }
    }
}

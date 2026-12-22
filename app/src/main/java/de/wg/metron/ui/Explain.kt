// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.PowerSource

/** What one thing means: its plain name, the explanation, what is normal and the technical term. */
data class Explanation(val title: String, val meaning: String, val normal: String? = null, val term: String? = null)

/** The (i) beside a value: opens a bottom sheet that explains it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoButton(explanation: Explanation, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier) {
        Icon(painterResource(R.drawable.ic_info), stringResource(R.string.action_explain, explanation.title),
            tint = MaterialTheme.colorScheme.primary)
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) { ExplanationBody(explanation) }
}

@Composable
fun ExplanationBody(explanation: Explanation) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(explanation.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Text(explanation.meaning, style = MaterialTheme.typography.bodyLarge)
        explanation.normal?.let {
            SectionTitle(stringResource(R.string.explain_normal_label))
            Text(it, style = MaterialTheme.typography.bodyLarge)
        }
        explanation.term?.let {
            Text(stringResource(R.string.explain_term, it), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The (i) texts that more than one screen shows. */
object Explanations {
    @Composable
    fun share(source: PowerSource?) = Explanation(
        stringResource(R.string.info_share_title),
        stringResource(if (source == PowerSource.CHECKIN) R.string.info_share_meaning_charging else R.string.info_share_meaning),
        stringResource(R.string.info_share_normal),
        stringResource(R.string.info_share_term),
    )

    @Composable
    fun unattributed() = Explanation(
        stringResource(R.string.export_part_unattributed),
        stringResource(R.string.info_unattributed_meaning),
        stringResource(R.string.info_unattributed_normal),
        stringResource(R.string.info_unattributed_term),
    )
}

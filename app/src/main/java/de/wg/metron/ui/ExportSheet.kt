// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.export.ExportFormat

/** Writes one export and hands it to the share sheet; a fake in tests. */
interface Exporter {
    fun rawAvailable(): Boolean
    fun write(format: ExportFormat): Uri
    fun share(uri: Uri, format: ExportFormat)
}

/** Content of the export sheet: report, data and raw dump, and the one sentence on what leaves the phone. */
@Composable
fun ExportContent(rawAvailable: Boolean, period: String?, onPick: (ExportFormat) -> Unit, onClose: () -> Unit, onOpenAccess: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 12.dp, bottom = 24.dp)) {
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.export_sheet_title), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() })
            IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.access_close)) }
        }
        Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            period?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            TermText(stringResource(R.string.export_sheet_privacy), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
            ExportRow(R.string.export_sheet_markdown, R.string.export_sheet_markdown_text) { onPick(ExportFormat.MARKDOWN) }
            ExportRow(R.string.export_sheet_json, R.string.export_sheet_json_text) { onPick(ExportFormat.JSON) }
            if (rawAvailable) {
                ExportRow(R.string.export_sheet_raw, R.string.export_sheet_raw_text) { onPick(ExportFormat.RAW) }
            } else {
                LockedRow(stringResource(R.string.export_sheet_raw_locked), onOpenAccess, title = stringResource(R.string.export_sheet_raw))
            }
        }
    }
}

@Composable
private fun ExportRow(title: Int, text: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(R.drawable.ic_export), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            TermText(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

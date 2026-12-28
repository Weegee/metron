// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import de.wg.debuglog.DebugLog
import de.wg.metron.R
import de.wg.metron.export.ExportWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** Lies next to the exports, which the FileProvider may hand out. */
private fun sharedCopy(context: Context) = File(File(context.cacheDir, ExportWriter.DIRECTORY), "metron-debug.jsonl")

private fun copyToShare(context: Context, log: DebugLog): Uri {
    val file = sharedCopy(context)
    file.parentFile?.mkdirs()
    file.outputStream().use(log::writeTo)
    return FileProvider.getUriForFile(context, context.packageName + ExportWriter.AUTHORITY_SUFFIX, file)
}

/** The debug log in the settings: whether it runs, what it leaves out, and taking it along or deleting it. */
@Composable
internal fun DebugLogRows(log: DebugLog, snackbar: SnackbarHostState?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var enabled by remember(log) { mutableStateOf(log.enabled) }
    var redact by remember(log) { mutableStateOf(log.redact) }
    var asking by rememberSaveable { mutableStateOf(false) }
    val saved = stringResource(R.string.debug_log_saved)
    val saveFailed = stringResource(R.string.debug_log_save_failed)
    val shareFailed = stringResource(R.string.debug_log_share_failed)
    val deleted = stringResource(R.string.debug_log_deleted)
    fun say(text: String) {
        scope.launch { snackbar?.showSnackbar(text) }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            scope.launch {
                val done = withContext(Dispatchers.IO) {
                    runCatching { checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use(log::writeTo) }
                }
                say(if (done.isSuccess) saved else saveFailed)
            }
        }
    }

    SwitchRow(stringResource(R.string.debug_log_title), stringResource(R.string.debug_log_text), enabled) {
        log.enabled = it
        enabled = it
    }
    SwitchRow(stringResource(R.string.debug_log_redact_title), stringResource(R.string.debug_log_redact_text), redact) {
        log.redact = it
        redact = it
        // A copy made for sharing may hold the private lines the log just dropped.
        if (it) sharedCopy(context).delete()
    }
    SettingRow(stringResource(R.string.debug_log_save_title), stringResource(R.string.debug_log_save_text)) {
        runCatching { save.launch("metron-debug-${LocalDate.now()}.jsonl") }.onFailure { say(saveFailed) }
    }
    SettingRow(stringResource(R.string.debug_log_share_title), stringResource(R.string.debug_log_share_text)) {
        scope.launch {
            runCatching {
                val uri = withContext(Dispatchers.IO) { copyToShare(context, log) }
                context.startActivity(ExportWriter(context).shareIntent(uri, "text/plain"))
            }.onFailure { say(shareFailed) }
        }
    }
    SettingRow(stringResource(R.string.debug_log_delete_title), stringResource(R.string.debug_log_delete_text)) {
        asking = true
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.debug_log_delete_question)) },
            text = { Text(stringResource(R.string.debug_log_delete_consequence)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    log.clear()
                    sharedCopy(context).delete()
                    say(deleted)
                }) { Text(stringResource(R.string.debug_log_delete_confirm)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun SwitchRow(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onCheckedChange = null)
    }
}

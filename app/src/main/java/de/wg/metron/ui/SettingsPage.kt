// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.wg.debuglog.DebugLog
import de.wg.metron.R
import de.wg.metron.data.DeepSource

/** What can be set or taken along: the access, the capacity when new, the daily values, the export, the language, the debug log and the tour. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPage(
    state: StartUiState,
    onBack: () -> Unit,
    onOpenAccess: () -> Unit,
    onCapacityWhenNew: () -> Unit,
    onKeepDays: () -> Unit,
    onExport: () -> Unit,
    snackbar: SnackbarHostState? = null,
    debugLog: DebugLog? = null,
    onTour: () -> Unit = {},
) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back)) }
                },
            )
        },
        snackbarHost = { snackbar?.let { SnackbarHost(it) } },
    ) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = MaxContentWidth).fillMaxWidth()) {
                SettingRow(stringResource(R.string.access_title), accessText(state), onOpenAccess)
                val value = state.health?.designMah?.let { format.number(it.toDouble(), 0) }
                SettingRow(
                    stringResource(R.string.capacity_dialog_title),
                    when {
                        value == null -> stringResource(R.string.health_unknown)
                        state.health.enteredMah != null -> stringResource(R.string.settings_capacity_entered, value)
                        state.health.suppliedByList -> stringResource(R.string.settings_capacity_list, value)
                        else -> stringResource(R.string.settings_capacity_phone, value)
                    },
                    onCapacityWhenNew,
                )
                state.days?.let { days ->
                    val duration = daysDuration(days.keepDays)
                    SettingRow(
                        stringResource(R.string.settings_days_title),
                        days.bytesPerDay?.let {
                            stringResource(R.string.settings_days_value, duration, format.megabytes(it * days.keepDays))
                        } ?: stringResource(R.string.settings_days_value_unknown, duration),
                        onKeepDays,
                    )
                }
                if (state.report != null) {
                    SettingRow(stringResource(R.string.export_sheet_title), stringResource(R.string.settings_export_text), onExport)
                }
                LanguageRow()
                debugLog?.let { DebugLogRows(it, snackbar) }
                SettingRow(stringResource(R.string.tour_title), stringResource(R.string.tour_settings_text), onTour)
            }
        }
    }
}

/** The level of access now, and for use per app how long it stays. */
@Composable
private fun accessText(state: StartUiState): String {
    val access = state.access
    return when {
        access?.deepSource == DeepSource.ADB_GRANT -> stringResource(R.string.settings_use_kept)
        access?.deepSource == DeepSource.SHIZUKU -> stringResource(R.string.settings_use_shizuku)
        access?.usageAccess == true -> stringResource(R.string.setup_time)
        else -> stringResource(R.string.setup_basic)
    }
}

@Composable
private fun LanguageRow() {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    // Read on every pass: closing the dialog brings one.
    val chosen = chosenLanguage(context)
    SettingRow(
        stringResource(R.string.language_title),
        chosen?.let(::ownName) ?: stringResource(R.string.language_system),
    ) { open = true }
    if (open) {
        LanguageDialog(
            appLanguages(context), chosen,
            onChoose = {
                chooseLanguage(context, it)
                open = false
            },
            onDismiss = { open = false },
        )
    }
}

@Composable
internal fun SettingRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            TermText(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

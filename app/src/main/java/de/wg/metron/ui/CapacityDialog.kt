// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.ActivityNotFoundException
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.wg.metron.R

/** The dialog for the capacity when new of this phone, with the search for it in the browser. */
@Composable
fun CapacityEntry(health: HealthUi, onSave: (Int?) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val term = BrowserSearch.term(Build.MANUFACTURER, Build.MODEL, stringResource(R.string.capacity_search_suffix))
    val search = remember(term) { BrowserSearch.intent(context, term) }
    CapacityDialog(
        health.enteredMah, health.suppliedMah, health.suppliedByList, remember(context) { Format(context) },
        searchTerm = term.takeIf { search != null },
        onSearch = {
            // A browser removed or closed off since the dialog opened: the dialog stays, nothing else to do.
            try {
                search?.let(context::startActivity)
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        },
        onSave = onSave, onDismiss = onDismiss,
    )
}

/**
 * Asks for the capacity the battery had when new. An empty field takes an entry back, so that
 * [suppliedMah], from the list or the phone, counts again. [searchTerm] is what the search in the browser sends, shown before it is sent;
 * null without a browser. The draft survives rotation, a trip to the browser and the end of the process.
 */
@Composable
fun CapacityDialog(
    enteredMah: Int?, suppliedMah: Int?, suppliedByList: Boolean, format: Format, searchTerm: String?, onSearch: () -> Unit,
    onSave: (Int?) -> Unit, onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(enteredMah?.toString().orEmpty()) }
    var rejected by rememberSaveable { mutableStateOf(false) }
    val wrong = stringResource(R.string.capacity_dialog_error)
    val help = if (suppliedMah == null) stringResource(R.string.capacity_dialog_help) else stringResource(
        if (suppliedByList) R.string.capacity_dialog_help_list else R.string.capacity_dialog_help_phone,
        format.number(suppliedMah.toDouble(), 0),
    )
    fun save() {
        // A keyboard may offer grouping marks: "5.000" means 5000.
        val digits = text.filterNot { it.isWhitespace() || it == '.' || it == ',' }
        val value = digits.toIntOrNull()
        when {
            digits.isEmpty() -> onSave(null)
            value != null && value in CapacityWhenNew.ACCEPTED -> onSave(value)
            else -> rejected = true
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.capacity_dialog_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; rejected = false },
                    modifier = Modifier.semantics { if (rejected) error(wrong) },
                    // The unit is part of the label: a suffix would only show once the field has the focus.
                    label = { Text(stringResource(R.string.capacity_field)) },
                    supportingText = { TermText(if (rejected) wrong else help) },
                    isError = rejected,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                )
                if (searchTerm != null) {
                    TextButton(onClick = onSearch, shape = MaterialTheme.shapes.extraSmall, contentPadding = PaddingValues(vertical = 8.dp)) {
                        Text(stringResource(R.string.capacity_search))
                    }
                    Text(stringResource(R.string.capacity_search_term, searchTerm), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = ::save) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

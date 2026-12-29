// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.store.DayRetention
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** A choice of [DayRetention.CHOICES] in months or years. */
@Composable
fun daysDuration(days: Int): String =
    if (days < 365) pluralStringResource(R.plurals.days_months, days / 30, days / 30)
    else pluralStringResource(R.plurals.days_years, days / 365, days / 365)

/**
 * Asks how long daily values stay, with what each choice takes. Choosing less than what is there says what goes
 * before anything is deleted.
 */
@Composable
fun DaysDialog(kept: DaysUi, today: LocalDate, format: Format, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var chosen by rememberSaveable { mutableIntStateOf(kept.keepDays) }
    val oldest = today.minusDays(chosen.toLong())
    val deletes = kept.firstDay != null && kept.firstDay.isBefore(oldest)
    val locale = LocalConfiguration.current.locales[0]
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_days_title)) },
        text = {
            // The warning stays below the scrolling part, so it is seen at any font size.
            Column {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    TermText(stringResource(R.string.days_dialog_text), Modifier.padding(bottom = 8.dp))
                    Column(Modifier.selectableGroup()) {
                        DayRetention.CHOICES.forEach { days ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .selectable(selected = days == chosen, role = Role.RadioButton) { chosen = days }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                RadioButton(selected = days == chosen, onClick = null)
                                Column {
                                    Text(daysDuration(days), style = MaterialTheme.typography.bodyLarge)
                                    kept.bytesPerDay?.let {
                                        Text(
                                            stringResource(R.string.days_dialog_about, format.megabytes(it * days)),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (deletes) {
                    val date = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "yMMMd"), locale)
                        .format(oldest)
                    TermText(
                        stringResource(R.string.days_dialog_shorter, date), Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(chosen) }) {
                Text(stringResource(if (deletes) R.string.days_dialog_delete else R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

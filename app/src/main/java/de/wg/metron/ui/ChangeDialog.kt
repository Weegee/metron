// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import de.wg.metron.R
import de.wg.metron.core.advice.FixPage
import de.wg.metron.core.advice.Setting
import de.wg.metron.core.advice.SettingState
import de.wg.metron.data.ChangeProblem

/** How a state of [setting] is called, as Android's own pages do. */
@Composable
internal fun stateName(setting: Setting, state: SettingState): String = stringResource(
    when (state) {
        SettingState.UNRESTRICTED -> R.string.change_state_unrestricted
        SettingState.ALLOWED ->
            if (setting == Setting.BACKGROUND_DATA) R.string.change_state_on else R.string.change_state_allowed
        SettingState.RESTRICTED ->
            if (setting == Setting.BACKGROUND_DATA) R.string.change_state_off else R.string.change_state_restricted
    },
)

/** The page where the person can set [setting] themselves. */
internal fun pageOf(setting: Setting): FixPage =
    if (setting == Setting.BACKGROUND_DATA) FixPage.APP_DATA else FixPage.APP_BATTERY

/**
 * The question before a setting is changed or a change is taken back: what changes, what stops working, the way back.
 * While something runs on the phone it cannot be closed; what failed stays until it is closed.
 */
@Composable
fun ChangeDialog(
    change: ChangeUi, page: FixPage?, onConfirm: () -> Unit, onDismiss: () -> Unit, onOpenPage: () -> Unit, onByHand: () -> Unit,
) {
    val back = change.changeId != null
    val working = change.step == ChangeStep.WORKING
    val offersPage = when (change.problem) {
        ChangeProblem.PROTECTED, ChangeProblem.NOT_STARTED, ChangeProblem.NOT_SAVED -> false
        // The change waits under Followed to be taken back; a switch to turn off here would say the opposite.
        ChangeProblem.INTERRUPTED -> back
        else -> true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = !working, dismissOnClickOutside = !working),
        title = {
            val title = when {
                back -> R.string.change_ask_back
                change.setting == Setting.BACKGROUND_DATA -> R.string.change_ask_data
                else -> R.string.change_ask_use
            }
            Text(stringResource(title, change.name))
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (change.step) {
                    ChangeStep.READING -> Busy(R.string.change_reading)
                    ChangeStep.WORKING -> Busy(R.string.change_working)
                    ChangeStep.PROBLEM -> {
                        TermText(stringResource(problemText(change.problem)))
                        if (offersPage && page != null) {
                            TermText(switchHint(change.setting, page, change.to))
                        }
                    }
                    ChangeStep.ASK -> Question(change, back)
                }
            }
        },
        confirmButton = {
            when (change.step) {
                ChangeStep.ASK -> Button(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                    val action = when {
                        back -> R.string.change_back
                        change.setting == Setting.BACKGROUND_DATA -> R.string.change_do_data
                        else -> R.string.change_do_restrict
                    }
                    Text(stringResource(action))
                }
                ChangeStep.PROBLEM -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    if (back) DialogButton(R.string.change_by_hand, onByHand)
                    DialogButton(R.string.access_close, onDismiss)
                    if (offersPage) {
                        DialogButton(R.string.change_open_page, onOpenPage)
                    }
                }
                ChangeStep.READING, ChangeStep.WORKING -> {}
            }
        },
        dismissButton = {
            if (change.step == ChangeStep.ASK || change.step == ChangeStep.READING) {
                DialogButton(R.string.action_cancel, onDismiss)
            }
        },
    )
}

@Composable
private fun DialogButton(text: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(text)) }
}

@Composable
private fun Busy(text: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(24.dp))
        Text(stringResource(text))
    }
}

@Composable
private fun Question(change: ChangeUi, back: Boolean) {
    val from = change.from?.let { stateName(change.setting, it) } ?: stringResource(R.string.change_state_unknown)
    val to = stateName(change.setting, change.to)
    val line = stringResource(
        if (change.setting == Setting.BACKGROUND_DATA) R.string.change_data else R.string.change_use, from, to,
    )
    Part(
        R.string.change_what,
        buildAnnotatedString {
            append(line)
            val at = line.lastIndexOf(to)
            if (at >= 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold), at, at + to.length)
        },
    )
    if (change.others.isNotEmpty()) {
        TermText(stringResource(R.string.change_shared, change.others.joinToString()))
    }
    if (back) {
        TermText(stringResource(R.string.change_back_note))
    } else {
        val lost = if (change.setting == Setting.BACKGROUND_DATA) R.string.change_lost_data else R.string.change_lost_use
        Part(R.string.change_lost, AnnotatedString(stringResource(lost)))
        Part(R.string.change_back, AnnotatedString(stringResource(R.string.change_back_how)))
    }
}

@Composable
private fun Part(title: Int, text: AnnotatedString) {
    Column {
        Text(
            stringResource(title), style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { heading() },
        )
        TermText(text)
    }
}

private fun problemText(problem: ChangeProblem?): Int = when (problem) {
    ChangeProblem.NO_SHIZUKU -> R.string.change_problem_shizuku
    ChangeProblem.PROTECTED -> R.string.change_problem_protected
    ChangeProblem.NOT_KEPT -> R.string.change_problem_not_kept
    ChangeProblem.NOT_TAKEN_BACK -> R.string.change_problem_not_back
    ChangeProblem.NOT_STARTED -> R.string.change_problem_not_started
    ChangeProblem.NOT_SAVED -> R.string.change_problem_not_saved
    ChangeProblem.INTERRUPTED -> R.string.change_problem_interrupted
    ChangeProblem.UNCLEAR, ChangeProblem.NOT_INSTALLED, null -> R.string.change_problem_unclear
}

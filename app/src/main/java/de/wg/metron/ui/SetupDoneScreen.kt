// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.wg.metron.R
import de.wg.metron.data.AccessState
import de.wg.metron.setup.SetupGoal

/**
 * What the setup has reached and what may be switched off again. [access] names only the parts of the way that the
 * phone shows: the commands from a computer need no Shizuku.
 */
@Composable
fun SetupDoneScreen(
    goal: SetupGoal,
    access: AccessState?,
    onClose: () -> Unit,
    onDeveloperOptions: () -> Unit,
    onNext: () -> Unit,
) {
    val see = goal == SetupGoal.SEE
    SetupFrame(
        title = stringResource(R.string.setup_done_title),
        icon = R.drawable.ic_close,
        iconLabel = R.string.setup_close,
        onIcon = onClose,
        scroll = rememberScrollState(),
        footer = { MainButton(stringResource(if (see) R.string.setup_done_see else R.string.setup_done_findings), onNext) },
    ) {
        TermText(
            stringResource(if (see) R.string.setup_done_heading_see else R.string.setup_done_heading_change),
            style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() },
        )
        if (see) See(access, onDeveloperOptions) else Note(R.string.setup_done_keep_title, R.string.setup_done_keep_text)
    }
}

@Composable
private fun See(access: AccessState?, onDeveloperOptions: () -> Unit) {
    TermText(stringResource(R.string.setup_done_first_shares), style = MaterialTheme.typography.bodyMedium)
    LevelCard {
        if (access?.shizukuRunning == true) Done(R.string.setup_done_shizuku)
        if (access?.shizukuPermitted == true) Done(R.string.setup_done_allowed)
        Done(R.string.setup_done_stays)
    }
    Note(R.string.setup_done_off_title, R.string.setup_done_off_text) {
        StartLink(onDeveloperOptions) { Text(stringResource(R.string.setup_open_options)) }
    }
    Note(R.string.setup_done_change_title, R.string.setup_done_change_text)
}

@Composable
private fun Done(@StringRes text: Int) =
    Mark(R.drawable.ic_check_circle, stringResource(text), color = MaterialTheme.colorScheme.primary)

@Composable
private fun Note(@StringRes title: Int, @StringRes text: Int, extra: @Composable () -> Unit = {}) {
    LevelCard {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        TermText(stringResource(text), style = MaterialTheme.typography.bodyMedium)
        extra()
    }
}

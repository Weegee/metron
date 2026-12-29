// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.setup.Brand
import de.wg.metron.setup.PhoneSetup
import de.wg.metron.setup.SetupStep
import de.wg.metron.setup.SetupUi

/** The four grants for use per app, in the order the probe of plan 003 runs them. */
val AdbCommands: List<String> = listOf("DUMP", "BATTERY_STATS", "PACKAGE_USAGE_STATS", "INTERACT_ACROSS_USERS")
    .map { "adb shell pm grant de.wg.metron android.permission.$it" }

/**
 * The setup step the phone still needs before a computer can reach it: the developer options, then USB debugging.
 * Null when both are on.
 */
internal fun PhoneSetup.computerStep(): SetupStep? = when {
    !(switches.options ?: (SetupStep.OPTIONS in confirmed)) -> SetupStep.OPTIONS
    !(switches.usb ?: (SetupStep.DEBUGGING in confirmed)) -> SetupStep.DEBUGGING
    else -> null
}

/** The other way to use per app: four commands typed on a computer. */
@Composable
fun SetupComputerScreen(
    ui: SetupUi,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    /** Shows the steps that switch on what a computer needs. */
    onShowSteps: () -> Unit,
    onDeveloperOptions: () -> Unit,
    onSend: () -> Unit,
    onCopy: () -> Unit,
) {
    var help by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    SetupFrame(
        title = stringResource(R.string.setup_computer_title),
        icon = R.drawable.ic_back,
        iconLabel = R.string.action_back,
        onIcon = onBack,
        scroll = scroll,
        snackbar = snackbar,
        footer = {
            if (!help) LinkButton(stringResource(R.string.setup_help), { help = true }, Modifier.fillMaxWidth())
        },
    ) {
        TermText(stringResource(R.string.setup_computer_intro), style = MaterialTheme.typography.bodyMedium)
        Numbered(steps()) { index ->
            when (index) {
                0 -> ui.phone?.let { PhoneButton(it, onShowSteps, onDeveloperOptions) }
                COMMANDS_STEP -> Commands(onSend, onCopy)
            }
        }
        TermText(stringResource(R.string.setup_computer_shizuku), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (help) OpenHelp(helpItems(ui.brand), scroll, onClose = { help = false })
    }
}

/** Where in [steps] the four lines stand. */
private const val COMMANDS_STEP = 4

@Composable
private fun steps(): List<AnnotatedString> {
    val usb = stringResource(R.string.setup_name_usb)
    return listOf(
        bolded(stringResource(R.string.setup_computer_usb, usb), listOf(usb)),
        // A break after each slash, so that the address does not break inside a word.
        AnnotatedString(stringResource(R.string.setup_computer_download).replace("/", "/\u200B")),
        AnnotatedString(stringResource(R.string.setup_computer_folder)),
        AnnotatedString(stringResource(R.string.setup_computer_cable)),
        AnnotatedString(stringResource(R.string.setup_computer_paste)),
        AnnotatedString(stringResource(R.string.setup_computer_back)),
    )
}

@Composable
private fun PhoneButton(phone: PhoneSetup, onShowSteps: () -> Unit, onDeveloperOptions: () -> Unit) {
    val ready = phone.computerStep() == null
    Tonal(if (ready) onDeveloperOptions else onShowSteps, Modifier.fillMaxWidth()) {
        Text(stringResource(if (ready) R.string.setup_open_options else R.string.setup_computer_show),
            textAlign = TextAlign.Center)
    }
}

@Composable
private fun Commands(onSend: () -> Unit, onCopy: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            // One block per command that breaks only after a dot, never inside a word. Send and Copy take the plain
            // commands; the zero-width spaces exist only on screen.
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AdbCommands.forEach {
                    Text(it.replace(".", ".\u200B"), fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tonal(onSend) { Text(stringResource(R.string.setup_computer_send)) }
            Tonal(onCopy) {
                Icon(painterResource(R.drawable.ic_copy), contentDescription = null)
                Text(stringResource(R.string.access_copy), Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun Tonal(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) { content() }
}

/** What can go wrong with a computer; what only one maker does, only there. */
@Composable
private fun helpItems(brand: Brand): List<HelpItem> = listOfNotNull(
    item(R.string.setup_computer_no_adb, R.string.setup_computer_no_adb_text),
    item(R.string.setup_computer_no_phone, R.string.setup_computer_no_phone_text),
    if (brand == Brand.SAMSUNG) item(R.string.setup_computer_blocked, R.string.setup_computer_blocked_text) else null,
    if (brand == Brand.XIAOMI) {
        HelpItem(stringResource(R.string.setup_help_xiaomi),
            stringResource(R.string.setup_debugging_xiaomi, stringResource(R.string.setup_name_usb_security)))
    } else {
        null
    },
)

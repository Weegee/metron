// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.wg.metron.R
import de.wg.metron.data.GrantResult
import de.wg.metron.setup.Brand
import de.wg.metron.setup.PhoneSetup
import de.wg.metron.setup.SetupGoal
import de.wg.metron.setup.SetupStep
import de.wg.metron.setup.SetupUi
import de.wg.metron.setup.Unlocking
import de.wg.metron.setup.needsWord
import de.wg.metron.setup.reached
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/** Where Shizuku is offered for download. */
const val ShizukuDownloadUrl = "https://shizuku.rikka.app/download/"

/** Invented values for the pictures of Android's pages. */
private const val EXAMPLE_BUILD = "BP4A.260205.001"
private const val EXAMPLE_XIAOMI_VERSION = "2.0.205.0"
private const val EXAMPLE_CODE = "482913"

/** What the steps can do on the phone and in the setup. */
data class SetupActions(
    /** False when no app can open the page. */
    val openShizukuPage: () -> Boolean,
    val openAboutPhone: () -> Unit,
    /** The developer options with [row] marked, one of the rows in [AppSettings]. */
    val openDeveloperOptions: (row: String) -> Unit,
    val openShizuku: () -> Unit,
    val openShizukuBattery: () -> Unit,
    val confirm: (SetupStep) -> Unit,
    val pairAgain: () -> Unit,
    val unlock: () -> Unit,
    val confirmUnlock: () -> Unit,
    val dismissUnlock: () -> Unit,
)

/**
 * One step of the setup on its own screen. Draws an empty frame while the phone is unread and once no step is left:
 * whoever shows it leaves it then.
 */
@Composable
fun SetupStepScreen(ui: SetupUi, actions: SetupActions, onClose: () -> Unit, onComputer: () -> Unit) {
    val phone = ui.phone
    val step = ui.step
    if (phone == null || step == null) {
        SetupFrame("", R.drawable.ic_close, R.string.setup_close, onClose, rememberScrollState(), footer = {}) {}
        return
    }
    key(step) { StepPage(ui, phone, step, actions, onClose, onComputer) }
    if (ui.unlocking == Unlocking.CONFIRM) KeepRightsDialog(actions)
}

@Composable
private fun StepPage(
    ui: SetupUi,
    phone: PhoneSetup,
    step: SetupStep,
    actions: SetupActions,
    onClose: () -> Unit,
    onComputer: () -> Unit,
) {
    var help by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    // The last step keeps its button above the open help, which names it.
    val buttonInContent = help && step == SetupStep.UNLOCK
    SetupFrame(
        title = stringResource(R.string.setup_step_of, step.ordinal + 1),
        icon = R.drawable.ic_close,
        iconLabel = R.string.setup_close,
        onIcon = onClose,
        scroll = scroll,
        footer = {
            Footer(ui, phone, step, actions, help, onHelp = { help = true }, onComputer = onComputer)
        },
    ) {
        Progress(step)
        ui.justDone?.let { DoneLine(it) }
        Text(stringResource(title(step)), style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() })
        Body(ui, phone, step)
        if (help) {
            OpenHelp(helpItems(ui, step, actions, onComputer), scroll, onClose = { help = false }) {
                if (buttonInContent) Unlock(ui, actions)
            }
        }
    }
}

@StringRes
private fun title(step: SetupStep): Int = when (step) {
    SetupStep.INSTALL -> R.string.setup_install_title
    SetupStep.OPTIONS -> R.string.setup_options_title
    SetupStep.DEBUGGING -> R.string.setup_debugging_title
    SetupStep.PAIR -> R.string.setup_pair_title
    SetupStep.START -> R.string.setup_start_title
    SetupStep.UNLOCK -> R.string.setup_unlock_title
}

/** Six parts; the header says the number, so TalkBack passes over them. */
@Composable
private fun Progress(step: SetupStep) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        SetupStep.entries.forEach {
            val color = when {
                it < step -> MaterialTheme.colorScheme.primary
                it == step -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
            Box(Modifier.weight(1f).height(6.dp).background(color, RoundedCornerShape(3.dp)))
        }
    }
}

@Composable
private fun DoneLine(done: SetupStep) {
    Mark(
        R.drawable.ic_check_circle, stringResource(R.string.setup_done_step, stringResource(title(done))),
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        MaterialTheme.colorScheme.primary,
    )
}

/** A line with a symbol in front. */
@Composable
internal fun Mark(
    icon: Int,
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp), tint = color)
        TermText(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/** A sentence whose [names], the labels of buttons and rows, are texts of their own and bold. */
@Composable
private fun named(@StringRes text: Int, @StringRes vararg names: Int): AnnotatedString {
    val filled = names.map { stringResource(it) }
    return bolded(stringResource(text, *filled.toTypedArray()), filled)
}

@Composable
private fun Intro(@StringRes text: Int) = TermText(stringResource(text), style = MaterialTheme.typography.bodyMedium)

@Composable
private fun ColumnScope.Body(ui: SetupUi, phone: PhoneSetup, step: SetupStep) {
    when (step) {
        SetupStep.INSTALL -> {
            TermText(bolded(stringResource(R.string.setup_what_shizuku), listOf(ShizukuName)),
                style = MaterialTheme.typography.bodyMedium)
            Numbered(
                listOf(
                    named(R.string.setup_install_get, R.string.setup_name_play, R.string.setup_name_github),
                    AnnotatedString(stringResource(R.string.setup_install_back)),
                ),
            )
        }
        SetupStep.OPTIONS -> OptionsBody(ui.brand)
        SetupStep.DEBUGGING -> DebuggingBody(ui.brand, phone)
        SetupStep.PAIR -> {
            Intro(R.string.setup_pair_text)
            Numbered(
                listOf(
                    named(R.string.setup_pair_open, R.string.setup_name_open_shizuku),
                    AnnotatedString(stringResource(R.string.setup_pair_allow)),
                    named(R.string.setup_pair_start, R.string.setup_name_start_via, R.string.setup_name_pairing),
                    AnnotatedString(stringResource(R.string.setup_pair_return)),
                    named(R.string.setup_pair_options, R.string.setup_name_open_options),
                    named(R.string.setup_pair_wifi, R.string.setup_name_wifi),
                    named(R.string.setup_pair_device, R.string.setup_name_pair_device),
                    AnnotatedString(stringResource(R.string.setup_pair_swipe)),
                    named(R.string.setup_pair_code, R.string.setup_name_paired),
                ),
            )
            PairPicture()
        }
        SetupStep.START -> Numbered(
            listOf(
                named(R.string.setup_start_tap, R.string.setup_name_open_shizuku, R.string.setup_name_start_via,
                    R.string.setup_name_start),
                named(R.string.setup_start_wait, R.string.setup_name_running),
            ),
        )
        // Seeing is the first goal; once it is reached, this step is only left for changing.
        SetupStep.UNLOCK ->
            Intro(if (phone.reached(SetupGoal.SEE)) R.string.setup_unlock_change else R.string.setup_unlock_see)
    }
}

@Composable
private fun OptionsBody(brand: Brand) {
    Intro(R.string.setup_options_text)
    // Before the steps: read after the button it would come too late.
    Surface(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(stringResource(R.string.setup_bank_title), style = MaterialTheme.typography.titleSmall)
            TermText(stringResource(R.string.setup_bank_text), style = MaterialTheme.typography.bodyMedium)
        }
    }
    Numbered(
        listOf(
            when (brand) {
                Brand.SAMSUNG -> named(R.string.setup_options_tap_samsung, R.string.setup_name_software, R.string.setup_name_build)
                Brand.XIAOMI -> named(R.string.setup_options_tap_xiaomi, R.string.setup_name_os, R.string.setup_name_miui)
                Brand.OPPO, Brand.OTHER -> named(R.string.setup_options_tap, R.string.setup_name_build)
            },
            AnnotatedString(stringResource(R.string.setup_options_pin)),
        ),
    )
    Picture(R.string.setup_row_caption) {
        val row = if (brand == Brand.XIAOMI) R.string.setup_row_os else R.string.setup_row_build
        SideBySide(
            {
                Column {
                    Text(stringResource(row), style = MaterialTheme.typography.labelLarge)
                    Text(if (brand == Brand.XIAOMI) EXAMPLE_XIAOMI_VERSION else EXAMPLE_BUILD,
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            {
                Text(stringResource(R.string.setup_row_taps), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
            },
        )
    }
}

@Composable
private fun DebuggingBody(brand: Brand, phone: PhoneSetup) {
    Intro(R.string.setup_debugging_text)
    Numbered(
        listOfNotNull(
            named(R.string.setup_debugging_usb, R.string.setup_name_usb),
            named(R.string.setup_debugging_wifi, R.string.setup_name_wifi),
            when (brand) {
                Brand.XIAOMI -> named(R.string.setup_debugging_xiaomi, R.string.setup_name_usb_security)
                Brand.OPPO -> named(R.string.setup_debugging_oppo, R.string.setup_name_monitoring)
                Brand.SAMSUNG, Brand.OTHER -> null
            },
            AnnotatedString(stringResource(R.string.setup_debugging_allow)),
        ),
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SwitchLine(R.string.setup_usb_state, phone.switches.usb)
        SwitchLine(R.string.setup_wifi_state, phone.switches.wifi)
    }
}

@Composable
private fun SwitchLine(@StringRes line: Int, on: Boolean?) {
    val (icon, state) = when (on) {
        true -> R.drawable.ic_check_circle to R.string.setup_switch_on
        false -> R.drawable.ic_close to R.string.setup_switch_off
        null -> R.drawable.ic_info to R.string.setup_switch_unknown
    }
    Mark(
        icon, stringResource(line, stringResource(state)), Modifier.semantics(mergeDescendants = true) {},
        if (on == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** [below] stands under the item with that index, at the full width. */
@Composable
internal fun Numbered(items: List<AnnotatedString>, below: @Composable (index: Int) -> Unit = {}) {
    // The circle grows with the text in it.
    val circle = with(LocalDensity.current) { 24.sp.toDp() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEachIndexed { index, text ->
            Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(circle).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text((index + 1).toString(), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                TermText(text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, letterSpacing = 0.sp))
            }
            below(index)
        }
    }
}

/** A drawing of what another app shows, not a control: the dashed line sets it apart. */
@Composable
private fun Picture(@StringRes caption: Int, content: @Composable () -> Unit) {
    val line = MaterialTheme.colorScheme.outline
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.drawBehind {
            drawRoundRect(
                line, cornerRadius = CornerRadius(12.dp.toPx()),
                style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
            )
        }.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(caption), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { content() }
        }
    }
}

/** [end] beside [start], below it with large text, where the two would break each other's words. */
@Composable
private fun SideBySide(start: @Composable () -> Unit, end: @Composable () -> Unit) {
    if (LocalDensity.current.fontScale > 1.3f) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            start()
            end()
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { start() }
            end()
        }
    }
}

@Composable
private fun PairPicture() {
    Picture(R.string.setup_notification_caption) {
        val line = MaterialTheme.colorScheme.primary
        SideBySide(
            {
                Column {
                    Text(stringResource(R.string.setup_notification_found), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.setup_notification_enter), style = MaterialTheme.typography.labelLarge)
                }
            },
            {
                Text(
                    EXAMPLE_CODE, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, letterSpacing = 0.2.em),
                    modifier = Modifier.drawBehind {
                        val width = 2.dp.toPx()
                        drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), width)
                    }.padding(horizontal = 2.dp, vertical = 2.dp),
                )
            },
        )
    }
}

@Composable
private fun ColumnScope.Footer(
    ui: SetupUi,
    phone: PhoneSetup,
    step: SetupStep,
    actions: SetupActions,
    help: Boolean,
    onHelp: () -> Unit,
    onComputer: () -> Unit,
) {
    val needsWord = phone.needsWord(step)
    if (needsWord) {
        TermText(youText(phone, step), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Mark(R.drawable.ic_check_circle, stringResource(R.string.setup_self))
    }
    when (step) {
        SetupStep.INSTALL -> {
            var noBrowser by rememberSaveable { mutableStateOf(false) }
            MainButton(stringResource(R.string.setup_install_open), { noBrowser = !actions.openShizukuPage() })
            if (noBrowser) {
                Problem(stringResource(R.string.access_shizuku_no_browser,
                    ShizukuDownloadUrl.removePrefix("https://").removeSuffix("/")))
            }
        }
        SetupStep.OPTIONS -> MainButton(
            stringResource(if (ui.brand == Brand.SAMSUNG) R.string.setup_about_samsung else R.string.setup_about),
            actions.openAboutPhone,
        )
        SetupStep.DEBUGGING -> MainButton(stringResource(R.string.setup_open_options), {
            actions.openDeveloperOptions(AppSettings.ROW_USB)
        })
        SetupStep.PAIR -> {
            MainButton(stringResource(R.string.setup_open_shizuku), actions.openShizuku)
            FilledTonalButton(
                onClick = { actions.openDeveloperOptions(AppSettings.ROW_WIFI) },
                modifier = Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.setup_open_options), textAlign = TextAlign.Center) }
        }
        SetupStep.START -> MainButton(stringResource(R.string.setup_open_shizuku), actions.openShizuku)
        SetupStep.UNLOCK -> if (!help) Unlock(ui, actions)
    }
    if (needsWord) {
        // Beside each other while they fit, else below.
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = if (help) Arrangement.End else Arrangement.SpaceBetween,
        ) {
            if (!help) LinkButton(stringResource(R.string.setup_help), onHelp)
            LinkButton(
                stringResource(if (step == SetupStep.PAIR) R.string.setup_paired else R.string.setup_confirm),
                { actions.confirm(step) },
            )
        }
    } else if (!help) {
        LinkButton(stringResource(R.string.setup_help), onHelp, Modifier.fillMaxWidth())
    }
    if (help && step == SetupStep.UNLOCK) {
        LinkButton(stringResource(R.string.setup_no_help), onComputer, Modifier.fillMaxWidth())
    }
}

/** What the person confirms: at the debugging step, the switches the phone keeps to itself. */
@Composable
private fun youText(phone: PhoneSetup, step: SetupStep): String {
    if (step != SetupStep.DEBUGGING) return stringResource(R.string.setup_you)
    val (usb, wifi) = phone.switches.usb to phone.switches.wifi
    if (usb == null && wifi == null) return stringResource(R.string.setup_you_switches)
    return stringResource(R.string.setup_you_switch,
        stringResource(if (wifi == null) R.string.setup_name_wifi else R.string.setup_name_usb))
}

@Composable
private fun Problem(text: String) {
    TermText(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

/** The button of the last step and what came of it. */
@Composable
private fun Unlock(ui: SetupUi, actions: SetupActions) {
    Column {
        MainButton(
            stringResource(if (ui.unlocking == Unlocking.WORKING) R.string.setup_unlocking else R.string.setup_unlock),
            actions.unlock, enabled = ui.unlocking == Unlocking.NO,
        )
        ui.problem?.let { problemText(it, ui) }?.let { Problem(it) }
        // The extra switch of these makers lies in the developer options.
        if (ui.problem == GrantResult.REFUSED && (ui.brand == Brand.XIAOMI || ui.brand == Brand.OPPO)) {
            LinkButton(stringResource(R.string.setup_open_options), {
                actions.openDeveloperOptions(AppSettings.ROW_USB)
            }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun problemText(problem: GrantResult, ui: SetupUi): String? = when (problem) {
    GrantResult.DONE -> null
    GrantResult.NO_SHIZUKU -> stringResource(R.string.setup_problem_shizuku)
    GrantResult.NOT_ALLOWED -> withMore(R.string.setup_problem_not_allowed,
        R.string.setup_problem_denied.takeIf { ui.deniedForGood })
    GrantResult.REFUSED -> listOfNotNull(
        stringResource(R.string.setup_problem_refused),
        when (ui.brand) {
            Brand.XIAOMI -> stringResource(R.string.setup_problem_switch_xiaomi,
                stringResource(R.string.setup_name_usb_security))
            Brand.OPPO -> stringResource(R.string.setup_problem_switch_oppo,
                stringResource(R.string.setup_name_monitoring))
            Brand.SAMSUNG, Brand.OTHER -> null
        },
    ).joinToString(" ")
    GrantResult.UNCLEAR -> stringResource(R.string.setup_problem_unclear)
    GrantResult.OTHER_USER -> stringResource(R.string.setup_main_user)
}

/** [first], followed by the sentence [more] where there is one. */
@Composable
private fun withMore(@StringRes first: Int, @StringRes more: Int?): String =
    listOfNotNull(stringResource(first), more?.let { stringResource(it) }).joinToString(" ")

@Composable
private fun KeepRightsDialog(actions: SetupActions) {
    AlertDialog(
        onDismissRequest = actions.dismissUnlock,
        title = { Text(stringResource(R.string.setup_keep_title)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { TermText(stringResource(R.string.setup_keep_text)) } },
        confirmButton = {
            Button(onClick = actions.confirmUnlock, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.setup_keep_give))
            }
        },
        dismissButton = {
            TextButton(onClick = actions.dismissUnlock, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

internal class HelpItem(val title: String, val text: String? = null, val button: Pair<String, () -> Unit>? = null)

@Composable
internal fun item(@StringRes title: Int, @StringRes text: Int) = HelpItem(stringResource(title), stringResource(text))

/** What can go wrong at [step] on this phone; what only one maker or Android version does, only there. */
@Composable
private fun helpItems(ui: SetupUi, step: SetupStep, actions: SetupActions, onComputer: () -> Unit): List<HelpItem> {
    val xiaomi = ui.brand == Brand.XIAOMI
    val battery = HelpItem(
        stringResource(R.string.setup_help_stops), stringResource(R.string.setup_help_stops_text),
        stringResource(R.string.setup_help_battery) to actions.openShizukuBattery,
    )
    return when (step) {
        SetupStep.INSTALL -> listOf(item(R.string.setup_help_blocked, R.string.setup_help_blocked_text))
        SetupStep.OPTIONS -> listOf(
            item(R.string.setup_help_taps, R.string.setup_help_taps_text),
            item(R.string.setup_help_unseen, R.string.setup_help_unseen_text),
        )
        SetupStep.DEBUGGING -> listOf(item(R.string.setup_help_wifi_off, R.string.setup_help_wifi_off_text))
        SetupStep.PAIR -> listOfNotNull(
            item(R.string.setup_help_no_notification, R.string.setup_help_no_notification_text),
            item(R.string.setup_help_vpn, R.string.setup_help_vpn_text),
            item(R.string.setup_help_pairing_fails, R.string.setup_help_pairing_fails_text),
            if (xiaomi) item(R.string.setup_help_typing, R.string.setup_help_typing_text) else null,
        )
        SetupStep.START -> listOfNotNull(
            item(R.string.setup_help_searching, R.string.setup_help_searching_text),
            item(R.string.setup_help_vpn, R.string.setup_help_vpn_text),
            HelpItem(stringResource(R.string.setup_help_asks_pairing), stringResource(R.string.setup_help_asks_pairing_text),
                button = stringResource(R.string.setup_help_pair_again) to actions.pairAgain),
            if (ui.sdk >= SDK_ANDROID_17) {
                HelpItem(
                    stringResource(R.string.setup_help_closes), stringResource(R.string.setup_help_closes_text),
                    stringResource(R.string.setup_no_help) to onComputer,
                )
            } else {
                null
            },
            battery,
        )
        SetupStep.UNLOCK -> listOfNotNull(
            if (xiaomi) item(R.string.setup_help_xiaomi, R.string.setup_help_xiaomi_text) else null,
            item(R.string.setup_help_no_question, R.string.setup_help_no_question_text),
            battery,
        )
    }
}

/** Shizuku 13.6.0 can crash there. */
private const val SDK_ANDROID_17 = 37

/**
 * The open help, with [before] above it. It opens below what is on the screen, so it scrolls into view; without this
 * a tap on the button shows nothing new.
 */
@Composable
internal fun OpenHelp(items: List<HelpItem>, scroll: ScrollState, onClose: () -> Unit, before: @Composable () -> Unit = {}) {
    var top by remember { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) { scroll.animateScrollTo(snapshotFlow { top }.first { it >= 0 }) }
    Column(
        Modifier.onPlaced { top = it.positionInParent().y.roundToInt() },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        before()
        Help(items, onClose)
    }
}

@Composable
private fun Help(items: List<HelpItem>, onClose: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StartLink(onClose, Modifier.semantics { collapse { onClose(); true } }) {
                Text(stringResource(R.string.setup_help))
                // The chevron points right; turned it points up.
                Icon(painterResource(R.drawable.ic_chevron), contentDescription = null,
                    modifier = Modifier.padding(start = 8.dp).rotate(-90f))
            }
            HorizontalDivider()
            items.forEach { item ->
                Column {
                    Column(Modifier.semantics(mergeDescendants = true) {}) {
                        Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        item.text?.let { TermText(it, style = MaterialTheme.typography.bodyMedium) }
                    }
                    item.button?.let { (label, onClick) -> StartLink(onClick) { Text(label) } }
                }
            }
        }
    }
}

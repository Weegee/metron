// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import de.wg.metron.R
import de.wg.metron.core.advice.Advice
import de.wg.metron.core.advice.AdviceKind
import de.wg.metron.core.advice.kind
import de.wg.metron.core.advice.FixPage
import de.wg.metron.core.advice.Metric
import de.wg.metron.core.advice.Setting
import de.wg.metron.core.advice.SettingState

/** The button that opens [page]. */
@Composable
internal fun fixButton(page: FixPage, name: String): String = when (page) {
    FixPage.APP_BATTERY -> stringResource(R.string.fix_open_battery, name)
    FixPage.APP_DATA -> stringResource(R.string.fix_open_data, name)
    FixPage.APP_INFO -> stringResource(R.string.fix_open_info, name)
    FixPage.WIFI_CALLING -> stringResource(R.string.fix_open_wifi_calling)
    FixPage.NETWORK -> stringResource(R.string.fix_open_network)
}

/** What to tap on [page], which may stand in for the page the recommendation asks for; the switch's name is bold. */
@Composable
internal fun fixHint(advice: Advice, page: FixPage): AnnotatedString {
    val instead = page == FixPage.APP_INFO
    // Two actions have their own steps, whatever was measured.
    when (advice.kind) {
        AdviceKind.UNINSTALL -> return boldName(R.string.fix_hint_tap, R.string.fix_label_uninstall)
        AdviceKind.OPTIMISE -> return boldName(
            if (instead) R.string.fix_hint_via_battery_optimised else R.string.fix_hint_optimised, R.string.fix_label_background,
        )
        else -> Unit
    }
    val (text, label) = when (advice.cause) {
        Metric.CPU, Metric.WAKELOCK -> R.string.fix_hint_tap to R.string.fix_label_force_stop
        Metric.SERVICE -> R.string.fix_hint_service to R.string.fix_label_force_stop
        Metric.GPS -> R.string.fix_hint_location to R.string.fix_label_permissions
        Metric.BACKGROUND_DATA ->
            (if (instead) R.string.fix_hint_via_data else R.string.fix_hint_off) to R.string.fix_label_data
        Metric.WAKEUPS, Metric.JOBS, Metric.WIFI_SCANS, Metric.POWER, Metric.POWER_SHARE ->
            (if (instead) R.string.fix_hint_via_battery else R.string.fix_hint_off) to R.string.fix_label_background
        Metric.WEAK_SIGNAL ->
            (if (page == FixPage.NETWORK) R.string.fix_hint_via_network else R.string.fix_hint_on) to R.string.fix_label_wifi_calling
        Metric.RADIO -> R.string.fix_hint_network to null
    }
    if (label == null) return AnnotatedString(stringResource(text))
    return boldName(text, label)
}

/** What to do on [page] to bring [setting] to [wanted] without Metron; the switch's name is bold. */
@Composable
internal fun switchHint(setting: Setting, page: FixPage, wanted: SettingState): AnnotatedString {
    val data = setting == Setting.BACKGROUND_DATA
    val off = wanted == SettingState.RESTRICTED
    val text = when {
        wanted == SettingState.UNRESTRICTED ->
            if (page != FixPage.APP_INFO) R.string.fix_hint_unrestricted else R.string.fix_hint_via_battery_unrestricted
        page != FixPage.APP_INFO -> if (off) R.string.fix_hint_off else R.string.fix_hint_on
        data -> if (off) R.string.fix_hint_via_data else R.string.fix_hint_via_data_on
        else -> if (off) R.string.fix_hint_via_battery else R.string.fix_hint_via_battery_on
    }
    return boldName(text, if (data) R.string.fix_label_data else R.string.fix_label_background)
}

/** [text] with the name [label] in it in bold. */
@Composable
internal fun boldName(text: Int, label: Int): AnnotatedString {
    val name = stringResource(label)
    val sentence = stringResource(text, name)
    return buildAnnotatedString {
        append(sentence)
        val at = sentence.indexOf(name)
        if (at >= 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold), at, at + name.length)
    }
}

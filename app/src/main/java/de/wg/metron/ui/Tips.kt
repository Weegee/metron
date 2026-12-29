// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.advice.Proof
import de.wg.metron.core.tips.PhoneState
import de.wg.metron.core.tips.Tip
import de.wg.metron.core.tips.TipKind
import de.wg.metron.core.tips.TipLimits
import de.wg.metron.core.tips.TipResult
import de.wg.metron.store.FollowedTip
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What the page shows about the settings of the phone; [phone] are the settings as they are now. */
data class TipsUi(
    val phone: PhoneState,
    val offered: List<Tip> = emptyList(),
    val followed: List<FollowedTip> = emptyList(),
    val hidden: Set<TipKind> = emptySet(),
)

/** What the page can do with a tip. */
class TipActions(
    val openPage: (TipKind) -> Unit = {},
    val openSource: (String) -> Unit = {},
    val hide: (TipKind) -> Unit = {},
    val show: (TipKind) -> Unit = {},
)

/** The texts and the symbol of one kind; [sources] name who measured, in the order of the links of its evidence. */
private class TipTexts(
    val symbol: Int,
    @StringRes val action: Int,
    @StringRes val done: Int,
    @StringRes val setting: Int,
    @StringRes val label: Int,
    @StringRes val where: Int,
    @StringRes val downside: Int,
    val sources: List<Int> = emptyList(),
)

private fun texts(kind: TipKind): TipTexts = when (kind) {
    TipKind.ALWAYS_ON_DISPLAY -> TipTexts(
        R.drawable.ic_tip_always_on, R.string.tip_action_always_on, R.string.tip_done_always_on,
        R.string.tip_setting_always_on, R.string.tip_label_always_on, R.string.tip_where_off,
        R.string.tip_downside_always_on, listOf(R.string.tip_source_always_on),
    )
    TipKind.REFRESH_RATE -> TipTexts(
        R.drawable.ic_tip_refresh, R.string.tip_action_refresh, R.string.tip_done_refresh,
        R.string.tip_setting_refresh, R.string.tip_label_refresh, R.string.tip_where_off, R.string.tip_downside_refresh,
        listOf(R.string.tip_source_refresh_study, R.string.tip_source_refresh_test),
    )
    TipKind.BRIGHTNESS -> TipTexts(
        R.drawable.ic_tip_brightness, R.string.tip_action_brightness, R.string.tip_done_brightness,
        R.string.tip_label_brightness, R.string.tip_label_brightness, R.string.tip_where_brightness,
        R.string.tip_downside_brightness, listOf(R.string.tip_source_brightness),
    )
    TipKind.DARK_THEME -> TipTexts(
        R.drawable.ic_tip_dark, R.string.tip_action_dark, R.string.tip_done_dark,
        R.string.tip_label_dark, R.string.tip_label_dark, R.string.tip_where_on, R.string.tip_downside_dark,
        listOf(R.string.tip_source_dark_university, R.string.tip_source_dark_study),
    )
    TipKind.SCREEN_TIMEOUT -> TipTexts(
        R.drawable.ic_tip_timeout, R.string.tip_action_timeout, R.string.tip_done_timeout,
        R.string.tip_label_timeout, R.string.tip_label_timeout, R.string.tip_where_timeout,
        R.string.tip_downside_timeout,
    )
    TipKind.WIFI_SCAN -> TipTexts(
        R.drawable.ic_part_wifi, R.string.tip_action_wifi_scan, R.string.tip_done_wifi_scan,
        R.string.tip_label_wifi_scan, R.string.tip_label_wifi_scan, R.string.tip_where_off,
        R.string.tip_downside_wifi_scan,
    )
    TipKind.BLUETOOTH_SCAN -> TipTexts(
        R.drawable.ic_part_bluetooth, R.string.tip_action_bluetooth_scan, R.string.tip_done_bluetooth_scan,
        R.string.tip_label_bluetooth_scan, R.string.tip_label_bluetooth_scan, R.string.tip_where_off,
        R.string.tip_downside_bluetooth_scan,
    )
}

/** The links to the measurements behind [kind], as its evidence names them. */
internal fun tipLinks(kind: TipKind): List<String> =
    Regex("https://[^\\s;]+").findAll(kind.evidence.source.orEmpty()).map { it.value }.toList()

/** Whole percents, half percents below 2. */
private fun step(percent: Double): Double =
    if (percent < 2) (percent * 2).roundToInt() / 2.0 else percent.roundToInt().toDouble()

private fun percentNumber(value: Double, format: Format) = format.number(value, if (value % 1.0 == 0.0) 0 else 1)

@Composable
private fun percentText(value: Double, format: Format) =
    stringResource(R.string.format_percent, percentNumber(value, format))

/** "5 to 9%"; a low end that rounds to nothing gives "up to 9%". */
@Composable
internal fun percentRange(low: Double, high: Double, format: Format): String {
    val to = max(step(high), 0.5)
    val from = min(step(low), to)
    return when {
        from <= 0 -> stringResource(R.string.tip_up_to, percentText(to, format))
        from == to -> stringResource(R.string.tip_about, percentText(to, format))
        else -> stringResource(R.string.tip_range, percentNumber(from, format), percentText(to, format))
    }
}

/** A bound is rounded up, so that it does not claim more than is known. */
private fun bound(percent: Double): Double =
    max(if (percent <= 2) ceil(percent * 2) / 2 else ceil(percent), 0.5)

@Composable
internal fun tipAction(kind: TipKind) = stringResource(texts(kind).action)

/** How the setting of [kind] is now; a tip is only offered for a value that could be read. */
@Composable
internal fun tipNow(kind: TipKind, phone: PhoneState): String = when (kind) {
    TipKind.ALWAYS_ON_DISPLAY, TipKind.WIFI_SCAN, TipKind.BLUETOOTH_SCAN -> stringResource(R.string.tip_now_on)
    TipKind.DARK_THEME -> stringResource(R.string.tip_now_light)
    TipKind.BRIGHTNESS -> stringResource(R.string.tip_now_bright)
    TipKind.REFRESH_RATE ->
        stringResource(R.string.tip_now_hz, min(phone.peakRefreshHz ?: 0.0, phone.maxRefreshHz ?: 0.0).roundToInt())
    TipKind.SCREEN_TIMEOUT -> {
        val minutes = ((phone.screenTimeoutMs ?: 0) / 60_000).toInt()
        pluralStringResource(R.plurals.tip_now_timeout, minutes, minutes)
    }
}

/** A tip as a row of the page. */
@Composable
internal fun TipRow(tip: Tip, phone: PhoneState, format: Format, modifier: Modifier, onClick: () -> Unit) {
    AdviceRow(
        tipAction(tip.kind), tipNow(tip.kind, phone),
        tip.saving?.let { stringResource(R.string.tip_estimate, percentRange(it.lowPercent, it.highPercent, format)) },
        false, modifier, onClick,
        note = stringResource(if (tip.kind.evidence.proof == Proof.PROVEN) R.string.tip_proven else R.string.advice_unproven_short),
    ) { Symbol(texts(tip.kind).symbol, 32.dp) }
}

/** A followed tip with what the days since show. It opens nothing: the row says all there is. */
@Composable
internal fun FollowedTipRow(f: FollowedTip, phone: PhoneState, format: Format, modifier: Modifier) {
    val result = f.result
    val measured = result is TipResult.Less || result is TipResult.More || result is TipResult.NoDifference
    val title = if (f.kind == TipKind.BRIGHTNESS && phone.brightnessAuto == true) R.string.tip_done_brightness_auto
        else texts(f.kind).done
    val otherReasons = result is TipResult.Less || result is TipResult.More
    AdviceRow(
        stringResource(title), tipResult(result, format),
        if (otherReasons) stringResource(R.string.advice_less_note) else null, false, modifier, null,
        note = if (measured) stringResource(R.string.tip_measured_here) else null,
    ) { Symbol(texts(f.kind).symbol, 32.dp) }
}

/** What the days since a change show, in words. A fall does not prove that the change is the reason. */
@Composable
internal fun tipResult(result: TipResult, format: Format): String = when (result) {
    is TipResult.NotEnoughBefore -> stringResource(R.string.tip_result_too_few, result.days, result.needed)
    is TipResult.Measuring -> stringResource(R.string.tip_result_measuring, result.days, result.needed)
    is TipResult.Judged -> {
        val text = when (result) {
            is TipResult.Less ->
                stringResource(R.string.tip_result_less, percentRange(result.lowPercent, result.highPercent, format))
            is TipResult.More ->
                stringResource(R.string.tip_result_more, percentRange(result.lowPercent, result.highPercent, format))
            is TipResult.NoDifference -> stringResource(R.string.tip_result_same)
            is TipResult.Undecided -> result.atMostPercent?.let {
                stringResource(R.string.tip_result_undecided_most, percentText(bound(it), format))
            } ?: stringResource(R.string.tip_result_undecided)
        }
        if (result.provisional) {
            stringResource(R.string.tip_result_provisional, result.days, TipLimits.FOLLOW_DAYS, text)
        } else {
            text
        }
    }
    is TipResult.Mixed -> {
        val names = result.others.sorted().map { stringResource(texts(it).setting) }
        stringResource(R.string.tip_result_mixed, names.joinToString(", "))
    }
    TipResult.NotMeasurable -> stringResource(R.string.tip_result_never)
}

/** Everything about one tip: what it saves and who says so, what is lost, and the way to the switch. */
@Composable
internal fun TipSheet(tip: Tip, phone: PhoneState, format: Format, actions: TipActions, onFine: () -> Unit) {
    val kind = tip.kind
    val texts = texts(kind)
    val proven = kind.evidence.proof == Proof.PROVEN
    SheetBody {
        SheetHead(tipNow(kind, phone), tipAction(kind)) { Symbol(texts.symbol, 32.dp) }
        tip.saving?.let {
            Column {
                TermText(
                    stringResource(R.string.tip_estimate_sheet, percentRange(it.lowPercent, it.highPercent, format)),
                    style = MaterialTheme.typography.titleMedium,
                )
                TermText(stringResource(R.string.tip_estimate_basis), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column {
            SectionTitle(stringResource(if (proven) R.string.tip_proven else R.string.tip_unproven_title))
            if (!proven) TermText(stringResource(R.string.tip_unproven_text), style = MaterialTheme.typography.bodyMedium)
            texts.sources.zip(tipLinks(kind)).forEach { (source, link) ->
                TermText(stringResource(source), style = MaterialTheme.typography.bodyMedium)
                TextButton(
                    onClick = { actions.openSource(link) }, modifier = Modifier.heightIn(min = 48.dp),
                    // A round shape would clip the ends of a link that takes two lines.
                    contentPadding = PaddingValues(0.dp), shape = RectangleShape,
                ) {
                    Text(link.removePrefix("https://"), style = MaterialTheme.typography.bodySmall,
                        textDecoration = TextDecoration.Underline)
                }
            }
        }
        Column {
            SectionTitle(stringResource(R.string.tip_downside))
            TermText(stringResource(texts.downside), style = MaterialTheme.typography.bodyMedium)
        }
        val measure = when {
            !kind.measurable -> R.string.tip_measure_never
            proven -> R.string.tip_measure
            else -> R.string.tip_measure_unproven
        }
        TermText(stringResource(measure), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        TermText(boldName(texts.where, texts.label), style = MaterialTheme.typography.bodyMedium)
        Column {
            Button(onClick = { actions.openPage(kind) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.tip_open))
            }
            SheetButton(R.string.tip_fine, onFine)
        }
    }
}

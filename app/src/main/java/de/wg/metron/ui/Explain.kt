// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.PowerSource
import androidx.annotation.StringRes
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.wg.metron.R

/** What one thing means: its plain name, the explanation, what is normal and the technical term. */
data class Explanation(
    val title: String, val meaning: String, val normal: String? = null, val term: String? = null,
    /** A button under the text, for what can be set right from here. */
    val action: Action? = null,
)

/** The (i) beside a value: opens a bottom sheet that explains it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoButton(explanation: Explanation, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = modifier) {
        Icon(painterResource(R.drawable.ic_info), stringResource(R.string.action_explain, explanation.title),
            tint = MaterialTheme.colorScheme.primary)
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        // The sheet goes before the action opens something of its own.
        ExplanationBody(explanation.copy(action = explanation.action?.let { Action(it.label) { open = false; it.run() } }))
    }
}

@Composable
fun ExplanationBody(explanation: Explanation) {
    // What the sheet is about is not marked as a term in it.
    val shown = rememberTermMatcher().find(explanation.title).map { it.term }.toSet()
    CompositionLocalProvider(LocalShownTerms provides shown) { ExplanationColumn(explanation) }
}

@Composable
private fun ExplanationColumn(explanation: Explanation) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(explanation.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        TermText(explanation.meaning, style = MaterialTheme.typography.bodyLarge)
        explanation.normal?.let {
            SectionTitle(stringResource(R.string.explain_normal_label))
            TermText(it, style = MaterialTheme.typography.bodyLarge)
        }
        explanation.term?.let {
            Text(stringResource(R.string.explain_term, it), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        explanation.action?.let { action ->
            TextButton(onClick = action.run, shape = MaterialTheme.shapes.extraSmall, contentPadding = PaddingValues(vertical = 8.dp)) { Text(action.label) }
        }
    }
}

/** The (i) texts that more than one screen shows. */
object Explanations {
    @Composable
    fun period(level: Level) = Explanation(
        stringResource(R.string.info_period_title),
        if (level != Level.DEEP) stringResource(R.string.info_period_meaning)
        else stringResource(R.string.info_period_meaning_deep) + " " + stringResource(R.string.info_period_charger),
    )

    /** How to read the curve and the bars of [timeline]: only what it really shows. */
    @Composable
    fun timeline(timeline: TimelineUi): Explanation {
        val kinds = timeline.lanes.map { it.kind }
        return Explanation(
            stringResource(R.string.info_timeline_title),
            listOfNotNull(
                stringResource(if (timeline.share) R.string.info_timeline_share else R.string.info_timeline_level),
                if (kinds.isNotEmpty()) stringResource(R.string.info_timeline_bars) else null,
                if (kinds.isEmpty()) null
                // The CPU lane exists with deep values only, and so do the shares.
                else stringResource(R.string.info_timeline_not_power) +
                    if (LaneKind.CPU in kinds) " " + stringResource(R.string.info_timeline_cost) else "",
                if (LaneKind.CPU in kinds) stringResource(R.string.info_timeline_cpu) else null,
                if (LaneKind.NETWORK in kinds) stringResource(R.string.info_timeline_relative) else null,
                wakeLanes(timeline).ifEmpty { null },
            ).joinToString("\n\n"),
        )
    }

    /** What the lanes for "kept active" and "woke the phone" mean, a line each; empty without them. */
    @Composable
    fun wakeLanes(timeline: TimelineUi): String = timeline.lanes.mapNotNull {
        val note = when (it.kind) {
            LaneKind.WAKELOCK -> R.string.fact_wakelocks_note
            LaneKind.ALARMS -> R.string.fact_alarms_note
            else -> return@mapNotNull null
        }
        stringResource(it.kind.label) + ": " + stringResource(note)
    }.joinToString("\n")

    /** [inUnattributed]: there is a "Not attributed" which the computing power is therefore part of. */
    @Composable
    fun noCpuText(inUnattributed: Boolean): String = stringResource(R.string.no_cpu) +
        if (inUnattributed) " " + stringResource(R.string.no_cpu_unattributed) else ""

    /** Android's statistics leave out the time on the charger; screen times from usage events count it. */
    fun chargerLeftOut(level: Level) = level == Level.DEEP

    /** [list]: beside a list, whose rows also name their main cause. */
    @Composable
    fun share(source: PowerSource?, list: Boolean = false, noCpu: Boolean = false, cpuUnattributed: Boolean = false) = Explanation(
        stringResource(R.string.info_share_title),
        // Only the newer statistics know what the battery gave out; the older ones know their own estimates alone.
        stringResource(if (source == PowerSource.CHECKIN) R.string.info_share_meaning_estimates else R.string.info_share_meaning) +
            (if (noCpu) "\n\n" + noCpuText(cpuUnattributed) else "") +
            (if (list) "\n\n" + stringResource(R.string.info_main_cause) else "") + "\n\n" + stringResource(R.string.info_apps_system),
        stringResource(R.string.info_share_normal),
        stringResource(R.string.info_share_term),
    )

    @Composable
    fun unattributed(noCpu: Boolean = false) = Explanation(
        stringResource(R.string.export_part_unattributed),
        stringResource(R.string.info_unattributed_meaning) + (if (noCpu) "\n\n" + noCpuText(inUnattributed = true) else ""),
        stringResource(R.string.info_unattributed_normal),
        stringResource(R.string.info_unattributed_term),
    )
}

/**
 * Under which condition a value is counted. Android's rules for time on battery hold for deep values only;
 * [WITH_CHARGER] says that a time from usage events goes on at the charger, unlike the values around it.
 */
enum class Counted { ALWAYS, WITH_CHARGER, ON_BATTERY, SCREEN_OFF }

/** The explanations of the values in the details; a plain class so that lists can be built without composables. */
class FactExplanations(private val context: Context, private val level: Level) {
    fun of(
        @StringRes title: Int,
        @StringRes meaning: Int,
        @StringRes term: Int? = null,
        counted: Counted = Counted.ON_BATTERY,
        @StringRes normal: Int? = null,
    ): Explanation {
        val rule = when {
            counted == Counted.WITH_CHARGER -> context.getString(R.string.info_counted_with_charger)
            level != Level.DEEP || counted == Counted.ALWAYS -> null
            counted == Counted.SCREEN_OFF -> context.getString(R.string.info_counted_screen_off)
            else -> context.getString(R.string.info_counted_on_battery)
        }
        return Explanation(
            context.getString(title),
            listOfNotNull(context.getString(meaning), rule).joinToString(" "),
            normal?.let(context::getString),
            term?.let(context::getString),
        )
    }
}

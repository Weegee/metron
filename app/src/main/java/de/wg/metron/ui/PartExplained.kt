// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.core.tips.NowHint

/**
 * What the page of a part or of a service of Android says at its top: [about] always, the rest after a tap. A null text
 * means that no source says it; without any of the three there is nothing to unfold. The claims and their sources are
 * in docs/development/power-explained.md.
 */
data class PartText(
    @param:StringRes val about: Int,
    @param:StringRes val draws: Int? = null,
    @param:StringRes val uses: Int? = null,
    @param:StringRes val helps: Int? = null,
    /** Metron has tips or recommendations about it, which the text links instead of repeating. */
    val tips: Boolean = false,
)

/** Null for "Not attributed", whose page has an explanation of its own. */
fun partText(place: SystemPlace): PartText? = when (place.part) {
    SystemPart.UNATTRIBUTED -> null
    SystemPart.SCREEN -> componentText("screen")
    SystemPart.CELL -> componentText("mobile_radio")
    SystemPart.WIFI -> componentText("wifi")
    SystemPart.BLUETOOTH -> componentText("bluetooth")
    SystemPart.GNSS -> componentText("gnss")
    SystemPart.IDLE -> componentText("idle")
    SystemPart.ANDROID_SYSTEM -> PartText(R.string.about_android_system, R.string.draws_android_system,
        null, R.string.helps_android_system)
    SystemPart.OTHER -> place.component?.let(::componentText) ?: PartText(R.string.about_other)
}

private fun componentText(name: String): PartText = when (name.lowercase()) {
    "screen", "display" -> PartText(R.string.about_screen, R.string.draws_screen, R.string.uses_screen,
        R.string.helps_screen, tips = true)
    "ambient_display" -> PartText(R.string.about_ambient, R.string.draws_ambient, R.string.uses_ambient,
        R.string.helps_ambient, tips = true)
    "cpu" -> PartText(R.string.about_cpu, R.string.draws_cpu, R.string.uses_cpu, R.string.helps_cpu, tips = true)
    "gpu" -> PartText(R.string.about_gpu, null, R.string.uses_gpu, R.string.helps_gpu)
    "tpu" -> PartText(R.string.about_tpu)
    "mobile_radio", "modem" -> PartText(R.string.about_cell, R.string.draws_cell, R.string.uses_cell,
        R.string.helps_cell, tips = true)
    "wifi" -> PartText(R.string.about_wifi, R.string.draws_wifi, R.string.uses_wifi, R.string.helps_wifi, tips = true)
    "bluetooth" -> PartText(R.string.about_bluetooth, R.string.draws_bluetooth, R.string.uses_bluetooth,
        R.string.helps_bluetooth)
    "gnss" -> PartText(R.string.about_gnss, R.string.draws_gnss, R.string.uses_gnss, R.string.helps_gnss, tips = true)
    "wakelock" -> PartText(R.string.about_wakelock, R.string.draws_wakelock, R.string.uses_wakelock,
        R.string.helps_wakelock, tips = true)
    "audio" -> PartText(R.string.about_audio, R.string.draws_audio, R.string.uses_audio, null)
    "video" -> PartText(R.string.about_video, R.string.draws_video, R.string.uses_video, R.string.helps_video)
    "camera" -> PartText(R.string.about_camera, R.string.draws_camera, R.string.uses_camera, R.string.helps_camera)
    "flashlight" -> PartText(R.string.about_flashlight, R.string.draws_flashlight, null, R.string.helps_flashlight)
    "sensors" -> PartText(R.string.about_sensors, R.string.draws_sensors, R.string.uses_sensors, R.string.helps_sensors)
    "memory" -> PartText(R.string.about_memory)
    "system_services" -> PartText(R.string.about_system_services, R.string.draws_system_services, null,
        R.string.helps_system_services)
    "phone" -> PartText(R.string.about_phone, R.string.draws_phone, null, R.string.helps_phone)
    "idle" -> PartText(R.string.about_idle, R.string.draws_idle, R.string.uses_idle, R.string.helps_idle)
    else -> PartText(R.string.about_unknown_part)
}

private const val PLAY_SERVICES = "com.google.android.gms"

/**
 * The [packages] of an ID whose page says what it is: all of them services of Android, or Google Play services, which
 * are an ordinary app where they run sandboxed, as on GrapheneOS. Else empty.
 */
fun explainedPackages(packages: List<String>, isAndroidService: (String) -> Boolean): List<String> =
    packages.takeIf { it.isNotEmpty() && (PLAY_SERVICES in it || it.all(isAndroidService)) }.orEmpty()

/** For the page of an app named by [explainedPackages]. */
fun serviceText(packages: List<String>): PartText = when {
    "com.android.systemui" in packages -> PartText(R.string.about_system_ui)
    PLAY_SERVICES in packages -> PartText(R.string.about_play_services, R.string.draws_play_services,
        R.string.uses_play_services, R.string.helps_play_services)
    else -> PartText(R.string.about_android_service)
}

/** The short explanation of a page; [onTips] opens the page with Metron's tips and recommendations. */
@Composable
fun Explained(text: PartText, onTips: () -> Unit) {
    var open by rememberSaveable(text.about) { mutableStateOf(false) }
    val sections = listOf(
        R.string.about_heading_draws to text.draws,
        R.string.about_heading_uses to text.uses,
        R.string.about_heading_helps to text.helps,
    )
    val more = sections.any { it.second != null }
    PageCard(Modifier.fillMaxWidth()) {
        TermText(stringResource(text.about), style = MaterialTheme.typography.bodyLarge)
        if (!more) {
            TermText(stringResource(R.string.about_nothing_more), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@PageCard
        }
        if (open) sections.forEach { (heading, body) ->
            Column {
                Text(stringResource(heading), style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() })
                TermText(stringResource(body ?: R.string.about_unknown), style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (open && text.tips) TextButton(onTips, Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.about_tips))
        }
        TextButton({ open = !open }, Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(if (open) R.string.about_less else R.string.about_more))
        }
    }
}

/** What is true right now and costs power. */
@Composable
fun NowHintBox(hint: NowHint) {
    val (title, text, value) = when (hint) {
        is NowHint.WeakSignal -> Triple(R.string.now_signal_title, R.string.now_signal_text,
            stringResource(R.string.now_signal_value, hint.level))
        is NowHint.Bright -> Triple(R.string.now_bright_title, R.string.now_bright_text,
            stringResource(R.string.now_bright_value, hint.percent))
        is NowHint.FastRefresh -> Triple(R.string.now_refresh_title, R.string.now_refresh_text,
            stringResource(R.string.now_refresh_value, hint.hz))
        NowHint.AlwaysOn -> Triple(R.string.now_always_on_title, R.string.now_always_on_text, null)
    }
    Surface(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            TermText(stringResource(text), style = MaterialTheme.typography.bodyLarge)
            if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

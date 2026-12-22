// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.data.AccessState
import de.wg.metron.data.DeepSource

/** The four grants for the deep values, in the order the probe of plan 003 runs them. */
val AdbCommands: List<String> = listOf("DUMP", "BATTERY_STATS", "PACKAGE_USAGE_STATS", "INTERACT_ACROSS_USERS")
    .map { "adb shell pm grant de.wg.metron android.permission.$it" }

const val ShizukuUrl = "https://shizuku.rikka.app/"

/**
 * Content of the access sheet: three levels with their state, and for the deep values two equal ways, adb from
 * a computer or Shizuku on the phone.
 */
@Composable
fun AccessContent(
    access: AccessState?,
    onClose: () -> Unit,
    onUsageSettings: () -> Unit,
    onCopy: () -> Unit,
    /** False when no app can open the page. */
    onShizukuLink: () -> Boolean,
    onShizukuConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val usage = access?.usageAccess == true
    val deep = access?.deepSource
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 12.dp, bottom = 24.dp)) {
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.access_title), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() })
            IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.access_close)) }
        }
        Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LevelRow(R.string.access_basic_title, R.string.access_basic_text, on = true)
            HorizontalDivider()
            LevelRow(R.string.access_usage_title, R.string.access_usage_text, on = usage)
            if (!usage) OutlinedButton(onClick = onUsageSettings) { Text(stringResource(R.string.access_usage_allow)) }
            HorizontalDivider()
            LevelRow(R.string.access_deep_title, R.string.access_deep_text, on = deep != null)
            when (deep) {
                DeepSource.ADB_GRANT -> Text(stringResource(R.string.access_deep_via_adb), style = MaterialTheme.typography.bodyMedium)
                DeepSource.SHIZUKU -> Text(stringResource(R.string.access_deep_via_shizuku), style = MaterialTheme.typography.bodyMedium)
                null -> {
                    WayCard(stringResource(R.string.access_adb_title)) {
                        Text(stringResource(R.string.access_adb_text), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(R.string.access_adb_needs), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(8.dp)) {
                            // One block per command that breaks only after a dot, never inside a word. Copy takes the
                            // plain commands; the zero-width spaces exist only on screen.
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AdbCommands.forEach {
                                    Text(it.replace(".", ".\u200B"), fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        FilledTonalButton(onClick = onCopy) {
                            Icon(painterResource(R.drawable.ic_copy), contentDescription = null)
                            Text(stringResource(R.string.access_copy), Modifier.padding(start = 8.dp))
                        }
                    }
                    WayCard(stringResource(R.string.access_shizuku_title)) {
                        when {
                            access?.shizukuInstalled != true -> {
                                Text(stringResource(R.string.access_shizuku_missing), style = MaterialTheme.typography.bodyMedium)
                                var noBrowser by rememberSaveable { mutableStateOf(false) }
                                OutlinedButton(onClick = { noBrowser = !onShizukuLink() }) {
                                    Text(stringResource(R.string.access_shizuku_link))
                                }
                                if (noBrowser) {
                                    Text(stringResource(R.string.access_shizuku_no_browser,
                                        ShizukuUrl.removePrefix("https://").removeSuffix("/")),
                                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                                }
                            }
                            !access.shizukuRunning ->
                                Text(stringResource(R.string.access_shizuku_stopped), style = MaterialTheme.typography.bodyMedium)
                            else -> {
                                Text(stringResource(R.string.access_shizuku_running), style = MaterialTheme.typography.bodyMedium)
                                FilledTonalButton(onClick = onShizukuConnect) { Text(stringResource(R.string.access_shizuku_connect)) }
                            }
                        }
                    }
                }
            }
            Text(stringResource(R.string.access_note), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LevelRow(title: Int, text: Int, on: Boolean) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (on) Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                Text(stringResource(if (on) R.string.access_on else R.string.access_missing), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun WayCard(title: String, content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            content()
        }
    }
}

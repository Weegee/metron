// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.SystemPart

/**
 * One finding as a card: a tap opens what it is about. [actions] stand below the text, outside the tap target.
 */
@Composable
fun FindingBox(
    finding: FindingUi, format: Format, nowMs: Long, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (finding.strong) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = if (finding.strong) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Column {
            Row(
                (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FindingLead(finding)
                Text(findingText(finding, format, nowMs), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                if (onClick != null) Icon(painterResource(R.drawable.ic_chevron), contentDescription = null)
            }
            if (actions != null) Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) { actions() }
        }
    }
}

/** The icon of the app the finding is about, with the warning symbol at its corner. */
@Composable
private fun FindingLead(finding: FindingUi) {
    Box(contentAlignment = Alignment.BottomEnd) {
        Box(Modifier.padding(end = 6.dp, bottom = 6.dp)) {
            if (finding.kind == FindingKind.MODEM_ACTIVE) PartSymbol(SystemPart.CELL, 32.dp) else AppIcon(finding.packageName, finding.name, 32.dp)
        }
        // Weight by symbol as well as by the colour of the card.
        Icon(painterResource(if (finding.strong) R.drawable.ic_warning else R.drawable.ic_alert),
            contentDescription = stringResource(if (finding.strong) R.string.finding_strong else R.string.finding_notice),
            modifier = Modifier.size(18.dp))
    }
}

@Composable
fun findingText(f: FindingUi, format: Format, nowMs: Long): String {
    val since = format.dateTime(f.sinceMs)
    val ms = f.value.toLong()
    return when (f.kind) {
        FindingKind.BACKGROUND_CPU -> stringResource(R.string.finding_background_cpu, f.name, format.duration(ms), since)
        FindingKind.STUCK_WAKELOCK -> stringResource(R.string.finding_stuck_wakelock, f.name, format.duration(ms))
        FindingKind.LONG_WAKELOCKS -> stringResource(R.string.finding_long_wakelocks, f.name, format.duration(ms), since)
        FindingKind.FREQUENT_WAKEUPS -> stringResource(R.string.finding_frequent_wakeups, f.name, format.number(f.value, 0))
        FindingKind.WIFI_SCANS -> stringResource(R.string.finding_wifi_scans, f.name, format.number(f.value, 0))
        FindingKind.FREQUENT_JOBS -> stringResource(R.string.finding_frequent_jobs, f.name, format.number(f.value, 0))
        FindingKind.BACKGROUND_GPS -> stringResource(R.string.finding_background_gps, f.name, format.duration(ms), since)
        FindingKind.MODEM_ACTIVE -> stringResource(R.string.finding_modem_active, f.name, format.percent(f.value * 100))
        FindingKind.LONG_FOREGROUND_SERVICE -> stringResource(R.string.finding_long_foreground_service, f.name, format.duration(ms), since)
        FindingKind.BACKGROUND_DATA -> stringResource(R.string.finding_background_data, f.name, format.megabytes(f.value.toLong()), since)
    }
}

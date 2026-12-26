// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.SystemGroup
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.core.analysis.SystemReport
import de.wg.metron.core.analysis.group
import de.wg.metron.core.analysis.place
import de.wg.metron.core.analysis.systemRows
import kotlin.math.floor
import kotlin.math.roundToInt

enum class RingKind(@StringRes val label: Int) {
    APPS(R.string.tab_apps),
    ANDROID(R.string.group_android),
    HARDWARE(R.string.group_hardware),
    UNATTRIBUTED(R.string.group_unattributed),
}

data class RingSegment(val kind: RingKind, val percent: Int)

/**
 * Where the power went, in whole percent of the battery use: the apps, Android with its services and standby,
 * the hardware, and what cannot be attributed. The apps are rounded as on the switch of the history; the others share what
 * is left of the rounded sum by the largest remainders, so that the parts add up. Null without shares.
 */
fun ringSegments(apps: List<AppRow>, system: List<SystemReport>): List<RingSegment>? {
    val exact = DoubleArray(RingKind.entries.size)
    fun add(kind: RingKind, share: Double?) {
        exact[kind.ordinal] += share ?: 0.0
    }
    apps.forEach { add(if (it.androidService) RingKind.ANDROID else RingKind.APPS, it.report.sharePercent) }
    systemRows(system).forEach { add(ringKind(it.place), it.sharePercent) }
    val sum = exact.sum()
    if (sum <= 0) return null
    val whole = IntArray(exact.size) { floor(exact[it]).toInt() }
    whole[RingKind.APPS.ordinal] = exact[RingKind.APPS.ordinal].roundToInt()
    var left = sum.roundToInt() - whole.sum()
    val others = exact.indices.filter { it != RingKind.APPS.ordinal && exact[it] > 0 }
        .sortedByDescending { exact[it] - floor(exact[it]) }
    for (i in others) {
        if (left <= 0) break
        whole[i]++
        left--
    }
    return RingKind.entries.mapNotNull { kind -> whole[kind.ordinal].takeIf { it > 0 }?.let { RingSegment(kind, it) } }
}

/** The group of the ring a part of the system counts in. */
fun ringKind(place: SystemPlace) = when (place.group) {
    SystemGroup.ANDROID -> RingKind.ANDROID
    SystemGroup.HARDWARE -> RingKind.HARDWARE
    SystemGroup.UNATTRIBUTED -> RingKind.UNATTRIBUTED
}

/** One group beside the apps: its parts and, for Android, its services. */
data class SystemSection(val kind: RingKind, val parts: List<SystemReport>, val services: List<AppRow>)

/** The groups that have something to list, in the order of the ring. */
fun systemSections(apps: List<AppRow>, system: List<SystemReport>): List<SystemSection> {
    // A component is listed like an app: not without a share, and not below the smallest one.
    val rows = systemRows(system).filter { it.component == null || (it.sharePercent ?: 0.0) >= LISTED_SHARE }
    val services = apps.filter { it.androidService }
    return (RingKind.entries - RingKind.APPS).map { kind ->
        SystemSection(kind, rows.filter { ringKind(it.place) == kind }, if (kind == RingKind.ANDROID) services else emptyList())
    }.filter { it.parts.isNotEmpty() || it.services.isNotEmpty() }
}

fun ChartColors.of(kind: RingKind) = when (kind) {
    RingKind.APPS -> apps
    RingKind.ANDROID -> android
    RingKind.HARDWARE -> data
    RingKind.UNATTRIBUTED -> other
}

/** Degrees left free between two parts, so that they are apart without their colours too. */
private const val GAP_DEGREES = 2.5f

/**
 * The ring with what is left of the battery in the middle and the parts beside or below it. Without [segments] the
 * ring stays empty: there is nothing to split.
 */
@Composable
fun PowerRing(segments: List<RingSegment>?, levelPercent: Int, format: Format, modifier: Modifier = Modifier) {
    val colors = LocalChartColors.current
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    // A large font needs a larger ring, or the level would not fit inside.
    val size = if (LocalDensity.current.fontScale > 1.3f) 220.dp else 132.dp
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(size).semantics(mergeDescendants = true) {}, contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(size)) {
                val width = this.size.minDimension * 0.15f
                val arc = Size(this.size.width - width, this.size.height - width)
                val corner = Offset(width / 2, width / 2)
                val style = Stroke(width)
                // The whole circle first: shares that do not add up to 100 leave their rest visible.
                drawArc(track, 0f, 360f, false, corner, arc, style = style)
                var from = -90f
                val total = maxOf(segments?.sumOf { it.percent } ?: 0, 100).toFloat()
                segments?.forEach {
                    val sweep = it.percent / total * 360f
                    drawArc(colors.of(it.kind), from + GAP_DEGREES / 2, (sweep - GAP_DEGREES).coerceAtLeast(1f), false, corner, arc,
                        style = style)
                    from += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(format.wholePercent(levelPercent), style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.ring_left), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
        if (segments != null) Column(Modifier.widthIn(min = 120.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            segments.forEach {
                Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(12.dp).background(colors.of(it.kind), RoundedCornerShape(3.dp)))
                    Text(stringResource(R.string.tab_with_share, stringResource(it.kind.label), format.wholePercent(it.percent)),
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

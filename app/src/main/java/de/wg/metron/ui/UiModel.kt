// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.analysis.AppReport
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.LevelPoint
import de.wg.metron.core.analysis.Report
import de.wg.metron.core.analysis.SystemReport
import de.wg.metron.data.AccessState

enum class ListTab { APPS, SYSTEM }

enum class LaneKind { SCREEN, CELL, CPU, GPS }

/** A piece of a lane: how much of the time between [fromMs] and [toMs] it was active (0 to 1). */
data class LaneSegment(val fromMs: Long, val toMs: Long, val share: Float)

data class Lane(val kind: LaneKind, val segments: List<LaneSegment>)

/** Level curve since the charge with the lanes below it; [stepsMs] are the snapshot times a selection snaps to. */
data class TimelineUi(
    val startMs: Long,
    val endMs: Long,
    val points: List<LevelPoint>,
    val lanes: List<Lane>,
    val stepsMs: List<Long>,
)

data class FindingUi(val kind: FindingKind, val key: String, val name: String, val value: Double, val sinceMs: Long)

data class AppRow(val report: AppReport, val name: String)

/** Everything the start screen shows; built by [MainViewModel], drawn by [StartScreen]. */
data class StartUiState(
    val loading: Boolean = true,
    val nowMs: Long = 0,
    val access: AccessState? = null,
    val level: Level = Level.BASIC,
    val levelPercent: Int? = null,
    val plugged: Boolean = false,
    val sinceMs: Long? = null,
    val drainPerHour: Double? = null,
    val drainScreenOffPerHour: Double? = null,
    val checkinFailure: String? = null,
    val findings: List<FindingUi> = emptyList(),
    val timeline: TimelineUi? = null,
    val selection: Pair<Long, Long>? = null,
    val tab: ListTab = ListTab.APPS,
    val apps: List<AppRow> = emptyList(),
    val system: List<SystemReport> = emptyList(),
    /** The report of the whole period since the charge, for the detail views and the export. */
    val report: Report? = null,
    val names: Map<String, String> = emptyMap(),
) {
    val hasData: Boolean get() = levelPercent != null
}

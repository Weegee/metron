// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.advice.Setting
import de.wg.metron.core.advice.SettingState
import de.wg.metron.data.ChangeProblem
import de.wg.metron.core.advice.Advice
import de.wg.metron.core.advice.FollowResult
import de.wg.metron.core.advice.Metric
import de.wg.metron.core.advice.Rule
import de.wg.metron.core.analysis.WakeGroup
import de.wg.metron.core.analysis.AppReport
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.PowerSource
import de.wg.metron.core.analysis.LevelPoint
import de.wg.metron.core.analysis.Report
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.core.analysis.SystemReport
import de.wg.metron.data.AccessState
import de.wg.metron.data.ServiceState
import java.time.LocalDate

enum class ListTab { APPS, SYSTEM }

/** Rows below this share of the battery use are not listed. */
const val LISTED_SHARE = 0.05

enum class LaneKind { SCREEN, CELL, CPU, GPS, WAKELOCK, NETWORK, ALARMS }

/** A piece of a lane: how much of the time between [fromMs] and [toMs] it was active (0 to 1). */
data class LaneSegment(val fromMs: Long, val toMs: Long, val share: Float)

data class Lane(val kind: LaneKind, val segments: List<LaneSegment>)

/** Level curve since the charge with the lanes below it; [stepsMs] are the times a selection snaps to. */
data class TimelineUi(
    val startMs: Long,
    val endMs: Long,
    val points: List<LevelPoint>,
    val lanes: List<Lane>,
    val stepsMs: List<Long>,
    /** Top of the value axis: 100 for the battery level, smaller for the share of one app. */
    val yMax: Int = 100,
    /** The curve is the share of one app, not the battery level. */
    val share: Boolean = false,
)

data class FindingUi(
    val kind: FindingKind,
    val key: String,
    val name: String,
    val value: Double,
    val sinceMs: Long,
    /** At least twice the threshold. */
    val strong: Boolean = false,
    /** Value by threshold: how bad it is. */
    val ratio: Double = 0.0,
) {
    /** The package behind the key, or null when the finding is not about one app. */
    val packageName: String? get() = key.takeUnless { it.startsWith("uid:") }
}

/** Something called fine: an app, or with [rule] a rule that is about no app. */
data class FineUi(val id: String, val rule: FindingKind?, val name: String = "", val packageName: String? = null)

/** [androidService]: part of Android with an app ID, listed under Android. */
data class AppRow(
    val report: AppReport,
    val name: String,
    val androidService: Boolean = false,
    /** The package whose icon fits the row. */
    val iconPackage: String? = report.packages.firstOrNull(),
)

/** The daily values: how long they are kept, and what they take. */
data class DaysUi(val keepDays: Int, val bytesPerDay: Long?, val firstDay: LocalDate?)

/** One recommendation as shown. [finding] is set for those of today. */
data class AdviceUi(
    val advice: Advice, val name: String, val packageName: String?, val strong: Boolean, val finding: FindingUi?,
)

/** What the pages of the apps need beyond what the Findings page shows. */
data class PerAppUi(
    /** By subject: the ids of what hides a recommendation for a while. */
    val hidden: Map<String, List<Long>> = emptyMap(),
    /** Days still to come until four weeks are known, all of them before the first daily value; null while unread. */
    val missingDays: Int? = null,
)

/** What the section with the recommendations on the page of one app is made of. */
data class AppAdviceUi(
    /** Each action once, from the shortest span that asks for it. */
    val rows: List<AdviceUi> = emptyList(),
    val followed: List<FollowedUi> = emptyList(),
    val changes: List<ChangedUi> = emptyList(),
    /** The id to report the app again; null unless it was called fine. */
    val fineId: String? = null,
    val hiddenFindings: List<FindingUi> = emptyList(),
    val hiddenIds: List<Long> = emptyList(),
    val missingDays: Int? = null,
    val canChange: Boolean = false,
)

/** Something the person did, and what the days since show. */
data class FollowedUi(
    val id: Long, val metric: Metric, val rule: Rule, val finding: FindingKind?, val subject: String, val name: String,
    val packageName: String?, val since: LocalDate, val result: FollowResult,
)

enum class ChangeStep { READING, ASK, WORKING, PROBLEM }

/** The question before a change, or before taking back the one with [changeId]. */
data class ChangeUi(
    val setting: Setting, val name: String, val packageName: String, val step: ChangeStep,
    val from: SettingState? = null, val to: SettingState = SettingState.RESTRICTED,
    val changeId: Long? = null, val problem: ChangeProblem? = null,
    /** Names of the other apps the change applies to, because they share an app ID. */
    val others: List<String> = emptyList(),
)

/** A change that holds. [certain] is false when nobody read that it was made. */
data class ChangedUi(
    val id: Long, val setting: Setting, val subject: String, val name: String, val packageName: String?,
    val atMs: Long, val before: SettingState, val certain: Boolean, val follow: FollowedUi?,
)

/** Everything the four pages show; built by [MainViewModel]. */
data class StartUiState(
    val loading: Boolean = true,
    val nowMs: Long = 0,
    /** Time of the newest snapshot, never the time the screen was drawn. */
    val updatedMs: Long? = null,
    val updating: Boolean = false,
    /** The person pulled for new values; what is read without being asked shows no wheel. */
    val pulling: Boolean = false,
    val access: AccessState? = null,
    val level: Level = Level.BASIC,
    val levelPercent: Int? = null,
    val plugged: Boolean = false,
    val sinceMs: Long? = null,
    val drainPerHour: Double? = null,
    val drainScreenOffPerHour: Double? = null,
    val checkinFailure: String? = null,
    /** The last reading could not be saved. */
    val saveFailed: Boolean = false,
    /** The open findings: neither hidden nor called fine. */
    val findings: List<FindingUi> = emptyList(),
    /** Findings that would be shown if they had not been hidden. */
    val hiddenFindings: List<FindingUi> = emptyList(),
    val fine: List<FineUi> = emptyList(),
    val timeline: TimelineUi? = null,
    val selection: Pair<Long, Long>? = null,
    val tab: ListTab = ListTab.APPS,
    /** The apps and system parts of the whole period since the charge. */
    val apps: List<AppRow> = emptyList(),
    val system: List<SystemReport> = emptyList(),
    /** The apps of the picked section, null without one. */
    val sectionApps: List<AppRow>? = null,
    /** The report of the whole period since the charge, for the detail views and the export. */
    val report: Report? = null,
    val days: DaysUi? = null,
    /** What helps, without what was hidden, called fine or is being measured. */
    val advice: List<AdviceUi> = emptyList(),
    val perApp: PerAppUi = PerAppUi(),
    val followed: List<FollowedUi> = emptyList(),
    /** The tips for the settings of the phone; null until the page that shows them has asked. */
    val tips: TipsUi? = null,
    /** Shizuku can change settings, so the recommendations offer it. */
    val canChange: Boolean = false,
    val changes: List<ChangedUi> = emptyList(),
    /** Days still to come until four weeks are known; null before the first daily value. */
    val adviceMissingDays: Int? = null,
    /** The report of the picked section, null without one. */
    val sectionReport: Report? = null,
    val names: Map<String, String> = emptyMap(),
    val health: HealthUi? = null,
    /** Foreground services that run or have ended, by package; an absent package is unknown. */
    val services: Map<String, ServiceState> = emptyMap(),
) {
    val hasData: Boolean get() = levelPercent != null
    /** The report behind [listApps] and [listSystem]: of the picked section, else of the whole period. */
    val listReport: Report? get() = sectionReport ?: report
    val listApps: List<AppRow> get() = sectionApps ?: apps
    val listSystem: List<SystemReport> get() = sectionReport?.system ?: system
}

/** Where the capacity the battery has now comes from. */
enum class CapacitySource { LEARNED, RUNS, CHARGE }

/** Battery facts below the timeline; all capacities are in mAh. */
data class HealthUi(
    val cycleCount: Int?,
    val temperatureDeciC: Int?,
    /** What the battery holds when full today. */
    val capacityMah: Int?,
    /** State of health in percent, at most 100; null when it cannot be told. */
    val healthPercent: Int? = null,
    /** The capacity when new: [enteredMah], else [suppliedMah]. */
    val designMah: Int? = null,
    /** The percent is what the battery reports, not Metron's estimate from the capacities. */
    val reportedByBattery: Boolean = false,
    val capacitySource: CapacitySource? = null,
    /** Number of charges and discharges behind a capacity from [CapacitySource.RUNS]. */
    val runs: Int = 0,
    val enteredMah: Int? = null,
    /** What counts without an entry: from the list Metron carries when [suppliedByList], else from the phone. */
    val suppliedMah: Int? = null,
    val suppliedByList: Boolean = false,
    /** No percent is shown: it would be about half after few cycles, as from a counter that sees one of two cells. */
    val halfCounted: Boolean = false,
)

data class AppDetailUi(
    val key: String,
    val name: String,
    val nowMs: Long,
    val level: de.wg.metron.core.analysis.Level,
    val app: de.wg.metron.core.analysis.AppReport?,
    val findings: List<FindingUi>,
    val timeline: TimelineUi?,
    val wakelockCount: Long?,
    val service: ServiceState? = null,
    /** For a service of Android and for Google Play services, the packages that share its ID; else empty. */
    val androidPackages: List<String> = emptyList(),
    val restricted: Boolean = false,
    /** It has to keep running: only its app info is offered. */
    val isProtected: Boolean = false,
    val powerSource: PowerSource? = null,
    val nameKind: NameKind = NameKind.INSTALLED,
    val iconPackage: String? = app?.packages?.firstOrNull() ?: key.takeUnless { it.startsWith("uid:") },
    val sharesPending: Boolean = false,
    val noCpu: Boolean = false,
    val cpuUnattributed: Boolean = false,
    val advice: AppAdviceUi = AppAdviceUi(),
)

/** Who used a piece of the phone: an app under its [key], or Android itself without one. */
data class PartUser(val key: String?, val name: String, val iconPackage: String?, val mah: Double?, val ms: Long? = null)

data class SystemDetailUi(
    val part: de.wg.metron.core.analysis.SystemPart,
    val level: de.wg.metron.core.analysis.Level,
    val parts: List<de.wg.metron.core.analysis.SystemReport>,
    val radioActiveMs: Long?,
    val unpluggedMs: Long?,
    val kernelWakelocks: List<WakeGroup>,
    val wakeupReasons: List<WakeGroup>,
    val powerSource: PowerSource? = null,
    val sharesPending: Boolean = false,
    val noCpu: Boolean = false,
    val cpuUnattributed: Boolean = false,
    /** What the battery gave out in the period, for the sum behind "Not attributed". */
    val drainedMah: Double? = null,
    val restScreenOffMah: Double? = null,
    /** With [part] OTHER, which one of the others. */
    val component: String? = null,
    /** For a piece of the phone: who used it, the most first. */
    val users: List<PartUser> = emptyList(),
) {
    val place: SystemPlace get() = SystemPlace(part, component)
}

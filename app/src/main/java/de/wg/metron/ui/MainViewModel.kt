// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import kotlin.math.roundToInt
import android.app.Application
import android.content.pm.PackageManager
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.wg.metron.MetronApp
import de.wg.metron.R
import de.wg.metron.core.analysis.Analysis
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.Range
import de.wg.metron.core.analysis.SnapshotData
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SYSTEM_PACKAGE
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.AccessState
import de.wg.metron.data.AndroidLiveReader
import de.wg.metron.data.LiveReader
import de.wg.metron.data.ServiceState
import de.wg.metron.store.SnapshotEntity
import de.wg.metron.store.SnapshotRepository
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Watches the snapshots and the access, and builds the start screen: report since the charge, timeline and the
 * list of the chosen section. Selection and tab live in the SavedStateHandle, so they survive rotation and the
 * end of the process.
 */
class MainViewModel(
    private val app: Application,
    private val saved: SavedStateHandle,
    private val repository: SnapshotRepository,
    private val detector: AccessDetector,
    private val live: LiveReader = LiveReader.None,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val access = MutableStateFlow<AccessState?>(null)
    /** Number of refreshes on the way, so that the screen can say that values are being read. */
    private val reading = MutableStateFlow(0)
    /** Which foreground services run or have ended, as of the last refresh. */
    private val services = MutableStateFlow<Map<String, ServiceState>>(emptyMap())
    private val cache = ConcurrentHashMap<Long, SnapshotData>()
    private val labels = ConcurrentHashMap<String, String>()

    /** Snapshots of the period since the charge and the newest row, kept for the detail views and the export. */
    @Volatile private var data: List<SnapshotData> = emptyList()
    @Volatile var latest: SnapshotEntity? = null
        private set

    private val built = combine(
        repository.dao.observeRange(clock() - SnapshotRepository.RETENTION_MS),
        access,
        saved.getStateFlow<LongArray?>(KEY_SELECTION, null),
        saved.getStateFlow(KEY_TAB, ListTab.APPS.name),
        saved.getStateFlow(KEY_ALL_FINDINGS, false),
    ) { rows, accessState, selection, tab, all ->
        build(rows, accessState, selection?.let { it[0] to it[1] }, ListTab.valueOf(tab)).copy(allFindings = all)
    }.flowOn(Dispatchers.Default)

    val state: StateFlow<StartUiState> = combine(built, reading, services) { s, running, now ->
        // A service that has ended is a fact in the detail, not something to act on at the top.
        val findings = s.findings.filterNot { it.kind == FindingKind.LONG_FOREGROUND_SERVICE && now[it.key] is ServiceState.Ended }
        s.copy(updating = running > 0, services = now, findings = findings)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StartUiState())

    fun select(range: Pair<Long, Long>?) {
        saved[KEY_SELECTION] = range?.let { longArrayOf(it.first, it.second) }
    }

    fun showAllFindings() {
        saved[KEY_ALL_FINDINGS] = true
    }

    fun showTab(tab: ListTab) {
        saved[KEY_TAB] = tab.name
    }

    /**
     * Reads the access again and takes a snapshot when the newest one is older than [minGapMs]; runs on every return
     * to the app, every 5 minutes while it is in front, and on pull to refresh ([minGapMs] 0). The start screen
     * shows the access level of the newest snapshot, so a snapshot is taken at once whenever the live level differs
     * from it: after a grant (also one made while the app was closed) and after a revoked grant, so that the screen
     * never claims values that are gone.
     */
    fun refresh(minGapMs: Long = SnapshotRepository.OPEN_GAP_MS) {
        reading.update { it + 1 }
        viewModelScope.launch {
            try {
                val now = withContext(Dispatchers.IO) { detector.current() }
                access.value = now
                withContext(Dispatchers.IO) {
                    val newest = repository.dao.latest()
                    val changed = newest != null && newest.accessLevel != now.level.name
                    repository.takeSnapshot(if (changed) 0L else minGapMs)
                    services.value = readServices()
                }
            } finally {
                reading.update { it - 1 }
            }
        }
    }

    /** Foreground services of the current period; without usage access there is nothing to say. */
    private suspend fun readServices(): Map<String, ServiceState> {
        val newest = repository.dao.latest() ?: return emptyMap()
        val from = windowStart(repository.dao.between(clock() - SnapshotRepository.RETENTION_MS, newest.timeMs), newest)
        return live.services(from, clock()).orEmpty()
    }

    private suspend fun build(
        rows: List<SnapshotEntity>,
        accessState: AccessState?,
        selection: Pair<Long, Long>?,
        tab: ListTab,
    ): StartUiState {
        val latest = rows.lastOrNull() ?: return StartUiState(loading = false, nowMs = clock(), access = accessState, tab = tab)
        val from = windowStart(rows, latest)
        val data = rows.filter { it.timeMs >= from }.map { load(it) }
        this.data = data
        this.latest = latest
        val report = Analysis.report(data, Range.SINCE_CHARGE, latest.timeMs)
        val timeline = TimelineBuilder.build(data, report.fromMs)
        val section = selection?.let { (a, b) ->
            Analysis.report(data.filter { it.timeMs in a..b }, Range.LAST_10_DAYS, b)
        }
        val shown = section ?: report
        val keys = shown.apps.map { it.key to it.packages } + report.apps.map { it.key to it.packages }
        val names = keys.associate { (key, packages) -> key to label(key, packages) } +
            report.findings.associate { it.subject to label(it.subject, emptyList()) }
        return StartUiState(
            loading = false,
            nowMs = clock(),
            updatedMs = latest.timeMs,
            access = accessState,
            level = report.level,
            levelPercent = latest.levelPercent,
            plugged = latest.plugged,
            sinceMs = report.fromMs,
            drainPerHour = report.drainPercentPerHour,
            drainScreenOffPerHour = report.drainScreenOffPercentPerHour,
            checkinFailure = latest.checkinFailure,
            findings = report.findings.map {
                FindingUi(it.kind, it.subject, names[it.subject] ?: it.subject, it.value, it.since, it.value >= 2 * it.threshold)
            },
            timeline = timeline,
            selection = selection,
            tab = tab,
            apps = shown.apps.map { app ->
                AppRow(app, names[app.key] ?: app.key, app.packages.isNotEmpty() && app.packages.all(live::isAndroidService))
            },
            system = shown.system,
            report = report,
            names = names,
            health = health(rows, latest),
        )
    }

    /**
     * Health from what the battery reports, else from the capacity Android learned (or, without one, the charge
     * counter at the current level) against the capacity the maker built in.
     */
    private fun health(rows: List<SnapshotEntity>, latest: SnapshotEntity): HealthUi {
        val capacity = latest.learnedCapacityMah
            ?: rows.lastOrNull { it.learnedCapacityMah != null }?.learnedCapacityMah
            ?: latest.chargeCounterUah?.takeIf { it > 0 && latest.levelPercent in 5..100 }?.let { (it / latest.levelPercent / 10).toInt() }
        val design = live.designCapacityMah()
        val reported = live.stateOfHealth()
        val estimated = if (capacity != null && design != null) (capacity * 100.0 / design).roundToInt() else null
        return HealthUi(
            cycleCount = latest.cycleCount,
            temperatureDeciC = latest.temperatureDeciC,
            capacityMah = capacity,
            healthPercent = (reported ?: estimated)?.coerceAtMost(100),
            designMah = design,
            reportedByBattery = reported != null,
        )
    }

    /** Detail of one app since the charge: its row, its findings and its own timeline. */
    fun appDetail(key: String): Flow<AppDetailUi> = state.map { s ->
        val app = s.report?.apps?.firstOrNull { it.key == key }
        val own = data.lastOrNull()?.uids.orEmpty().filter { (it.packages.singleOrNull() ?: "uid:${it.uid}") == key }
        AppDetailUi(
            key = key, name = s.names[key] ?: label(key, app?.packages.orEmpty()), nowMs = s.nowMs, level = s.level, app = app,
            findings = s.findings.filter { it.key == key },
            service = s.services[key],
            restricted = live.backgroundRestricted(key) == true,
            powerSource = s.report?.powerSource,
            timeline = s.sinceMs?.let { TimelineBuilder.forApp(data, it, key) },
            wakelockCount = if (s.level == Level.DEEP && own.isNotEmpty()) own.sumOf { it.wakelockCount } else null,
        )
    }.flowOn(Dispatchers.Default)

    /** All system parts since the charge with the largest kernel wakelocks and wakeup reasons. */
    fun systemDetail(part: SystemPart): Flow<SystemDetailUi> = state.map { s ->
        val device = data.lastOrNull()?.device
        SystemDetailUi(
            part = part, level = s.level, parts = s.report?.system.orEmpty(),
            radioActiveMs = device?.mobileRadioActiveMs, unpluggedMs = device?.unpluggedMs,
            kernelWakelocks = device?.kernelWakelockMs.orEmpty().entries.sortedByDescending { it.value }.take(10).map { it.key to it.value },
            wakeupReasons = device?.wakeupReasonCounts.orEmpty().entries.sortedByDescending { it.value }.take(10).map { it.key to it.value },
            powerSource = s.report?.powerSource,
        )
    }.flowOn(Dispatchers.Default)

    /** Start of the period since the charge: the checkin window with deep values, else the last unplugging. */
    private fun windowStart(rows: List<SnapshotEntity>, latest: SnapshotEntity): Long {
        latest.windowStartClockMs?.let { return it }
        val i = rows.indices.lastOrNull { it > 0 && rows[it - 1].plugged && !rows[it].plugged }
        return if (i != null) rows[i - 1].timeMs else rows.first().timeMs
    }

    private suspend fun load(row: SnapshotEntity): SnapshotData = cache.getOrPut(row.id) {
        val dao = repository.dao
        SnapshotMapping.toData(row, dao.uidTotals(row.id), dao.appUsage(row.id), dao.systemTotals(row.id))
    }

    /** Name a person knows: the app label, "Android system" for the system part, else the package name. */
    private fun label(key: String, packages: List<String>): String = labels.getOrPut(key) {
        when {
            key == SYSTEM_PACKAGE -> app.getString(R.string.export_part_android_system)
            key == "system" -> app.getString(R.string.export_system_subject)
            else -> {
                val pkg = if (key.startsWith("uid:")) packages.firstOrNull() else key
                when {
                    pkg != null -> appLabel(pkg) ?: pkg
                    // Android keeps the estimate of apps removed since the charge, without their name.
                    else -> app.getString(R.string.app_unknown, key.removePrefix("uid:"))
                }
            }
        }
    }

    private fun appLabel(pkg: String): String? = try {
        val pm = app.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    companion object {
        private const val KEY_SELECTION = "selection"
        private const val KEY_TAB = "tab"
        private const val KEY_ALL_FINDINGS = "allFindings"

        val Factory = viewModelFactory {
            initializer {
                val app = this[androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MetronApp
                MainViewModel(app, createSavedStateHandle(), app.repository, AccessDetector(app), live = AndroidLiveReader(app))
            }
        }
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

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
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.Range
import de.wg.metron.core.analysis.SnapshotData
import de.wg.metron.core.analysis.SYSTEM_PACKAGE
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.AccessState
import de.wg.metron.store.SnapshotEntity
import de.wg.metron.store.SnapshotRepository
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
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
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val access = MutableStateFlow<AccessState?>(null)
    private val cache = ConcurrentHashMap<Long, SnapshotData>()
    private val labels = ConcurrentHashMap<String, String>()

    val state: StateFlow<StartUiState> = combine(
        repository.dao.observeRange(clock() - SnapshotRepository.RETENTION_MS),
        access,
        saved.getStateFlow<LongArray?>(KEY_SELECTION, null),
        saved.getStateFlow(KEY_TAB, ListTab.APPS.name),
    ) { rows, accessState, selection, tab ->
        build(rows, accessState, selection?.let { it[0] to it[1] }, ListTab.valueOf(tab))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StartUiState())

    fun select(range: Pair<Long, Long>?) {
        saved[KEY_SELECTION] = range?.let { longArrayOf(it.first, it.second) }
    }

    fun showTab(tab: ListTab) {
        saved[KEY_TAB] = tab.name
    }

    /** Reads the access again (on every return to the app); a higher level takes a fresh snapshot at once. */
    fun refreshAccess() {
        viewModelScope.launch {
            val before = access.value?.level
            val now = withContext(Dispatchers.IO) { detector.current() }
            access.value = now
            if (before != null && now.level > before) withContext(Dispatchers.IO) { repository.takeSnapshot(force = true) }
        }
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
            access = accessState,
            level = report.level,
            levelPercent = latest.levelPercent,
            plugged = latest.plugged,
            sinceMs = report.fromMs,
            drainPerHour = report.drainPercentPerHour,
            drainScreenOffPerHour = report.drainScreenOffPercentPerHour,
            checkinFailure = latest.checkinFailure,
            findings = report.findings.map {
                FindingUi(it.kind, it.subject, names[it.subject] ?: it.subject, it.value, it.since)
            },
            timeline = timeline,
            selection = selection,
            tab = tab,
            apps = shown.apps.map { AppRow(it, names[it.key] ?: it.key) },
            system = shown.system,
            report = report,
            names = names,
        )
    }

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
                pkg?.let { appLabel(it) } ?: pkg ?: key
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

        val Factory = viewModelFactory {
            initializer {
                val app = this[androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MetronApp
                MainViewModel(app, createSavedStateHandle(), app.repository, AccessDetector(app))
            }
        }
    }
}

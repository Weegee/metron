// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.Debug
import kotlin.math.roundToInt
import android.app.Application
import android.content.pm.PackageManager
import android.os.Process
import android.database.sqlite.SQLiteException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.wg.metron.MetronApp
import de.wg.metron.change.ChangeResult
import de.wg.metron.change.SettingChanges
import de.wg.metron.core.advice.Setting
import de.wg.metron.core.advice.SettingState
import de.wg.metron.core.advice.setting
import de.wg.metron.data.ChangeProblem
import de.wg.metron.data.SettingControl
import de.wg.metron.data.SettingReading
import de.wg.metron.data.shell.ShizukuBridge
import de.wg.metron.store.SettingChangeEntity
import de.wg.metron.R
import de.wg.metron.core.analysis.Analysis
import de.wg.metron.core.analysis.Capacity
import de.wg.metron.core.analysis.Finding
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.Range
import de.wg.metron.core.analysis.Report
import de.wg.metron.core.analysis.SnapshotData
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.core.analysis.systemRows
import de.wg.metron.core.analysis.SYSTEM_PACKAGE
import de.wg.metron.core.analysis.WakeGroup
import de.wg.metron.core.analysis.WakeNames
import de.wg.metron.core.analysis.chargedUnseen
import de.wg.metron.core.analysis.periodStart
import de.wg.metron.core.analysis.startsNewStatistics
import de.wg.metron.data.PackageMemory
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.AccessState
import de.wg.metron.data.AndroidLiveReader
import de.wg.metron.data.LiveReader
import de.wg.metron.data.ServiceState
import de.wg.metron.store.SnapshotEntity
import de.wg.metron.store.SnapshotOutcome
import de.wg.metron.store.SnapshotRepository
import de.wg.metron.store.upToLastDeep
import de.wg.metron.store.withoutWrongTimes
import de.wg.metron.core.advice.Advice
import de.wg.metron.core.advice.AdviceLimits
import de.wg.metron.core.advice.AdviceRules
import de.wg.metron.core.advice.FollowResult
import de.wg.metron.core.advice.FollowUp
import de.wg.metron.core.advice.Metric
import de.wg.metron.core.advice.action
import de.wg.metron.core.advice.kind
import de.wg.metron.core.advice.kindOf
import de.wg.metron.core.advice.Rule
import de.wg.metron.core.advice.Span
import de.wg.metron.store.AdviceSource
import de.wg.metron.store.TipMemory
import de.wg.metron.store.TipSource
import de.wg.metron.data.PhoneStateReader
import de.wg.metron.data.signalLevelOf
import de.wg.metron.core.tips.NowHint
import de.wg.metron.core.tips.NowHints
import de.wg.metron.core.tips.PhoneState
import de.wg.metron.core.tips.TipKind
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import de.wg.metron.store.chargeCapacityMah
import de.wg.metron.store.learnedCapacityMah
import de.wg.metron.store.newestRuns
import de.wg.metron.store.ReactionEntity
import kotlinx.coroutines.flow.distinctUntilChanged
import java.io.IOException
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import java.time.LocalDate
import java.time.Instant
import de.wg.metron.store.bytesPerDay
import de.wg.metron.store.DayRetention
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The ten longest, without those under a minute: their rows would read "0 min". */
internal fun largestKernelWakelocks(all: Map<String, Long>): List<WakeGroup> =
    WakeNames.wakelocks(all.filterValues { it >= 60_000 }).take(10)

/**
 * Watches the snapshots and the access, and builds what the pages show: report since the charge, findings, timeline
 * and the list of the chosen section. Selection and tab live in the SavedStateHandle, so they survive rotation and the
 * end of the process.
 */
class MainViewModel(
    private val app: Application,
    private val saved: SavedStateHandle,
    private val repository: SnapshotRepository,
    private val detector: AccessDetector,
    private val live: LiveReader = LiveReader.None,
    private val whenNew: CapacityWhenNew = CapacityWhenNew(app),
    private val packages: PackageMemory = PackageMemory(app),
    private val marks: FindingMarks = FindingMarks(app),
    private val retention: DayRetention = DayRetention(app),
    private val changes: SettingChanges? = null,
    private val phone: () -> PhoneState = PhoneStateReader(app)::read,
    private val signalLevel: () -> Int? = { signalLevelOf(app) },
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val tipMemory = TipMemory(app)
    private val tipSource = TipSource(repository.database, tipMemory, phone, clock)
    private val tips = MutableStateFlow<TipsUi?>(null)
    /** One reading of the tips after another, so that the last one asked for is the one shown. */
    private val tipReading = Mutex()
    private val access = MutableStateFlow<AccessState?>(null)
    /** Refreshes on the way, so that the screen can say that values are being read; [byHand] those the person asked for. */
    private data class Underway(val all: Int = 0, val byHand: Int = 0) {
        fun plus(n: Int, asked: Boolean) = Underway(all + n, if (asked) byHand + n else byHand)
    }

    private val reading = MutableStateFlow(Underway())
    /** Set when a reading could not be saved, until one is saved again. */
    private val saveFailed = MutableStateFlow(false)
    /** Which foreground services run or have ended, as of the last refresh. */
    private val services = MutableStateFlow<Map<String, ServiceState>>(emptyMap())
    private val cache = ConcurrentHashMap<Long, SnapshotData>()
    /** Rebuilt with every state, so that a removed app is named as such at once. */
    @Volatile private var appNames = AppNames(app, emptyList(), packages)

    /** Snapshots of the period since the charge and the newest row, kept for the detail views and the export. */
    @Volatile private var data: List<SnapshotData> = emptyList()
    @Volatile var latest: SnapshotEntity? = null
        private set

    private val source = AdviceSource(repository.days)

    /** What rests on the daily values; [ratesAfter] belongs to the reactions that are followed, by their id. */
    private data class Known(
        val longer: AdviceSource.Longer?, val reactions: List<ReactionEntity>, val ratesAfter: Map<Long, List<Double>>,
        val changes: List<SettingChangeEntity>,
    )

    private fun today(): LocalDate = Instant.ofEpochMilli(clock()).atZone(ZoneId.systemDefault()).toLocalDate()

    // The rules over weeks are worked out once a day, not with every snapshot or return to the app.
    @Volatile private var lastLonger: Pair<Pair<Long?, Int>, AdviceSource.Longer?>? = null
    /** Raised when days were dropped by hand: what rests on them is then worked out again. */
    private val dropped = MutableStateFlow(0)
    private val longer = combine(repository.days.observeLastDay().distinctUntilChanged(), dropped, ::Pair).map { key ->
        (lastLonger?.takeIf { it.first == key } ?: (key to source.longer(today())).also { lastLonger = it }).second
    }

    private val known: Flow<Known?> =
        combine(longer, repository.days.observeReactions(), repository.changes.observeOpen()) { rules, reactions, open ->
            val rates = reactions.filter { it.kind == FOLLOWED }.associate { it.id to source.after(it, today()) }
            Known(rules, reactions, rates, open)
        }.flowOn(Dispatchers.Default)

    /** What was known when the screen was last looked at, so that a return does not start without recommendations. */
    @Volatile private var lastKnown: Known? = null

    /** What the pages show without a picked section, and what a section is worked out from. */
    private class Whole(
        val ui: StartUiState, val data: List<SnapshotData> = emptyList(), val capacityMah: Int? = null,
        val rowsOf: (Report) -> List<AppRow> = { emptyList() },
    )

    private val whole = combine(
        repository.dao.observeRange(clock() - SnapshotRepository.RETENTION_MS),
        combine(access, whenNew.entered, marks.marks) { a, _, _ -> a },
        known.onEach { lastKnown = it }.onStart { emit(lastKnown) },
    ) { rows, accessState, daily -> suspend { build(rows, accessState, daily) } }
        .conflate().map { it() }

    // Picking a section works out the section alone, not the whole period again.
    private val built = combine(whole, saved.getStateFlow<LongArray?>(KEY_SELECTION, null)) { all, selection ->
        suspend { withSection(all, selection?.let { it[0] to it[1] }) }
    }.conflate() // What was picked meanwhile is skipped, only the newest is worked out.
        .map { it() }.flowOn(Dispatchers.Default)

    private val days: Flow<DaysUi?> =
        combine(repository.days.observeLastDay(), retention.days) { _, keep ->
            val size = repository.days.size()
            DaysUi(keep, bytesPerDay(size), size.firstDay?.let(LocalDate::ofEpochDay))
        }.flowOn(Dispatchers.IO)

    val state: StateFlow<StartUiState> = combine(
        built, reading, services, saveFailed, saved.getStateFlow(KEY_TAB, ListTab.APPS.name),
    ) { s, running, now, unsaved, tab ->
        // A service that has ended is a fact in the detail, not something to act on at the top.
        fun List<FindingUi>.toActOn() =
            filterNot { it.kind == FindingKind.LONG_FOREGROUND_SERVICE && now[it.key] is ServiceState.Ended }
        fun List<AdviceUi>.toAct() = filterNot { a -> a.finding?.let { listOf(it).toActOn().isEmpty() } == true }
        s.copy(updating = running.all > 0, pulling = running.byHand > 0, tab = ListTab.valueOf(tab), saveFailed = unsaved,
            services = now, findings = s.findings.toActOn(),
            hiddenFindings = s.hiddenFindings.toActOn(),
            advice = s.advice.toAct())
    }.combine(days.onStart { emit(null) }) { s, kept -> s.copy(days = kept) }
        .combine(tips) { s, t -> s.copy(tips = t) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StartUiState())

    /** The state for the detail screens: that values are being read changes nothing there. */
    private val settled: Flow<StartUiState> =
        state.filterNot { it.loading }.map { it.copy(updating = false, pulling = false) }.distinctUntilChanged()

    fun select(range: Pair<Long, Long>?) {
        saved[KEY_SELECTION] = range?.let { longArrayOf(it.first, it.second) }
    }

    /** Keeps the capacity when new the person entered; null goes back to the value the phone names. */
    fun enterCapacityWhenNew(mah: Int?) = whenNew.set(mah)

    /** Keeps daily values for [days] from now on; older ones go at once. */
    fun keepDaysFor(days: Int) {
        retention.set(days)
        val oldest = Instant.ofEpochMilli(clock()).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay() - days
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (repository.dropDaysBefore(oldest) > 0) dropped.update { it + 1 }
            } catch (e: SQLiteException) {
                // The background run drops them on its next day.
                Debug.log.warn("ui", "days.drop_failed", error = e)
            }
        }
    }

    /** Works out the tips for the settings as they are now; the background run does not do this. */
    fun loadTips() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { readTips() }
            } catch (e: SQLiteException) {
                Debug.log.error("ui", "save.failed", error = e)
                saveFailed.value = true
            }
        }
    }

    private suspend fun readTips() = tipReading.withLock {
        // So that what was changed a moment ago is followed at once, without waiting for the next reading.
        repository.noteTipsNow()
        val now = phone()
        val day = today()
        tips.value = TipsUi(now, tipSource.tips(day, now), tipSource.followed(day), tipMemory.hidden())
    }

    /** "Fine as it is" for a tip, for good; [hidden] false takes it back. */
    fun hideTip(kind: TipKind, hidden: Boolean) {
        tipMemory.setHidden(kind, hidden)
        loadTips()
    }

    /** Hides this finding until the next charge. */
    fun hide(finding: FindingUi) {
        latest?.let { marks.hide(finding.kind, finding.key, it.id, finding.ratio) }
    }

    fun unhide(finding: FindingUi) = marks.unhide(finding.kind, finding.key)

    /** No finding about this app from now on, or about this rule where there is no app. */
    fun markFine(finding: FindingUi) = marks.markFine(finding.kind, finding.key)

    fun unmarkFine(id: String) = marks.unmarkFine(id)

    /** The person did what was recommended: it goes, and the days from tomorrow show what changed. */
    fun follow(a: AdviceUi, onKept: (Long) -> Unit = {}) = react(FOLLOWED, a, onKept)

    /** Today's recommendation is hidden with its finding; a longer one for a while, under an id to take it back. */
    fun hideAdvice(a: AdviceUi, onKept: (Long) -> Unit = {}) {
        if (a.advice.span == Span.TODAY) a.finding?.let(::hide) else react(HIDDEN, a, onKept)
    }

    fun fineAdvice(a: AdviceUi) = marks.markFine(fineKind(a.advice), a.advice.subject)

    /** The id under which [fineAdvice] keeps it, to take it back. */
    fun fineIdOf(a: AdviceUi): String = FindingMarks.fineId(fineKind(a.advice), a.advice.subject)

    fun endReaction(id: Long) = write { repository.endReaction(id) }

    /** Takes [endReaction] back. */
    fun resumeReaction(id: Long) = write { repository.resumeReaction(id) }

    private fun reactionOf(kind: String, a: AdviceUi): ReactionEntity {
        val advice = a.advice
        return ReactionEntity(
            kind = kind, span = advice.span.name, rule = advice.rule.name, finding = advice.finding?.name,
            metric = advice.metric.name, subject = advice.subject, atMs = clock(), epochDay = today().toEpochDay(),
            measured = advice.rate, normal = advice.normalRate,
        )
    }

    private fun react(kind: String, a: AdviceUi, onKept: (Long) -> Unit) {
        val reaction = reactionOf(kind, a)
        write {
            val id = repository.react(reaction)
            withContext(Dispatchers.Main) { onKept(id) }
        }
    }

    private fun write(change: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { change() }
            } catch (e: SQLiteException) {
                Debug.log.error("ui", "save.failed", error = e)
                saveFailed.value = true
            }
        }
    }

    private val asked = MutableStateFlow<ChangeUi?>(null)

    /** The question before a change; null while none is open. */
    val change: StateFlow<ChangeUi?> = asked.asStateFlow()
    private var reactionAsked: ReactionEntity? = null

    /** Reads how the setting is now and then asks. When there is nothing to do, [onDone] is told at once. */
    fun askChange(a: AdviceUi, setting: Setting, onDone: (ChangeUi, ChangeResult) -> Unit) {
        val pkg = a.advice.subject.takeIf { it != SYSTEM_SUBJECT && !it.startsWith("uid:") } ?: return
        val question = ChangeUi(setting, a.name, pkg, ChangeStep.READING)
        reactionAsked = reactionOf(FOLLOWED, a)
        readForQuestion(question, onDone)
    }

    fun askTakeBack(c: ChangedUi, onDone: (ChangeUi, ChangeResult) -> Unit) {
        val question = ChangeUi(c.setting, c.name, c.subject, ChangeStep.READING, to = c.before, changeId = c.id)
        readForQuestion(question, onDone)
    }

    /** Ends the changes the person lifted in Android's own settings since they last looked. */
    fun checkChanges() {
        val control = changes ?: return
        if (asked.value != null) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val now = detector.current()
                control.endLifted(live, withShizuku = now.shizukuRunning && now.shizukuPermitted)
            } catch (e: SQLiteException) {
                Debug.log.error("ui", "save.failed", error = e)
                saveFailed.value = true
            }
        }
    }

    private fun readForQuestion(question: ChangeUi, onDone: (ChangeUi, ChangeResult) -> Unit) {
        val control = changes ?: return
        if (asked.value != null) return
        asked.value = question
        viewModelScope.launch {
            val (reading, others) = withContext(Dispatchers.IO) {
                val sharing =
                    if (question.setting == Setting.BACKGROUND_DATA) control.sharing(question.packageName) else emptyList()
                control.read(question.setting, question.packageName) to sharing.map { appNames.of(it, listOf(it)).name }
            }
            // Dismissed meanwhile.
            if (asked.value !== question) return@launch
            val problem = (reading as? SettingReading.Unknown)?.problem
            val state = (reading as? SettingReading.Known)?.state
            val atTarget = reading == SettingReading.Known(question.to, settled = true)
            val id = question.changeId
            if (problem == ChangeProblem.NOT_INSTALLED || atTarget) {
                // Taking back closes the row without running anything.
                val result = question.changeId?.let { takeBackNow(it) }
                    ?: state?.let { ChangeResult.Already(it) } ?: ChangeResult.Gone
                finish(question, result, onDone)
            } else if (id != null && state == question.to) {
                // Set back already, only Android does not act on it yet: there is nothing to ask.
                val working = question.copy(step = ChangeStep.WORKING)
                asked.value = working
                finish(working, takeBackNow(id), onDone)
            } else {
                asked.value = when {
                    // Taking back sets what was before, whatever applies now.
                    problem == ChangeProblem.UNCLEAR && id != null -> question.copy(step = ChangeStep.ASK, others = others)
                    problem != null -> question.copy(step = ChangeStep.PROBLEM, problem = problem)
                    // Set, but Android does not act on it: nothing Metron could ask for.
                    state == question.to && question.changeId == null ->
                        question.copy(step = ChangeStep.PROBLEM, problem = ChangeProblem.UNCLEAR)
                    else -> question.copy(step = ChangeStep.ASK, from = state, others = others)
                }
            }
        }
    }

    private suspend fun takeBackNow(id: Long): ChangeResult = try {
        withContext(Dispatchers.IO) { checkNotNull(changes).takeBack(id) }
    } catch (e: SQLiteException) {
        Debug.log.error("ui", "save.failed", error = e)
        saveFailed.value = true
        ChangeResult.Failed(ChangeProblem.NOT_SAVED)
    }

    /** Only while the question stands: a second tap starts nothing. */
    fun confirmChange(onDone: (ChangeUi, ChangeResult) -> Unit) {
        val control = changes ?: return
        val question = asked.value?.takeIf { it.step == ChangeStep.ASK } ?: return
        val reaction = reactionAsked
        val working = question.copy(step = ChangeStep.WORKING)
        asked.value = working
        viewModelScope.launch {
            val id = question.changeId
            val result = when {
                id != null -> takeBackNow(id)
                reaction != null -> withContext(Dispatchers.IO) { control.restrict(question.setting, question.packageName, reaction) }
                else -> ChangeResult.Failed(ChangeProblem.UNCLEAR)
            }
            finish(working, result, onDone)
        }
    }

    /** What failed stays on the screen until it is dismissed. */
    private fun finish(question: ChangeUi, result: ChangeResult, onDone: (ChangeUi, ChangeResult) -> Unit) {
        asked.value = (result as? ChangeResult.Failed)?.let { question.copy(step = ChangeStep.PROBLEM, problem = it.problem) }
        onDone(question, result)
    }

    fun dismissChange() {
        if (asked.value?.step == ChangeStep.WORKING) return
        asked.value = null
        // The person may have been to Android's settings while the question stood, and nothing was looked at then.
        checkChanges()
    }

    /** The person set it back in Android's settings; the change asked about no longer counts. */
    fun tookBackByHand(onDone: (ChangeUi, ChangeResult) -> Unit) {
        val control = changes ?: return
        val question = asked.value?.takeIf { it.step != ChangeStep.WORKING } ?: return
        val id = question.changeId ?: return
        asked.value = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { control.tookBackByHand(id) }
                onDone(question, ChangeResult.Already(question.to))
            } catch (e: SQLiteException) {
                Debug.log.error("ui", "save.failed", error = e)
                saveFailed.value = true
            }
        }
    }

    fun showTab(tab: ListTab) {
        saved[KEY_TAB] = tab.name
    }

    /**
     * Reads the access again and takes a snapshot when the newest one is older than [minGapMs]; runs on every return
     * to the app, every 5 minutes while it is in front, and on pull to refresh ([minGapMs] 0). The start screen
     * shows the access level of the newest snapshot, so a snapshot is taken at once whenever the live level differs
     * from it: after a grant (also one made while the app was closed) and after a revoked grant, so that the screen
     * never claims values that are gone. [byHand]: the person pulled, and the wheel turns until the values are there.
     */
    fun refresh(minGapMs: Long = SnapshotRepository.OPEN_GAP_MS, byHand: Boolean = false) {
        reading.update { it.plus(1, byHand) }
        viewModelScope.launch {
            try {
                val now = withContext(Dispatchers.IO) { detector.current() }
                access.value = now
                withContext(Dispatchers.IO) {
                    val newest = repository.dao.latest()
                    // Right after an update from 0.1.1 the newest snapshot has deep access but no usable charge values.
                    val outdated = newest?.accessLevel == Level.DEEP.name && newest.powerSource == null && newest.checkinFailure == null
                    val changed = outdated || newest != null && newest.accessLevel != now.level.name
                    val outcome = repository.takeSnapshot(if (changed) 0L else minGapMs)
                    services.value = readServices()
                    // A skipped reading wrote nothing, so it says nothing about saving.
                    if (outcome != SnapshotOutcome.Skipped) saveFailed.value = false
                    // A pull on a page that shows the tips reads them anew as well.
                    if (byHand && tips.value != null) readTips()
                }
            } catch (e: SQLiteException) {
                // Most likely full storage: the screen says so instead of the app ending.
                Debug.log.error("ui", "save.failed", error = e)
                saveFailed.value = true
            } catch (e: IOException) {
                Debug.log.error("ui", "save.failed", error = e)
                saveFailed.value = true
            } finally {
                reading.update { it.plus(-1, byHand) }
            }
        }
    }

    /** Foreground services of the current period; without usage access there is nothing to say. */
    private suspend fun readServices(): Map<String, ServiceState> {
        val newest = repository.dao.latest() ?: return emptyMap()
        val rows = repository.dao.between(newest.timeMs - SnapshotRepository.RETENTION_MS, newest.timeMs).withoutWrongTimes().upToLastDeep()
        val from = period(rows, rows.last()).fromMs
        return live.services(from, clock()).orEmpty()
    }

    private suspend fun build(
        stored: List<SnapshotEntity>,
        accessState: AccessState?,
        daily: Known?,
    ): Whole {
        val read = stored.withoutWrongTimes()
        // While the newest deep values are missing, the screen stays at the last good ones, with their time.
        val rows = read.upToLastDeep()
        val latest = rows.lastOrNull() ?: return Whole(StartUiState(loading = false, nowMs = clock(), access = accessState))
        val period = period(rows, latest)
        val from = period.fromMs
        val inPeriod = rows.filter { it.timeMs >= from }
        inPeriod.chunked(AT_ONCE).forEach { preload(it) }
        val data = inPeriod.map { load(it) }
        // Older rows are not asked for again; those just before the period are, to find its start.
        val kept = rows.takeLast(inPeriod.size + AT_ONCE).mapTo(HashSet()) { it.id }
        cache.keys.retainAll(kept)
        this.data = data
        this.latest = latest
        val health = health(rows, latest)
        val whole = Analysis.report(data, Range.SINCE_CHARGE, latest.timeMs, health.capacityMah)
        // Names and kinds of apps are asked for again only after a package changed.
        packages.refresh()
        // A VPN has to keep running: that it does is no finding.
        val packagesOf = whole.apps.associate { it.key to it.packages }
        val report = whole.copy(findings = whole.findings.filterNot { f ->
            f.kind == FindingKind.LONG_FOREGROUND_SERVICE && (packagesOf[f.subject] ?: listOf(f.subject)).any(::isVpnApp)
        })
        val timeline = TimelineBuilder.build(data, report.fromMs)
        val current = marks.marks.value
        // A charge nobody saw ends what was hidden too; the period itself stays as it is.
        val unseen = (data.lastIndex downTo 1).firstOrNull { chargedUnseen(data[it - 1], data[it]) }
        val sinceCharge = maxOf(period.firstRowId, unplugged(rows)?.let { rows[it].id } ?: 0L, unseen?.let { inPeriod[it].id } ?: 0L)
        val (hidden, open) = report.findings.filterNot { current.isFine(it.kind, it.subject) }
            .partition { current.hides(it.kind, it.subject, sinceCharge, it.value / it.threshold) }
        val resolver = AppNames(app, repository.dao.knownApps(), packages)
        appNames = resolver
        val keys = report.apps.map { it.key to it.packages } +
            report.findings.map { it.subject to emptyList() } +
            current.fine.mapNotNull(FindingMarks::appOf).map { it to emptyList() } +
            daily?.longer?.advice.orEmpty().map { it.subject to emptyList() } +
            daily?.reactions.orEmpty().map { it.subject to emptyList() } +
            daily?.changes.orEmpty().map { it.packageName to emptyList() }
        // A finding names its subject without packages: the list entry of the same key wins.
        val resolved = keys.sortedBy { it.second.size }.toMap().mapValues { (key, packages) -> resolver.of(key, packages) }
        val names = resolved.mapValues { it.value.name }
        // An app that is gone cannot be stopped or restricted any more.
        fun gone(subject: String) = resolved[subject]?.kind == NameKind.REMOVED
        val stillThere = open.filterNot { gone(it.subject) }
        fun rows(shown: Report) = shown.apps.map { app ->
            val name = resolved[app.key] ?: resolver.of(app.key, app.packages)
            AppRow(app, name.name, app.packages.isNotEmpty() && app.packages.all(::isAndroidService), name.packageName)
        }
        val fine = current.fine.map { id ->
            val key = FindingMarks.appOf(id)
            FineUi(id, FindingMarks.ruleOf(id), key?.let { names[it] ?: it }.orEmpty(), key?.let { resolved[it]?.packageName })
        }.sortedBy { it.name.lowercase() }
        fun shown(f: Finding) = FindingUi(
            f.kind, f.subject, names[f.subject] ?: f.subject, f.value, f.since, stronglyMarked(f), f.value / f.threshold,
        )
        val results = followResults(daily)
        val measuring = results.filter { it.second is FollowResult.Measuring }.map { it.first }
        val followedFindings = measuring.filter { it.rule == Rule.FINDING.name }.mapTo(HashSet()) { it.finding to it.subject }
        val shownFindings = stillThere.filterNot { (it.kind.name to it.subject) in followedFindings }.map(::shown)
        val today = todayAdvice(stillThere, report, latest, daily)
        val inUse = live.inUse()
        val reactions = daily?.reactions.orEmpty()
        val asked = (today + daily?.longer?.advice.orEmpty().filterNot { fine(current, it) })
            .filterNot { gone(it.subject) }
            .filterNot { a -> measuring.any { answers(it, a) } }
        val wanted = asked
            .filterNot { hiddenByReaction(reactions, it) }
            // Who hid today's finding is not asked for the same by the rule of a longer span.
            .filterNot { a -> hidden.any { it.subject == a.subject && it.kind.action == a.kind } }
            // What Metron has set already is not asked for again, also after the measuring.
            .filterNot { a ->
                daily?.changes.orEmpty().any {
                    it.packageName == a.subject && it.setting == a.setting?.name && it.stateAfter == it.stateWanted
                }
            }
            // Nor what the person has set in Android's settings.
            .filterNot { it.setting == Setting.BACKGROUND_USE && live.backgroundRestricted(it.subject) == true }
            // Apps that have to keep running get no recommendation.
            .filterNot { isProtected(it.subject, packagesOf[it.subject], inUse) }
            .filter(stillApplies())
        fun adviceUi(a: Advice): AdviceUi {
            val finding = shownFindings.firstOrNull { a.span == Span.TODAY && it.kind == a.finding && it.key == a.subject }
            return AdviceUi(a, names[a.subject] ?: a.subject, resolved[a.subject]?.packageName, finding?.strong == true, finding)
        }
        val perApp = PerAppUi(
            hidden = reactions.filter { r -> asked.any { hiddenByReaction(listOf(r), it) } }.groupBy({ it.subject }, { it.id }),
            missingDays = daily?.let { it.longer?.missingDays ?: AdviceLimits.LONG_DAYS },
        )
        val followed = results.map { (r, result) ->
            FollowedUi(
                r.id, Metric.valueOf(r.metric), Rule.valueOf(r.rule), FindingKind.entries.firstOrNull { it.name == r.finding },
                r.subject, names[r.subject] ?: r.subject, resolved[r.subject]?.packageName,
                LocalDate.ofEpochDay(r.epochDay), result,
            )
        }
        val changed = daily?.changes.orEmpty().mapNotNull { c ->
            val setting = Setting.entries.firstOrNull { it.name == c.setting } ?: return@mapNotNull null
            val before = SettingState.entries.firstOrNull { it.name == c.stateBefore } ?: return@mapNotNull null
            ChangedUi(
                c.id, setting, c.packageName, names[c.packageName] ?: c.packageName, resolved[c.packageName]?.packageName,
                c.atMs, before, c.stateAfter == c.stateWanted, followed.firstOrNull { it.id == c.reactionId },
            )
        }
        val ofChanges = daily?.changes.orEmpty().mapNotNullTo(HashSet()) { it.reactionId }
        val ui = StartUiState(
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
            checkinFailure = read.last().checkinFailure,
            findings = shownFindings,
            hiddenFindings = hidden.filterNot { gone(it.subject) }.map(::shown),
            fine = fine,
            timeline = timeline,
            apps = rows(report),
            system = report.system,
            report = report,
            names = names,
            health = health,
            advice = AdviceRules.distinct(wanted).map(::adviceUi),
            perApp = perApp,
            followed = followed.filterNot { it.id in ofChanges },
            canChange = changes != null && accessState?.let { it.shizukuRunning && it.shizukuPermitted } == true &&
                Process.myUid() / PER_USER == 0,
            changes = changed,
            adviceMissingDays = daily?.longer?.missingDays,
        )
        return Whole(ui, data, health.capacityMah, ::rows)
    }

    /** A section picked before the last charge lies outside of the timeline now and is let go. */
    private fun withSection(all: Whole, selection: Pair<Long, Long>?): StartUiState {
        val since = all.ui.sinceMs ?: return all.ui
        val picked = selection?.takeIf { it.first >= since } ?: return all.ui
        val (a, b) = picked
        val section = Analysis.report(all.data.filter { it.timeMs in a..b }, Range.LAST_10_DAYS, b, all.capacityMah)
        val rows = all.rowsOf(section)
        return all.ui.copy(
            selection = picked, sectionApps = rows, sectionReport = section, names = rows.associate { it.report.key to it.name } + all.ui.names,
        )
    }

    /**
     * The reactions that are being followed with what the days since show; rows of unknown names are left out, and so are
     * those about reception, which older versions took down: calls over Wi-Fi do not change it.
     */
    private fun followResults(daily: Known?): List<Pair<ReactionEntity, FollowResult>> =
        daily?.reactions.orEmpty()
            .filter { r ->
                r.kind == FOLLOWED && r.rule != Rule.WEAK_SIGNAL.name && Metric.entries.any { it.name == r.metric } && Rule.entries.any { it.name == r.rule }
            }
            .map { it to FollowUp.judge(it.measured, daily?.ratesAfter?.get(it.id).orEmpty()) }

    /** One recommendation for each open finding, compared with the days of the same level and source. */
    private suspend fun todayAdvice(
        open: List<Finding>, report: Report, latest: SnapshotEntity, daily: Known?,
    ): List<Advice> {
        if (open.isEmpty()) return emptyList()
        val comparable = daily?.longer?.takeIf {
            it.accessLevel == report.level.name && (report.level != Level.DEEP || it.powerSource == latest.powerSource)
        }
        val days = comparable?.days.orEmpty()
        val own = if (days.isEmpty()) emptyMap() else open.map { it.subject }.distinct().associateWith { source.own(it, today()) }
        return AdviceRules.today(open, report.apps, open.first().windowMs, { own[it].orEmpty() }, days)
    }

    /**
     * UNUSED and UNRESTRICTED rest also on what only the phone knows now. It is asked for the apps those rules name,
     * and only here, never in the background run.
     */
    private fun stillApplies(): (Advice) -> Boolean {
        val since = clock() - TimeUnit.DAYS.toMillis(AdviceLimits.LONG_DAYS.toLong())
        val shown by lazy { live.shownSince(since) }
        return { a ->
            when (a.rule) {
                Rule.UNUSED -> !live.isSystemApp(a.subject) && live.hasLauncherIcon(a.subject) && a.subject !in shown &&
                    live.installedMs(a.subject) <= since
                Rule.UNRESTRICTED -> !live.isSystemApp(a.subject) && live.batteryExempt(a.subject) == true
                else -> true
            }
        }
    }

    /** What was called fine counts for every span. Those of today have been filtered with their findings. */
    private fun fine(marks: FindingMarks.Marks, advice: Advice): Boolean =
        marks.isFine(fineKind(advice), advice.subject)

    private fun matches(reaction: ReactionEntity, advice: Advice) =
        reaction.rule == advice.rule.name && reaction.subject == advice.subject && reaction.finding == advice.finding?.name

    /** Also when another rule asks for the action that was answered: it is not asked for again at once. */
    private fun answers(reaction: ReactionEntity, advice: Advice): Boolean {
        if (matches(reaction, advice)) return true
        val rule = Rule.entries.firstOrNull { it.name == reaction.rule } ?: return false
        val metric = Metric.entries.firstOrNull { it.name == reaction.metric } ?: return false
        return reaction.subject == advice.subject && kindOf(rule, metric) == advice.kind
    }

    /** A week stays hidden for 7 days, four weeks for 28; today's findings are hidden by [FindingMarks]. */
    private fun hiddenByReaction(reactions: List<ReactionEntity>, advice: Advice): Boolean {
        val days = when (advice.span) {
            Span.TODAY -> return false
            Span.WEEK -> 7
            Span.LONG -> 28
        }
        val today = today().toEpochDay()
        return reactions.any { (it.kind == HIDDEN || it.rule == Rule.WEAK_SIGNAL.name) && answers(it, advice) && today - it.epochDay < days }
    }

    private fun fineKind(advice: Advice): FindingKind = advice.finding
        ?: if (advice.rule == Rule.WEAK_SIGNAL) FindingKind.MODEM_ACTIVE else FindingKind.BACKGROUND_CPU

    /**
     * What the battery holds today: as Android learned it, else the median of the last larger charges and
     * discharges, else the charge counter at the current level. Health compares it with the capacity when new
     * (entered, else named by the phone).
     * The first of these that can be told counts: learned against new; what the phone reports, unless it still claims
     * 100 % after hundreds of cycles, lies clearly above what the runs measured, or the capacity when new was
     * entered; runs against new; charge against new. About half may be one of two cells: then what the phone reports
     * comes first, and after few cycles without such a report no percentage is shown.
     */
    private suspend fun health(rows: List<SnapshotEntity>, latest: SnapshotEntity): HealthUi {
        val learned = learnedCapacityMah(rows, latest)
        val runs = newestRuns(repository.dao.capacityRuns(), clock())
        val (capacity, source) = learned?.let { it to CapacitySource.LEARNED }
            ?: Capacity.median(runs)?.let { it to CapacitySource.RUNS }
            ?: chargeCapacityMah(latest)?.let { it to CapacitySource.CHARGE }
            ?: (null to null)
        val entered = whenNew.entered.value
        // A battery that measures far more than the list says is another variant of the model.
        val measured = capacity.takeIf { source == CapacitySource.LEARNED || source == CapacitySource.RUNS }
        val listed = live.listedCapacityMah()?.takeUnless { measured != null && measured > it * VARIANT_MARGIN }
        // The list goes by the data sheet; what the phone names is often a placeholder.
        val supplied = listed ?: live.designCapacityMah()
        val design = entered ?: supplied
        fun against(mah: Int?): Int? = if (mah == null || design == null) null else plausibleHealth((mah * 100.0 / design).roundToInt())
        val fromLearned = if (source == CapacitySource.LEARNED) against(capacity) else null
        // Who enters a value wants it used: then the phone's own percent, often a placeholder, steps back.
        val fromRuns = if (source == CapacitySource.RUNS) against(capacity) else null
        val reported = if (fromLearned != null && fromLearned !in HALF_COUNTED || entered != null && capacity != null) null else {
            live.stateOfHealth()?.takeUnless { it >= 100 && (latest.cycleCount ?: 0) > WORN_CYCLES }?.let(::plausibleHealth)
                ?.takeUnless { fromRuns != null && it - fromRuns > MEASURED_MARGIN && fromRuns !in HALF_COUNTED }
        }
        // Half the capacity after few cycles is no wear, but one of two cells: without the battery's word, say nothing.
        val halfCounted = reported == null && entered == null && against(capacity) in HALF_COUNTED &&
            (latest.cycleCount ?: 0) <= WORN_CYCLES
        return HealthUi(
            cycleCount = latest.cycleCount,
            temperatureDeciC = latest.temperatureDeciC,
            capacityMah = capacity,
            healthPercent = if (halfCounted) null else reported ?: against(capacity),
            halfCounted = halfCounted,
            designMah = design,
            reportedByBattery = reported != null,
            capacitySource = source,
            runs = if (source == CapacitySource.RUNS) runs.size else 0,
            enteredMah = entered,
            suppliedMah = supplied,
            suppliedByList = listed != null,
        )
    }

    /** A battery under 30 % of its first capacity is a wrong value, not a battery; above 100 % counts as 100 %. */
    private fun plausibleHealth(percent: Int): Int? = percent.takeIf { it >= MIN_HEALTH }?.coerceAtMost(100)

    /** Detail of one app since the charge: its row, its findings and its own timeline. */
    fun appDetail(key: String): Flow<AppDetailUi> = settled.map { s ->
        val app = s.report?.apps?.firstOrNull { it.key == key }
        val own = data.lastOrNull()?.uids.orEmpty().filter { Analysis.keyOf(it) == key }
        val named = appNames.of(key, app?.packages.orEmpty())
        AppDetailUi(
            key = key, name = s.names[key] ?: named.name, nameKind = named.kind, iconPackage = named.packageName, nowMs = s.nowMs, level = s.level, app = app,
            findings = s.findings.filter { it.key == key },
            service = s.services[key],
            androidPackages = explainedPackages(app?.packages.orEmpty(), ::isAndroidService),
            restricted = live.backgroundRestricted(key) == true,
            isProtected = isProtected(key, app?.packages, live.inUse()),
            powerSource = s.report?.powerSource,
            timeline = s.sinceMs?.let { TimelineBuilder.forApp(data, it, key, s.health?.capacityMah) },
            wakelockCount = if (s.level == Level.DEEP && own.isNotEmpty()) own.sumOf { it.wakelockCount } else null,
            sharesPending = s.report?.sharesPending == true,
            noCpu = s.report?.noCpu == true,
            cpuUnattributed = s.report?.cpuUnattributed == true,
            advice = appAdvice(s, key),
        )
    }.flowOn(Dispatchers.Default)

    /** "Show" on an app's page: what was hidden of it comes back. */
    fun showHidden(findings: List<FindingUi>, ids: List<Long>) {
        findings.forEach(::unhide)
        ids.forEach(::endReaction)
    }

    /** What the page of a part can say about this moment; read only while that page is open. */
    suspend fun nowHints(place: SystemPlace): List<NowHint> =
        withContext(Dispatchers.Default) { NowHints.of(place, phone(), signalLevel) }

    /** One system part since the charge: who used it, or for Android the largest kernel wakelocks and wakeup reasons. */
    fun systemDetail(place: SystemPlace): Flow<SystemDetailUi> = settled.map { s ->
        val device = data.lastOrNull()?.device
        SystemDetailUi(
            part = place.part, component = place.component, level = s.level, parts = systemRows(s.report?.system.orEmpty()),
            users = partUsers(place, s.apps, s.report?.system.orEmpty()),
            radioActiveMs = device?.mobileRadioActiveMs, unpluggedMs = device?.unpluggedMs,
            kernelWakelocks = largestKernelWakelocks(device?.kernelWakelockMs.orEmpty()),
            wakeupReasons = WakeNames.reasons(device?.wakeupReasonCounts.orEmpty()).take(10),
            powerSource = s.report?.powerSource,
            drainedMah = s.report?.drainedMah,
            restScreenOffMah = s.report?.restScreenOffMah,
            sharesPending = s.report?.sharesPending == true,
            noCpu = s.report?.noCpu == true,
            cpuUnattributed = s.report?.cpuUnattributed == true,
        )
    }.flowOn(Dispatchers.Default)

    private fun isVpnApp(packageName: String) = packages.of("vpn:$packageName") { live.isVpnApp(packageName) }

    private fun isAndroidService(packageName: String) =
        packages.of("service:$packageName") { live.isAndroidService(packageName) }

    /** True for an app that gets no recommendation to restrict it. The entry for the whole phone never is one. */
    private fun isProtected(subject: String, packages: List<String>?, inUse: Set<String>): Boolean {
        if (subject == SYSTEM_SUBJECT) return false
        if (subject.startsWith("uid:")) {
            val uid = subject.removePrefix("uid:").toIntOrNull()
            if (uid != null && uid % PER_USER < FIRST_APP_UID) return true
        }
        return (packages?.takeIf { it.isNotEmpty() } ?: listOf(subject)).any {
            it == app.packageName || it == AccessDetector.SHIZUKU_PACKAGE || it == SYSTEM_PACKAGE ||
                isVpnApp(it) || isAndroidService(it) || live.isNeeded(it, inUse)
        }
    }

    /** The period since the charge: when it began, and the id of the first snapshot that belongs to it alone. */
    private data class Period(val fromMs: Long, val firstRowId: Long)

    /**
     * With deep values the start named by the first snapshot of the same statistics, else the last unplugging.
     */
    private suspend fun period(rows: List<SnapshotEntity>, latest: SnapshotEntity): Period {
        if (latest.windowStartClockMs != null) {
            var first = load(latest)
            var firstId = latest.id
            val before = rows.asReversed().drop(1).filter { it.windowStartClockMs != null }
            for ((i, row) in before.withIndex()) {
                if (i % AT_ONCE == 0) preload(before.subList(i, minOf(i + AT_ONCE, before.size)))
                val earlier = load(row)
                if (startsNewStatistics(earlier, first)) break
                first = earlier
                firstId = row.id
            }
            return Period(periodStart(first) ?: latest.timeMs, firstId)
        }
        val i = unplugged(rows)
        // The reading on the charger begins the period, but is not yet part of it: what was hidden then ends here.
        return if (i != null) Period(rows[i - 1].timeMs, rows[i].id) else Period(rows.first().timeMs, rows.first().id)
    }

    /** The index of the first reading after the last charge; null when none was seen. */
    private fun unplugged(rows: List<SnapshotEntity>): Int? =
        rows.indices.lastOrNull { it > 0 && rows[it - 1].plugged && !rows[it].plugged }

    /** Reads the values of [rows] that are not at hand with three questions instead of three for each. */
    private suspend fun preload(rows: List<SnapshotEntity>) {
        val missing = rows.filter { !cache.containsKey(it.id) }
        if (missing.size < 2) return
        val dao = repository.dao
        val first = missing.minOf { it.id }
        val last = missing.maxOf { it.id }
        val uids = dao.uidTotalsOf(first, last).groupBy { it.snapshotId }
        val usage = dao.appUsageOf(first, last).groupBy { it.snapshotId }
        val system = dao.systemTotalsOf(first, last).groupBy { it.snapshotId }
        missing.forEach { row ->
            cache[row.id] = SnapshotMapping.toData(row, uids[row.id].orEmpty(), usage[row.id].orEmpty(), system[row.id].orEmpty())
        }
    }

    private suspend fun load(row: SnapshotEntity): SnapshotData = cache.getOrPut(row.id) {
        val dao = repository.dao
        SnapshotMapping.toData(row, dao.uidTotals(row.id), dao.appUsage(row.id), dao.systemTotals(row.id))
    }.copy(timeMs = row.timeMs) // The time of a stored row changes when the clock is set, nothing else does.

    /** The stored icon of an app that is gone; blocking, so never on the main thread. */
    fun knownIcon(packageName: String): ByteArray? = repository.dao.knownIcon(packageName)

    companion object {
        /** Snapshots read together: about a day of them, so that a short period reads little too much. */
        private const val AT_ONCE = 48

        /** After this many charge cycles no battery holds all of its first capacity. */
        private const val WORN_CYCLES = 300
        private const val MIN_HEALTH = 30
        /** A measurement this many points below what the phone reports is believed over it. */
        private const val MEASURED_MARGIN = 5
        private const val VARIANT_MARGIN = 1.1

        /** Of two cells in a row some counters count only one: half the capacity, while the phone reports a sound battery. */
        private val HALF_COUNTED = 45..55

        /** Far past its limit. A running service never is: a VPN runs all day, and that alone costs little. */
        private const val PER_USER = 100_000
        private const val FIRST_APP_UID = 10_000

        internal fun stronglyMarked(f: Finding): Boolean = f.kind != FindingKind.LONG_FOREGROUND_SERVICE && f.value >= 2 * f.threshold

        private const val KEY_SELECTION = "selection"
        private const val KEY_TAB = "tab"
        private const val HIDDEN = "HIDDEN"
        private const val FOLLOWED = "FOLLOWED"

        val Factory = viewModelFactory {
            initializer {
                val app = this[androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MetronApp
                val live = AndroidLiveReader(app)
                // Binds only with the first reading after a tap.
                val shizuku = ShizukuBridge(app)
                val uidOf = { pkg: String ->
                    runCatching {
                        app.packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0)).uid
                    }.getOrNull()
                }
                val control = SettingControl(
                    app.packageName, live, uidOf,
                    packagesOf = { app.packageManager.getPackagesForUid(it)?.toList().orEmpty() },
                    shell = { command, target -> shizuku.run(command, target) },
                )
                MainViewModel(
                    app, createSavedStateHandle(), app.repository, AccessDetector(app), live = live,
                    changes = SettingChanges(app.repository, control, System::currentTimeMillis),
                )
            }
        }
    }
}

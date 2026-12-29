// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import de.wg.metron.Debug
import kotlin.coroutines.cancellation.CancellationException
import de.wg.metron.data.InstalledApps
import de.wg.metron.data.InstalledApp
import android.content.Context
import android.os.SystemClock
import de.wg.metron.core.analysis.DeviceTotals
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.SYSTEM_PACKAGE
import de.wg.metron.core.analysis.SnapshotData
import de.wg.metron.core.analysis.UidTotals
import de.wg.metron.core.analysis.carryCharge
import de.wg.metron.core.analysis.isSystemUid
import de.wg.metron.core.analysis.powerTotals
import de.wg.metron.core.checkin.CheckinBlock
import de.wg.metron.core.checkin.CheckinParser
import de.wg.metron.core.checkin.withoutAccountNames
import de.wg.metron.core.usage.UsageDumpParser
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.AccessLevel
import de.wg.metron.data.AccessState
import de.wg.metron.data.AppUsage
import de.wg.metron.data.BatteryReader
import de.wg.metron.data.BatteryReading
import de.wg.metron.data.DefaultDumpsysRunner
import de.wg.metron.core.analysis.Capacity
import de.wg.metron.core.analysis.ChargeReading
import de.wg.metron.data.DumpResult
import de.wg.metron.data.DumpsysRunner
import de.wg.metron.data.NetworkReader
import de.wg.metron.data.PhoneStateReader
import de.wg.metron.data.UidTraffic
import de.wg.metron.data.UsageReader
import de.wg.metron.data.shell.ShizukuBridge
import de.wg.metron.export.ExportFormat
import de.wg.metron.export.ExportWriter
import de.wg.metron.ui.SnapshotMapping
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

sealed interface SnapshotOutcome {
    data class Saved(val snapshotId: Long, val level: AccessLevel, val checkinFailure: String?) : SnapshotOutcome
    /** The newest snapshot is younger than the asked gap; nothing was written. */
    data object Skipped : SnapshotOutcome
}

/** Takes snapshots and keeps them; the only writer of the database. */
class SnapshotRepository(
    private val db: MetronDatabase,
    private val readBattery: () -> BatteryReading,
    private val readAccess: suspend () -> AccessState,
    private val readUsage: (Long, Long) -> List<AppUsage>?,
    private val readTraffic: (Long, Long) -> List<UidTraffic>?,
    private val dumpsys: DumpsysRunner,
    private val packagesForUid: (Int) -> List<String>,
    /** Where the newest checkin text is kept for the raw export; never in the database or a log. */
    private val lastCheckinFile: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val installedApps: () -> List<InstalledApp> = { emptyList() },
    private val appIcon: (String) -> ByteArray? = { null },
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
    private val bootId: () -> String? = { null },
    /** Where exports lie: a raw one goes with the text it was made from. */
    private val exportDirectory: File? = null,
    /** Says when the installed apps need to be read again; null reads them with every snapshot. */
    private val appsNoted: AppsNoted? = null,
    /** Notes which settings are as a tip suggests, once for every stored snapshot; the time is that of the snapshot. */
    private val noteTips: suspend (Long) -> Unit = {},
) {
    private val mutex = Mutex()
    val database: MetronDatabase get() = db
    val dao: SnapshotDao get() = db.snapshots()
    val days: DayDao get() = db.days()

    /**
     * Nothing is written when the newest snapshot is younger than [minGapMs]; 0 always takes one. The [background] run
     * asks less of Android: nothing while the battery stays at one level on the charger ([restsOnCharger]), and the
     * charge at most every hour while the screen stays off ([carriedCharge]).
     */
    suspend fun takeSnapshot(minGapMs: Long = MIN_GAP_MS, background: Boolean = false): SnapshotOutcome = noted(background) { mutex.withLock {
        val now = clock()
        // Before anything reads the rows, also when this call is then skipped.
        bootId()?.let { dao.retime(it, now, elapsedRealtime(), CLOCK_TOLERANCE_MS) }
        val access = readAccess()
        val level = access.level
        // The raw export must not outlive the access it came through, nor the history.
        if (level != AccessLevel.DEEP) dropCheckinOlderThan(Long.MAX_VALUE)
        dropCheckinOlderThan(now - RETENTION_MS)
        val previous = dao.latest()
        // Whoever opens the app sees the charge of now, not one a background run carried.
        val enough = background || previous?.chargeElapsedMs == null
        if (previous != null && enough && now - previous.timeMs in 0 until minGapMs) return SnapshotOutcome.Skipped
        if (background && previous != null && restsOnCharger(previous, level, now)) return SnapshotOutcome.Skipped

        // Both clocks at once, as retiming pairs them, and after the access, which may take seconds: the dump below names
        // the age of the statistics, and the app usage of the next snapshot begins at this time.
        val readAt = elapsedRealtime()
        val takenAt = clock()
        val battery = readBattery()
        val usageRows = if (level == AccessLevel.BASIC) emptyList() else {
            val from = previous?.timeMs?.takeIf { it < takenAt } ?: (takenAt - FIRST_SECTION_MS)
            usageRows(from, takenAt)
        }

        var uids = emptyList<UidTotalEntity>()
        var system = emptyList<SystemTotalEntity>()
        var failure: String? = null
        var device: DeviceTotals? = null
        var source: String? = null
        var powerSource: String? = null
        var drainMah: Double? = null
        var learnedMah: Int? = null
        var chargeAt: Long? = null
        fun keep(totals: Pair<DeviceTotals, List<UidTotals>>) {
            device = totals.first
            uids = totals.second.map { it.toEntity() }
            system = systemRows(totals.first)
            powerSource = totals.first.powerSource?.name
            drainMah = totals.first.drainMah
        }
        if (level == AccessLevel.DEEP) {
            val read = currentCheckin(previous, battery, takenAt, readAt)
            val block = read.block
            when (val dump = read.dump) {
                is DumpResult.Failure -> failure = dump.reason.name
                is DumpResult.Success -> {
                    source = dump.source.name
                    if (block == null) {
                        failure = "PARSE"
                    } else {
                        runCatching { keepCheckin(withoutAccountNames(dump.text)) }
                        learnedMah = block.battery?.maxLearnedCapacityUah?.takeIf { it > 0 }?.let { (it / 1000).toInt() }
                        val carried = if (background && previous != null) carriedCharge(previous, block, battery, takenAt, readAt) else null
                        if (carried != null) {
                            keep(carried)
                            if (carried.first.chargeCarried) chargeAt = previous!!.chargeReadAt()
                        } else {
                            // Without the charge of the second command there are no shares: it counts as a failed dump.
                            when (val usage = dumpsys.batterystatsUsage()) {
                                is DumpResult.Failure -> failure = usage.reason.name
                                is DumpResult.Success -> {
                                    val totals = UsageDumpParser.parse(usage.text)?.let { block.powerTotals(it) }
                                    if (totals == null) failure = "PARSE" else keep(totals)
                                }
                            }
                        }
                    }
                }
            }
        }

        val snapshot = SnapshotEntity(
            timeMs = takenAt,
            levelPercent = battery.levelPercent,
            chargeCounterUah = battery.chargeCounterUah,
            currentAverageUa = battery.currentAverageUa,
            temperatureDeciC = battery.temperatureDeciC,
            voltageMv = battery.voltageMv,
            plugged = battery.plugged,
            screenOn = battery.screenOn,
            cycleCount = battery.cycleCount,
            accessLevel = level.name,
            deepSource = source,
            windowStartClockMs = device?.windowStartClockMs,
            unpluggedMs = device?.unpluggedMs,
            screenOffMs = device?.screenOffMs,
            screenOnMs = device?.screenOnMs,
            mobileRadioActiveMs = device?.mobileRadioActiveMs,
            dischargeMah = device?.dischargeMah,
            checkinFailure = failure,
            powerSource = powerSource,
            usageDrainMah = drainMah,
            learnedCapacityMah = learnedMah,
            statsAgeMs = device?.statsAgeMs,
            elapsedRealtimeMs = readAt,
            bootId = bootId(),
            signalNoneMs = device?.signal?.noneMs,
            signalPoorMs = device?.signal?.poorMs,
            signalTotalMs = device?.signal?.totalMs,
            chargeElapsedMs = chargeAt,
        )
        // Before the snapshot, so that whoever watches the snapshots finds the sessions already there.
        // A run ends at the latest when the charger comes or goes, and the rows of 10 days are all there then.
        if (previous?.plugged != snapshot.plugged) keepCapacityRuns(snapshot)
        val id = dao.insertSnapshot(snapshot, uids, usageRows, system)
        rememberApps(now)
        // After the snapshot is stored: a failure here never costs it.
        runCatching { noteTips(takenAt) }.onFailure { if (it is CancellationException) throw it }
        SnapshotOutcome.Saved(id, level, failure)
    } }

    /** One line per snapshot: how long it took and what came of it, no values. */
    private inline fun noted(background: Boolean, take: () -> SnapshotOutcome): SnapshotOutcome {
        val start = clock()
        val outcome = take()
        if (outcome is SnapshotOutcome.Saved) {
            Debug.log.info(
                "store", "snapshot.saved", "dur_ms" to clock() - start, "level" to outcome.level.name,
                "failure" to outcome.checkinFailure, "background" to background,
            )
        } else {
            Debug.log.debug("store", "snapshot.skipped", "background" to background)
        }
        return outcome
    }

    /**
     * Notes which settings are as a tip suggests, now, for a page that shows the tips. It does not wait for a reading
     * on the way: a setting is noted once however often it is seen.
     */
    suspend fun noteTipsNow() {
        runCatching { noteTips(clock()) }.onFailure { if (it is CancellationException) throw it }
    }

    /**
     * True when a reading now would say what [previous] said: on the charger then and now, at the same level, in the same
     * start of the phone. Android counts only the time on battery, so nothing is lost: the next reading holds what this
     * one would have. Off the charger every run reads, also with an unchanged level: the time the radio was on with the
     * screen off and the drain with the screen off are told step by step, and longer steps would change them.
     * Only with deep access: below it the period since the charge begins at the last reading on the charger, and app
     * times count by the clock, so a pause would count use on the charger as use on battery.
     */
    private fun restsOnCharger(previous: SnapshotEntity, level: AccessLevel, now: Long): Boolean {
        if (level != AccessLevel.DEEP) return false
        if (!previous.plugged || previous.checkinFailure != null || previous.accessLevel != level.name) return false
        if (now - previous.timeMs !in 0 until REST_MS || bootId() != previous.bootId) return false
        val battery = readBattery()
        return battery.plugged && battery.levelPercent == previous.levelPercent
    }

    /**
     * The values of [block] with the charge of [previous], or null when `--usage` has to be asked: an hour after it was
     * last, and whenever [carryCharge] says so.
     */
    private suspend fun carriedCharge(
        previous: SnapshotEntity, block: CheckinBlock, battery: BatteryReading, takenAt: Long, readAt: Long,
    ): Pair<DeviceTotals, List<UidTotals>>? {
        val chargeAt = previous.chargeReadAt() ?: return null
        val boot = bootId()
        // First what costs nothing: the values of [previous] are read only when they may serve.
        if (boot == null || boot != previous.bootId || readAt - chargeAt !in 0 until CHARGE_GAP_MS) return null
        if (previous.windowStartClockMs == null || previous.plugged || battery.plugged || battery.screenOn) return null
        val before = SnapshotMapping.toData(previous, dao.uidTotals(previous.id), emptyList(), dao.systemTotals(previous.id))
        val taken = SnapshotData(
            timeMs = takenAt, levelPercent = battery.levelPercent, plugged = battery.plugged, screenOn = battery.screenOn,
            level = Level.DEEP, device = null, uids = emptyList(), appUsage = emptyList(), elapsedMs = readAt, bootId = boot,
        )
        return block.carryCharge(before, taken)
    }

    /** When the charge values of this snapshot were read, as the time since the phone started. */
    private fun SnapshotEntity.chargeReadAt(): Long? = chargeElapsedMs ?: elapsedRealtimeMs

    /**
     * The checkin of the statistics that run now. When Android begins new ones after a charge it keeps the old ones, and
     * the next `--checkin` prints and deletes those instead. A text is known to be current when its age has grown by the
     * time since [previous] and the phone was not unplugged in between, or by the time since the text read just before.
     * Android keeps only one old text, so when two do not follow each other the third is current.
     */
    private suspend fun currentCheckin(
        previous: SnapshotEntity?, battery: BatteryReading, takenAt: Long, readAt: Long,
    ): CheckinRead {
        val first = readCheckin()
        val age = first.ageMs ?: return first
        if (previous != null && sameBoot(previous, takenAt, readAt)) {
            val mayBeUnplugged = !battery.plugged && (previous.plugged || battery.levelPercent > previous.levelPercent)
            val ageBefore = previous.statsAgeMs
            val upBefore = previous.elapsedRealtimeMs
            // From the start of one reading to that of the other: what comes before the dump takes about as long in both.
            if (!mayBeUnplugged && ageBefore != null && upBefore != null &&
                age - ageBefore >= readAt - upBefore - AGE_TOLERANCE_MS
            ) return first
        }
        val second = readCheckin()
        val ageAfter = second.ageMs ?: return second
        val follows = abs((ageAfter - age) - (second.startedAt - first.startedAt)) <= AGE_TOLERANCE_MS
        return if (follows) second else readCheckin()
    }

    private suspend fun readCheckin(): CheckinRead {
        val startedAt = elapsedRealtime()
        val dump = dumpsys.batterystatsCheckin()
        return CheckinRead(startedAt, dump, (dump as? DumpResult.Success)?.let { CheckinParser.parse(it.text).current })
    }

    /** A phone that does not tell its boot id is in the same start when its clock and the time since the start agree. */
    private fun sameBoot(previous: SnapshotEntity, takenAt: Long, readAt: Long): Boolean {
        val boot = bootId()
        if (boot != null && previous.bootId != null) return boot == previous.bootId
        val upBefore = previous.elapsedRealtimeMs ?: return false
        return readAt >= upBefore && abs((takenAt - previous.timeMs) - (readAt - upBefore)) <= AGE_TOLERANCE_MS
    }

    private class CheckinRead(val startedAt: Long, val dump: DumpResult, val block: CheckinBlock?) {
        val ageMs: Long? get() = block?.battery?.totalRealtimeMs
    }

    /** Keeps what the charges and discharges up to [next] say about the capacity; a failure never costs the snapshot. */
    private suspend fun keepCapacityRuns(next: SnapshotEntity) {
        runCatching {
            val rows = (dao.between(next.timeMs - RETENTION_MS, next.timeMs) + next).withoutWrongTimes()
            val found = Capacity.runs(rows.map { ChargeReading(it.timeMs, it.plugged, it.levelPercent, it.chargeCounterUah) })
            dao.keepRuns(found.map { CapacityRunEntity(it.endMs, it.points, it.capacityMah) })
            dao.keepNewestRuns(KEPT_RUNS)
        }.onFailure { if (it is CancellationException) throw it }
    }

    /** Names and icons of what is installed now; a failure here never costs the snapshot. */
    private suspend fun rememberApps(now: Long) {
        runCatching {
            if (appsNoted == null) noteApps(now) else appsNoted.unlessCurrent(now) { noteApps(now) }
        }.onFailure { if (it is CancellationException) throw it }
    }

    private suspend fun noteApps(now: Long) {
        // Icons are large: a row that has what it needs gets its name and date, and its icon is not touched.
        val hasIcon = dao.knownAppIcons().associate { (it.uid to it.packageName) to it.hasIcon }
        val (kept, new) = installedApps().partition { app ->
            val icon = hasIcon[app.uid to app.packageName]
            icon != null && (icon || !app.removable)
        }
        dao.seenAgain(kept.map { KnownAppSeen(it.uid, it.packageName, it.label, now) })
        dao.rememberApps(new.map {
            KnownAppEntity(it.uid, it.packageName, it.label, now, if (it.removable) appIcon(it.packageName) else null)
        })
        dao.forgetAppsUnseenSince(now - KNOWN_APPS_MS)
    }

    /**
     * Writes the finished days that are missing and drops those older than [days]. Returns how many were written; a
     * failure writes nothing and leaves the snapshots as they are.
     */
    suspend fun keepDays(days: Int): Int = mutex.withLock {
        runCatching { DayKeeper(db).keep(clock(), days) }.getOrElse { if (it is CancellationException) throw it else 0 }
    }

    /** Keeps what the person did with a recommendation and returns its id. */
    suspend fun react(reaction: ReactionEntity): Long = mutex.withLock { db.days().react(reaction) }

    suspend fun endReaction(id: Long) = mutex.withLock { db.days().endReaction(id, clock()) }

    suspend fun resumeReaction(id: Long) = mutex.withLock { db.days().resumeReaction(id) }

    val changes: ChangeDao get() = db.changes()

    suspend fun startChange(change: SettingChangeEntity): Long = mutex.withLock { db.changes().start(change) }

    suspend fun finishChange(id: Long, stateAfter: String?, reaction: ReactionEntity?) =
        mutex.withLock { db.changes().finish(id, stateAfter, reaction) }

    suspend fun closeChange(id: Long, how: String) = mutex.withLock { db.changes().close(id, clock(), how) }

    /** Drops the daily values before [epochDay]. */
    suspend fun dropDaysBefore(epochDay: Long): Int = mutex.withLock { db.days().deleteBefore(epochDay) }

    suspend fun deleteOlderThan(ms: Long): Int {
        dropCheckinOlderThan(ms)
        return dao.deleteOlderThan(ms)
    }

    private fun dropCheckinOlderThan(ms: Long) {
        if (lastCheckinFile.lastModified() < ms) lastCheckinFile.delete()
        // The exported copy carries the time of the text it was made from.
        exportDirectory?.listFiles().orEmpty()
            .filter { it.name.endsWith(ExportFormat.RAW.suffix) && it.lastModified() < ms }.forEach { it.delete() }
    }

    /** In one step: an export at the same moment reads the old text or the new one, never a part. */
    private fun keepCheckin(text: String) {
        val new = File(lastCheckinFile.path + ".new")
        try {
            new.writeText(text)
            Files.move(new.toPath(), lastCheckinFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            new.delete()
        }
    }

    private fun usageRows(fromMs: Long, toMs: Long): List<AppUsageEntity> {
        val rows = HashMap<String, LongArray>() // foreground, fgs, mobile, wifi, mobile bg, wifi bg
        readUsage(fromMs, toMs)?.forEach { u ->
            val v = rows.getOrPut(u.packageName) { LongArray(6) }
            v[0] += u.foregroundMs
            v[1] += u.foregroundServiceMs
        }
        readTraffic(fromMs, toMs)?.forEach { t ->
            // Bytes belong to a UID; shared UIDs go to their first package, system UIDs to "android".
            val pkg = if (isSystemUid(t.uid)) SYSTEM_PACKAGE else packagesForUid(t.uid).minOrNull() ?: return@forEach
            val v = rows.getOrPut(pkg) { LongArray(6) }
            v[2] += t.mobileBytes
            v[3] += t.wifiBytes
            v[4] += t.mobileBackgroundBytes
            v[5] += t.wifiBackgroundBytes
        }
        return rows.entries.sortedBy { it.key }.map { (pkg, v) ->
            AppUsageEntity(0, pkg, v[0], v[1], v[2], v[3], v[4], v[5])
        }
    }

    private fun systemRows(d: DeviceTotals): List<SystemTotalEntity> =
        listOfNotNull(
            d.dischargeScreenOffMah?.let { SystemTotalEntity(0, SystemTotalEntity.SCREEN_OFF, SystemTotalEntity.DRAIN, it.toDouble()) },
            d.screenOffEstimatedMah?.let { SystemTotalEntity(0, SystemTotalEntity.SCREEN_OFF, SystemTotalEntity.ESTIMATED, it) },
        ) + d.componentMah.map { SystemTotalEntity(0, SystemTotalEntity.COMPONENT, it.key, it.value) } +
            d.appsMah.map { SystemTotalEntity(0, SystemTotalEntity.COMPONENT_APPS, it.key, it.value) } +
            d.kernelWakelockMs.entries.sortedByDescending { it.value }.take(TOP_ROWS)
                .map { SystemTotalEntity(0, SystemTotalEntity.KERNEL_WAKELOCK, it.key, it.value.toDouble()) } +
            d.wakeupReasonCounts.entries.sortedByDescending { it.value }.take(TOP_ROWS)
                .map { SystemTotalEntity(0, SystemTotalEntity.WAKEUP_REASON, it.key, it.value.toDouble()) }

    private fun UidTotals.toEntity() = UidTotalEntity(
        snapshotId = 0, uid = uid, packages = packages.joinToString("\n"), powerMah = powerMah, screenMah = screenMah,
        cpuMs = cpuMs, topMs = topMs, backgroundMs = backgroundMs, foregroundServiceMs = foregroundServiceMs,
        partialWakelockMs = partialWakelockMs, longestWakelockMs = longestWakelockMs, wakelockCount = wakelockCount,
        wakeupAlarms = wakeupAlarms, jobCount = jobCount, jobMs = jobMs, syncCount = syncCount, gpsMs = gpsMs,
        wifiScanCountBackground = wifiScanCountBackground, mobileBytes = mobileBytes, wifiBytes = wifiBytes,
        mobileBackgroundBytes = mobileBackgroundBytes, wifiBackgroundBytes = wifiBackgroundBytes,
        components = components.entries.joinToString("\n") { "${it.key}=${it.value}" },
    )

    companion object {
        /** Gap of the background worker. */
        const val MIN_GAP_MS = 5L * 60 * 1000
        /** So long the background worker leaves a battery resting on the charger alone. */
        const val REST_MS = 2L * 60 * 60 * 1000
        /**
         * So long the background worker carries the charge while the screen stays off. `--usage` took 1500 ms of
         * Android's system service on top of the 460 ms of the checkin (Pixel 8 Pro, 2026-12-24).
         */
        const val CHARGE_GAP_MS = 60L * 60 * 1000
        /** Gap when the app comes to the front. */
        const val OPEN_GAP_MS = 60L * 1000
        const val FIRST_SECTION_MS = 30L * 60 * 1000
        /**
         * A stored time further than this from what the clock says now is corrected.
         * Android keeps correcting the clock by small amounts and the two clocks are read one after the other; a
         * screen that names minutes shows neither.
         */
        const val CLOCK_TOLERANCE_MS = 2_000L
        const val RETENTION_MS = 10L * 24 * 60 * 60 * 1000
        const val TOP_ROWS = 30
        const val KEPT_RUNS = 20
        const val KNOWN_APPS_MS = 60L * 24 * 60 * 60_000
        /** How far the age of the statistics and the time that passed may lie apart. */
        private const val AGE_TOLERANCE_MS = 2_000L
        const val LAST_CHECKIN_FILE = "checkin.txt"
        private const val BOOT_ID = "/proc/sys/kernel/random/boot_id"
        /** Written by 0.1.2 and older, account names and all. */
        private const val OLD_CHECKIN_FILE = "last-checkin.txt"

        /** Once after the update: the old checkin text goes, and with it any export copied from it. */
        fun dropOldCheckin(filesDir: File, cacheDir: File) {
            val old = File(filesDir, OLD_CHECKIN_FILE)
            if (!old.exists()) return
            File(cacheDir, ExportWriter.DIRECTORY).deleteRecursively()
            old.delete()
        }

        fun create(context: Context): SnapshotRepository {
            val app = context.applicationContext
            val shizuku = ShizukuBridge(app)
            val access = AccessDetector(app, shizuku)
            val battery = BatteryReader(app)
            val usage = UsageReader(app, File(app.noBackupFilesDir, UsageReader.MEMORY_FILE))
            val network = NetworkReader(app)
            val installed = InstalledApps(app)
            val boot = { runCatching { File(BOOT_ID).readText().trim() }.getOrNull()?.ifEmpty { null } }
            val db = MetronDatabase.open(app)
            val phone = PhoneStateReader(app)
            val tips = TipChanges(db.tips(), TipMemory(app))
            return SnapshotRepository(
                db = db,
                readBattery = battery::read,
                readAccess = access::awaited,
                readUsage = usage::appUsage,
                readTraffic = network::traffic,
                dumpsys = DefaultDumpsysRunner(app, access, shizuku),
                packagesForUid = { uid -> app.packageManager.getPackagesForUid(uid)?.toList().orEmpty() },
                lastCheckinFile = File(app.filesDir, LAST_CHECKIN_FILE),
                exportDirectory = File(app.cacheDir, ExportWriter.DIRECTORY),
                installedApps = installed::read,
                appIcon = installed::icon,
                bootId = boot,
                // A system update may rename an app without a new time; it always restarts the phone.
                appsNoted = AppsNoted(app.getSharedPreferences("apps", Context.MODE_PRIVATE)) {
                    boot()?.let { "$it ${installed.state()}" }
                },
                noteTips = { tips.note(phone.readForChanges(), it) },
            )
        }
    }
}

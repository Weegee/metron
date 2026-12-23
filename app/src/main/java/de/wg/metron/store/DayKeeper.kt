// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import de.wg.metron.core.analysis.DayTotals
import de.wg.metron.core.analysis.Days
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.SnapshotData
import de.wg.metron.core.analysis.UidTotals
import de.wg.metron.ui.SnapshotMapping
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Turns finished days of snapshots into daily values, once a day. */
class DayKeeper(private val db: MetronDatabase, private val zone: () -> ZoneId = ZoneId::systemDefault) {
    /** Returns how many days were written. Costs one query when no finished day is missing. */
    suspend fun keep(nowMs: Long, keepDays: Int): Int {
        val zone = zone()
        fun dateOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        val dao = db.days()
        val today = dateOf(nowMs).toEpochDay()
        val edge = dao.edge()
        var last = edge.lastDay
        if (last != null && last >= today) {
            // The clock was wrong when those were written.
            dao.deleteFrom(today)
            last = dao.lastDay()
        }
        if (last == today - 1) return 0
        // On the first day there is no finished one yet.
        if (last == null && (edge.firstReadingMs == null || dateOf(edge.firstReadingMs).toEpochDay() >= today)) return 0

        val rows = db.snapshots().between(nowMs - SnapshotRepository.RETENTION_MS - ONE_DAY_MS, nowMs).withoutWrongTimes()
        // Without a reading of today the step over midnight is still missing.
        if (rows.isEmpty() || dateOf(rows.last().timeMs).toEpochDay() != today) return 0
        val day = Day(rows, zone)
        val first = maxOf(dateOf(rows.first().timeMs).toEpochDay(), last?.let { it + 1 } ?: Long.MIN_VALUE)
        var written = 0
        for (epochDay in first until today) {
            val (entity, apps) = day.of(LocalDate.ofEpochDay(epochDay), isYesterday = epochDay == today - 1) ?: continue
            dao.keep(entity, apps)
            written++
        }
        dao.deleteBefore(today - keepDays)
        return written
    }

    /** The days within [rows]; the values of a reading are loaded once, and only for the ends of a pair. */
    private inner class Day(private val rows: List<SnapshotEntity>, zone: ZoneId) {
        private val skeletons = rows.map { SnapshotMapping.toData(it, emptyList(), emptyList(), emptyList()) }
        private val pairs = Days.pairs(skeletons, zone)
        private val radio = Days.radioScreenOffMs(skeletons, zone)
        private val drop = Days.levelDrop(skeletons, zone)
        /** By day, the indices of the readings whose step from the one before belongs to it. */
        private val steps = (1..rows.lastIndex).groupBy { Days.dayOf(rows[it - 1].timeMs, rows[it].timeMs, zone) }
        private val loaded = HashMap<Int, SnapshotData>()

        private suspend fun full(index: Int): SnapshotData = loaded[index] ?: run {
            val dao = db.snapshots()
            val row = rows[index]
            SnapshotMapping.toData(row, dao.uidTotals(row.id), emptyList(), dao.systemTotals(row.id))
                .also { loaded[index] = it }
        }

        /** null for a day without any step, unless it is yesterday: that one gets a row, so it is not tried again. */
        suspend fun of(date: LocalDate, isYesterday: Boolean): Pair<DayEntity, List<AppDayEntity>>? {
            val ends = steps[date].orEmpty()
            if (ends.isEmpty() && !isYesterday) return null
            val total = pairs[date]?.let { list -> Days.total(list.map { full(it.first) to full(it.second) }) }
            val levelDrop = drop[date] ?: 0
            val epochDay = date.toEpochDay()
            if (total != null) return deep(epochDay, total, levelDrop, radio[date])
            val clockMs = ends.sumOf { (rows[it].timeMs - rows[it - 1].timeMs).coerceAtLeast(0L) }
            val withUsage = ends.any { rows[it].accessLevel != Level.BASIC.name }
            val apps = if (withUsage) usage(epochDay, ends.map { rows[it].id }) else emptyList()
            val level = if (withUsage) Level.USAGE else Level.BASIC
            return DayEntity(
                epochDay, level.name, null, clockMs, levelDrop,
                null, null, null, null, null, null, null, null, null, null, null,
            ) to apps
        }

        private fun deep(epochDay: Long, total: DayTotals, levelDrop: Int, radioMs: Long?): Pair<DayEntity, List<AppDayEntity>> {
            val device = total.device
            val parts = device.componentMah
            val entity = DayEntity(
                epochDay = epochDay, accessLevel = Level.DEEP.name, powerSource = device.powerSource?.name,
                lengthMs = device.unpluggedMs, levelDrop = levelDrop, screenOnMs = device.screenOnMs,
                screenOffMs = device.screenOffMs, mobileRadioActiveMs = device.mobileRadioActiveMs,
                radioScreenOffMs = radioMs, signalNoneMs = device.signal?.noneMs, signalPoorMs = device.signal?.poorMs,
                signalTotalMs = device.signal?.totalMs, baseMah = total.baseMah,
                screenMah = parts["screen"] ?: parts["scrn"], cellMah = parts["mobile_radio"] ?: parts["cell"],
                dischargeMah = device.dischargeMah,
            )
            return entity to total.apps.map { (key, u) -> app(epochDay, key, u) }
        }

        private fun app(epochDay: Long, key: String, u: UidTotals) = AppDayEntity(
            epochDay = epochDay, appKey = key, powerMah = u.powerMah, onScreenMs = u.topMs,
            foregroundServiceMs = u.foregroundServiceMs, cpuMs = u.cpuMs, partialWakelockMs = u.partialWakelockMs,
            longestWakelockMs = u.longestWakelockMs, wakeupAlarms = u.wakeupAlarms, jobCount = u.jobCount + u.syncCount,
            gpsMs = u.gpsMs, wifiScansBackground = u.wifiScanCountBackground, mobileBytes = u.mobileBytes,
            wifiBytes = u.wifiBytes, mobileBackgroundBytes = u.mobileBackgroundBytes,
        )

        private suspend fun usage(epochDay: Long, ids: List<Long>): List<AppDayEntity> =
            db.days().usageSums(ids)
                .filter { it.foregroundMs > 0 || it.foregroundServiceMs > 0 || it.mobileBytes > 0 || it.wifiBytes > 0 }
                .map {
                    AppDayEntity(
                        epochDay, it.packageName, null, it.foregroundMs, it.foregroundServiceMs, null, null, null, null,
                        null, null, null, it.mobileBytes, it.wifiBytes, it.mobileBackgroundBytes,
                    )
                }
    }

    private companion object {
        const val ONE_DAY_MS = 24L * 60 * 60 * 1000
    }
}

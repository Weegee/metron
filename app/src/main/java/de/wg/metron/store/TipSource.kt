// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import de.wg.metron.core.analysis.Capacity
import de.wg.metron.core.tips.PhoneState
import de.wg.metron.core.tips.Tip
import de.wg.metron.core.tips.TipFollowUp
import de.wg.metron.core.tips.TipKind
import de.wg.metron.core.tips.TipResult
import de.wg.metron.core.tips.TipRules
import de.wg.metron.core.tips.UseDay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A setting that is as suggested since [day], and what the days show of it. */
data class FollowedTip(val kind: TipKind, val atMs: Long, val day: LocalDate, val result: TipResult)

/** What the rules of the tips read from the phone and the daily values. */
class TipSource(
    private val db: MetronDatabase,
    private val memory: TipMemory,
    private val phone: () -> PhoneState,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val days = AdviceSource(db.days())

    /** The tips for the phone as it is in [state], without the hidden ones. */
    suspend fun tips(today: LocalDate, state: PhoneState = phone()): List<Tip> =
        TipRules.tips(state, days.comparable(today).map { it.use() }, capacityMah(), memory.hidden())

    /**
     * Each setting that is still as suggested, the oldest first. Compared are days of the access level and power source
     * of the last day before the change.
     */
    suspend fun followed(today: LocalDate): List<FollowedTip> {
        val rows = db.tips().all()
        val open = rows.filter { it.endedMs == null }
        if (open.isEmpty()) return emptyList()
        val capacity = capacityMah()
        return open.mapNotNull { row ->
            val kind = kindOf(row) ?: return@mapNotNull null
            val day = LocalDate.ofEpochDay(row.epochDay)
            memory.result(row.id)?.let { return@mapNotNull FollowedTip(kind, row.atMs, day, it) }
            // Days on which this setting was as suggested before say nothing about the time before this change.
            val earlier = rows.filter { it.kind == row.kind && it.id != row.id }
                .mapNotNull { old -> old.endedMs?.let { old.epochDay..dayOf(it).toEpochDay() } }
            val before = days.comparable(day).filterNot { d -> earlier.any { d.epochDay in it } }
            val after = before.lastOrNull()?.let { reference ->
                db.days().days(row.epochDay + 1, today.toEpochDay() - 1)
                    .filter { it.accessLevel == reference.accessLevel && it.powerSource == reference.powerSource }
            }.orEmpty()
            val old = before.map { it.use() }
            val new = after.map { it.use() }
            var result = TipFollowUp.judge(kind, old, new, capacity)
            val final = (result as? TipResult.Judged)?.provisional == false && capacity != null
            if (result is TipResult.Judged) {
                val others = othersWithin(rows, kind, TipFollowUp.period(old, new)!!)
                if (others.isNotEmpty()) result = TipResult.Mixed(others)
            }
            if (final) memory.keepResult(row.id, result)
            FollowedTip(kind, row.atMs, day, result)
        }
    }

    /** The other measurable kinds that were changed or set back within [period]. */
    private fun othersWithin(rows: List<TipChangeEntity>, kind: TipKind, period: ClosedRange<LocalDate>): Set<TipKind> =
        rows.mapNotNull { row ->
            kindOf(row)?.takeIf { other ->
                other != kind && other.measurable &&
                    (LocalDate.ofEpochDay(row.epochDay) in period || row.endedMs?.let { dayOf(it) in period } == true)
            }
        }.toSet()

    private fun kindOf(row: TipChangeEntity): TipKind? = TipKind.entries.firstOrNull { it.name == row.kind }

    private fun dayOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone()).toLocalDate()

    private suspend fun capacityMah(): Double? {
        val latest = db.snapshots().latest() ?: return null
        val now = clock()
        val rows = db.snapshots().between(latest.timeMs - SnapshotRepository.RETENTION_MS, latest.timeMs)
        val mah = learnedCapacityMah(rows, latest)
            ?: Capacity.median(newestRuns(db.snapshots().capacityRuns(), now))
            ?: chargeCapacityMah(latest)
        return mah?.toDouble()
    }

    private fun DayEntity.use() = UseDay(
        LocalDate.ofEpochDay(epochDay), lengthMs, screenOnMs, screenOffMs, screenMah, dischargeMah, baseMah,
    )
}

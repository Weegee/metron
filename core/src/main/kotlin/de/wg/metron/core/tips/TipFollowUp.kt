// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.tips

import de.wg.metron.core.advice.AdviceLimits
import java.time.LocalDate
import kotlin.math.sqrt
import de.wg.metron.core.tips.TipLimits as L

/** Whether the drain fell after a change. A fall does not prove that the change is the reason. */
sealed interface TipResult {
    /** [days]: the usable days before the change. */
    data class NotEnoughBefore(val days: Int, val needed: Int) : TipResult

    /** [days]: the usable days after the change. */
    data class Measuring(val days: Int, val needed: Int) : TipResult

    /** A result from [days] usable days after the change; while [provisional] it can still change. */
    sealed interface Judged : TipResult {
        val days: Int
        val provisional: Boolean get() = days < L.FOLLOW_DAYS
    }

    /** The saving, in percent of the battery per day, with 95 % confidence. */
    data class Less(val lowPercent: Double, val highPercent: Double, override val days: Int) : Judged

    /** The rise, in percent of the battery per day, as positive numbers, with 95 % confidence. */
    data class More(val lowPercent: Double, val highPercent: Double, override val days: Int) : Judged

    data class NoDifference(override val days: Int) : Judged

    /**
     * The days vary too much to tell. [atMostPercent]: if it saves, then with 95 % confidence no more than this, in
     * percent of the battery per day; null when nothing could be fitted.
     */
    data class Undecided(override val days: Int, val atMostPercent: Double? = null) : Judged

    /**
     * [others] act on the same time, the screen on or off, and were changed or set back within the measured days: what
     * the days show cannot be told apart, so no saving is named.
     */
    data class Mixed(val others: Set<TipKind>) : TipResult

    /** The days cannot show it, see [TipKind.measurable]. */
    data object NotMeasurable : TipResult
}

/**
 * Fits the drain per hour as y = a + b*s + c*x by least squares: s is the share of the day with the screen on, x is
 * s (screen off kinds: 1 - s) on the days after the change and 0 before. So c is the change of the drain during the
 * time the setting acts, and a change of the screen time alone is not counted as a saving.
 */
object TipFollowUp {
    private const val ROUNDING = 1e-9

    private class Point(val y: Double, val s: Double, val x: Double)

    /** [before] and [after] leave out the day of the change. */
    fun judge(kind: TipKind, before: List<UseDay>, after: List<UseDay>, capacityMah: Double?): TipResult {
        if (!kind.measurable) return TipResult.NotMeasurable
        val (old, new) = judged(before, after)
        if (old.size < L.MIN_DAYS_BEFORE) return TipResult.NotEnoughBefore(old.size, L.MIN_DAYS_BEFORE)
        if (new.size < L.MIN_DAYS_AFTER) return TipResult.Measuring(new.size, L.MIN_DAYS_AFTER)

        val undecided = TipResult.Undecided(new.size)
        if (capacityMah == null || !(capacityMah > 0) || !capacityMah.isFinite()) return undecided
        val screenOff = actsWithScreenOff(kind)
        fun active(s: Double) = if (screenOff) 1 - s else s
        fun point(day: UseDay, changed: Boolean): Point {
            val s = (day.screenOnMs!!.toDouble() / day.lengthMs).coerceIn(0.0, 1.0)
            return Point(day.dischargeMah!!.toDouble() * L.HOUR_MS / day.lengthMs, s, if (changed) active(s) else 0.0)
        }
        val newPoints = new.map { point(it, true) }
        val points = old.map { point(it, false) } + newPoints

        val meanY = points.sumOf { it.y } / points.size
        val meanS = points.sumOf { it.s } / points.size
        val meanX = points.sumOf { it.x } / points.size
        var ss = 0.0
        var xx = 0.0
        var sx = 0.0
        var sy = 0.0
        var xy = 0.0
        var yy = 0.0
        for (p in points) {
            val y = p.y - meanY
            val s = p.s - meanS
            val x = p.x - meanX
            ss += s * s
            xx += x * x
            sx += s * x
            sy += s * y
            xy += x * y
            yy += y * y
        }
        val det = ss * xx - sx * sx
        // The same screen share or the same drain every day, or x not apart from s: nothing to fit.
        if (ss <= ROUNDING || xx <= ROUNDING || det <= ROUNDING * ss * xx || yy <= ROUNDING * meanY * meanY) {
            return undecided
        }
        val b = (xx * sy - sx * xy) / det
        val c = (ss * xy - sx * sy) / det
        // The noise of a day grows with its drain, which the usual standard error does not allow for and would find
        // effects too often. So it is the one that does (MacKinnon and White, 1985, HC3).
        val variance = points.sumOf {
            val s = it.s - meanS
            val x = it.x - meanX
            val leverage = 1.0 / points.size + (xx * s * s - 2 * sx * s * x + ss * x * x) / det
            val residual = it.y - meanY - b * s - c * x
            val part = (ss * x - sx * s) / det * residual / (1 - leverage)
            part * part
        }
        val freedom = points.size - 3
        val error = sqrt(variance)

        // From mAh per hour of that time to percent of the battery per day.
        val scale = newPoints.sumOf { active(it.s) } / newPoints.size * 24 / capacityMah * 100
        val saving = -c * scale
        val half = studentT95(freedom) * error * scale
        val low = saving - half
        val high = saving + half
        return when {
            !low.isFinite() || !high.isFinite() -> undecided
            low > ROUNDING -> TipResult.Less(low, high, new.size)
            high < -ROUNDING -> TipResult.More(-high, -low, new.size)
            half <= L.NO_DIFFERENCE_HALF_WIDTH -> TipResult.NoDifference(new.size)
            else -> TipResult.Undecided(new.size, high)
        }
    }

    /** The first and the last day [judge] reads from [before] and [after]; null when it reads none. */
    fun period(before: List<UseDay>, after: List<UseDay>): ClosedRange<LocalDate>? {
        val (old, new) = judged(before, after)
        val days = old + new
        return if (days.isEmpty()) null else days.first().day..days.last().day
    }

    private fun judged(before: List<UseDay>, after: List<UseDay>) =
        usable(before).takeLast(L.FOLLOW_DAYS) to usable(after).take(L.FOLLOW_DAYS)

    private fun usable(days: List<UseDay>) = days
        .filter {
            it.lengthMs >= AdviceLimits.MIN_DAY_MS && it.dischargeMah != null && it.screenOnMs != null &&
                it.screenOffMs != null
        }
        .sortedBy { it.day }

    /** Whether [kind] acts while the screen is off; the others act while it is on. */
    fun actsWithScreenOff(kind: TipKind): Boolean = when (kind) {
        TipKind.ALWAYS_ON_DISPLAY, TipKind.WIFI_SCAN, TipKind.BLUETOOTH_SCAN -> true
        TipKind.REFRESH_RATE, TipKind.BRIGHTNESS, TipKind.DARK_THEME, TipKind.SCREEN_TIMEOUT -> false
    }

    /**
     * The two-sided 95 % quantile of Student's t, by the Cornish-Fisher expansion around the normal quantile
     * (Abramowitz and Stegun, 26.7.5); good to 0.001 from 10 degrees of freedom on.
     */
    internal fun studentT95(freedom: Int): Double {
        val z = 1.959963984540054
        val z3 = z * z * z
        val z5 = z3 * z * z
        val z7 = z5 * z * z
        val n = freedom.toDouble()
        return z + (z3 + z) / (4 * n) + (5 * z5 + 16 * z3 + 3 * z) / (96 * n * n) +
            (3 * z7 + 19 * z5 + 17 * z3 - 15 * z) / (384 * n * n * n)
    }
}

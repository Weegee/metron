// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.tips

import de.wg.metron.core.advice.AdviceLimits
import de.wg.metron.core.advice.AdviceRules
import de.wg.metron.core.advice.Proof
import de.wg.metron.core.tips.TipLimits as L

/**
 * Which settings to suggest, and what a proven one saves. The savings are estimates from measurements on other phones,
 * each on its own: they overlap and must not be added up.
 *
 * The savings of the screen kinds are derived and cautious: the sources measured the whole phone, but their share is
 * applied only to the battery use of the screen, which is a part of it.
 */
object TipRules {
    /** Proven tips first, the largest saving first; then the others in the order of [TipKind]. */
    fun tips(state: PhoneState, days: List<UseDay>, capacityMah: Double?, hidden: Set<TipKind>): List<Tip> {
        val recent = days.filter { it.lengthMs >= AdviceLimits.MIN_DAY_MS }.sortedBy { it.day }.takeLast(L.USE_DAYS)
        val capacity = capacityMah?.takeIf { it > 0 && it.isFinite() }
        return TipKind.entries
            .filter { it !in hidden && suggested(it, state, recent) }
            .mapNotNull { kind ->
                if (kind.evidence.proof == Proof.NOT_PROVEN) {
                    Tip(kind, null)
                } else {
                    capacity?.let { saving(kind, state, recent, it) }
                        ?.takeIf { it.highPercent >= L.WORTH_NAMING_PERCENT }
                        ?.let { Tip(kind, it) }
                }
            }
            .sortedByDescending { it.saving?.highPercent ?: -1.0 }
    }

    /** Whether the setting is not yet as suggested; a value that could not be read never counts. */
    private fun suggested(kind: TipKind, state: PhoneState, days: List<UseDay>): Boolean = when (kind) {
        TipKind.ALWAYS_ON_DISPLAY -> state.alwaysOn == true
        TipKind.REFRESH_RATE -> {
            val peak = state.peakRefreshHz
            val max = state.maxRefreshHz
            peak != null && max != null && minOf(peak, max) >= L.REFRESH_FROM_HZ
        }
        TipKind.BRIGHTNESS ->
            state.brightnessAuto == false && state.brightnessShare?.let { it >= L.BRIGHT_FROM } == true
        TipKind.DARK_THEME -> state.darkTheme == false && state.oled == true
        TipKind.SCREEN_TIMEOUT ->
            state.screenTimeoutMs?.let { it > L.LONG_TIMEOUT_MS } == true &&
                perDay(days) { it.screenOnMs?.toDouble() }?.let { it >= L.TIMEOUT_MIN_SCREEN_MS } == true
        TipKind.WIFI_SCAN -> state.wifiScanAlways == true
        TipKind.BLUETOOTH_SCAN -> state.bluetoothScanAlways == true
    }

    private fun saving(kind: TipKind, state: PhoneState, days: List<UseDay>, capacityMah: Double): Saving? {
        fun percent(mah: Double) = mah / capacityMah * 100
        fun ofScreen(low: Double, high: Double) =
            perDay(days) { it.screenMah }?.let { Saving(percent(it * low), percent(it * high)) }
        return when (kind) {
            TipKind.ALWAYS_ON_DISPLAY -> perDay(days) { it.screenOffMs?.toDouble() }?.let {
                val high = percent(L.ALWAYS_ON_MA * it / L.HOUR_MS)
                Saving(high * L.ALWAYS_ON_LOW_PART, high)
            }
            TipKind.REFRESH_RATE -> ofScreen(L.REFRESH_LOW_SHARE, L.REFRESH_HIGH_SHARE)
            TipKind.BRIGHTNESS -> {
                val share = brightnessSaving(state.brightnessShare!!)
                ofScreen(share * L.BRIGHTNESS_LOW_PART, share)
            }
            TipKind.DARK_THEME -> ofScreen(L.DARK_LOW_SHARE, L.DARK_HIGH_SHARE)
            TipKind.SCREEN_TIMEOUT, TipKind.WIFI_SCAN, TipKind.BLUETOOTH_SCAN -> null
        }
    }

    /** The part of the screen's energy saved by going from [present] to the suggested brightness. */
    private fun brightnessSaving(present: Double): Double {
        val above = (present.coerceAtMost(1.0) - L.BRIGHT_SUGGESTED) / (1 - L.BRIGHT_SUGGESTED)
        val energy = L.ENERGY_AT_HALF + above * (L.ENERGY_AT_FULL - L.ENERGY_AT_HALF)
        return 1 - L.ENERGY_AT_HALF / energy
    }

    /** The median of [value] per 24 h over the days that have it; null with less than a week of them. */
    private fun perDay(days: List<UseDay>, value: (UseDay) -> Double?): Double? {
        val values = days.mapNotNull { day -> value(day)?.let { it * L.DAY_MS / day.lengthMs } }
        return if (values.size < L.MIN_USE_DAYS) null else AdviceRules.median(values)
    }
}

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

    /**
     * Whether the setting is as the tip of [kind] suggests it; null: not readable, or, for the brightness, between what
     * is named as bright and what is suggested.
     */
    fun asSuggested(kind: TipKind, state: PhoneState): Boolean? = when (kind) {
        TipKind.ALWAYS_ON_DISPLAY -> state.alwaysOn?.not()
        TipKind.REFRESH_RATE -> {
            val peak = state.peakRefreshHz
            val max = state.maxRefreshHz
            if (peak == null || max == null) null else minOf(peak, max) < L.REFRESH_FROM_HZ
        }
        TipKind.BRIGHTNESS -> brightnessAsSuggested(state)
        // Without an OLED display the dark theme saves nothing, so it says nothing there.
        TipKind.DARK_THEME -> state.darkTheme.takeIf { state.oled == true }
        TipKind.SCREEN_TIMEOUT -> state.screenTimeoutMs?.let { it <= L.LONG_TIMEOUT_MS }
        TipKind.WIFI_SCAN -> state.wifiScanAlways?.not()
        TipKind.BLUETOOTH_SCAN -> state.bluetoothScanAlways?.not()
    }

    private fun brightnessAsSuggested(state: PhoneState): Boolean? {
        val auto = state.brightnessAuto ?: return null
        if (auto) return true
        val share = state.brightnessShare ?: return null
        return when {
            share <= L.BRIGHT_SUGGESTED -> true
            share >= L.BRIGHT_FROM -> false
            else -> null
        }
    }

    /** Whether to suggest [kind]; a value that could not be read never counts. */
    private fun suggested(kind: TipKind, state: PhoneState, days: List<UseDay>): Boolean =
        asSuggested(kind, state) == false && (
            kind != TipKind.SCREEN_TIMEOUT ||
                perDay(days) { it.screenOnMs?.toDouble() }?.let { it >= L.TIMEOUT_MIN_SCREEN_MS } == true
            )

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

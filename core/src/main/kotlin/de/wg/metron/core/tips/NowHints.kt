// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.tips

import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SystemPlace

/** What the page of a part can say about this very moment, each with the value that was read. */
sealed interface NowHint {
    data class WeakSignal(val level: Int) : NowHint
    data class Bright(val percent: Int) : NowHint
    data class FastRefresh(val hz: Int) : NowHint
    data object AlwaysOn : NowHint
}

/**
 * Only values readable without a new permission, and only limits docs/development/power-explained.md backs. A value
 * that cannot be read says nothing.
 */
object NowHints {
    /**
     * Android's SignalStrength.SIGNAL_STRENGTH_POOR, the lower of the two weak levels of its four. The level below also
     * stands for "no signal" and "unknown", as with airplane mode, so it says nothing.
     */
    const val WEAK_SIGNAL = 1

    /** [signalLevel] is asked only for the mobile network. */
    fun of(place: SystemPlace, phone: PhoneState, signalLevel: () -> Int?): List<NowHint> = when {
        place.part == SystemPart.SCREEN -> screen(phone)
        place.part == SystemPart.CELL || place.component in setOf("mobile_radio", "modem") -> cell(signalLevel())
        place.component == "ambient_display" -> listOfNotNull(NowHint.AlwaysOn.takeIf { phone.alwaysOn == true })
        else -> emptyList()
    }

    private fun cell(level: Int?) = listOfNotNull(level?.takeIf { it == WEAK_SIGNAL }?.let(NowHint::WeakSignal))

    private fun screen(phone: PhoneState): List<NowHint> = listOfNotNull(
        // With automatic brightness the stored value need not be the one the screen has.
        phone.brightnessShare?.takeIf { phone.brightnessAuto == false && it >= TipLimits.BRIGHT_FROM }
            ?.let { NowHint.Bright((it * 100).toInt()) },
        phone.peakRefreshHz?.let { minOf(it, phone.maxRefreshHz ?: it) }?.takeIf { it >= TipLimits.REFRESH_FROM_HZ }
            ?.let { NowHint.FastRefresh(Math.round(it).toInt()) },
    )
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.tips

/** The values behind the tips; every value names where it comes from. */
object TipLimits {
    private const val MINUTE_MS = 60L * 1000
    const val HOUR_MS = 60 * MINUTE_MS
    const val DAY_MS = 24 * HOUR_MS

    // Derived by Metron: the use is that of the last four weeks, and a week of it is needed (as AdviceLimits).
    const val USE_DAYS = 28
    const val MIN_USE_DAYS = 7

    // Derived by Metron: below 1 % of the battery per day a saving is not worth naming.
    const val WORTH_NAMING_PERCENT = 1.0

    // DXOMARK, 2022/23: about 36 mA with the always-on display, about 10 mA idle.
    const val ALWAYS_ON_MA = 36.0 - 10.0

    // Derived by Metron: the always-on display goes dark in a pocket or face down.
    const val ALWAYS_ON_LOW_PART = 0.5

    // Both sources compared with 120 Hz, so nothing is said about 90 Hz; displays report 120 Hz as a little less.
    const val REFRESH_FROM_HZ = 119.0

    // Preprint arXiv 2604.25587v1: 30 to 60 Hz +3.7 %, 30 to 120 Hz +10.8 %.
    const val REFRESH_LOW_SHARE = 1 - 1.037 / 1.108

    // Tom's Guide, 2020: 9 h 13 min at 120 Hz, 11 h 58 min at 60 Hz.
    const val REFRESH_HIGH_SHARE = 1 - (9 * 60 + 13) / (11 * 60 + 58.0)

    // Preprint arXiv 2604.25587v1: 1.4 % overall.
    const val DARK_LOW_SHARE = 0.014

    // Purdue University, 2021: up to 9 % at 30 to 50 % brightness.
    const val DARK_HIGH_SHARE = 0.09

    // Derived by Metron: brightness is named from three quarters, and half is suggested.
    const val BRIGHT_FROM = 0.75
    const val BRIGHT_SUGGESTED = 0.5

    // Preprint arXiv 2604.25587v1: energy against 0 % brightness, +46 % at 50 % and +86.5 % at 100 %.
    const val ENERGY_AT_HALF = 1.46
    const val ENERGY_AT_FULL = 1.865

    // Derived by Metron: the lower end is half of what the preprint's estimate gives.
    const val BRIGHTNESS_LOW_PART = 0.5

    // Derived by Metron: a timeout up to 2 minutes is short, and under 1 h of screen time it matters little.
    const val LONG_TIMEOUT_MS = 2 * MINUTE_MS
    const val TIMEOUT_MIN_SCREEN_MS = HOUR_MS

    // Derived by Metron: two weeks before and one after at least, four weeks on each side at most.
    const val MIN_DAYS_BEFORE = 14
    const val MIN_DAYS_AFTER = 7
    const val FOLLOW_DAYS = 28

    // Derived by Metron: "no difference" needs an interval of at most 1 percentage point to each side.
    const val NO_DIFFERENCE_HALF_WIDTH = 1.0
}

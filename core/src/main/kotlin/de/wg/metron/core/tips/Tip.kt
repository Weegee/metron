// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.tips

import de.wg.metron.core.advice.Evidence
import de.wg.metron.core.advice.Proof
import java.time.LocalDate

private const val PREPRINT = "Preprint, Galaxy S23 Ultra, 2026, https://arxiv.org/html/2604.25587v1"

/**
 * A setting of the phone that Metron can suggest. Every kind states its [evidence]. [measurable]: whether the days after
 * the change can show a saving.
 */
enum class TipKind(val evidence: Evidence, val measurable: Boolean = true) {
    ALWAYS_ON_DISPLAY(
        proven(
            "DXOMARK; iPhone 14 Pro Max, Pixel 7 Pro, Galaxy S22 Ultra, Xiaomi 12S Ultra; 2022/23, " +
                "https://www.dxomark.com/always-on-display-how-does-it-affect-battery-life/",
        ),
    ),
    REFRESH_RATE(
        proven(
            "$PREPRINT; Tom's Guide, read at Android Central, Galaxy S20 Ultra, 2020, " +
                "https://www.androidcentral.com/samsung-galaxy-s20-ultras-120hz-display-big-drain-battery",
        ),
    ),
    BRIGHTNESS(proven(PREPRINT)),
    DARK_THEME(
        proven(
            "Purdue University; Pixel 2, Moto Z3, Pixel 4, Pixel 5; 2021, " +
                "https://www.purdue.edu/newsroom/releases/2021/Q3/dark-mode-may-not-save-your-phones-battery-life-" +
                "as-much-as-you-think,-but-there-are-a-few-silver-linings.html; $PREPRINT",
        ),
    ),
    /** Not measurable: it saves by a shorter screen time, which cannot be told from using the phone less. */
    SCREEN_TIMEOUT(Evidence.NOT_PROVEN, measurable = false),
    WIFI_SCAN(Evidence.NOT_PROVEN),
    BLUETOOTH_SCAN(Evidence.NOT_PROVEN),
}

private fun proven(source: String) = Evidence(Proof.PROVEN, source)

/** The settings as read from Android; null: not readable. */
data class PhoneState(
    val alwaysOn: Boolean?,
    /** The setting, or the highest mode the display uses. */
    val peakRefreshHz: Double?,
    /** The highest rate the display can do. */
    val maxRefreshHz: Double?,
    /** From 0 to 1. */
    val brightnessShare: Double?,
    val brightnessAuto: Boolean?,
    val darkTheme: Boolean?,
    /** Null: unknown. */
    val oled: Boolean?,
    val screenTimeoutMs: Long?,
    val wifiScanAlways: Boolean?,
    val bluetoothScanAlways: Boolean?,
)

/** The use on one day, as in the daily values of the app; null: not known. */
data class UseDay(
    val day: LocalDate,
    val lengthMs: Long,
    val screenOnMs: Long?,
    val screenOffMs: Long?,
    val screenMah: Double?,
    val dischargeMah: Long?,
    val baseMah: Double?,
)

/** Percent of the battery per day. */
data class Saving(val lowPercent: Double, val highPercent: Double)

/** [saving] is null when no measurement shows how much the kind saves. */
data class Tip(val kind: TipKind, val saving: Saving?) {
    init {
        require(saving == null || kind.evidence.proof == Proof.PROVEN) { "only a proven tip names a saving" }
    }
}

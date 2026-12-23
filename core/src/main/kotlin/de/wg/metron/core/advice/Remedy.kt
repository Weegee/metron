// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

import de.wg.metron.core.analysis.FindingKind

/** A page of Android's settings where the person can do what a recommendation says. */
enum class FixPage { APP_BATTERY, APP_DATA, APP_INFO, WIFI_CALLING, NETWORK }

/** What Metron can change about one app. */
enum class Setting { BACKGROUND_USE, BACKGROUND_DATA }

/** UNRESTRICTED: exempt from battery optimisation; only [Setting.BACKGROUND_USE] knows it. */
enum class SettingState { UNRESTRICTED, ALLOWED, RESTRICTED }

private fun pageOf(cause: Metric): FixPage = when (cause) {
    Metric.CPU, Metric.WAKELOCK, Metric.SERVICE, Metric.GPS -> FixPage.APP_INFO
    Metric.BACKGROUND_DATA -> FixPage.APP_DATA
    Metric.WAKEUPS, Metric.JOBS, Metric.WIFI_SCANS, Metric.POWER, Metric.POWER_SHARE -> FixPage.APP_BATTERY
    Metric.WEAK_SIGNAL -> FixPage.WIFI_CALLING
    Metric.RADIO -> FixPage.NETWORK
}

val Advice.page: FixPage
    get() = when (kind) {
        AdviceKind.UNINSTALL -> FixPage.APP_INFO
        AdviceKind.OPTIMISE -> FixPage.APP_BATTERY
        else -> pageOf(cause)
    }

/** The change that is the recommendation itself; null where only the person can act. */
val Advice.setting: Setting?
    get() = when {
        // Metron cannot uninstall, and it does not end an exemption from battery optimisation.
        kind == AdviceKind.UNINSTALL || kind == AdviceKind.OPTIMISE -> null
        page == FixPage.APP_BATTERY -> Setting.BACKGROUND_USE
        page == FixPage.APP_DATA -> Setting.BACKGROUND_DATA
        else -> null
    }

/** The change that keeps it from coming back, where the recommendation is to stop the app. */
val Advice.laterSetting: Setting? get() = if (kind == AdviceKind.STOP) Setting.BACKGROUND_USE else null

/**
 * Whether the days after the action can show a change. Calls over Wi-Fi do not change the reception, and an amount that
 * is nothing on most days cannot get smaller in the middle value.
 */
val Advice.measurable: Boolean get() = rule != Rule.WEAK_SIGNAL && rate > 0

/** The page that fits a finding without a recommendation. */
val FindingKind.page: FixPage get() = pageOf(AdviceRules.metricOf(this))

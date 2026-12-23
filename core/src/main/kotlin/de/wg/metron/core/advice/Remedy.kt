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

val Advice.page: FixPage get() = pageOf(cause)

/** The change that is the recommendation itself; null where only the person can act. */
val Advice.setting: Setting? get() = when (page) {
    FixPage.APP_BATTERY -> Setting.BACKGROUND_USE
    FixPage.APP_DATA -> Setting.BACKGROUND_DATA
    else -> null
}

/** The change that keeps it from coming back, where the recommendation is to stop the app. */
val Advice.laterSetting: Setting? get() =
    if (cause == Metric.CPU || cause == Metric.WAKELOCK) Setting.BACKGROUND_USE else null

/** The page that fits a finding without a recommendation. */
val FindingKind.page: FixPage get() = pageOf(AdviceRules.metricOf(this))

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.export

import android.content.Context
import de.wg.metron.R
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.PowerSource
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.Range
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.export.Column
import de.wg.metron.core.export.ExportText
import java.util.Locale

/** The texts of the Markdown report from the app's string catalogs, in the app's language. */
class AndroidExportText(private val context: Context) : ExportText {
    override val locale: Locale get() = context.resources.configuration.locales[0]
    private fun s(id: Int, vararg args: Any): String = context.getString(id, *args)

    override fun title() = s(R.string.export_title)
    override fun range(range: Range) = s(when (range) {
        Range.SINCE_CHARGE -> R.string.export_range_since_charge
        Range.LAST_24H -> R.string.export_range_24h
        Range.LAST_10_DAYS -> R.string.export_range_10_days
    })
    override fun period(from: String, to: String) = s(R.string.export_period, from, to)
    override fun levels(from: Int, to: Int) = s(R.string.export_levels, from, to)
    override fun drainPerHour(value: String) = s(R.string.export_drain_per_hour, value)
    override fun findingCount(count: Int) = context.resources.getQuantityString(R.plurals.export_finding_count, count, count)
    override fun powerNote(source: PowerSource) =
        s(if (source == PowerSource.CHECKIN) R.string.export_power_estimates else R.string.export_power_on_battery)
    override fun findingsHeading() = s(R.string.export_findings_heading)
    override fun noFindings() = s(R.string.export_no_findings)
    override fun findingKind(kind: FindingKind) = s(when (kind) {
        FindingKind.BACKGROUND_CPU -> R.string.export_finding_background_cpu
        FindingKind.STUCK_WAKELOCK -> R.string.export_finding_stuck_wakelock
        FindingKind.LONG_WAKELOCKS -> R.string.export_finding_long_wakelocks
        FindingKind.FREQUENT_WAKEUPS -> R.string.export_finding_frequent_wakeups
        FindingKind.WIFI_SCANS -> R.string.export_finding_wifi_scans
        FindingKind.FREQUENT_JOBS -> R.string.export_finding_frequent_jobs
        FindingKind.BACKGROUND_GPS -> R.string.export_finding_background_gps
        FindingKind.MODEM_ACTIVE -> R.string.export_finding_modem_active
        FindingKind.LONG_FOREGROUND_SERVICE -> R.string.export_finding_long_foreground_service
        FindingKind.BACKGROUND_DATA -> R.string.export_finding_background_data
    })
    override fun findingLine(subject: String, kind: String, value: String, limit: String, source: String) =
        s(R.string.export_finding_line, subject, kind, value, limit, source)
    override fun sourceDerived() = s(R.string.export_source_derived)
    override fun systemSubject() = s(R.string.export_system_subject)
    override fun appsHeading() = s(R.string.export_apps_heading)
    override fun noApps() = s(R.string.export_no_apps)
    override fun column(column: Column) = s(when (column) {
        Column.APP -> R.string.export_column_app
        Column.SHARE -> R.string.export_column_share
        Column.ON_SCREEN -> R.string.export_column_on_screen
        Column.BACKGROUND -> R.string.export_column_background
        Column.CPU -> R.string.export_column_cpu
        Column.WAKELOCKS -> R.string.export_column_wakelocks
        Column.WAKEUPS -> R.string.export_column_wakeups
        Column.MOBILE_DATA -> R.string.export_column_mobile_data
        Column.PART -> R.string.export_column_part
        Column.ACTIVE -> R.string.export_column_active
    })
    override fun notAvailable() = s(R.string.export_not_available)
    override fun sharesPending() = s(R.string.shares_pending)
    override fun unattributed(drained: String, estimated: String, rest: String, noCpu: Boolean) =
        s(R.string.export_unattributed_sum, drained, estimated, rest) + " " +
            s(if (noCpu) R.string.rest_harmless_no_cpu else R.string.rest_harmless)
    override fun noCpu(unattributed: Boolean) =
        s(R.string.no_cpu) + if (unattributed) " " + s(R.string.no_cpu_unattributed) else ""
    override fun notYet() = s(R.string.export_not_yet)
    override fun systemHeading() = s(R.string.export_system_heading)
    override fun systemPart(part: SystemPart) = s(when (part) {
        SystemPart.SCREEN -> R.string.export_part_screen
        SystemPart.CELL -> R.string.export_part_cell
        SystemPart.WIFI -> R.string.export_part_wifi
        SystemPart.BLUETOOTH -> R.string.export_part_bluetooth
        SystemPart.GNSS -> R.string.export_part_gnss
        SystemPart.IDLE -> R.string.export_part_idle
        SystemPart.ANDROID_SYSTEM -> R.string.export_part_android_system
        SystemPart.OTHER -> R.string.export_part_other
        SystemPart.UNATTRIBUTED -> R.string.export_part_unattributed
    })
    override fun batteryHeading() = s(R.string.export_battery_heading)
    override fun cycles(count: Int) = context.resources.getQuantityString(R.plurals.export_cycles, count, count)
    override fun temperature(celsius: String) = s(R.string.export_temperature, celsius)
    override fun capacity(mah: String) = s(R.string.export_capacity, mah)
    override fun batteryUnknown() = s(R.string.export_battery_unknown)
    override fun accessHeading() = s(R.string.export_access_heading)
    override fun level(level: Level) = s(when (level) {
        Level.BASIC -> R.string.export_level_basic
        Level.USAGE -> R.string.export_level_usage
        Level.DEEP -> R.string.export_level_deep
    })
    override fun deepSource(source: String) = s(if (source == "SHIZUKU") R.string.export_source_shizuku else R.string.export_source_adb)
    override fun accessLine(level: String, source: String) = s(R.string.export_access_line, level, source)
    override fun footer(version: String, generatedAt: String) = s(R.string.export_footer, version, generatedAt)
    override fun hoursMinutes(hours: Long, minutes: Long) = s(R.string.export_hours_minutes, hours, minutes)
    override fun minutes(minutes: Long) = s(R.string.export_minutes, minutes)
    override fun megabytes(value: String) = s(R.string.export_megabytes, value)
    override fun percent(value: String) = s(R.string.export_percent, value)
    override fun perHour(value: String) = s(R.string.export_per_hour, value)
}

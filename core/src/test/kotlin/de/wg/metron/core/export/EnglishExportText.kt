// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.export

import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.PowerSource
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.Range
import de.wg.metron.core.analysis.SystemPart
import java.util.Locale

/** English texts for core tests; the app takes the same texts from values/strings.xml. */
object EnglishExportText : ExportText {
    override val locale: Locale = Locale.ENGLISH
    override fun title() = "Metron report"
    override fun range(range: Range) = when (range) {
        Range.SINCE_CHARGE -> "Since the last charge"
        Range.LAST_24H -> "Last 24 hours"
        Range.LAST_10_DAYS -> "Last 10 days"
    }
    override fun period(from: String, to: String) = "$from to $to"
    override fun levels(from: Int, to: Int) = "battery $from % to $to %"
    override fun drainPerHour(value: String) = "$value % per hour"
    override fun findingCount(count: Int) = if (count == 1) "1 finding" else "$count findings"
    override fun powerNote(source: PowerSource) = "Shares cover time on battery."
    override fun findingsHeading() = "Findings"
    override fun noFindings() = "No findings in this period."
    override fun findingKind(kind: FindingKind) = kind.name.lowercase().replace('_', ' ')
    override fun findingLine(subject: String, kind: String, value: String, limit: String, source: String) =
        "$subject: $kind $value, limit $limit ($source)"
    override fun sourceDerived() = "derived by Metron from documented cases"
    override fun systemSubject() = "System"
    override fun appsHeading() = "Apps"
    override fun noApps() = "No app data in this period."
    override fun column(column: Column) = when (column) {
        Column.APP -> "App"
        Column.SHARE -> "Share"
        Column.ON_SCREEN -> "On screen"
        Column.BACKGROUND -> "Background"
        Column.CPU -> "CPU"
        Column.WAKELOCKS -> "Wakelocks"
        Column.WAKEUPS -> "Wake-ups"
        Column.MOBILE_DATA -> "Mobile data"
        Column.PART -> "Part"
        Column.ACTIVE -> "Active"
    }
    override fun notAvailable() = "n/a (needs adb or Shizuku)"
    override fun sharesPending() = "Not enough time on battery for shares yet"
    override fun unattributed(drained: String, estimated: String, rest: String, noCpu: Boolean) =
        "Not attributed: $drained mAh measured - $estimated mAh estimated = $rest mAh." +
            if (noCpu) " Apps with a busy processor can partly be in it." else ""
    override fun noCpu(unattributed: Boolean) =
        "Android does not estimate here how much battery the apps’ computing takes." +
            if (unattributed) " That battery use is part of “Not attributed”." else ""
    override fun notYet() = "n/a yet"
    override fun systemHeading() = "System"
    override fun systemPart(part: SystemPart) = part.name.lowercase()
    override fun batteryHeading() = "Battery"
    override fun cycles(count: Int) = "Charge cycles: $count"
    override fun temperature(celsius: String) = "Temperature: $celsius °C"
    override fun capacity(mah: String) = "Estimated capacity: $mah mAh"
    override fun batteryUnknown() = "No battery details."
    override fun accessHeading() = "Access"
    override fun level(level: Level) = level.name.lowercase()
    override fun deepSource(source: String) = "via $source"
    override fun accessLine(level: String, source: String) = "$level, $source"
    override fun footer(version: String, generatedAt: String) = "Metron $version, generated $generatedAt"
    override fun hoursMinutes(hours: Long, minutes: Long) = "$hours h $minutes min"
    override fun minutes(minutes: Long) = "$minutes min"
    override fun megabytes(value: String) = "$value MB"
    override fun percent(value: String) = "$value %"
    override fun perHour(value: String) = "$value per hour"
}

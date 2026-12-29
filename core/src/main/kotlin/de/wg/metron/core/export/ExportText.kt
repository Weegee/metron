// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.export

import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.PowerSource
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.Range
import de.wg.metron.core.analysis.SystemPart
import java.util.Locale

/** Columns of the tables in the Markdown report. */
enum class Column { APP, SHARE, ON_SCREEN, BACKGROUND, CPU, WAKELOCKS, WAKEUPS, MOBILE_DATA, PART, ACTIVE }

/**
 * Every text of the Markdown report, in the language of the app. The app implements it with its string
 * catalogs; core only arranges the pieces and formats numbers with [locale].
 */
interface ExportText {
    val locale: Locale
    fun title(): String
    fun range(range: Range): String
    /** "%1$s to %2$s": start and end of the period. */
    fun period(from: String, to: String): String
    /** "battery %1$d % to %2$d %". */
    fun levels(from: Int, to: Int): String
    /** "%1$s % per hour". */
    fun drainPerHour(value: String): String
    /** "N finding(s)". */
    fun findingCount(count: Int): String
    /** One sentence on what the shares cover, by where they come from. */
    fun powerNote(source: PowerSource): String
    fun findingsHeading(): String
    fun noFindings(): String
    fun findingKind(kind: FindingKind): String
    /** "%1$s: %2$s %3$s, limit %4$s (%5$s)": app, kind, value, limit, source. */
    fun findingLine(subject: String, kind: String, value: String, limit: String, source: String): String
    /** Source of a limit that Metron derived from documented cases. */
    fun sourceDerived(): String
    /** Name of the whole system as the subject of a finding. */
    fun systemSubject(): String
    fun appsHeading(): String
    fun noApps(): String
    fun column(column: Column): String
    /** "n/a (needs adb or Shizuku)". */
    fun notAvailable(): String
    /** One sentence: too little time on battery for shares. */
    fun sharesPending(): String
    /** Android estimates no computing; [unattributed]: what it takes is in "Not attributed". */
    fun noCpu(unattributed: Boolean): String
    /**
     * How "Not attributed" comes about, in mAh: [drained] - [estimated] = [rest], and what is not behind it. With [noCpu]
     * an app that keeps the processor busy can partly be in it.
     */
    fun unattributed(drained: String, estimated: String, rest: String, noCpu: Boolean): String
    /** "n/a yet", in the share column of such a report. */
    fun notYet(): String
    fun systemHeading(): String
    fun systemPart(part: SystemPart): String
    fun batteryHeading(): String
    fun cycles(count: Int): String
    /** "Temperature: %1$s °C". */
    fun temperature(celsius: String): String
    /** "Estimated capacity: %1$s mAh". */
    fun capacity(mah: String): String
    fun batteryUnknown(): String
    fun accessHeading(): String
    fun level(level: Level): String
    /** "via adb" or "via Shizuku". */
    fun deepSource(source: String): String
    /** "%1$s: %2$s": level and the way to it. */
    fun accessLine(level: String, source: String): String
    /** "Metron %1$s, generated %2$s". */
    fun footer(version: String, generatedAt: String): String
    /** "%1$d h %2$d min". */
    fun hoursMinutes(hours: Long, minutes: Long): String
    /** "%1$d min". */
    fun minutes(minutes: Long): String
    /** "%1$s MB". */
    fun megabytes(value: String): String
    /** "%1$s %". */
    fun percent(value: String): String
    /** "%1$s per hour". */
    fun perHour(value: String): String
}

/** Facts of the battery and the access that are not part of the report. */
data class ExportFacts(
    val cycleCount: Int? = null,
    val temperatureDeciC: Int? = null,
    val capacityMah: Long? = null,
    /** ADB_GRANT or SHIZUKU. */
    val deepSource: String? = null,
)

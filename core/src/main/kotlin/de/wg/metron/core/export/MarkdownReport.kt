// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.export

import de.wg.metron.core.analysis.AppReport
import de.wg.metron.core.analysis.Finding
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.Report
import de.wg.metron.core.analysis.restSum
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The report as Markdown, for a person or a chat: result line first, then findings, apps and the rest. */
object MarkdownReport {
    private val SOURCES = mapOf(
        FindingKind.STUCK_WAKELOCK to "https://developer.android.com/topic/performance/vitals/wakelock",
        FindingKind.LONG_WAKELOCKS to "https://developer.android.com/topic/performance/vitals/wakelock",
        FindingKind.FREQUENT_WAKEUPS to "https://developer.android.com/topic/performance/vitals/wakeup",
        FindingKind.WIFI_SCANS to "https://developer.android.com/topic/performance/vitals/bg-wifi",
        FindingKind.FREQUENT_JOBS to "https://developer.android.com/topic/performance/power/battery-historian",
    )
    private val MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun render(
        report: Report, text: ExportText, version: String, nowMs: Long, zone: ZoneId, facts: ExportFacts = ExportFacts(),
    ): String {
        val f = Formats(text)
        val out = StringBuilder()
        out.append("# ").append(text.title()).append("\n\n")
        out.append(summary(report, text, f, zone)).append("\n\n")
        report.powerSource?.let { out.append(text.powerNote(it)).append("\n\n") }
        if (report.sharesPending) out.append(text.sharesPending()).append("\n\n")
        if (report.noCpu) out.append(text.noCpu(report.cpuUnattributed)).append("\n\n")

        out.append("## ").append(text.findingsHeading()).append("\n\n")
        if (report.findings.isEmpty()) out.append(text.noFindings()).append('\n')
        for (finding in report.findings) out.append("- ").append(findingLine(finding, text, f)).append('\n')

        out.append("\n## ").append(text.appsHeading()).append("\n\n")
        if (report.apps.isEmpty()) {
            out.append(text.noApps()).append('\n')
        } else {
            val columns = listOf(Column.APP, Column.SHARE, Column.ON_SCREEN, Column.BACKGROUND, Column.CPU,
                Column.WAKELOCKS, Column.WAKEUPS, Column.MOBILE_DATA)
            table(out, columns.map(text::column), report.apps.map { appRow(it, noShare(report, text), text, f) })
        }

        if (report.system.isNotEmpty()) {
            out.append("\n## ").append(text.systemHeading()).append("\n\n")
            table(out, listOf(Column.PART, Column.SHARE, Column.ACTIVE).map(text::column), report.system.map { s ->
                listOf(text.systemPart(s.part), s.sharePercent?.let(f::share) ?: noShare(report, text),
                    s.activeMs?.let(f::duration) ?: "")
            })
            restSum(report.drainedMah, report.system)?.let {
                fun mah(value: Long) = f.number(value.toDouble(), 0)
                out.append('\n').append(text.unattributed(mah(it.drainedMah), mah(it.estimatedMah), mah(it.restMah), report.noCpu)).append('\n')
            }
        }

        out.append("\n## ").append(text.batteryHeading()).append("\n\n")
        val battery = listOfNotNull(
            facts.cycleCount?.let(text::cycles),
            facts.temperatureDeciC?.let { text.temperature(f.number(it / 10.0, 1)) },
            facts.capacityMah?.let { text.capacity(f.number(it.toDouble(), 0)) },
        )
        if (battery.isEmpty()) out.append(text.batteryUnknown()).append('\n')
        for (line in battery) out.append("- ").append(line).append('\n')

        out.append("\n## ").append(text.accessHeading()).append("\n\n")
        val level = text.level(report.level)
        out.append(facts.deepSource?.let { text.accessLine(level, text.deepSource(it)) } ?: level).append("\n\n")

        out.append("---\n\n")
        out.append(text.footer(version, Instant.ofEpochMilli(nowMs).atZone(zone).toOffsetDateTime().toString())).append('\n')
        return out.toString()
    }

    private fun summary(report: Report, text: ExportText, f: Formats, zone: ZoneId): String {
        val period = text.period(MINUTE.format(Instant.ofEpochMilli(report.fromMs).atZone(zone)),
            MINUTE.format(Instant.ofEpochMilli(report.toMs).atZone(zone)))
        val first = report.levelCurve.firstOrNull()
        val last = report.levelCurve.lastOrNull()
        val parts = listOfNotNull(
            if (first != null && last != null && report.levelCurve.size > 1) text.levels(first.levelPercent, last.levelPercent) else null,
            report.drainPercentPerHour?.let { text.drainPerHour(f.number(it, 2)) },
            text.findingCount(report.findings.size),
        )
        return "${text.range(report.range)}, $period: ${parts.joinToString(", ")}."
    }

    private fun findingLine(finding: Finding, text: ExportText, f: Formats): String {
        val subject = if (finding.subject == "system") text.systemSubject() else finding.subject
        val (value, limit) = when (finding.kind) {
            FindingKind.FREQUENT_WAKEUPS, FindingKind.WIFI_SCANS, FindingKind.FREQUENT_JOBS ->
                text.perHour(f.number(finding.value, 1)) to text.perHour(f.number(finding.threshold, 0))
            FindingKind.MODEM_ACTIVE -> f.share(finding.value * 100) to f.share(finding.threshold * 100)
            FindingKind.BACKGROUND_DATA -> f.megabytes(finding.value) to f.megabytes(finding.threshold)
            else -> f.duration(finding.value.toLong()) to f.duration(finding.threshold.toLong())
        }
        return text.findingLine(subject, text.findingKind(finding.kind), value, limit, SOURCES[finding.kind] ?: text.sourceDerived())
    }

    private fun noShare(report: Report, text: ExportText) = if (report.sharesPending) text.notYet() else text.notAvailable()

    private fun appRow(app: AppReport, noShare: String, text: ExportText, f: Formats): List<String> {
        val na = text.notAvailable()
        return listOf(
            app.key,
            app.sharePercent?.let(f::share) ?: noShare,
            f.duration(app.onScreenMs),
            app.backgroundMs?.let(f::duration) ?: na,
            app.cpuMs?.let(f::duration) ?: na,
            app.partialWakelockMs?.let(f::duration) ?: na,
            app.wakeupAlarms?.toString() ?: na,
            f.megabytes(app.mobileBytes.toDouble()),
        )
    }

    private fun table(out: StringBuilder, header: List<String>, rows: List<List<String>>) {
        out.append("| ").append(header.joinToString(" | ")).append(" |\n")
        out.append("|").append(header.indices.joinToString("|") { if (it == 0) " --- " else " ---: " }).append("|\n")
        for (row in rows) out.append("| ").append(row.joinToString(" | ") { it.replace("|", "\\|") }).append(" |\n")
    }

    private class Formats(private val text: ExportText) {
        fun number(value: Double, decimals: Int): String = String.format(text.locale, "%,.${decimals}f", value)
        fun share(percent: Double) = text.percent(number(percent, 1))
        fun megabytes(bytes: Double) = text.megabytes(number(bytes / 1_000_000, if (bytes < 10_000_000) 1 else 0))
        fun duration(ms: Long): String {
            val minutes = ms / 60_000
            return if (minutes >= 60) text.hoursMinutes(minutes / 60, minutes % 60) else text.minutes(minutes)
        }
    }
}

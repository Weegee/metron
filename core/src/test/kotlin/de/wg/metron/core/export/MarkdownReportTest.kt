// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.export

import de.wg.metron.core.analysis.Analysis
import de.wg.metron.core.analysis.AppReport
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.Range
import de.wg.metron.core.analysis.Report
import de.wg.metron.core.analysis.SnapshotData
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SystemReport
import de.wg.metron.core.analysis.deviceTotals
import de.wg.metron.core.analysis.uidTotals
import de.wg.metron.core.checkin.CheckinParser
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownReportTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val now = 1_766_400_000_000L

    private fun libRePods(): String {
        val block = javaClass.getResourceAsStream("/checkin/librepods.txt")!!.reader().use { CheckinParser.parse(it) }.current!!
        val device = block.deviceTotals()!!
        val time = device.windowStartClockMs + device.unpluggedMs
        val snapshot = SnapshotData(time, 76, false, false, Level.DEEP, device, block.uidTotals(), emptyList())
        val report = Analysis.report(listOf(snapshot), Range.SINCE_CHARGE, time)
        return MarkdownReport.render(report, EnglishExportText, "0.1.0", now, zone, ExportFacts(582, 301, 4_430, "ADB_GRANT"))
    }

    @Test
    fun startsWithTitleAndResultLine() {
        val lines = libRePods().lines()
        assertEquals("# Metron report", lines.first())
        val result = lines.drop(1).first { it.isNotBlank() }
        assertTrue(result, Regex("""\b\d+ findings?\b""").containsMatchIn(result))
        assertTrue(result, !result.contains("0 findings"))
    }

    @Test
    fun appTableListsLibRePods() {
        val md = libRePods()
        assertTrue(md.lines().any { it.startsWith("| me.kavishdevar.librepods |") })
        assertTrue(md.contains("| App | Share | On screen | Background | CPU | Wakelocks | Wake-ups | Mobile data |"))
        assertTrue(md.contains("Charge cycles: 582"))
        assertTrue(md.contains("Metron 0.1.0, generated 2025-12-22T"))
    }

    @Test
    fun missingComputingIsSaidAboveTheFindings() {
        val report = Report(Range.SINCE_CHARGE, now - 3_600_000, now, Level.DEEP, emptyList(), null, null, null, null, null,
            emptyList(), emptyList(), emptyList(), emptySet())
        fun render(r: Report) = MarkdownReport.render(r, EnglishExportText, "0.1.0", now, zone)
        assertTrue(!render(report).contains("computing"))
        val said = render(report.copy(noCpu = true))
        assertTrue(said, said.substringBefore("## ").contains(EnglishExportText.noCpu(false) + "\n"))
        val part = render(report.copy(noCpu = true, cpuUnattributed = true))
        assertTrue(part, part.substringBefore("## ").contains(EnglishExportText.noCpu(true)))
    }

    @Test
    fun theRestIsShownAsASumBelowTheSystemTable() {
        val system = listOf(
            SystemReport(SystemPart.SCREEN, 20.0, 60.0, null),
            SystemReport(SystemPart.UNATTRIBUTED, 70.0, 210.0, null),
        )
        val report = Report(Range.SINCE_CHARGE, now - 3_600_000, now, Level.DEEP, emptyList(), null, null, null, null, null,
            emptyList(), system, emptyList(), emptySet(), drainedMah = 300.0)
        fun render(r: Report) = MarkdownReport.render(r, EnglishExportText, "0.1.0", now, zone)
        val said = render(report)
        assertTrue(said, said.contains("\n\nNot attributed: 300 mAh measured - 90 mAh estimated = 210 mAh.\n"))
        assertTrue(!render(report.copy(system = system.take(1))).contains("Not attributed:"))
        // Without processor values the sentence after the sum has to say so.
        assertTrue(render(report.copy(noCpu = true)).contains("= 210 mAh. Apps with a busy processor can partly be in it.\n"))
    }

    @Test
    fun basicLevelShowsWhatIsMissing() {
        val app = AppReport("org.example.player", listOf("org.example.player"), null, null, 600_000, null, 0, null, null,
            null, null, null, null, null, 1_000_000, 0, 0)
        val report = Report(Range.LAST_24H, now - 3_600_000, now, Level.BASIC, emptyList(), null, null, null, null, null,
            listOf(app), emptyList(), emptyList(), emptySet())
        val row = MarkdownReport.render(report, EnglishExportText, "0.1.0", now, zone).lines()
            .first { it.startsWith("| org.example.player |") }.removePrefix("| ").removeSuffix(" |").split(" | ")
        // Columns: App, Share, On screen, Background, CPU, ...
        assertEquals("n/a (needs adb or Shizuku)", row[4])
    }
}

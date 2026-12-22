// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.export

import de.wg.metron.core.analysis.Analysis
import de.wg.metron.core.analysis.AppSlice
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.Range
import de.wg.metron.core.analysis.SnapshotData
import de.wg.metron.core.analysis.deviceTotals
import de.wg.metron.core.analysis.uidTotals
import de.wg.metron.core.checkin.CheckinParser
import java.time.ZoneId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonReportTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val appKeys = setOf("key", "packages", "sharePercent", "powerMah", "onScreenMs", "backgroundMs",
        "foregroundServiceMs", "cpuMs", "partialWakelockMs", "longestWakelockMs", "wakeupAlarms", "jobCount", "gpsMs",
        "wifiScansBackground", "mobileBytes", "wifiBytes", "mobileBackgroundBytes", "components")

    @Test
    fun deepReportReadsBack() {
        val block = javaClass.getResourceAsStream("/checkin/librepods.txt")!!.reader().use { CheckinParser.parse(it) }.current!!
        val device = block.deviceTotals()!!
        val time = device.windowStartClockMs + device.unpluggedMs
        val report = Analysis.report(
            listOf(SnapshotData(time, 76, false, false, Level.DEEP, device, block.uidTotals(), emptyList())), Range.SINCE_CHARGE, time,
        )
        val doc = Json.parseToJsonElement(JsonReport.render(report, "0.1.0", time, zone)).jsonObject
        assertEquals(1, doc["schema"]!!.jsonPrimitive.int)
        assertEquals("Metron", doc["app"]!!.jsonPrimitive.content)
        assertEquals("SINCE_CHARGE", doc["range"]!!.jsonPrimitive.content)
        assertTrue(doc["apps"] is JsonArray)
        for (app in doc["apps"]!!.jsonArray) assertEquals(appKeys, app.jsonObject.keys)
        assertTrue(doc["findings"]!!.jsonArray.isNotEmpty())
    }

    @Test
    fun saysWhySharesAreMissing() {
        val now = 1_766_400_000_000L
        val empty = Analysis.report(listOf(SnapshotData(now, 80, false, false, Level.USAGE, null, emptyList(), emptyList())),
            Range.LAST_24H, now)
        fun flags(pending: Boolean, noCpu: Boolean) = Json.parseToJsonElement(
            JsonReport.render(empty.copy(sharesPending = pending, noCpu = noCpu), "0.1.0", now, zone),
        ).jsonObject.let { it["sharesPending"]!!.jsonPrimitive.content to it["noCpu"]!!.jsonPrimitive.content }
        assertEquals("true" to "false", flags(pending = true, noCpu = false))
        assertEquals("false" to "true", flags(pending = false, noCpu = true))
    }

    @Test
    fun missingValuesAreNullNotLeftOut() {
        val now = 1_766_400_000_000L
        val slice = AppSlice("org.example.player", 600_000, 0, 1_000_000, 0, 0, 0)
        val report = Analysis.report(
            listOf(SnapshotData(now - 3_600_000, 90, false, false, Level.USAGE, null, emptyList(), emptyList()),
                SnapshotData(now, 80, false, false, Level.USAGE, null, emptyList(), listOf(slice))),
            Range.LAST_24H, now,
        )
        val doc = Json.parseToJsonElement(JsonReport.render(report, "0.1.0", now, zone)).jsonObject
        val app = doc["apps"]!!.jsonArray.single().jsonObject
        assertEquals(appKeys, app.keys)
        assertEquals(JsonNull, app["cpuMs"])
        assertEquals(JsonNull, doc["screenOffMs"])
        assertTrue(doc["generatedAt"]!!.jsonPrimitive.content.endsWith("+01:00"))
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.export

import de.wg.metron.core.analysis.Report
import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The report as JSON for scripts. Schema 1: field names are English, missing values are null and never left
 * out; later versions only add fields.
 */
object JsonReport {
    const val SCHEMA = 1
    private val json = Json { prettyPrint = true; encodeDefaults = true; explicitNulls = true }

    fun render(report: Report, version: String, nowMs: Long, zone: ZoneId): String {
        fun iso(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toOffsetDateTime().toString()
        val doc = JsonDoc(
            schema = SCHEMA, app = "Metron", version = version, generatedAt = iso(nowMs),
            range = report.range.name, from = iso(report.fromMs), to = iso(report.toMs), level = report.level.name,
            drainPercentPerHour = report.drainPercentPerHour, drainScreenOffPercentPerHour = report.drainScreenOffPercentPerHour,
            unpluggedMs = report.unpluggedMs, screenOnMs = report.screenOnMs, screenOffMs = report.screenOffMs,
            lockedFindingKinds = report.lockedFindingKinds.map { it.name }.sorted(),
            findings = report.findings.map {
                JsonFinding(it.kind.name, it.subject, it.value, it.threshold, it.windowMs, iso(it.since))
            },
            apps = report.apps.map {
                JsonApp(it.key, it.packages, it.sharePercent, it.powerMah, it.onScreenMs, it.backgroundMs,
                    it.foregroundServiceMs, it.cpuMs, it.partialWakelockMs, it.longestWakelockMs, it.wakeupAlarms,
                    it.jobCount, it.gpsMs, it.wifiScansBackground, it.mobileBytes, it.wifiBytes, it.mobileBackgroundBytes,
                    it.components)
            },
            system = report.system.map { JsonSystem(it.part.name, it.sharePercent, it.powerMah, it.activeMs, it.components) },
            levelCurve = report.levelCurve.map { JsonPoint(iso(it.timeMs), it.levelPercent, it.plugged, it.screenOn) },
            powerSource = report.powerSource?.name,
            sharesPending = report.sharesPending,
            noCpu = report.noCpu,
        )
        return json.encodeToString(JsonDoc.serializer(), doc) + "\n"
    }

    @Serializable
    private data class JsonDoc(
        val schema: Int, val app: String, val version: String, val generatedAt: String,
        val range: String, val from: String, val to: String, val level: String,
        val drainPercentPerHour: Double?, val drainScreenOffPercentPerHour: Double?,
        val unpluggedMs: Long?, val screenOnMs: Long?, val screenOffMs: Long?,
        val lockedFindingKinds: List<String>,
        val findings: List<JsonFinding>, val apps: List<JsonApp>, val system: List<JsonSystem>, val levelCurve: List<JsonPoint>,
        val powerSource: String?,
        val sharesPending: Boolean,
        val noCpu: Boolean,
    )

    @Serializable
    private data class JsonFinding(
        val kind: String, val subject: String, val value: Double, val threshold: Double, val windowMs: Long, val since: String,
    )

    @Serializable
    private data class JsonApp(
        val key: String, val packages: List<String>, val sharePercent: Double?, val powerMah: Double?,
        val onScreenMs: Long, val backgroundMs: Long?, val foregroundServiceMs: Long, val cpuMs: Long?,
        val partialWakelockMs: Long?, val longestWakelockMs: Long?, val wakeupAlarms: Long?, val jobCount: Long?,
        val gpsMs: Long?, val wifiScansBackground: Long?, val mobileBytes: Long, val wifiBytes: Long,
        val mobileBackgroundBytes: Long, val components: Map<String, Double>,
    )

    @Serializable
    private data class JsonSystem(
        val part: String, val sharePercent: Double?, val powerMah: Double?, val activeMs: Long?,
        val components: Map<String, Double>,
    )

    @Serializable
    private data class JsonPoint(val time: String, val levelPercent: Int, val plugged: Boolean, val screenOn: Boolean)
}

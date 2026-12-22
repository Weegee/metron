// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import de.wg.metron.core.analysis.Report
import de.wg.metron.core.export.ExportFacts
import de.wg.metron.core.export.ExportText
import de.wg.metron.core.export.JsonReport
import de.wg.metron.core.export.MarkdownReport
import de.wg.metron.store.SnapshotEntity
import de.wg.metron.store.SnapshotRepository
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class ExportFormat(val suffix: String, val mime: String) {
    MARKDOWN(".md", "text/markdown"),
    JSON(".json", "application/json"),
    RAW("-checkin.txt", "text/plain"),
}

/**
 * Writes one export to cacheDir/exports/ (removing older ones first) and shares it through a FileProvider.
 * Only on a tap; nothing is uploaded and no storage permission is needed.
 */
class ExportWriter(
    private val context: Context,
    private val text: ExportText = AndroidExportText(context),
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val directory: File get() = File(context.cacheDir, DIRECTORY)
    private val lastCheckin: File get() = File(context.filesDir, SnapshotRepository.LAST_CHECKIN_FILE)

    /** True when a checkin text exists, that is with deep values. */
    fun rawAvailable(): Boolean = lastCheckin.isFile && lastCheckin.length() > 0

    fun write(format: ExportFormat, report: Report, facts: ExportFacts = ExportFacts()): Uri {
        val now = clock()
        val zone = zone()
        val content = when (format) {
            ExportFormat.MARKDOWN -> MarkdownReport.render(report, text, version(), now, zone, facts)
            ExportFormat.JSON -> JsonReport.render(report, version(), now, zone)
            ExportFormat.RAW -> {
                check(rawAvailable()) { "no checkin text without deep values" }
                lastCheckin.readText()
            }
        }
        val dir = directory
        dir.listFiles()?.forEach { it.delete() }
        dir.mkdirs()
        val file = File(dir, "metron-" + NAME_TIME.format(Instant.ofEpochMilli(now).atZone(zone)) + format.suffix)
        // The copy is as old as its text, so that it can go with it.
        val textMs = if (format == ExportFormat.RAW) lastCheckin.lastModified() else 0
        file.writeText(content)
        if (textMs > 0) file.setLastModified(textMs)
        return FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)
    }

    fun shareIntent(uri: Uri, mime: String): Intent {
        val send = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun version(): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"

    companion object {
        const val DIRECTORY = "exports"
        const val AUTHORITY_SUFFIX = ".exports"
        private val NAME_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")

        /** Battery facts of a snapshot; capacity is estimated from charge counter and level. */
        fun facts(snapshot: SnapshotEntity?): ExportFacts = ExportFacts(
            cycleCount = snapshot?.cycleCount,
            temperatureDeciC = snapshot?.temperatureDeciC,
            capacityMah = snapshot?.let { s ->
                s.chargeCounterUah?.takeIf { s.levelPercent > 0 && it > 0 }?.let { it * 100 / s.levelPercent / 1000 }
            },
            deepSource = snapshot?.deepSource,
        )
    }
}

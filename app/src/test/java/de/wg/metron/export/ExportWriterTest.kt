// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import de.wg.metron.core.analysis.Analysis
import de.wg.metron.core.analysis.PowerSource
import de.wg.metron.core.analysis.Range
import de.wg.metron.store.SnapshotRepository
import java.io.File
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// The plain application: Metron's own starts a reading in the background, which clears raw exports without access.
@Config(application = android.app.Application::class)
class ExportWriterTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var now = 1_766_400_000_000L
    private val writer = ExportWriter(context, clock = { now }, zone = { ZoneId.of("Europe/Berlin") })
    private val report = Analysis.report(emptyList(), Range.LAST_24H, now)
    private val exports get() = File(context.cacheDir, "exports")

    @Before
    fun clean() {
        // FileProvider keeps its roots in a static cache, but Robolectric gives every test a new data folder.
        val cache = FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null)
        (cache as MutableMap<*, *>).clear()
        exports.deleteRecursively()
        File(context.filesDir, SnapshotRepository.LAST_CHECKIN_FILE).delete()
    }

    @Test
    fun writesIntoTheCacheAndReplacesTheLastExport() {
        val first = writer.write(ExportFormat.MARKDOWN, report)
        assertEquals("content", first.scheme)
        assertEquals("de.wg.metron.exports", first.authority)
        val name = exports.list()!!.single()
        assertTrue(name, Regex("""metron-\d{4}-\d{2}-\d{2}-\d{4}\.md""").matches(name))
        assertTrue(File(exports, name).readText().startsWith("# Metron report"))

        now += 2 * 60 * 1000
        writer.write(ExportFormat.JSON, report)
        assertEquals(listOf("metron-2025-12-22-1142.json"), exports.list()!!.toList())
    }

    @Test
    fun shareIntentGrantsRead() {
        val uri = writer.write(ExportFormat.MARKDOWN, report)
        val chooser = writer.shareIntent(uri, ExportFormat.MARKDOWN.mime)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/markdown", send.type)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertTrue(chooser.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun rawNeedsTheCheckinText() {
        assertFalse(writer.rawAvailable())
        File(context.filesDir, SnapshotRepository.LAST_CHECKIN_FILE).writeText("9,0,i,vers,36\n")
        assertTrue(writer.rawAvailable())
        File(context.filesDir, SnapshotRepository.LAST_CHECKIN_FILE).setLastModified(now - 60_000)
        writer.write(ExportFormat.RAW, report)
        assertEquals(now - 60_000, File(exports, exports.list()!!.single()).lastModified())
        assertEquals("9,0,i,vers,36\n", File(exports, exports.list()!!.single()).readText())
        assertTrue(exports.list()!!.single().endsWith("-checkin.txt"))
    }

    @Test
    fun theReportSaysWhatItsSharesAreOf() {
        fun text(source: PowerSource): String {
            writer.write(ExportFormat.MARKDOWN, report.copy(powerSource = source))
            return File(exports, exports.list()!!.single()).readText()
        }
        assertTrue(context.getString(R.string.export_power_on_battery) in text(PowerSource.USAGE))
        assertTrue(context.getString(R.string.export_power_estimates) in text(PowerSource.CHECKIN))
    }

    @Test
    @Config(qualifiers = "de")
    fun germanAppGivesAGermanReport() {
        writer.write(ExportFormat.MARKDOWN, report)
        assertTrue(File(exports, exports.list()!!.single()).readText().startsWith("# Metron-Bericht"))
    }
}

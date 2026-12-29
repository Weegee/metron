// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class GlossaryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun resources(language: String) = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) },
    ).resources

    @Test
    fun everyTermIsExplainedInBothLanguagesAndFoundByItsWords() {
        for (language in listOf("en", "de")) {
            val resources = resources(language)
            val matcher = TermMatcher.of(resources)
            for (term in GlossaryTerm.entries) {
                assertTrue("$language $term", resources.getString(term.title).isNotBlank())
                assertTrue("$language $term", resources.getString(term.meaning).length > 10)
                for (form in resources.getString(term.forms).split('|')) {
                    assertEquals("$language: '$form'", listOf(term), matcher.find(form).map { it.term })
                }
            }
        }
        for (term in GlossaryTerm.entries) {
            assertNotEquals("$term is not translated", resources("en").getString(term.meaning),
                resources("de").getString(term.meaning))
        }
    }

    /** Jargon that needs an explanation wherever a text uses it. A new technical word gets its line here. */
    private val jargon = listOf(
        "Wakelock", "Wakelocks", "Shizuku", "Prozessor", "Prozessors", "processor", "Kern", "Kerne", "core", "cores",
        "Arbeitsspeicher", "Hintergrund", "background", "Debugging", "debugging", "Entwickleroptionen",
        "developer options", "Sandbox", "Sensor", "Sensoren", "sensor", "sensors", "Modem", "Kapazität", "capacity",
        "Ladezyklen", "cycles", "mAh", "Play-Dienste", "Play services", "Vordergrunddienst", "foreground service",
        "Standort", "location", "Mobilfunk", "Jobs", "jobs", "Syncs", "Weckalarm", "Weckalarme", "Bildwiederholrate",
        "refresh rate", "Kernel", "kernel", "API", "Root", "Firmware", "Cache", "Bugreport", "bugreport",
    )

    /** Acronyms everyone knows, names of licences and labs, and names that stand on Android's own screens. */
    private val everyday = setOf("SIM", "PIN", "SMS", "MB", "OS", "ID", "KI", "AI", "GPL", "SPDX", "MIUI", "SDK", "DXOMARK")

    @Test
    fun everyTechnicalWordOfTheTextsIsInTheGlossary() {
        val names = R.string::class.java.fields.filterNot { it.name.startsWith("forms_") }
        val missing = sortedSetOf<String>()
        for (language in listOf("en", "de")) {
            val resources = resources(language)
            val matcher = TermMatcher.of(resources)
            for (field in names) {
                if (!field.name.matches(Regex("[a-z].*"))) continue
                val text = runCatching { resources.getString(field.getInt(null)) }.getOrNull() ?: continue
                val found = matcher.find(text)
                val words = jargon.flatMap { word ->
                    Regex("(?<![\\p{L}\\p{N}-])${Regex.escape(word)}(?![\\p{L}\\p{N}-])").findAll(text).toList()
                } + Regex("(?<![\\p{L}\\p{N}])\\p{Lu}{2,}(?![\\p{L}\\p{N}])").findAll(text).toList()
                for (word in words) {
                    if (word.value in everyday || matcher.find(word.value).isNotEmpty()) continue
                    if (found.none { word.range.first >= it.start && word.range.last < it.end }) {
                        missing += "$language ${field.name}: ${word.value}"
                    }
                }
            }
        }
        assertEquals(emptySet<String>(), missing)
    }

    @Test
    fun onlyTheFirstPlaceInAParagraphAndOnlyWholeWordsAreMarked() {
        val matcher = TermMatcher.of(resources("de"))
        val text = "Weckalarme und Weckalarm.\nWeckalarm, Kernobst, USB-Debugging."
        assertEquals(
            listOf("Weckalarme", "Weckalarm", "USB-Debugging"),
            matcher.find(text).map { text.substring(it.start, it.end) },
        )
        assertEquals(emptyList<TermMatch>(), matcher.find("Weckalarm", setOf(GlossaryTerm.WAKE_UP)))
    }
}

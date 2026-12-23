// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The pictures of README and fastlane, 1080 x 2400 with invented apps. `make screenshots` records them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-rUS-w432dp-h960dp-notnight-400dpi")
class StoreScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() = TimeZone.setDefault(TimeZone.getTimeZone(UiFixtures.zone))

    private fun shoot(name: String, content: @Composable () -> Unit) {
        compose.setContent { MetronTheme(dark = false) { CompositionLocalProvider(LocalAppIcons provides DrawnIcons) { content() } } }
        compose.onRoot().captureRoboImage("build/outputs/screenshots/$name.png")
    }

    /** Neutral names: a public picture must not blame an app that exists. */
    private val neutral = mapOf(
        "org.example.pods" to "Earbuds", "org.example.music" to "Music", "org.example.browser" to "Browser",
        "org.example.chat" to "Messenger", "org.example.push" to "Push service", "org.example.maps" to "Maps",
        "org.example.store" to "App store",
    )

    /** 142 min of CPU in this period is a notice in the app, not a warning. */
    private fun List<FindingUi>.renamed() = map { it.copy(name = neutral[it.key] ?: it.name, strong = false) }
    private fun StartUiState.renamed() =
        copy(apps = apps.neutral(), sectionApps = sectionApps?.neutral(), findings = findings.renamed(),
            advice = UiFixtures.advice.advice.map { a ->
                a.copy(name = neutral[a.advice.subject] ?: a.name, strong = false, finding = a.finding?.let { listOf(it).renamed().single() })
            },
            followed = UiFixtures.advice.followed.map { it.copy(name = neutral[it.subject] ?: it.name) },
            changes = UiFixtures.changed.changes.map { c ->
                val name = neutral[c.subject] ?: c.name
                c.copy(name = name, follow = c.follow?.copy(name = name))
            })

    private fun List<AppRow>.neutral() = map { it.copy(name = neutral[it.iconPackage] ?: it.name) }

    @Test
    fun everyListedAppHasANeutralName() {
        val shown = UiFixtures.deep.renamed().apps.filter { !it.androidService }.map { it.name }
        assertEquals(emptyList<String>(), shown - neutral.values.toSet())
        val advised = UiFixtures.deep.renamed().let { s -> s.advice.map { it.advice.subject to it.name } + s.followed.map { it.subject to it.name } +
            s.changes.map { it.subject to it.name } }
        assertEquals(emptyList<String>(), advised.filter { it.first != "system" }.map { it.second } - neutral.values.toSet())
    }

    @Test fun overview() = shoot("1_overview") { Overview(UiFixtures.deep.renamed()) }
    @Test fun history() = shoot("2_history") { History(UiFixtures.deepSelected.renamed()) }
    @Test fun findings() = shoot("3_findings") { Findings(UiFixtures.deep.renamed()) }
    @Test fun battery() = shoot("4_battery") { Battery(UiFixtures.deep.renamed()) }
    @Test fun app() = shoot("5_app") {
        val detail = UiFixtures.appAdvised
        val rows = detail.advice.rows.map { a ->
            a.copy(name = "Earbuds", strong = false, finding = a.finding?.let { listOf(it).renamed().single() })
        }
        AppDetailScreen(
            detail.copy(name = "Earbuds", findings = detail.findings.renamed(), advice = detail.advice.copy(rows = rows)),
            {}, {}, {},
        )
    }
}

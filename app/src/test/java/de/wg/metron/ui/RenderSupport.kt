// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.robolectric.RuntimeEnvironment

/** One cell of the render matrix: language, width, height, theme and font scale. */
data class Look(val lang: String, val widthDp: Int, val dark: Boolean = false, val fontScale: Float = 1f, val heightDp: Int = 800) {
    val name: String get() = "$lang-${widthDp}dp-${if (dark) "dark" else "light"}" + (if (fontScale != 1f) "-font${fontScale.toInt()}" else "") +
        (if (heightDp != 800) "-h$heightDp" else "")
}

val Matrix = listOf(
    Look("de", 360),
    Look("de", 360, dark = true),
    Look("en", 360),
    Look("de", 448),
    Look("de", 360, fontScale = 2f),
    Look("de", 360, heightDp = 2000),
)

fun ComposeContentTestRule.render(file: String, look: Look, content: @Composable () -> Unit) {
    RuntimeEnvironment.setQualifiers("${look.lang}-w${look.widthDp}dp-h${look.heightDp}dp-${if (look.dark) "night" else "notnight"}")
    RuntimeEnvironment.setFontScale(look.fontScale)
    setContent { MetronTheme(dark = look.dark) { content() } }
    onRoot().captureRoboImage("build/outputs/roborazzi/$file-${look.name}.png")
}

/** A sheet body as the bottom sheet draws it, for rendering sheet content alone. */
@Composable
fun Sheet(content: @Composable () -> Unit) =
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) { content() }

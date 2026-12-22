// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
    setContent { MetronTheme(dark = look.dark) { CompositionLocalProvider(LocalAppIcons provides DrawnIcons) { content() } } }
    onRoot().captureRoboImage("build/outputs/roborazzi/$file-${look.name}.png")
}

/** Invented icons for the invented apps: a coloured square with a white circle; LibrePods has none. */
object DrawnIcons : AppIcons {
    private val colors = listOf(0xFF1565C0, 0xFF2E7D32, 0xFF6A1B9A, 0xFFEF6C00, 0xFF00838F, 0xFFAD1457)
    private val made = HashMap<String, ImageBitmap>()

    override fun cached(packageName: String): ImageBitmap? = if (packageName == "org.example.pods") null else {
        made.getOrPut(packageName) {
            val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = colors[Math.floorMod(packageName.hashCode(), colors.size)].toInt()
            canvas.drawRoundRect(0f, 0f, 96f, 96f, 24f, 24f, paint)
            paint.color = android.graphics.Color.WHITE
            canvas.drawCircle(48f, 48f, 20f, paint)
            bitmap.asImageBitmap()
        }
    }
}

/** A sheet body as the bottom sheet draws it, for rendering sheet content alone. */
@Composable
fun Sheet(content: @Composable () -> Unit) =
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow) { content() }

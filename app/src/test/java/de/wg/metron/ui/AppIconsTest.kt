// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.app.Application
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.content.pm.PackageInfo
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.robolectric.annotation.GraphicsMode
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Icons come from the PackageManager once and then from memory; an app that is not installed has none. */
@RunWith(RobolectricTestRunner::class)
class AppIconsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @get:Rule
    val compose = createComposeRule()

    /** A list sorted anew gives the same place another app, and with it another icon. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aPlaceThatChangesItsAppChangesItsIcon() {
        val red = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }.asImageBitmap()
        val icons = object : AppIcons {
            override fun cached(packageName: String) = red.takeIf { packageName == "org.example.red" }
        }
        var app by mutableStateOf("org.example.red")
        compose.setContent { CompositionLocalProvider(LocalAppIcons provides icons) { AppIcon(app, "Name") } }
        fun corner() = compose.onRoot().captureToImage().toPixelMap()[20, 6].toArgb()
        assertEquals(Color.RED, corner())
        app = "org.example.other"
        compose.waitForIdle()
        // Without an icon of its own the first letter stands there, never the icon of the app before.
        assertNotEquals(Color.RED, corner())
    }

    @Test
    fun iconsAreReadOnceAndKept() {
        val pm = shadowOf(context.packageManager)
        pm.installPackage(PackageInfo().apply {
            packageName = "org.example.icon"
            applicationInfo = ApplicationInfo().apply { packageName = "org.example.icon" }
        })
        pm.setApplicationIcon("org.example.icon", ColorDrawable(Color.RED))
        val icons = PackageIcons(context)
        assertNull(icons.cached("org.example.icon"))
        val first = icons.load("org.example.icon")
        assertNotNull(first)
        assertSame(first, icons.cached("org.example.icon"))
        assertNull(icons.load("org.example.gone"))
    }
}

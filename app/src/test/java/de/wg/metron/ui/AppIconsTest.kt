// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.app.Application
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.content.pm.PackageInfo
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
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

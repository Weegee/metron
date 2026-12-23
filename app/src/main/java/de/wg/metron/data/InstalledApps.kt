// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import java.io.ByteArrayOutputStream

/** One installed app; [removable] when the person can uninstall it. */
data class InstalledApp(val uid: Int, val packageName: String, val label: String, val removable: Boolean)

/** What is installed now, so that an app keeps its name and icon after it is removed. */
class InstalledApps(context: Context, private val memory: PackageMemory = PackageMemory(context.applicationContext)) {
    private val app = context.applicationContext
    private val pm = app.packageManager

    /** Read from the package service only after a change: every label costs a look into another app. */
    fun read(): List<InstalledApp> {
        memory.refresh()
        return memory.of("installed") {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0)).map {
                InstalledApp(it.uid, it.packageName, pm.getApplicationLabel(it).toString(),
                    it.flags and ApplicationInfo.FLAG_SYSTEM == 0)
            }
        }
    }

    /**
     * Changes when an app is installed, updated or removed, or the language changes. Android's own count of changes
     * will not do: it also rises when an app only switches one of its parts on or off, which happens all the time.
     */
    fun state(): String {
        val installed = pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
            .map { it.packageName to it.lastUpdateTime }.toSet()
        return "${installed.hashCode()} ${PackageMemory.languages(app)}"
    }

    /** The icon as a small PNG; null when the package is gone. */
    fun icon(packageName: String): ByteArray? = try {
        val bitmap = pm.getApplicationIcon(packageName).toBitmap(ICON_PIXELS, ICON_PIXELS)
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private companion object {
        const val ICON_PIXELS = 96
    }
}

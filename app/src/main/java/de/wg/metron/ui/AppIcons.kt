// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import de.wg.metron.R
import de.wg.metron.core.analysis.SYSTEM_PACKAGE
import de.wg.metron.core.analysis.SystemPart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The icons of apps by package name. */
interface AppIcons {
    /** What is at hand without reading anything. */
    fun cached(packageName: String): ImageBitmap? = null

    /** May read from the system or the disk: never call it on the main thread. null when there is no icon. */
    fun load(packageName: String): ImageBitmap? = cached(packageName)

    object None : AppIcons
}

/** Icons from the PackageManager, kept in memory; [fallback] knows the icons of apps that are gone. */
class PackageIcons(context: Context, private val fallback: (String) -> ImageBitmap? = { null }) : AppIcons {
    private val app = context.applicationContext
    private val pixels = (ICON_DP * app.resources.displayMetrics.density).toInt()
    private val cache = object : LruCache<String, ImageBitmap>(CACHE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 / 1024
    }

    override fun cached(packageName: String): ImageBitmap? = cache.get(packageName)

    override fun load(packageName: String): ImageBitmap? {
        cache.get(packageName)?.let { return it }
        val icon = try {
            app.packageManager.getApplicationIcon(packageName).toBitmap(pixels, pixels).asImageBitmap()
        } catch (_: PackageManager.NameNotFoundException) {
            fallback(packageName)
        }
        return icon?.also { cache.put(packageName, it) }
    }

    private companion object {
        const val ICON_DP = 40
        const val CACHE_KB = 8 * 1024
    }
}

val LocalAppIcons = staticCompositionLocalOf<AppIcons> { AppIcons.None }

val SystemPart.symbol: Int
    get() = when (this) {
        SystemPart.SCREEN -> R.drawable.ic_part_screen
        SystemPart.CELL -> R.drawable.ic_part_cell
        SystemPart.WIFI -> R.drawable.ic_part_wifi
        SystemPart.BLUETOOTH -> R.drawable.ic_part_bluetooth
        SystemPart.GNSS -> R.drawable.ic_part_gps
        SystemPart.IDLE -> R.drawable.ic_part_idle
        SystemPart.ANDROID_SYSTEM -> R.drawable.ic_part_android
        SystemPart.OTHER -> R.drawable.ic_part_other
        SystemPart.UNATTRIBUTED -> R.drawable.ic_part_unknown
    }

/** The symbol of a part of the system in a circle. */
@Composable
fun PartSymbol(part: SystemPart, size: Dp = 40.dp) = Symbol(part.symbol, size, LocalChartColors.current.of(part))

@Composable
internal fun Symbol(drawable: Int, size: Dp, color: Color? = null) {
    val circle = if (color != null) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.secondaryContainer
    Box(Modifier.size(size).background(circle, CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(drawable), contentDescription = null, tint = color ?: MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(size * 0.6f))
    }
}

/**
 * The icon of an app, read off the main thread. Without one (a removed app nobody saw, a UID without a package) the
 * first letter of [name] stands in. It says nothing the name beside it does not, so screen readers skip it.
 */
@Composable
fun AppIcon(packageName: String?, name: String, size: Dp = 40.dp) {
    if (packageName == SYSTEM_PACKAGE) {
        Symbol(R.drawable.ic_part_android, size)
        return
    }
    val icons = LocalAppIcons.current
    // A list that is sorted anew hands this place to another app: without the key it would keep the icon of the last one.
    val bitmap = key(packageName, icons) {
        produceState(packageName?.let(icons::cached), packageName, icons) {
            if (value == null && packageName != null) value = withContext(Dispatchers.IO) { icons.load(packageName) }
        }.value
    }
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = Modifier.size(size))
    } else {
        Box(
            Modifier.size(size).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

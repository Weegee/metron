// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/** Material 3 scheme from the source colour #FF91AF, light and dark by the system; no dynamic colours. */
internal val Light = lightColorScheme(
    primary = Color(0xFF8E4962), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9E2), onPrimaryContainer = Color(0xFF3A071F),
    secondary = Color(0xFF74565F), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF8DCE3), onSecondaryContainer = Color(0xFF2B151B),
    tertiary = Color(0xFF7A5100), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDDB8), onTertiaryContainer = Color(0xFF2B1700),
    error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFFF8F8), onBackground = Color(0xFF201A1B),
    surface = Color(0xFFFFF8F8), onSurface = Color(0xFF201A1B),
    surfaceVariant = Color(0xFFF0DEE1), onSurfaceVariant = Color(0xFF514346),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFF0F2),
    surfaceContainer = Color(0xFFFCEAEC), surfaceContainerHigh = Color(0xFFF6E4E7),
    surfaceContainerHighest = Color(0xFFF0DEE1),
    outline = Color(0xFF837377), outlineVariant = Color(0xFFD5C2C6),
    inverseSurface = Color(0xFF362F30), inverseOnSurface = Color(0xFFFBEDEF), inversePrimary = Color(0xFFFFB1C8),
)

internal val Dark = darkColorScheme(
    primary = Color(0xFFFFB1C8), onPrimary = Color(0xFF5E1133),
    primaryContainer = Color(0xFF7B2949), onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = Color(0xFFE2BDC6), onSecondary = Color(0xFF422931),
    secondaryContainer = Color(0xFF5C3F47), onSecondaryContainer = Color(0xFFF8DCE3),
    tertiary = Color(0xFFF6BD6A), onTertiary = Color(0xFF452B00),
    tertiaryContainer = Color(0xFF5D4000), onTertiaryContainer = Color(0xFFFFDDB8),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF181113), onBackground = Color(0xFFECDFE0),
    surface = Color(0xFF181113), onSurface = Color(0xFFECDFE0),
    surfaceVariant = Color(0xFF514346), onSurfaceVariant = Color(0xFFD5C2C6),
    surfaceContainerLowest = Color(0xFF120C0E), surfaceContainerLow = Color(0xFF201A1B),
    surfaceContainer = Color(0xFF251E1F), surfaceContainerHigh = Color(0xFF2F282A),
    surfaceContainerHighest = Color(0xFF3A3335),
    outline = Color(0xFF9E8C90), outlineVariant = Color(0xFF514346),
    inverseSurface = Color(0xFFECDFE0), inverseOnSurface = Color(0xFF362F30), inversePrimary = Color(0xFF8E4962),
)

@Composable
fun MetronTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalChartColors provides if (dark) DarkChartColors else LightChartColors) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}

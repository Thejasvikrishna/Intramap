package com.intramap.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Color(0xFF1967D2), onPrimary = Color.White,
    primaryContainer = Color(0xFFE8F0FE), onPrimaryContainer = Color(0xFF123F85),
    secondary = Color(0xFF506078), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8EDF5), onSecondaryContainer = Color(0xFF243449),
    tertiary = Color(0xFF137568), onTertiary = Color.White,
    background = Color(0xFFFFFFFF), onBackground = Color(0xFF182230),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF182230),
    surfaceVariant = Color(0xFFEEF2F7), onSurfaceVariant = Color(0xFF526174),
    outline = Color(0xFF748194), outlineVariant = Color(0xFFDCE3ED),
    error = Color(0xFFBA1A1A), onError = Color.White,
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    surfaceTint = Color(0xFF1967D2)
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFADC6FF), onPrimary = Color(0xFF002E69),
    primaryContainer = Color(0xFF124889), onPrimaryContainer = Color(0xFFD8E5FF),
    secondary = Color(0xFFBAC7DB), onSecondary = Color(0xFF243449),
    secondaryContainer = Color(0xFF3B4B60), onSecondaryContainer = Color(0xFFDCE7F7),
    tertiary = Color(0xFF81D5C4), onTertiary = Color(0xFF00382F),
    background = Color(0xFF000000), onBackground = Color(0xFFE3E9F2),
    surface = Color(0xFF151D28), onSurface = Color(0xFFE3E9F2),
    surfaceVariant = Color(0xFF273242), onSurfaceVariant = Color(0xFFB9C5D5),
    outline = Color(0xFF8895A8), outlineVariant = Color(0xFF3B485A),
    surfaceTint = Color(0xFFADC6FF)
)

/** Maximum-contrast variants: pure black and white text, strong outlines, deep accent colour. */
private val HighContrastLight = LightColors.copy(
    primary = Color(0xFF0A2E73), onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E4FF), onPrimaryContainer = Color.Black,
    secondaryContainer = Color(0xFFE0E0E0), onSecondaryContainer = Color.Black,
    onBackground = Color.Black, onSurface = Color.Black,
    surfaceVariant = Color(0xFFEDEDED), onSurfaceVariant = Color.Black,
    outline = Color.Black, outlineVariant = Color(0xFF444444)
)
private val HighContrastDark = DarkColors.copy(
    primary = Color(0xFFFFE066), onPrimary = Color.Black,
    primaryContainer = Color(0xFF2B2B2B), onPrimaryContainer = Color.White,
    secondaryContainer = Color(0xFF2B2B2B), onSecondaryContainer = Color.White,
    onBackground = Color.White, onSurface = Color.White,
    surface = Color.Black, surfaceVariant = Color(0xFF1A1A1A), onSurfaceVariant = Color.White,
    outline = Color.White, outlineVariant = Color(0xFFBBBBBB)
)
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun IntramapTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    highContrast: Boolean = AccessibilityPrefs.highContrast,
    largeText: Boolean = AccessibilityPrefs.largeText,
    content: @Composable () -> Unit
) {
    val colors = when {
        highContrast -> if (darkTheme) HighContrastDark else HighContrastLight
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    val density = LocalDensity.current
    val scaled = if (largeText) Density(density.density, density.fontScale * 1.3f) else density
    CompositionLocalProvider(LocalDensity provides scaled) {
        MaterialTheme(colorScheme = colors, typography = Typography, shapes = AppShapes, content = content)
    }
}

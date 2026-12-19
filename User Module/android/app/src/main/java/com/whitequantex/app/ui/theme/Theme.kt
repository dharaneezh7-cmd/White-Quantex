package com.whitequantex.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

data class WqColors(
    val bg: Color,
    val surface: Color,
    val elevated: Color,
    val fg: Color,
    val muted: Color,
    val subtle: Color,
    val border: Color,
    val borderStrong: Color,
    val accent: Color,
    val accentHover: Color,
    val accentSubtle: Color,
    val onAccent: Color,
    val success: Color,
    val destructive: Color,
    val warning: Color,
    val info: Color,
    val isDark: Boolean,
)

private val LightWqColors = WqColors(
    bg = LightBg,
    surface = LightSurface,
    elevated = LightElevated,
    fg = LightFg,
    muted = LightMuted,
    subtle = LightSubtle,
    border = LightBorder,
    borderStrong = LightBorderStrong,
    accent = Emerald,
    accentHover = EmeraldHover,
    accentSubtle = EmeraldSubtleLight,
    onAccent = Color.White,
    success = Success,
    destructive = Destructive,
    warning = Warning,
    info = Info,
    isDark = false,
)

private val DarkWqColors = WqColors(
    bg = DarkBg,
    surface = DarkSurface,
    elevated = DarkElevated,
    fg = DarkFg,
    muted = DarkMuted,
    subtle = DarkSubtle,
    border = DarkBorder,
    borderStrong = DarkBorderStrong,
    accent = Emerald,
    accentHover = Color(0xFF00E6AB),
    accentSubtle = EmeraldSubtleDark,
    onAccent = Color.Black,
    success = SuccessDark,
    destructive = DestructiveDark,
    warning = WarningDark,
    info = InfoDark,
    isDark = true,
)

val LocalWqColors = staticCompositionLocalOf { LightWqColors }

private val LightColorScheme = lightColorScheme(
    primary = Emerald,
    onPrimary = Color.White,
    primaryContainer = EmeraldSubtleLight,
    onPrimaryContainer = Color(0xFF00382A),
    secondary = LightElevated,
    onSecondary = LightFg,
    background = LightBg,
    onBackground = LightFg,
    surface = LightSurface,
    onSurface = LightFg,
    surfaceVariant = LightElevated,
    onSurfaceVariant = LightMuted,
    outline = LightBorder,
    outlineVariant = LightBorderStrong,
    error = Destructive,
    onError = Color.White,
)

private val DarkColorScheme = darkColorScheme(
    primary = Emerald,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF00382A),
    onPrimaryContainer = Emerald,
    secondary = DarkElevated,
    onSecondary = DarkFg,
    background = DarkBg,
    onBackground = DarkFg,
    surface = DarkSurface,
    onSurface = DarkFg,
    surfaceVariant = DarkElevated,
    onSurfaceVariant = DarkMuted,
    outline = DarkBorder,
    outlineVariant = DarkBorderStrong,
    error = DestructiveDark,
    onError = Color.Black,
)

object WqTheme {
    val colors: WqColors
        @Composable get() = LocalWqColors.current
}

@Composable
fun WhiteQuantexTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val wqColors = if (darkTheme) DarkWqColors else LightWqColors
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = wqColors.bg.toArgb()
            window.navigationBarColor = wqColors.bg.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalWqColors provides wqColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WQTypography,
            content = content,
        )
    }
}

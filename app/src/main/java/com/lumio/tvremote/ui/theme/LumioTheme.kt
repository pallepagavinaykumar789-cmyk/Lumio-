package com.lumio.tvremote.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light"),
}

val LumioBackground = Color(0xFF090A0D)
val LumioSurface = Color(0xFF111317)
val LumioSurfaceElevated = Color(0xFF181B21)
val LumioBorder = Color(0xFF252A33)
val LumioAccent = Color(0xFF3898FF)
val LumioAccentSoft = Color(0xFF12263F)
val LumioGreen = Color(0xFF22C55E)
val LumioYellow = Color(0xFFF5B041)
val LumioRed = Color(0xFFEF4444)
val LumioGrey = Color(0xFF717884)
val LumioTextPrimary = Color(0xFFF2F4F7)
val LumioTextSecondary = Color(0xFF9AA2AE)

private val LumioDarkColorScheme = darkColorScheme(
    primary = LumioAccent,
    onPrimary = Color(0xFF04111F),
    secondary = Color(0xFF8C96A6),
    background = LumioBackground,
    onBackground = LumioTextPrimary,
    surface = LumioSurface,
    onSurface = LumioTextPrimary,
    surfaceVariant = LumioSurfaceElevated,
    onSurfaceVariant = LumioTextSecondary,
    error = LumioRed,
    outline = LumioBorder,
)

private val LumioLightColorScheme = lightColorScheme(
    primary = Color(0xFF0B57D0),
    onPrimary = Color.White,
    secondary = Color(0xFF445978),
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF111827),
    surface = Color.White,
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEAEFF7),
    onSurfaceVariant = Color(0xFF4B5563),
    error = Color(0xFFD93025),
    outline = Color(0xFFD0D7E2),
)

@Composable
fun LumioTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) LumioDarkColorScheme else LumioLightColorScheme,
        content = content,
    )
}

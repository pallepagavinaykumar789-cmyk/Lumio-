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

val LumioBackground = Color(0xFF0E1117)
val LumioSurface = Color(0xFF161B24)
val LumioSurfaceElevated = Color(0xFF1F2633)
val LumioBorder = Color(0xFF2B3447)
val LumioAccent = Color(0xFF4DA3FF)
val LumioAccentSoft = Color(0xFF1D3554)
val LumioGreen = Color(0xFF2ECC71)
val LumioYellow = Color(0xFFF5B041)
val LumioRed = Color(0xFFFF5C5C)
val LumioGrey = Color(0xFF6B7689)
val LumioTextPrimary = Color(0xFFF2F5FA)
val LumioTextSecondary = Color(0xFF9AA7BD)

private val LumioDarkColorScheme = darkColorScheme(
    primary = LumioAccent,
    onPrimary = Color(0xFF051326),
    secondary = Color(0xFF8AA4C8),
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

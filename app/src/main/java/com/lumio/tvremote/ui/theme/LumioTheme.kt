package com.lumio.tvremote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val LumioBackground = Color(0xFF0A0D12)
val LumioSurface = Color(0xFF131822)
val LumioSurfaceElevated = Color(0xFF1B2230)
val LumioBorder = Color(0xFF283246)
val LumioAccent = Color(0xFF4DA3FF)
val LumioAccentSoft = Color(0xFF1D3554)
val LumioGreen = Color(0xFF2ECC71)
val LumioYellow = Color(0xFFF5B041)
val LumioRed = Color(0xFFFF5C5C)
val LumioGrey = Color(0xFF6B7689)
val LumioTextPrimary = Color(0xFFF2F5FA)
val LumioTextSecondary = Color(0xFF9AA7BD)

private val LumioColorScheme = darkColorScheme(
    primary = LumioAccent,
    onPrimary = Color(0xFF051326),
    secondary = Color(0xFF7B90B0),
    background = LumioBackground,
    onBackground = LumioTextPrimary,
    surface = LumioSurface,
    onSurface = LumioTextPrimary,
    surfaceVariant = LumioSurfaceElevated,
    onSurfaceVariant = LumioTextSecondary,
    error = LumioRed,
    outline = LumioBorder,
)

@Composable
fun LumioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LumioColorScheme,
        content = content,
    )
}

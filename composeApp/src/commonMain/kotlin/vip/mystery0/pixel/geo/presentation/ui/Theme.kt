package vip.mystery0.pixel.geo.presentation.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color

@Immutable
class PixelGeoColors {
    val background = Color(0xFF070E18)
    val dialCenter = Color(0xFF0E2236)
    val dialEdge = Color(0xFF070E18)
    val surface = Color(0xFF101E2D)
    val surfaceElevated = Color(0xFF16283B)
    val surfacePressed = Color(0xFF203A50)
    val ink = Color(0xFFF3F8FF)
    val muted = Color(0xFFB0C7DB)
    val tickMedium = Color(0xFFC5D9EB)
    val tickMinor = Color(0xFF93B6D0).copy(alpha = .72f)
    val outline = Color(0xFF41617A)
    val divider = Color(0xFF304B61)
    val primary = Color(0xFF93D7FF)
    val onPrimary = Color(0xFF041A29)
    val north = Color(0xFF6DE7FC)
    val bearing = Color(0xFF62EBEB)
    val bubble = Color(0xFF5795B6)
    val level = Color(0xFF96F7F0)
    val gpsExcellent = Color(0xFF36E6A0)
    val gpsGood = Color(0xFFFFCF5B)
    val gpsPoor = Color(0xFFFF7885)
    val gpsNone = Color(0xFF7C91A7)
    val interference = Color(0xFFFF968D)
}

private val palette = PixelGeoColors()
val LocalPixelGeoColors = staticCompositionLocalOf { palette }

private val PixelGeoDarkColorScheme = with(palette) {
    darkColorScheme(
        background = background, onBackground = ink,
        surface = surface, onSurface = ink,
        surfaceVariant = surfaceElevated, onSurfaceVariant = muted,
        primary = primary, onPrimary = onPrimary,
        secondary = bearing, error = interference,
        outline = outline, outlineVariant = divider
    )
}

@Composable
fun PixelGeoTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPixelGeoColors provides palette) {
        MaterialTheme(colorScheme = PixelGeoDarkColorScheme, content = content)
    }
}

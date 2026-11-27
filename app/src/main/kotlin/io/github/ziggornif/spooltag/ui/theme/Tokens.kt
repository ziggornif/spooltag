package io.github.ziggornif.spooltag.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
internal data class SpoolTagColors(
    val accentText: Color,
    val swatchRing: Color,
    val divider: Color,
    val disabledContainer: Color,
    val disabledContent: Color,
)

private val primary = Color(0xFF11A89A)
private val onPrimary = Color(0xFF06231F)
private val darkSurface = Color(0xFF1C1F25)
private val lightSurface = Color.White
private val darkSurfaceVariant = Color(0xFF252931)
private val lightSurfaceVariant = Color(0xFFEEECE6)
private val darkText = Color(0xFFF2F1EC)
private val lightText = Color(0xFF15171C)

internal val DarkScheme = darkColorScheme(
    background = Color(0xFF121418),
    surface = darkSurface,
    surfaceVariant = darkSurfaceVariant,
    surfaceContainer = darkSurface,
    surfaceContainerLow = darkSurface,
    surfaceContainerHigh = darkSurfaceVariant,
    outline = Color(0xFF3A3F49),
    onBackground = darkText,
    onSurface = darkText,
    onSurfaceVariant = Color(0xFFBFC3CA),
    primary = primary,
    onPrimary = onPrimary,
    error = Color(0xFFFF9B8F),
)

internal val LightScheme = lightColorScheme(
    background = Color(0xFFF5F4F0),
    surface = lightSurface,
    surfaceVariant = lightSurfaceVariant,
    surfaceContainer = lightSurface,
    surfaceContainerLow = lightSurface,
    surfaceContainerHigh = lightSurfaceVariant,
    outline = Color(0xFFD6D3CB),
    onBackground = lightText,
    onSurface = lightText,
    onSurfaceVariant = Color(0xFF4F535B),
    primary = primary,
    onPrimary = onPrimary,
    error = Color(0xFFB3261E),
)

internal val DarkColors = SpoolTagColors(
    accentText = Color(0xFF3FD3BF),
    swatchRing = darkText.copy(alpha = 0.45f),
    divider = Color(0xFF2A2E36),
    disabledContainer = Color(0xFF2E333C),
    disabledContent = Color(0xFF8A8F98),
)

internal val LightColors = SpoolTagColors(
    accentText = Color(0xFF086B62),
    swatchRing = lightText.copy(alpha = 0.30f),
    divider = Color(0xFFE6E3DC),
    disabledContainer = Color(0xFFE6E3DC),
    disabledContent = Color(0xFF7A7E86),
)

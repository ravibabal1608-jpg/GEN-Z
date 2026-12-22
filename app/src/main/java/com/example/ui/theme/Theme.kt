package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VibeDarkColorScheme = darkColorScheme(
    primary = VibeWhite,
    onPrimary = VibeBlack,
    primaryContainer = VibeDarkElevated,
    onPrimaryContainer = VibeWhite,
    secondary = VibeVerifiedBlue,
    onSecondary = VibeWhite,
    tertiary = VibeAccentPink,
    onTertiary = VibeWhite,
    background = VibeBlack,
    onBackground = VibeWhite,
    surface = VibeObsidian,
    onSurface = VibeWhite,
    surfaceVariant = VibeDarkSurface,
    onSurfaceVariant = VibeDarkMuted,
    outline = VibeDarkHairline,
    outlineVariant = VibeDarkHairline,
    error = VibeDangerRed,
    onError = VibeWhite
)

private val VibeLightColorScheme = lightColorScheme(
    primary = VibeBlack,
    onPrimary = VibeWhite,
    primaryContainer = VibeOffWhite,
    onPrimaryContainer = VibeBlack,
    secondary = VibeVerifiedBlue,
    onSecondary = VibeWhite,
    tertiary = VibeAccentPink,
    onTertiary = VibeWhite,
    background = VibeWhite,
    onBackground = VibeBlack,
    surface = VibePearl,
    onSurface = VibeBlack,
    surfaceVariant = VibeOffWhite,
    onSurfaceVariant = VibeLightMuted,
    outline = VibeLightHairline,
    outlineVariant = VibeLightHairline,
    error = VibeDangerRed,
    onError = VibeWhite
)

private val VibeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun VibeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) VibeDarkColorScheme else VibeLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = VibeShapes,
        content = content
    )
}

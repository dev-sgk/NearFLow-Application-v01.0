package com.nascraft.neerflow.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NeerLightColorScheme = lightColorScheme(
    primary = NeerColors.ActionBlue,
    onPrimary = Color.White,
    primaryContainer = NeerColors.ActionBlueSoft,
    onPrimaryContainer = NeerColors.ActionBlue,
    secondary = NeerColors.SkyGradientTop,
    onSecondary = Color.White,
    tertiary = NeerColors.AccentRed,
    onTertiary = Color.White,
    background = NeerColors.CanvasBackground,
    onBackground = NeerColors.TextPrimary,
    surface = NeerColors.SurfaceWhite,
    onSurface = NeerColors.TextPrimary,
    surfaceVariant = NeerColors.NeutralSlateSoft,
    onSurfaceVariant = NeerColors.TextSecondary,
    error = NeerColors.AccentRed,
    onError = Color.White
)

@Composable
fun NeerFlowTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NeerLightColorScheme,
        typography = NeerTypography,
        shapes = NeerShapes,
        content = content
    )
}

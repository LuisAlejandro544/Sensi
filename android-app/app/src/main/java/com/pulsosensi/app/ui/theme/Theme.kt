package com.pulsosensi.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PulsoSensiDarkColors = darkColorScheme(
    primary = SignalOrange,
    onPrimary = ObsidianBg,
    primaryContainer = SignalOrangeDim,
    onPrimaryContainer = SignalOrange,
    secondary = SignalCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = SignalCyanDim,
    onSecondaryContainer = SignalCyan,
    tertiary = SignalEmerald,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = SlateBorder,
    error = SignalRose,
    onError = TextPrimary
)

/**
 * Tema principal Material 3 de PulsoSensi.
 */
@Composable
fun PulsoSensiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PulsoSensiDarkColors,
        typography = PulsoSensiTypography,
        content = content
    )
}

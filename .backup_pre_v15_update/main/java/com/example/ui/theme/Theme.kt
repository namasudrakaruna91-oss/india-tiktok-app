package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CinemaNoirColorScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = NoirTextPrimary,
    primaryContainer = CrimsonSoft,
    onPrimaryContainer = CrimsonHighlight,
    secondary = NoirSurfaceHigh,
    onSecondary = NoirTextPrimary,
    secondaryContainer = NoirSurfaceElevated,
    onSecondaryContainer = NoirTextPrimary,
    tertiary = WarningAmber,
    onTertiary = NoirBackground,
    background = NoirBackground,
    onBackground = NoirTextPrimary,
    surface = NoirSurface,
    onSurface = NoirTextPrimary,
    surfaceVariant = NoirSurfaceElevated,
    onSurfaceVariant = NoirTextSecondary,
    surfaceContainerLowest = NoirBackground,
    surfaceContainerLow = NoirSurface,
    surfaceContainer = NoirSurfaceElevated,
    surfaceContainerHigh = NoirSurfaceHigh,
    surfaceContainerHighest = NoirBorder,
    outline = NoirBorder,
    outlineVariant = NoirBorderStrong,
    error = CrimsonPrimary,
    onError = NoirTextPrimary,
    errorContainer = CrimsonSoft,
    onErrorContainer = CrimsonHighlight,
)

private val CinemaNoirShapes = Shapes(
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(10.dp),
)

@Composable
fun IndiaTikTokTheme(
    content: @Composable () -> Unit,
) {
    // Cinema Noir is strictly Dark Mode Only per specification
    MaterialTheme(
        colorScheme = CinemaNoirColorScheme,
        typography = IndiaTikTokTypography,
        shapes = CinemaNoirShapes,
        content = content,
    )
}

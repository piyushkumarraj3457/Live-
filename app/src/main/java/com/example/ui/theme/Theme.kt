package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MapLightColorScheme = lightColorScheme(
    primary = MapBlue,
    onPrimary = MapWhite,
    primaryContainer = MapBlueLight,
    onPrimaryContainer = MapBlueDark,
    secondary = MapBlack,
    onSecondary = MapWhite,
    secondaryContainer = MapSlate100,
    onSecondaryContainer = MapBlack,
    tertiary = MapLiveGreen,
    onTertiary = MapWhite,
    tertiaryContainer = MapLiveGreenContainer,
    onTertiaryContainer = MapLiveGreen,
    background = MapOffWhite,
    onBackground = MapBlack,
    surface = MapWhite,
    onSurface = MapBlack,
    surfaceVariant = MapSlate100,
    onSurfaceVariant = MapSlate500,
    surfaceContainerLowest = MapWhite,
    surfaceContainerLow = MapOffWhite,
    surfaceContainer = MapSlate100,
    surfaceContainerHigh = MapSlate200,
    surfaceContainerHighest = MapSlate300,
    outline = MapSlate300,
    outlineVariant = MapSlate200,
    error = MapDangerRed,
    onError = MapWhite,
    errorContainer = MapDangerContainer,
    onErrorContainer = MapDangerRed
)

private val ColorMixDarkBlue = androidx.compose.ui.graphics.Color(0xFF132C5E)
private val ColorMixDarkGreen = androidx.compose.ui.graphics.Color(0xFF0B2F1D)
private val ColorMixDarkRed = androidx.compose.ui.graphics.Color(0xFF3E1517)

private val MapDarkColorScheme = darkColorScheme(
    primary = MapBlueTint,
    onPrimary = MapWhite,
    primaryContainer = ColorMixDarkBlue,
    onPrimaryContainer = MapBlueLight,
    secondary = MapWhite,
    onSecondary = MapBlack,
    secondaryContainer = DarkSurfaceHigh,
    onSecondaryContainer = DarkOnSurface,
    tertiary = MapLiveGreen,
    onTertiary = MapWhite,
    tertiaryContainer = ColorMixDarkGreen,
    onTertiaryContainer = MapLiveGreenContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkOnSurfaceMuted,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceHigh,
    surfaceContainerHigh = DarkBorder,
    surfaceContainerHighest = MapSlate700,
    outline = DarkBorder,
    outlineVariant = DarkSurfaceHigh,
    error = MapDangerRed,
    onError = MapWhite,
    errorContainer = ColorMixDarkRed,
    onErrorContainer = MapDangerContainer
)

val MapShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MAPTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MapDarkColorScheme else MapLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = MapShapes,
        content = content
    )
}

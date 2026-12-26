package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = MintPrimary,
    onPrimary = OnMintPrimary,
    primaryContainer = MintPrimaryDim,
    onPrimaryContainer = MintPrimaryBright,
    secondary = SolarAmber,
    onSecondary = CarbonBg,
    secondaryContainer = SolarAmberDim,
    onSecondaryContainer = SolarAmber,
    tertiary = IndigoTertiary,
    onTertiary = CarbonBg,
    tertiaryContainer = IndigoTertiaryDim,
    onTertiaryContainer = IndigoTertiary,
    error = StopCoral,
    onError = OnStopCoral,
    errorContainer = StopCoralDim,
    onErrorContainer = StopCoral,
    background = CarbonBg,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = CarbonBg,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = CarbonSurfaceElevated,
    surfaceContainerHigh = CarbonSurfaceHigh,
    surfaceContainerHighest = CarbonSurfaceHigh,
    outline = CarbonOutline,
    outlineVariant = CarbonOutlineSubtle,
)

private val LightColorScheme = lightColorScheme(
    primary = LightMint,
    onPrimary = LightOnMint,
    primaryContainer = LightMintContainer,
    onPrimaryContainer = LightTextPrimary,
    secondary = SolarAmber,
    onSecondary = LightTextPrimary,
    tertiary = LightIndigo,
    onTertiary = LightOnMint,
    tertiaryContainer = LightIndigoContainer,
    onTertiaryContainer = LightIndigo,
    error = StopCoral,
    onError = OnStopCoral,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = LightSurfaceElevated,
)

val TapPulseShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TapPulseTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = TapPulseShapes,
        content = content,
    )
}

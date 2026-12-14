package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val OrbitalDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnCyan,
    primaryContainer = CyanContainer,
    onPrimaryContainer = ElectricCyan,
    secondary = NovaMagenta,
    onSecondary = OnMagenta,
    secondaryContainer = MagentaContainer,
    onSecondaryContainer = StarlightWhite,
    tertiary = SolarGold,
    onTertiary = OnGold,
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = SolarGold,
    background = DeepSpaceBlack,
    onBackground = StarlightWhite,
    surface = MidnightIndigo,
    onSurface = StarlightWhite,
    surfaceVariant = CosmicSlate,
    onSurfaceVariant = NebulaMuted,
    surfaceContainerHigh = CosmicSlateHigh,
    outline = CosmicBorder,
    outlineVariant = OrbitDim,
    error = DangerCoral,
    onError = StarlightWhite
)

private val OrbitalShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun OrbitalDriftTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = OrbitalDarkColorScheme,
        typography = Typography,
        shapes = OrbitalShapes,
        content = content
    )
}

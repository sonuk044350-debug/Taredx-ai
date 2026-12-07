package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TradexDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianDeep,
    primaryContainer = ColorContainerCyan,
    onPrimaryContainer = ElectricCyan,
    secondary = ChampagneGold,
    onSecondary = ObsidianDeep,
    secondaryContainer = WaitContainer,
    onSecondaryContainer = ChampagneGold,
    tertiary = BullishEmerald,
    onTertiary = ObsidianDeep,
    tertiaryContainer = BullishContainer,
    onTertiaryContainer = BullishEmerald,
    error = BearishCrimson,
    onError = ObsidianDeep,
    errorContainer = BearishContainer,
    onErrorContainer = BearishCrimson,
    background = ObsidianDeep,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorder.copy(alpha = 0.5f)
)

private val ColorContainerCyan
    get() = androidx.compose.ui.graphics.Color(0xFF0A2E3B)

val TradexShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TradexTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TradexDarkColorScheme,
        typography = TradexTypography,
        shapes = TradexShapes,
        content = content
    )
}

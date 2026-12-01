package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FxDarkColorScheme = darkColorScheme(
    primary = BullishEmerald,
    onPrimary = BgPrimary,
    primaryContainer = BullishEmeraldDim,
    onPrimaryContainer = BullishEmerald,
    secondary = GoldAccent,
    onSecondary = BgPrimary,
    secondaryContainer = GoldAccentDim,
    onSecondaryContainer = GoldAccent,
    tertiary = CyanSignal,
    onTertiary = BgPrimary,
    tertiaryContainer = CyanSignalDim,
    onTertiaryContainer = CyanSignal,
    error = BearishCrimson,
    onError = TextPrimary,
    errorContainer = BearishCrimsonDim,
    onErrorContainer = BearishCrimson,
    background = BgPrimary,
    onBackground = TextPrimary,
    surface = SurfaceElevated,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceHigher,
    onSurfaceVariant = TextMuted,
    outline = BorderGlass,
    outlineVariant = BorderAccent
)

val FxShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun FXVisionTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FxDarkColorScheme,
        typography = FxTypography,
        shapes = FxShapes,
        content = content
    )
}

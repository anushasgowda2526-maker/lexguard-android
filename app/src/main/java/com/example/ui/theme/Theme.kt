package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LexGuardLightColorScheme = lightColorScheme(
    primary = DeepNavy,
    onPrimary = PureWhite,
    primaryContainer = NavyContainer,
    onPrimaryContainer = NavyOnContainer,
    secondary = SubtlePurple,
    onSecondary = PureWhite,
    secondaryContainer = SoftLavender,
    onSecondaryContainer = DeepPurpleText,
    tertiary = NavyPrimary,
    onTertiary = PureWhite,
    tertiaryContainer = SoftLavender,
    onTertiaryContainer = DeepNavy,
    background = PureWhite,
    onBackground = SlateInk,
    surface = PureWhite,
    onSurface = SlateInk,
    surfaceVariant = SoftAlabaster,
    onSurfaceVariant = SlateBody,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = SoftAlabaster,
    surfaceContainer = SurfaceMuted,
    outline = CrispBorder,
    outlineVariant = LavenderBorder,
    error = HighRiskRed,
    onError = PureWhite,
    errorContainer = HighRiskBg,
    onErrorContainer = HighRiskRed
)

val LexGuardShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun LexGuardTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LexGuardLightColorScheme,
        typography = LexGuardTypography,
        shapes = LexGuardShapes,
        content = content
    )
}

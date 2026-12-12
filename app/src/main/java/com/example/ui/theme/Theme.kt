package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.example.domain.model.TextSizeOption
import com.example.domain.model.ThemeMode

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
    background = SoftAlabaster,
    onBackground = SlateInk,
    surface = PureWhite,
    onSurface = SlateInk,
    surfaceVariant = SurfaceMuted,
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

private val LexGuardDarkColorScheme = darkColorScheme(
    primary = DarkPrimaryBlue,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnPrimary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkPrimaryBlue,
    onTertiary = DarkOnPrimary,
    tertiaryContainer = DarkSurfaceElevated,
    onTertiaryContainer = DarkTextPrimary,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextBody,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceContainer,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = DarkHighRiskFg,
    onError = DarkHighRiskBg,
    errorContainer = DarkHighRiskBg,
    onErrorContainer = DarkHighRiskFg
)

@Immutable
data class LexGuardSemanticColors(
    val isDark: Boolean,
    val mutedText: Color,
    val highRiskFg: Color,
    val highRiskBg: Color,
    val highRiskBorder: Color,
    val mediumRiskFg: Color,
    val mediumRiskBg: Color,
    val mediumRiskBorder: Color,
    val lowRiskFg: Color,
    val lowRiskBg: Color,
    val lowRiskBorder: Color,
    val heroCardBg: Color,
    val heroCardFg: Color,
    val heroCardSubFg: Color
)

private val LightSemanticColors = LexGuardSemanticColors(
    isDark = false,
    mutedText = SlateMuted,
    highRiskFg = HighRiskRed,
    highRiskBg = HighRiskBg,
    highRiskBorder = HighRiskBorder,
    mediumRiskFg = MediumRiskAmber,
    mediumRiskBg = MediumRiskBg,
    mediumRiskBorder = MediumRiskBorder,
    lowRiskFg = LowRiskEmerald,
    lowRiskBg = LowRiskBg,
    lowRiskBorder = LowRiskBorder,
    heroCardBg = DeepNavy,
    heroCardFg = PureWhite,
    heroCardSubFg = Color(0xFFDCE8FF)
)

private val DarkSemanticColors = LexGuardSemanticColors(
    isDark = true,
    mutedText = DarkTextMuted,
    highRiskFg = DarkHighRiskFg,
    highRiskBg = DarkHighRiskBg,
    highRiskBorder = DarkHighRiskBorder,
    mediumRiskFg = DarkMediumRiskFg,
    mediumRiskBg = DarkMediumRiskBg,
    mediumRiskBorder = DarkMediumRiskBorder,
    lowRiskFg = DarkLowRiskFg,
    lowRiskBg = DarkLowRiskBg,
    lowRiskBorder = DarkLowRiskBorder,
    heroCardBg = DarkSurfaceElevated,
    heroCardFg = DarkTextPrimary,
    heroCardSubFg = DarkTextBody
)

val LocalLexGuardColors = staticCompositionLocalOf { LightSemanticColors }

val LexGuardShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

private fun Typography.scaledAndTyped(scale: Float, overrideFontFamily: androidx.compose.ui.text.font.FontFamily?): Typography {
    if (scale == 1.0f && overrideFontFamily == null) return this
    fun TextStyle.s() = copy(
        fontSize = fontSize * scale,
        lineHeight = lineHeight * scale,
        fontFamily = overrideFontFamily ?: fontFamily
    )
    return copy(
        displaySmall = displaySmall.s(),
        headlineMedium = headlineMedium.s(),
        headlineSmall = headlineSmall.s(),
        titleLarge = titleLarge.s(),
        titleMedium = titleMedium.s(),
        titleSmall = titleSmall.s(),
        bodyLarge = bodyLarge.s(),
        bodyMedium = bodyMedium.s(),
        bodySmall = bodySmall.s(),
        labelLarge = labelLarge.s(),
        labelMedium = labelMedium.s(),
        labelSmall = labelSmall.s()
    )
}

@Composable
fun LexGuardTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    textSizeOption: TextSizeOption = TextSizeOption.STANDARD,
    language: com.example.domain.model.AppLanguage = com.example.domain.model.AppLanguage.EN,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) LexGuardDarkColorScheme else LexGuardLightColorScheme
    val semanticColors = if (useDark) DarkSemanticColors else LightSemanticColors
    val fontFamilyOverride = if (language == com.example.domain.model.AppLanguage.EN) {
        null
    } else {
        rememberReportFontFamily(language)
    }
    val scaledTypography = LexGuardTypography.scaledAndTyped(textSizeOption.scale, fontFamilyOverride)

    CompositionLocalProvider(LocalLexGuardColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = scaledTypography,
            shapes = LexGuardShapes,
            content = content
        )
    }
}

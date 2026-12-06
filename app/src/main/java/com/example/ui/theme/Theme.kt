package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ForestDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    primaryContainer = ElectricVioletContainer,
    onPrimaryContainer = ElectricVioletSoft,
    secondary = SandBeige,
    onSecondary = ForestDeep,
    secondaryContainer = SandContainer,
    onSecondaryContainer = SandBeige,
    tertiary = ForestEmerald,
    onTertiary = Color(0xFF002114),
    tertiaryContainer = ForestEmeraldContainer,
    onTertiaryContainer = ForestEmerald,
    background = ForestDeep,
    onBackground = SandCreamText,
    surface = ForestSurface,
    onSurface = SandCreamText,
    surfaceVariant = ForestElevated,
    onSurfaceVariant = SandMutedText,
    surfaceContainerLow = ForestSurface,
    surfaceContainer = ForestElevated,
    surfaceContainerHigh = ForestHigh,
    outline = ForestOutline,
    outlineVariant = ForestOutlineSoft,
    error = ErrorRose,
    onError = Color(0xFF3A0610),
    errorContainer = ErrorContainerDark,
    onErrorContainer = SandBeige
)

private val SandLightColorScheme = lightColorScheme(
    primary = ElectricVioletDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEBDCFF),
    onPrimaryContainer = Color(0xFF28005B),
    secondary = ForestElevated,
    onSecondary = SandCreamText,
    secondaryContainer = SandLightElevated,
    onSecondaryContainer = ForestDeepText,
    tertiary = Color(0xFF176B49),
    onTertiary = Color.White,
    background = SandLightBackground,
    onBackground = ForestDeepText,
    surface = SandLightSurface,
    onSurface = ForestDeepText,
    surfaceVariant = SandLightElevated,
    onSurfaceVariant = ForestMutedText,
    outline = Color(0xFFC2B29C),
    error = Color(0xFFBA1A2D),
    onError = Color.White
)

val BingwaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun BingwaMusikaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ForestDarkColorScheme else SandLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = BingwaTypography,
        shapes = BingwaShapes,
        content = content
    )
}

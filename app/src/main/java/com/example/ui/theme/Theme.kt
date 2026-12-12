package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioAccentRed,
    onPrimary = StudioTextPrimary,
    primaryContainer = StudioCard,
    onPrimaryContainer = StudioTextPrimary,
    secondary = StudioAccentBlue,
    onSecondary = StudioBg,
    secondaryContainer = StudioPanel,
    onSecondaryContainer = StudioTextPrimary,
    tertiary = StudioAccentBlue,
    background = StudioBg,
    onBackground = StudioTextPrimary,
    surface = StudioPanel,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioCard,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioBar,
    surfaceContainerLow = StudioBg,
    surfaceContainer = StudioPanel,
    surfaceContainerHigh = StudioCard,
    outline = StudioBorder,
    outlineVariant = StudioBorder,
    error = StudioAccentRed,
    onError = StudioTextPrimary
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp)
)

@Composable
fun NanoRigTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioDarkColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}

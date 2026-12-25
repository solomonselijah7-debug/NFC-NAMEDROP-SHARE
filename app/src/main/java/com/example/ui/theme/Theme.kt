package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NameDropDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = VoidObsidian,
    primaryContainer = GlassSurfaceElevated,
    onPrimaryContainer = TextPrimary,
    secondary = NeonPurple,
    onSecondary = TextPrimary,
    secondaryContainer = ColorTokens.PurpleGlowContainer,
    onSecondaryContainer = TextPrimary,
    tertiary = AuraMagenta,
    onTertiary = TextPrimary,
    background = VoidObsidian,
    onBackground = TextPrimary,
    surface = DeepGlassNavy,
    onSurface = TextPrimary,
    surfaceVariant = GlassSurface,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorder,
    error = RoseDecline,
    onError = TextPrimary
)

private object ColorTokens {
    val PurpleGlowContainer = androidx.compose.ui.graphics.Color(0xFF28174A)
}

val NameDropShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun NameDropTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NameDropDarkColorScheme,
        typography = NameDropTypography,
        shapes = NameDropShapes,
        content = content
    )
}

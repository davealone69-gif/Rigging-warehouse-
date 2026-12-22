package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val RigDarkColorScheme = darkColorScheme(
    primary = RigCyan,
    onPrimary = StudioVoid,
    primaryContainer = RigCyanContainer,
    onPrimaryContainer = RigCyan,
    secondary = RigAmber,
    onSecondary = StudioVoid,
    secondaryContainer = RigAmberContainer,
    onSecondaryContainer = RigAmber,
    tertiary = RigMint,
    onTertiary = StudioVoid,
    background = StudioVoid,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = StudioVoid,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceVariant,
    surfaceContainerHigh = StudioCard,
    surfaceContainerHighest = StudioCardElevated,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = RigCoral,
    onError = StudioVoid
)

private val RigShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RigForgeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = RigDarkColorScheme,
        typography = RigTypography,
        shapes = RigShapes,
        content = content
    )
}

package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = EspressoInk,
    onPrimary = CreamCanvas,
    primaryContainer = CreamContainerHigh,
    onPrimaryContainer = EspressoInk,
    secondary = BlossomPink,
    onSecondary = Color.White,
    secondaryContainer = BlossomPinkContainer,
    onSecondaryContainer = OnBlossomPinkContainer,
    tertiary = SageGreen,
    onTertiary = Color.White,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = OnSageContainer,
    background = CreamCanvas,
    onBackground = EspressoInk,
    surface = CreamSurface,
    onSurface = EspressoInk,
    surfaceVariant = CreamSurfaceVariant,
    onSurfaceVariant = EspressoSoft,
    outline = OutlineWarm,
    outlineVariant = OutlineSubtle,
    surfaceContainerLowest = CreamSurface,
    surfaceContainerLow = Color(0xFFFFFBF7),
    surfaceContainer = Color(0xFFFBF0E6),
    surfaceContainerHigh = CreamSurfaceVariant,
    surfaceContainerHighest = CreamContainerHigh
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkBlossom,
    onPrimary = Color(0xFF3E0F22),
    primaryContainer = DarkBlossomContainer,
    onPrimaryContainer = Color(0xFFFFD8E5),
    secondary = DarkGolden,
    onSecondary = Color(0xFF332100),
    secondaryContainer = DarkGoldenContainer,
    onSecondaryContainer = Color(0xFFFFDF9B),
    tertiary = DarkSage,
    onTertiary = Color(0xFF142E18),
    background = DarkKitchenBg,
    onBackground = DarkCreamInk,
    surface = DarkKitchenSurface,
    onSurface = DarkCreamInk,
    surfaceVariant = DarkKitchenVariant,
    onSurfaceVariant = DarkMutedInk,
    outline = DarkOutline,
    outlineVariant = Color(0xFF3B2B24),
    surfaceContainerLowest = Color(0xFF160F0D),
    surfaceContainerLow = Color(0xFF231915),
    surfaceContainer = DarkKitchenSurface,
    surfaceContainerHigh = DarkKitchenVariant,
    surfaceContainerHighest = Color(0xFF45332C)
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AsmrStudioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}

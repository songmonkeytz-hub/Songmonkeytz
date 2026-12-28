package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val StudioDarkColorScheme = darkColorScheme(
    primary = OnAirVermilion,
    onPrimary = Color.White,
    primaryContainer = OnAirVermilionContainer,
    onPrimaryContainer = Color(0xFFFFD1D1),
    secondary = VuAmber,
    onSecondary = StudioObsidian,
    secondaryContainer = VuAmberContainer,
    onSecondaryContainer = Color(0xFFFFEBA8),
    tertiary = MutedSilver,
    onTertiary = StudioObsidian,
    tertiaryContainer = Color(0xFF232530),
    onTertiaryContainer = WarmBone,
    background = StudioObsidian,
    onBackground = WarmBone,
    surface = StudioObsidian,
    onSurface = WarmBone,
    surfaceVariant = StudioConsole,
    onSurfaceVariant = MutedSilver,
    surfaceContainerLowest = Color(0xFF050508),
    surfaceContainerLow = StudioConsole,
    surfaceContainer = StudioDeck,
    surfaceContainerHigh = StudioDeckHigh,
    surfaceContainerHighest = Color(0xFF2F2F3D),
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = Color(0xFFFF4D4D),
    onError = StudioObsidian
)

private val StudioLightColorScheme = lightColorScheme(
    primary = Color(0xFFD91414),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDADA),
    onPrimaryContainer = Color(0xFF410002),
    secondary = Color(0xFFB58500),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFECC0),
    onSecondaryContainer = Color(0xFF362400),
    tertiary = Color(0xFF3A3D4A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE4E6EE),
    onTertiaryContainer = Color(0xFF14161D),
    background = PaperCanvas,
    onBackground = InkCharcoal,
    surface = PaperCanvas,
    onSurface = InkCharcoal,
    surfaceVariant = PaperDeck,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = PaperCard,
    surfaceContainerLow = Color(0xFFF1EDED),
    surfaceContainer = PaperDeck,
    surfaceContainerHigh = Color(0xFFE5DFE0),
    surfaceContainerHighest = Color(0xFFDBD4D6),
    outline = PaperOutline,
    outlineVariant = Color(0xFFE5DFDF)
)

val WaveDeckShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun WaveDeckTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) StudioDarkColorScheme else StudioLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = WaveDeckTypography,
        shapes = WaveDeckShapes,
        content = content
    )
}

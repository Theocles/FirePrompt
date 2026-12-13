package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AtelierDarkColorScheme = darkColorScheme(
    primary = BurnishedGold,
    onPrimary = Color(0xFF1F1606),
    primaryContainer = DeepBronze,
    onPrimaryContainer = ChampagneGold,
    secondary = CopperAccent,
    onSecondary = Color(0xFF281008),
    secondaryContainer = CopperContainer,
    onSecondaryContainer = Color(0xFFFFDBD0),
    tertiary = AtelierTeal,
    onTertiary = Color(0xFF0A221D),
    tertiaryContainer = AtelierTealContainer,
    onTertiaryContainer = Color(0xFFB5EDE1),
    background = ObsidianBg,
    onBackground = IvoryText,
    surface = VelvetSurface,
    onSurface = IvoryText,
    surfaceVariant = VelvetSurfaceContainer,
    onSurfaceVariant = WarmStoneText,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = VelvetSurface,
    surfaceContainer = VelvetSurfaceContainer,
    surfaceContainerHigh = VelvetSurfaceHigh,
    surfaceContainerHighest = Color(0xFF36312C),
    outline = HairlineOutline,
    outlineVariant = Color(0xFF2C2722),
    error = ErrorCrimson,
    onError = Color(0xFF2D0A0A)
)

private val AtelierLightColorScheme = lightColorScheme(
    primary = OchreGoldPrimary,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = OchreGoldContainer,
    onPrimaryContainer = Color(0xFF371C00),
    secondary = TerracottaLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDBD1),
    onSecondaryContainer = Color(0xFF3E1004),
    tertiary = SageTealLight,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC5EFE4),
    onTertiaryContainer = Color(0xFF00201A),
    background = ParchmentBg,
    onBackground = EspressoInk,
    surface = LinenSurface,
    onSurface = EspressoInk,
    surfaceVariant = LinenSurfaceHigh,
    onSurfaceVariant = UmberSecondaryText,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = ParchmentBg,
    surfaceContainer = LinenSurface,
    surfaceContainerHigh = LinenSurfaceHigh,
    surfaceContainerHighest = Color(0xFFDFD3C3),
    outline = WarmOutlineLight,
    outlineVariant = Color(0xFFE7DDD0),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
)

val PromptcraftShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun PromptcraftTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AtelierDarkColorScheme else AtelierLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PromptcraftTypography,
        shapes = PromptcraftShapes,
        content = content
    )
}

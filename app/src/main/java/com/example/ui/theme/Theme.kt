package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LoopShotDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2E1E6B),
    onPrimaryContainer = Color(0xFFE9DDFF),
    secondary = NeonCyan,
    onSecondary = Color(0xFF042233),
    secondaryContainer = Color(0xFF133352),
    onSecondaryContainer = Color(0xFFCFF4FF),
    tertiary = RoyalBlue,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF192B56),
    onTertiaryContainer = Color(0xFFD6E2FF),
    background = AbyssalMidnight,
    onBackground = SoftLavenderText,
    surface = DeepIndigoSurface,
    onSurface = SoftLavenderText,
    surfaceVariant = ElevatedSlateViolet,
    onSurfaceVariant = MutedPeriwinkle,
    outline = SubtleVioletOutline,
    outlineVariant = Color(0xFF26234D),
    error = AiOffRed,
    onError = Color.White,
    errorContainer = AiOffRedContainer,
    onErrorContainer = Color(0xFFFFDAD6)
)

val LoopShotShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LoopShotTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LoopShotDarkColorScheme,
        typography = LoopShotTypography,
        shapes = LoopShotShapes,
        content = content
    )
}

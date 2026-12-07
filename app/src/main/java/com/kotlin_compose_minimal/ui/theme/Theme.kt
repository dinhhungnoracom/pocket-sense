package com.kotlin_compose_minimal.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Solana Seeker Dark Mode Palette
val ObsidianBg = Color(0xFF0A0D14)
val CardSurface = Color(0xFF131824)
val ElevatedSurface = Color(0xFF1B2232)
val SubtleBorder = Color(0xFF283247)
val SolanaMint = Color(0xFF14F195)
val SolanaPurple = Color(0xFF9945FF)
val TextPrimary = Color(0xFFF4F7FB)
val TextSecondary = Color(0xFF8E9BB2)
val DangerRed = Color(0xFFFF5A6E)
val CautionAmber = Color(0xFFF5A623)

private val PocketSenseDarkScheme = darkColorScheme(
    primary = SolanaMint,
    onPrimary = Color(0xFF052014),
    primaryContainer = Color(0xFF0E3A2A),
    onPrimaryContainer = SolanaMint,
    secondary = SolanaPurple,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF241A3A),
    onSecondaryContainer = Color(0xFFD6B8FF),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CardSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedSurface,
    onSurfaceVariant = TextSecondary,
    outline = SubtleBorder,
    error = DangerRed,
    errorContainer = Color(0xFF3A151D),
    onErrorContainer = Color(0xFFFFB3BD),
)

@Composable
fun KotlinComposeMinimalTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PocketSenseDarkScheme,
        typography = Typography,
        content = content
    )
}

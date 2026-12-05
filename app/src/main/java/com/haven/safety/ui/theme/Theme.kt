package com.haven.safety.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = EmergencyCrimson,
    onPrimary = Color.White,
    primaryContainer = EmergencyDarkRed,
    onPrimaryContainer = Color.White,
    secondary = SafeEmerald,
    onSecondary = DarkBackground,
    secondaryContainer = SafeTeal,
    onSecondaryContainer = Color.White,
    tertiary = CautionAmber,
    background = DarkBackground,
    onBackground = TextPrimary,
    surface = DarkSurface,
    onSurface = TextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = CardBorder
)

@Composable
fun HavenSafetyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // We prioritize dark high-contrast theme for emergency legibility and battery efficiency
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content
    )
}

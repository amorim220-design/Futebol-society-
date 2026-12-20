package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SocietyDarkColorScheme = darkColorScheme(
    primary = BroadcastBlueBright,
    onPrimary = Color.White,
    primaryContainer = BroadcastBlueMid,
    onPrimaryContainer = Color.White,
    secondary = TurfBright,
    onSecondary = Color(0xFF042608),
    secondaryContainer = TurfGreen,
    onSecondaryContainer = Color.White,
    tertiary = StaminaGold,
    onTertiary = Color(0xFF2E1900),
    background = NightNavy,
    onBackground = Color.White,
    surface = BroadcastBlueDark,
    onSurface = Color.White,
    surfaceVariant = ScoreSlate,
    onSurfaceVariant = Color(0xFFD0E3F7),
    error = ScoreRed,
    onError = Color.White,
    outline = BroadcastCyanBorder
)

@Composable
fun SocietyTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SocietyDarkColorScheme,
        typography = Typography,
        content = content
    )
}

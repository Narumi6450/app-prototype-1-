package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AtmosphericDarkScheme =
  darkColorScheme(
    primary = CyanPulse,
    onPrimary = StratosphereBg,
    primaryContainer = StratosphereSurfaceHigh,
    onPrimaryContainer = CyanPulse,
    secondary = EmeraldAir,
    onSecondary = StratosphereBg,
    secondaryContainer = Color(0xFF102A3A),
    onSecondaryContainer = EmeraldAir,
    tertiary = AmberAir,
    background = StratosphereBg,
    onBackground = SlateTextPrimary,
    surface = StratosphereSurface,
    onSurface = SlateTextPrimary,
    surfaceVariant = StratosphereSurfaceHigh,
    onSurfaceVariant = SlateTextSecondary,
    outline = StratosphereBorder,
    error = CoralAir,
    onError = StratosphereBg,
  )

@Composable
fun AirPulseTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = AtmosphericDarkScheme,
    typography = AppTypography,
    content = content,
  )
}

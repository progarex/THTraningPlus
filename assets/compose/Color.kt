package com.opentraining.core.designsystem.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// OpenTraining+ brand palette
object OtColors {
    val Ink = Color(0xFF0B1220)
    val Ink2 = Color(0xFF16213A)
    val InkLine = Color(0xFF24304A)
    val Signal = Color(0xFFFF5426)        // primary accent
    val SignalPressed = Color(0xFFE0441A)
    val Chalk = Color(0xFFF4F5F7)
    val White = Color(0xFFFFFFFF)
    val Volt = Color(0xFFD4FF3A)          // reserved for PR badges
    val MutedOnLight = Color(0xFF5B6475)
    val MutedOnDark = Color(0xFF9AA3B5)
    val DividerLight = Color(0xFFE3E7ED)
}

// Text on Signal must be Ink (white on Signal fails contrast at body sizes).
val OtLightColorScheme = lightColorScheme(
    primary = OtColors.Signal,
    onPrimary = OtColors.Ink,
    secondary = OtColors.Ink,
    onSecondary = OtColors.White,
    tertiary = OtColors.Volt,
    onTertiary = OtColors.Ink,
    background = OtColors.Chalk,
    onBackground = OtColors.Ink,
    surface = OtColors.White,
    onSurface = OtColors.Ink,
    onSurfaceVariant = OtColors.MutedOnLight,
    outlineVariant = OtColors.DividerLight,
)

val OtDarkColorScheme = darkColorScheme(
    primary = OtColors.Signal,
    onPrimary = OtColors.Ink,
    secondary = OtColors.White,
    onSecondary = OtColors.Ink,
    tertiary = OtColors.Volt,
    onTertiary = OtColors.Ink,
    background = OtColors.Ink,
    onBackground = OtColors.White,
    surface = OtColors.Ink2,
    onSurface = OtColors.White,
    onSurfaceVariant = OtColors.MutedOnDark,
    outlineVariant = OtColors.InkLine,
)

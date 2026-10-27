package dev.trainingplus.core.designsystem

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

object OpenTrainingColors {
    val Ink = Color(0xFF0B1220)
    val Ink2 = Color(0xFF16213A)
    val InkLine = Color(0xFF24304A)
    val Signal = Color(0xFFFF5426)
    val SignalPressed = Color(0xFFE0441A)
    val Chalk = Color(0xFFF4F5F7)
    val White = Color(0xFFFFFFFF)
    val Volt = Color(0xFFD4FF3A)
    val MutedOnLight = Color(0xFF5B6475)
    val MutedOnDark = Color(0xFF9AA3B5)
    val DividerLight = Color(0xFFE3E7ED)
    val Cyan = Color(0xFF22D3EE)
    val CyanDeep = Color(0xFF0E8FA8)
    val VoltDeep = Color(0xFF5E8C00)
    val Ultraviolet = Color(0xFFA78BFA)
    val UltravioletDeep = Color(0xFF6D3FE0)
}

val OpenTrainingLightColors =
    lightColorScheme(
        primary = OpenTrainingColors.Signal,
        onPrimary = OpenTrainingColors.Ink,
        primaryContainer = OpenTrainingColors.Ink,
        onPrimaryContainer = OpenTrainingColors.White,
        inversePrimary = OpenTrainingColors.Signal,
        secondary = OpenTrainingColors.Ink,
        onSecondary = OpenTrainingColors.White,
        secondaryContainer = OpenTrainingColors.DividerLight,
        onSecondaryContainer = OpenTrainingColors.Ink,
        tertiary = OpenTrainingColors.Volt,
        onTertiary = OpenTrainingColors.Ink,
        tertiaryContainer = OpenTrainingColors.Chalk,
        onTertiaryContainer = OpenTrainingColors.Ink,
        background = OpenTrainingColors.Chalk,
        onBackground = OpenTrainingColors.Ink,
        surface = OpenTrainingColors.White,
        onSurface = OpenTrainingColors.Ink,
        surfaceVariant = OpenTrainingColors.Chalk,
        onSurfaceVariant = OpenTrainingColors.MutedOnLight,
        surfaceTint = Color.Transparent,
        inverseSurface = OpenTrainingColors.Ink,
        inverseOnSurface = OpenTrainingColors.White,
        outline = OpenTrainingColors.MutedOnLight,
        outlineVariant = OpenTrainingColors.DividerLight,
        scrim = OpenTrainingColors.Ink,
        surfaceBright = OpenTrainingColors.White,
        surfaceDim = OpenTrainingColors.DividerLight,
        surfaceContainerLowest = OpenTrainingColors.White,
        surfaceContainerLow = OpenTrainingColors.White,
        surfaceContainer = OpenTrainingColors.Chalk,
        surfaceContainerHigh = OpenTrainingColors.DividerLight,
        surfaceContainerHighest = OpenTrainingColors.DividerLight,
    )

val OpenTrainingDarkColors =
    darkColorScheme(
        primary = OpenTrainingColors.Signal,
        onPrimary = OpenTrainingColors.Ink,
        primaryContainer = OpenTrainingColors.InkLine,
        onPrimaryContainer = OpenTrainingColors.White,
        inversePrimary = OpenTrainingColors.Signal,
        secondary = OpenTrainingColors.White,
        onSecondary = OpenTrainingColors.Ink,
        secondaryContainer = OpenTrainingColors.InkLine,
        onSecondaryContainer = OpenTrainingColors.White,
        tertiary = OpenTrainingColors.Volt,
        onTertiary = OpenTrainingColors.Ink,
        tertiaryContainer = OpenTrainingColors.Ink2,
        onTertiaryContainer = OpenTrainingColors.White,
        background = OpenTrainingColors.Ink,
        onBackground = OpenTrainingColors.White,
        surface = OpenTrainingColors.Ink2,
        onSurface = OpenTrainingColors.White,
        surfaceVariant = OpenTrainingColors.InkLine,
        onSurfaceVariant = OpenTrainingColors.MutedOnDark,
        surfaceTint = Color.Transparent,
        inverseSurface = OpenTrainingColors.Chalk,
        inverseOnSurface = OpenTrainingColors.Ink,
        outline = OpenTrainingColors.MutedOnDark,
        outlineVariant = OpenTrainingColors.InkLine,
        scrim = OpenTrainingColors.Ink,
        surfaceBright = OpenTrainingColors.InkLine,
        surfaceDim = OpenTrainingColors.Ink,
        surfaceContainerLowest = OpenTrainingColors.Ink,
        surfaceContainerLow = OpenTrainingColors.Ink2,
        surfaceContainer = OpenTrainingColors.Ink2,
        surfaceContainerHigh = OpenTrainingColors.InkLine,
        surfaceContainerHighest = OpenTrainingColors.InkLine,
    )

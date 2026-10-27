package com.opentraining.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Tokens Material3 has no slot for (deltas, soft tints). Read via OtTheme.extra. */
@Immutable
data class OtExtraColors(
    val emberSoft: Color, val emberInk: Color,
    val up: Color, val upSoft: Color,
    val down: Color, val downSoft: Color,
    val muted: Color, val line: Color, val ink2: Color,
)

val LocalOtExtra = staticCompositionLocalOf { lightExtra }

private val lightExtra = OtExtraColors(
    OtLight.EmberSoft, OtLight.EmberInk, OtLight.Up, OtLight.UpSoft,
    OtLight.Down, OtLight.DownSoft, OtLight.Muted, OtLight.Line, OtLight.Ink2,
)
private val darkExtra = OtExtraColors(
    OtDark.EmberSoft, OtDark.EmberInk, OtDark.Up, OtDark.UpSoft,
    OtDark.Down, OtDark.DownSoft, OtDark.Muted, OtDark.Line, OtDark.Ink2,
)

private val LightScheme = lightColorScheme(
    primary = OtLight.Ember, onPrimary = OtLight.OnEmber,
    primaryContainer = OtLight.EmberSoft, onPrimaryContainer = OtLight.EmberInk,
    background = OtLight.Bg, onBackground = OtLight.Ink,
    surface = OtLight.Card, onSurface = OtLight.Ink,
    surfaceVariant = OtLight.Muted, onSurfaceVariant = OtLight.Ink2,
    outline = OtLight.Line, outlineVariant = OtLight.Line,
)
private val DarkScheme = darkColorScheme(
    primary = OtDark.Ember, onPrimary = OtDark.OnEmber,
    primaryContainer = OtDark.EmberSoft, onPrimaryContainer = OtDark.EmberInk,
    background = OtDark.Bg, onBackground = OtDark.Ink,
    surface = OtDark.Card, onSurface = OtDark.Ink,
    surfaceVariant = OtDark.Muted, onSurfaceVariant = OtDark.Ink2,
    outline = OtDark.Line, outlineVariant = OtDark.Line,
)

@Composable
fun OpenTrainingTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    // Dynamic colour is intentionally OFF so the brand accent stays consistent.
    androidx.compose.runtime.CompositionLocalProvider(LocalOtExtra provides if (dark) darkExtra else lightExtra) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = OtTypography,
            content = content,
        )
    }
}

object OtTheme {
    val extra: OtExtraColors @Composable get() = LocalOtExtra.current
}

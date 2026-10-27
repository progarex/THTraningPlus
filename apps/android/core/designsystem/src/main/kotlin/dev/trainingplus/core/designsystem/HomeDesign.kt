package dev.trainingplus.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

data class HomeDesignColors(
    val background: Color,
    val card: Color,
    val muted: Color,
    val line: Color,
    val ink: Color,
    val ink2: Color,
    val ember: Color,
    val onEmber: Color,
    val emberSoft: Color,
    val emberInk: Color,
    val up: Color,
    val upSoft: Color,
    val down: Color,
    val downSoft: Color,
    val navigation: Color,
) {
    fun withPalette(
        palette: OpenTrainingPalette,
        darkTheme: Boolean,
    ): HomeDesignColors {
        if (palette == OpenTrainingPalette.Default) return this
        val scheme = palette.colorScheme(darkTheme)
        val soft = lerp(card, scheme.primary, if (darkTheme) .18f else .12f)
        val ink =
            (0..20).asSequence().map { lerp(scheme.primary, this.ink, it / 20f) }.first {
                listOf(soft, background, navigation).all { surface ->
                    BackdropContrast.contrast(it.toArgb(), surface.toArgb()) >= 4.5
                }
            }
        return copy(ember = scheme.primary, onEmber = scheme.onPrimary, emberSoft = soft, emberInk = ink)
    }

    fun scheme(): ColorScheme {
        val base = if (background == Light.background) lightColorScheme() else darkColorScheme()
        return base.copy(
            primary = ember, onPrimary = onEmber, primaryContainer = emberSoft, onPrimaryContainer = emberInk,
            secondary = ember, onSecondary = onEmber, secondaryContainer = emberSoft, onSecondaryContainer = emberInk,
            tertiary = ember, onTertiary = onEmber, tertiaryContainer = emberSoft, onTertiaryContainer = emberInk,
            background = background, onBackground = ink, surface = card, onSurface = ink,
            surfaceVariant = muted, onSurfaceVariant = ink2, outline = line, outlineVariant = line,
            surfaceTint = Color.Transparent, surfaceContainer = muted, surfaceContainerLow = card,
            surfaceContainerHigh = muted, surfaceContainerHighest = muted, surfaceContainerLowest = background,
            surfaceBright = card, surfaceDim = background,
        )
    }

    companion object {
        val Light =
            HomeDesignColors(
                Color(0xFFF6F5F2), Color.White, Color(0xFFECEAE5), Color(0xFFE4E1DB),
                Color(0xFF111418), Color(0xFF565B63), Color(0xFFC93A12), Color.White,
                Color(0xFFFCE9E2), Color(0xFFA82F0D), Color(0xFF17704F), Color(0xFFE2F2EA),
                Color(0xFF9A4A00), Color(0xFFFBEBDD), Color.White,
            )
        val Dark =
            HomeDesignColors(
                Color(0xFF0E1013), Color(0xFF181B20), Color(0xFF22262C), Color(0xFF2A2E35),
                Color(0xFFF3F2EF), Color(0xFFA6ABB3), Color(0xFFFF6A3D), Color(0xFF1A0A04),
                Color(0xFF3A1E15), Color(0xFFFF8A63), Color(0xFF4CC08F), Color(0xFF15302A),
                Color(0xFFF0A35A), Color(0xFF352616), Color(0xFF14171B),
            )
    }
}

val homeDesignColors: HomeDesignColors
    @Composable get() {
        val appearance = LocalOpenTrainingAppearance.current
        return (if (appearance.darkTheme) HomeDesignColors.Dark else HomeDesignColors.Light)
            .withPalette(appearance.palette, appearance.darkTheme)
    }

val BarlowSemiCondensed =
    FontFamily(
        Font(R.font.barlow_semi_condensed_medium, FontWeight.Medium),
        Font(R.font.barlow_semi_condensed_semibold, FontWeight.SemiBold),
    )

fun homeTypography(scale: OpenTrainingTextScale): Typography {
    fun text(
        size: Int,
        line: Int,
        weight: FontWeight = FontWeight.Medium,
        metric: Boolean = false,
    ): TextStyle {
        val scaled = scaledTextSize(size.toFloat(), scale.factor)
        return TextStyle(
            fontFamily = if (metric) BarlowSemiCondensed else Inter,
            fontWeight = weight,
            fontSize = scaled.sp,
            lineHeight = (line * scaled / size).sp,
            fontFeatureSettings = if (metric) "tnum" else null,
        )
    }
    return Typography(
        displayLarge = text(48, 48, FontWeight.SemiBold, true),
        displayMedium = text(34, 38, FontWeight.SemiBold, true),
        displaySmall = text(32, 36, FontWeight.SemiBold, true),
        headlineLarge = text(32, 38, FontWeight.Bold).copy(letterSpacing = (-0.02).em),
        headlineMedium = text(28, 34, FontWeight.Bold).copy(letterSpacing = (-0.02).em),
        headlineSmall = text(24, 30, FontWeight.Bold),
        titleLarge = text(20, 26, FontWeight.Bold),
        titleMedium = text(18, 24, FontWeight.Bold),
        titleSmall = text(14, 20, FontWeight.SemiBold),
        bodyLarge = text(16, 24, FontWeight.Normal),
        bodyMedium = text(14, 20, FontWeight.Normal),
        bodySmall = text(12, 16, FontWeight.Normal),
        labelLarge = text(15, 20, FontWeight.SemiBold),
        labelMedium = text(13, 18),
        labelSmall = text(12, 16),
    )
}

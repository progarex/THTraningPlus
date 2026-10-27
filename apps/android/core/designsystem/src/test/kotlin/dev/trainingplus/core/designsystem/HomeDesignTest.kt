package dev.trainingplus.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDesignTest {
    @Test fun suppliedTextPairsMeetWcagInBothThemes() {
        for (colors in listOf(HomeDesignColors.Light, HomeDesignColors.Dark)) {
            val pairs =
                listOf(
                    colors.ink to colors.card, colors.ink to colors.background,
                    colors.ink2 to colors.card, colors.ink2 to colors.background, colors.ink2 to colors.muted,
                    colors.onEmber to colors.ember, colors.emberInk to colors.emberSoft,
                    colors.emberInk to colors.background, colors.up to colors.upSoft, colors.down to colors.downSoft,
                    colors.ink2 to colors.navigation,
                )
            pairs.forEach { (text, background) ->
                val ratio = BackdropContrast.contrast(text.toArgb(), background.toArgb())
                assertTrue("$text on $background: $ratio", ratio >= 4.5)
            }
        }
    }

    @Test fun defaultHomeTokensAndMetricTypographyRemainUnchanged() {
        assertEquals(Color(0xFFF6F5F2), HomeDesignColors.Light.scheme().background)
        assertEquals(Color(0xFF0E1013), HomeDesignColors.Dark.scheme().background)
        assertEquals(Color(0xFFC93A12), HomeDesignColors.Light.scheme().primary)
        assertEquals(Color(0xFFFF6A3D), HomeDesignColors.Dark.scheme().primary)
        for (scale in OpenTrainingTextScale.entries) {
            val type = homeTypography(scale)
            assertEquals(BarlowSemiCondensed, type.displayLarge.fontFamily)
            assertEquals("tnum", type.displayLarge.fontFeatureSettings)
            assertEquals(Inter, type.headlineMedium.fontFamily)
            assertTrue(type.labelSmall.fontSize.value >= 12)
            assertTrue(type.displayLarge.fontSize.value >= 44)
        }
    }

    @Test fun allTypographyRolesUseHomeFontsAndScaleWithThePreference() {
        fun roles(scale: OpenTrainingTextScale) =
            homeTypography(scale).let {
                listOf(
                    it.displayLarge, it.displayMedium, it.displaySmall,
                    it.headlineLarge, it.headlineMedium, it.headlineSmall,
                    it.titleLarge, it.titleMedium, it.titleSmall,
                    it.bodyLarge, it.bodyMedium, it.bodySmall,
                    it.labelLarge, it.labelMedium, it.labelSmall,
                )
            }
        roles(OpenTrainingTextScale.COMPACT).zip(roles(OpenTrainingTextScale.LARGE)).forEachIndexed { index, (compact, large) ->
            assertEquals(if (index < 3) BarlowSemiCondensed else Inter, large.fontFamily)
            assertTrue("role $index scales", large.fontSize > compact.fontSize)
            assertTrue("role $index line height scales", large.lineHeight > compact.lineHeight)
        }
    }

    @Test fun everySelectedPaletteUpdatesHomeAccentsWithoutChangingLayoutNeutrals() {
        for (dark in listOf(false, true)) {
            val base = if (dark) HomeDesignColors.Dark else HomeDesignColors.Light
            assertEquals(base, base.withPalette(OpenTrainingPalette.Default, dark))
            val colors = OpenTrainingPalette.entries.map { base.withPalette(it, dark) }
            assertEquals(8, colors.map { it.ember }.distinct().size)
            assertEquals(8, colors.map { it.emberSoft }.distinct().size)
            colors.forEach {
                assertEquals(base.background, it.background)
                assertEquals(base.card, it.card)
                assertEquals(base.navigation, it.navigation)
                listOf(it.onEmber to it.ember, it.emberInk to it.emberSoft, it.emberInk to it.background).forEach { (text, bg) ->
                    assertTrue("$text on $bg", BackdropContrast.contrast(text.toArgb(), bg.toArgb()) >= 4.5)
                }
            }
        }
    }

    @Test fun logoChoosesMostContrastingVariantRatherThanSystemNightMode() {
        listOf(Color.White, HomeDesignColors.Light.card, HomeDesignColors.Light.background).forEach {
            assertEquals(R.drawable.logo_horizontal, contrastingLogoResource(it))
        }
        listOf(Color.Black, HomeDesignColors.Dark.card, HomeDesignColors.Dark.background).forEach {
            assertEquals(R.drawable.logo_horizontal_on_dark, contrastingLogoResource(it))
        }
    }
}

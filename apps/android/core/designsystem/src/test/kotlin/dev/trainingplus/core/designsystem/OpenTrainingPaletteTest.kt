package dev.trainingplus.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenTrainingPaletteTest {
    private fun ratio(
        a: Color,
        b: Color,
    ) = BackdropContrast.contrast(a.toArgb(), b.toArgb())

    private fun check(
        name: String,
        a: Color,
        b: Color,
        min: Double,
    ) {
        val value = ratio(a, b)
        assertTrue("$name was $value, needs $min", value >= min)
    }

    private fun verify(
        label: String,
        s: ColorScheme,
    ) {
        check("$label onPrimary", s.onPrimary, s.primary, 4.5)
        check("$label onSecondary", s.onSecondary, s.secondary, 4.5)
        check("$label onTertiary", s.onTertiary, s.tertiary, 4.5)
        check("$label onError", s.onError, s.error, 4.5)
        check("$label onPrimaryContainer", s.onPrimaryContainer, s.primaryContainer, 4.5)
        check("$label onSecondaryContainer", s.onSecondaryContainer, s.secondaryContainer, 4.5)
        check("$label onTertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer, 4.5)
        check("$label onBackground", s.onBackground, s.background, 7.0)
        check("$label onSurface", s.onSurface, s.surface, 7.0)
        check("$label onSurfaceVariant/surface", s.onSurfaceVariant, s.surface, 4.5)
        check("$label onSurfaceVariant/background", s.onSurfaceVariant, s.background, 4.5)
        check("$label onSurfaceVariant/variant", s.onSurfaceVariant, s.surfaceVariant, 4.5)
        check("$label inverse", s.inverseOnSurface, s.inverseSurface, 4.5)
        check("$label primary/surface", s.primary, s.surface, 3.0)
        check("$label outline/surface", s.outline, s.surface, 3.0)
    }

    @Test
    fun everyPaletteMeetsWcagInDarkAndLightModes() {
        for (palette in OpenTrainingPalette.entries) {
            verify("${palette.name} dark", palette.colorScheme(darkTheme = true))
            verify("${palette.name} light", palette.colorScheme(darkTheme = false))
        }
    }

    @Test
    fun darkAccentsStayReadableAsLargeTextAndIconsOnInk() {
        for (palette in OpenTrainingPalette.entries) {
            val dark = palette.colorScheme(darkTheme = true)
            check("${palette.name} primary/background", dark.primary, dark.background, 4.5)
        }
    }

    @Test
    fun palettesOnlyChangeAccentRolesNotNeutrals() {
        for (dark in listOf(true, false)) {
            val base = OpenTrainingPalette.SIGNAL_ORANGE.colorScheme(dark)
            for (palette in OpenTrainingPalette.entries) {
                val scheme = palette.colorScheme(dark)
                assertEquals(base.background, scheme.background)
                assertEquals(base.surface, scheme.surface)
                assertEquals(base.onSurface, scheme.onSurface)
                assertEquals(base.onSurfaceVariant, scheme.onSurfaceVariant)
            }
            assertEquals(8, OpenTrainingPalette.entries.map { it.colorScheme(dark).primary }.distinct().size)
        }
    }

    @Test
    fun signalOrangeDefaultKeepsTheExistingBrandSchemes() {
        assertEquals(OpenTrainingPalette.SIGNAL_ORANGE, OpenTrainingPalette.Default)
        assertEquals(OpenTrainingDarkColors.toString(), OpenTrainingPalette.Default.colorScheme(true).toString())
        assertEquals(OpenTrainingLightColors.toString(), OpenTrainingPalette.Default.colorScheme(false).toString())
    }

    @Test
    fun paletteKeysAreStableAndUnknownKeysFallBack() {
        assertEquals(
            listOf("signal", "cyan", "volt", "ultraviolet", "rose", "mint", "sky", "amber"),
            OpenTrainingPalette.entries.map { it.key },
        )
        assertEquals(OpenTrainingPalette.ULTRAVIOLET, OpenTrainingPalette.fromKey("ultraviolet"))
        assertEquals(OpenTrainingPalette.SIGNAL_ORANGE, OpenTrainingPalette.fromKey("neon"))
        assertEquals(OpenTrainingPalette.SIGNAL_ORANGE, OpenTrainingPalette.fromKey(null))
    }
}

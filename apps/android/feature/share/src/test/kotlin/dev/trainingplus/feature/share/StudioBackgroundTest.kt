package dev.trainingplus.feature.share

import dev.trainingplus.core.designsystem.BackdropColors
import dev.trainingplus.core.designsystem.BackdropContrast
import dev.trainingplus.core.designsystem.BackdropPreset
import dev.trainingplus.core.designsystem.BackdropRenderer
import dev.trainingplus.core.designsystem.BackdropVariant
import dev.trainingplus.core.designsystem.OpenTrainingPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioBackgroundTest {
    @Test
    fun retiredDecorativePresetsAndPlainInkMigrateExplicitlyToContour() {
        assertEquals(BackgroundKind.CONTOUR_MESH, BackgroundKind.fromStored("INK"))
        assertEquals(BackgroundKind.CONTOUR_MESH, BackgroundKind.fromStored("CHALK"))
        assertEquals(BackgroundKind.VELOCITY_LINES, BackgroundKind.fromStored("SIGNAL"))
        assertEquals(BackgroundKind.CONTOUR_MESH, BackgroundKind.fromStored("INK_GRADIENT"))
        assertEquals(BackgroundKind.VELOCITY_LINES, BackgroundKind.fromStored("SIGNAL_GRADIENT"))
        for (retired in BackgroundKind.retired.keys - "INK") assertNull(BackgroundKind.entries.find { it.name == retired })
        for (target in BackgroundKind.retired.values) assertTrue(target in BackgroundKind.designed)
    }

    @Test
    fun mediaTransparentAndCurrentValuesRoundTripAndUnknownFallsBackToContour() {
        for (kind in BackgroundKind.entries - BackgroundKind.INK) assertEquals(kind, BackgroundKind.fromStored(kind.name))
        assertEquals(BackgroundKind.PHOTO, BackgroundKind.fromStored("PHOTO"))
        assertEquals(BackgroundKind.VIDEO, BackgroundKind.fromStored("VIDEO"))
        assertEquals(BackgroundKind.TRANSPARENT, BackgroundKind.fromStored("TRANSPARENT"))
        assertEquals(BackgroundKind.CONTOUR_MESH, BackgroundKind.Default)
        assertEquals(BackgroundKind.CONTOUR_MESH, BackgroundKind.fromStored("AURORA"))
        assertEquals(BackgroundKind.CONTOUR_MESH, BackgroundKind.fromStored(null))
        assertEquals(BackgroundKind.CONTOUR_MESH, StudioChoices().background)
        assertEquals(BackgroundKind.CONTOUR_MESH, Background().kind)
        assertEquals(OpenTrainingPalette.Default, Background().palette)
    }

    @Test
    fun selectorOffersOnlyProceduralPresetsWithoutInkOrMedia() {
        assertEquals(BackgroundKind.CONTOUR_MESH, BackgroundKind.designed.first())
        assertEquals(BackdropPreset.entries, BackgroundKind.designed.map { requireNotNull(it.backdrop) })
        for (kind in listOf(BackgroundKind.PHOTO, BackgroundKind.VIDEO, BackgroundKind.TRANSPARENT, BackgroundKind.INK)) {
            assertNull(kind.backdrop)
            assertFalse(kind in BackgroundKind.designed)
        }
    }

    @Test
    fun everyPaletteShareBackdropKeepsCardTextAndAccentsReadable() {
        val white = 0xFFFFFFFF.toInt()
        for (palette in OpenTrainingPalette.entries) {
            val colors = BackdropColors.share(palette)
            assertEquals(palette.shareAccent, colors.accent)
            assertEquals(palette.shareHighlight, colors.secondary)
            assertTrue(palette.shareAccent != palette.shareHighlight)
            val alpha = BackdropRenderer.layerAlpha(colors, BackdropVariant.SHARE)
            assertTrue(alpha > 0)
            for (step in 0..alpha) {
                for (tone in listOf(colors.accent, colors.secondary, colors.neutral)) {
                    for (base in listOf(colors.baseTop, colors.baseBottom)) {
                        val pixel = BackdropContrast.mix(base, tone, step / 255f)
                        assertTrue("$palette text", BackdropContrast.contrast(white, pixel) >= 4.5)
                        // Ring/route/fastest split (accent) and the bold "PR" badge (highlight) are large/graphical: 3:1.
                        // Checked over the base and the dominant neutral mesh; the sparse thin accent strokes are
                        // decorative and may cross marks of a similar hue.
                        if (tone == colors.neutral) {
                            assertTrue("$palette accent", BackdropContrast.contrast(colors.accent, pixel) >= 3.0)
                            assertTrue("$palette highlight", BackdropContrast.contrast(colors.secondary, pixel) >= 3.0)
                        }
                    }
                }
            }
        }
        assertEquals(BackdropColors.share(OpenTrainingPalette.SIGNAL_ORANGE), BackdropColors.Share)
    }
}

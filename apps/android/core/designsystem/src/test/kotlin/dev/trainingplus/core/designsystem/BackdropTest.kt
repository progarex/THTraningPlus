package dev.trainingplus.core.designsystem

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackdropTest {
    @Test
    fun geometryIsDeterministicForEveryPresetAndVariant() {
        for (preset in BackdropPreset.entries) {
            for (variant in BackdropVariant.entries) {
                val a = BackdropGeometry.strokes(preset, variant, 1080f, 1920f)
                val b = BackdropGeometry.strokes(preset, variant, 1080f, 1920f)
                assertTrue(a.isNotEmpty())
                assertEquals(a.size, b.size)
                a.zip(b).forEach { (x, y) ->
                    assertArrayEquals(x.points, y.points, 0f)
                    assertEquals(x.tone, y.tone)
                    assertEquals(x.width, y.width, 0f)
                }
            }
        }
    }

    @Test
    fun geometryIsFiniteNearTheCanvasAndScreenIsSparserThanShare() {
        for (preset in BackdropPreset.entries) {
            val screen = BackdropGeometry.strokes(preset, BackdropVariant.SCREEN, 400f, 800f)
            val share = BackdropGeometry.strokes(preset, BackdropVariant.SHARE, 400f, 800f)
            assertTrue("$preset screen should be restrained", screen.size < share.size)
            assertTrue(screen.maxOf { it.width } < share.maxOf { it.width })
            for (stroke in screen + share) {
                assertTrue(stroke.points.size >= 4 && stroke.points.size % 2 == 0)
                stroke.points.forEach { assertTrue(it.isFinite()) }
                for (i in stroke.points.indices step 2) {
                    assertTrue(stroke.points[i] in -1700f..2100f)
                    assertTrue(stroke.points[i + 1] in -400f..1200f)
                }
            }
            assertTrue(share.any { it.tone == BackdropTone.ACCENT })
            assertTrue(share.count { it.tone == BackdropTone.NEUTRAL } > share.count { it.tone == BackdropTone.ACCENT })
        }
    }

    @Test
    fun presetsProduceDistinctGeometryAndEmptyCanvasesDrawNothing() {
        val signatures =
            BackdropPreset.entries.map { preset ->
                BackdropGeometry.strokes(preset, BackdropVariant.SHARE, 1080f, 1350f).sumOf { s -> s.points.sum().toDouble() }
            }
        assertEquals(4, signatures.distinct().size)
        assertTrue(BackdropGeometry.strokes(BackdropPreset.PRISM_GRID, BackdropVariant.SCREEN, 0f, 100f).isEmpty())
    }

    @Test
    fun presetKeysMapNoneAndUnknownValues() {
        assertEquals(listOf("contour", "velocity", "topographic", "prism"), BackdropPreset.entries.map { it.key })
        assertNull(BackdropPreset.fromKey("none"))
        assertEquals(BackdropPreset.PRISM_GRID, BackdropPreset.fromKey("prism"))
        assertEquals(BackdropPreset.CONTOUR_MESH, BackdropPreset.fromKey("aurora"))
    }

    @Test
    fun contrastMathMatchesWcagReferences() {
        assertEquals(21.0, BackdropContrast.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertEquals(1.0, BackdropContrast.contrast(0xFF777777.toInt(), 0xFF777777.toInt()), 0.0001)
        assertEquals(0xFF808080.toInt(), BackdropContrast.mix(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f))
        assertEquals(0xFF0B1220.toInt(), BackdropContrast.mix(0xFF0B1220.toInt(), 0xFFFF5426.toInt(), 0f))
        assertEquals(0xFFFF5426.toInt(), BackdropContrast.mix(0xFF0B1220.toInt(), 0xFFFF5426.toInt(), 1f))
    }

    private fun assertProtected(
        colors: BackdropColors,
        variant: BackdropVariant,
    ): Int {
        val alpha = BackdropContrast.safeLayerAlpha(colors, variant.maxAlpha)
        assertTrue(alpha <= (variant.maxAlpha * 255).toInt())
        val tones = listOf(colors.accent, colors.secondary, colors.neutral)
        for (step in 0..alpha) {
            for (tone in tones) {
                for (base in listOf(colors.baseTop, colors.baseBottom)) {
                    val pixel = BackdropContrast.mix(base, tone, step / 255f)
                    for (text in colors.texts) {
                        assertTrue(BackdropContrast.contrast(text, pixel) >= colors.minContrast)
                    }
                }
            }
        }
        return alpha
    }

    @Test
    fun screenBackdropsKeepTextContrastForEveryPaletteAndMode() {
        for (palette in OpenTrainingPalette.entries) {
            for (dark in listOf(true, false)) {
                val alpha = assertProtected(palette.colorScheme(dark).backdropColors(), BackdropVariant.SCREEN)
                assertTrue("$palette dark=$dark lines should remain visible", alpha >= 12)
            }
        }
    }

    @Test
    fun shareBackdropIsExpressiveButKeepsWhiteTextReadable() {
        val alpha = assertProtected(BackdropColors.Share, BackdropVariant.SHARE)
        val screenMax = (BackdropVariant.SCREEN.maxAlpha * 255).toInt()
        assertTrue("share alpha $alpha should exceed restrained screen cap", alpha > screenMax)
    }

    @Test
    fun solverRefusesLinesWhenTheBaseItselfFails() {
        val grey = 0xFF777777.toInt()
        val colors = BackdropColors(grey, grey, grey, grey, grey, listOf(0xFF7A7A7A.toInt()))
        assertEquals(0, BackdropContrast.safeLayerAlpha(colors, 1f))
    }

    @Test
    fun screenBackdropColoursFollowThemeRoles() {
        val scheme = OpenTrainingPalette.ELECTRIC_CYAN.colorScheme(darkTheme = true)
        val colors = scheme.backdropColors()
        assertEquals(scheme.background.toArgb(), colors.baseTop)
        assertEquals(scheme.primary.toArgb(), colors.accent)
        assertEquals(listOf(scheme.onBackground.toArgb(), scheme.onSurfaceVariant.toArgb()), colors.texts)
    }
}

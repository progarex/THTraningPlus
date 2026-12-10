package dev.trainingplus.feature.competition

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CompetitionOverlayRendererTest {
    @Test
    fun backgroundSwitchesAreIndependentAndLogoHasNoFooterPanel() {
        val renderer = CompetitionOverlayRenderer(InstrumentationRegistry.getInstrumentation().targetContext)
        for (height in listOf(405, 1280)) {
            for ((timerBackground, identityBackground) in listOf(true to false, false to true, false to false)) {
                val bitmap = Bitmap.createBitmap(720, height, Bitmap.Config.ARGB_8888)
                try {
                    renderer.draw(
                        Canvas(bitmap),
                        height.toFloat(),
                        CompetitionTimerPosition.TOP_LEFT,
                        OverlayLabels("ATHLETE", "", "WORKOUT"),
                        ClockReading(ClockPhase.READY, 0, 0),
                        null,
                        CompetitionOverlayOptions(timerBackground = timerBackground, identityBackground = identityBackground),
                    )
                    assertEquals(identityBackground, Color.alpha(bitmap.getPixel(36, 36)) > 0)
                    assertEquals(timerBackground, Color.alpha(bitmap.getPixel(36, 132)) > 0)
                    var logoPixels = 0
                    for (y in height - 50 until height - 28) {
                        for (x in 28 until 692) {
                            val alpha = Color.alpha(bitmap.getPixel(x, y))
                            if (x < 544) assertEquals("Logo must not have a full-width background", 0, alpha)
                            if (x >= 544 && alpha > 0) logoPixels++
                        }
                    }
                    assertTrue("Small bottom-right logo is missing", logoPixels > 100)
                    assertEquals(0, Color.alpha(bitmap.getPixel(544, height - 50)))
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    @Test
                fun transparentTextHasNoOrangeLineOrDotAndEveryLineFollowsTheChosenEdgeAtAllSizes() {
                    val renderer = CompetitionOverlayRenderer(InstrumentationRegistry.getInstrumentation().targetContext)
                    for (size in CompetitionOverlaySize.entries) {
                        for (right in listOf(false, true)) {
                            val side = if (right) CompetitionTimerPosition.TOP_RIGHT else CompetitionTimerPosition.TOP_LEFT
                            val options =
                                CompetitionOverlayOptions(
                                    timerSize = size, timerBackground = false,
                                    identityPosition = side, identitySize = size, identityBackground = false,
                                )
                            val layout = CompetitionOverlayLayout(1280f, side, options)
                            val bitmap = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
                            try {
                                renderer.draw(
                                    Canvas(bitmap), 1280f, side, OverlayLabels("ATHLETE", "RX", "WORKOUT"),
                                    ClockReading(ClockPhase.RUNNING, 12345, 12345), "R1/3", options,
                                )
                                val pixels = IntArray(720 * 1280)
                                bitmap.getPixels(pixels, 0, 720, 0, 0, 720, 1280)
                                assertFalse(
                                    "No-background overlays must not draw orange decoration",
                                    pixels.any { Color.alpha(it) > 0 && Color.red(it) > Color.green(it) + 60 },
                                )
                                for ((top, baseline, font) in listOf(
                                    Triple(layout.identity.top, 34f, 25f),
                                    Triple(layout.identity.top, 60f, 18f),
                                    Triple(layout.identity.top, 86f, 19f),
                                    Triple(layout.timer.top, 28f, 17f),
                                    Triple(layout.timer.top, 79f, 42f),
                                    Triple(layout.timer.top, 108f, 16f),
                                )) {
                                    assertTextEdge(bitmap, top + baseline * size.scale, font * size.scale, size.scale, right)
                                }
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }

                private fun assertTextEdge(bitmap: Bitmap, baseline: Float, font: Float, scale: Float, right: Boolean) {
                    var left = bitmap.width
                    var last = -1
                    for (y in (baseline - font).toInt()..(baseline + 6f * scale).toInt()) {
                        for (x in 0 until bitmap.width) {
                            if (Color.alpha(bitmap.getPixel(x, y)) > 100) {
                                left = minOf(left, x)
                                last = maxOf(last, x)
                            }
                        }
                    }
                    assertTrue("Text line is missing", last >= left)
                    if (right) {
                        assertTrue("Right-aligned line ends at $last instead of the shared edge", last in 672..676)
                    } else {
                        assertTrue("Left-aligned line starts at $left instead of the shared edge", left in 44..48)
                    }
                }
}

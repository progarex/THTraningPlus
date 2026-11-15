package dev.trainingplus.feature.share

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.TrainingResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Graphics & Media Engineer: pixel/dimension contracts; approved golden comparisons remain QA-owned. */
@RunWith(AndroidJUnit4::class)
class StudioRendererTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val fixture =
        ShareCardData(
            title = "Long workout title ".repeat(10), date = "2026-10-22", score = "123:45", supporting = "Rx · 1:23:45",
            rows = (1..50).map { CardRow("Movement $it ".repeat(8), "200 kg × 20", "Detail ".repeat(15)) },
            splits = (1..20).map { CardSplit("$it km", 180.0 + it) },
            stats = listOf(CardStat("Distance", "12.34 km"), CardStat("Moving", "55:34"), CardStat("Pace", "4:30 /km")),
            route = listOf((0..20).map { RoutePoint(0.0, it * .001, it, it * 1_000_000_000L) }),
            gps = true, personalRecord = true,
        )

    @Test fun outdoorResultsLoadAndRenderWithoutDivisionInEveryLayout() {
        val id = "outdoor-projection-test"
        val database = JournalDatabase.open(context)
        try {
            TrackingRules.activities.forEach { workout ->
                database.training().deleteResult(id)
                val result = TrainingResult(
                    id, workout, LocalProfile("Test"),
                    listOf(BlockResult(PerformedScore.DistanceTime(1000.0, 300), Division.RX)),
                    "2026-01-01", 1,
                )
                database.training().insertResult(
                    TrainingResultRow(id, 1, LibraryJson.encodeToString(TrainingResult.serializer(), result)),
                )
                listOf(false, true).forEach { spanish ->
                    val card = loadStudio(context, StudioSource(sessionId = id, workoutName = workout.name), false, spanish).card
                    assertEquals("", card.supporting)
                    assertEquals(2, card.stats.size)
                    assertTrue(card.stats.none { it.value.contains("Rx", ignoreCase = true) })
                    applicableLayouts(card).forEach { layout ->
                        val bitmap = ShareCardRenderer.render(
                            context, card, Background(), AspectRatio.SQUARE, layout, preview = true, spanish = spanish,
                        )
                        try {
                            val png = java.io.ByteArrayOutputStream()
                            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, png))
                            assertTrue(png.size() > 0)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        } finally {
            database.training().deleteResult(id)
            database.close()
        }
    }

    @Test fun everyLayoutEveryRatioAndLanguageRendersFullSizeAndBoundedPreview() {
        listOf(false, true).forEach { spanish ->
            ShareLayout.entries.forEach { layout ->
                AspectRatio.entries.forEach { ratio ->
                    val full = ShareCardRenderer.render(context, fixture, Background(), ratio, layout, spanish = spanish)
                    try {
                        assertEquals(ratio.width, full.width)
                        assertEquals(ratio.height, full.height)
                        assertEquals(255, Color.alpha(full.getPixel(0, 0)))
                    } finally {
                        full.recycle()
                    }
                    val preview = ShareCardRenderer.render(context, fixture, Background(), ratio, layout, preview = true, spanish = spanish)
                    try {
                        assertTrue(maxOf(preview.width, preview.height) <= 360)
                    } finally {
                        preview.recycle()
                    }
                }
            }
        }
    }

    @Test fun bothOverlayColorsPreservePngAlphaAtEveryRatio() {
        val layouts = listOf(ShareLayout.OVERLAY_MINIMAL, ShareLayout.OVERLAY_STATS)
        layouts.forEach { layout ->
            listOf(false, true).forEach { ink ->
                AspectRatio.entries.forEach { ratio ->
                    val bitmap = ShareCardRenderer.render(context, fixture, Background(BackgroundKind.TRANSPARENT, ink), ratio, layout)
                    try {
                        assertTrue(bitmap.hasAlpha())
                        assertEquals(0, Color.alpha(bitmap.getPixel(0, 0)))
                        assertEquals(0, Color.alpha(bitmap.getPixel(bitmap.width - 1, bitmap.height - 1)))
                        val bytes = java.io.ByteArrayOutputStream()
                        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes))
                        val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes.toByteArray(), 0, bytes.size())
                        try {
                            assertEquals(0, Color.alpha(decoded.getPixel(0, 0)))
                        } finally {
                            decoded.recycle()
                        }
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
        }
    }

    @Test fun photoScrimMeetsContrastForBothTextColorsAndAdversarialExtrema() {
        val photo = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        try {
            photo.eraseColor(Color.WHITE)
            photo.setPixel(63, 63, Color.BLACK)
            val samples = ShareCardRenderer.sampleColors(photo)
            listOf(false, true).forEach { ink ->
                val bitmap =
                    ShareCardRenderer.render(
                        context,
                        fixture,
                        Background(BackgroundKind.PHOTO, ink, true),
                        AspectRatio.SQUARE,
                        ShareLayout.SCORE_HERO,
                        photo = photo,
                    )
                try {
                    val backdrop = bitmap.getPixel(0, 0)
                    assertTrue(CardContrast.ratio(if (ink) CardContrast.INK else Color.WHITE, backdrop) >= 4.5)
                    val alpha = CardContrast.scrimAlpha(samples, ink)
                    samples.forEach { sample ->
                        assertTrue(
                            CardContrast.ratio(
                                if (ink) CardContrast.INK else Color.WHITE,
                                CardContrast.composite(sample, if (ink) Color.WHITE else Color.BLACK, alpha),
                            ) >= 4.5,
                        )
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        } finally {
            photo.recycle()
        }
    }

    @Test fun inkOverlayUsesDarkLogoOnTransparentAndWhitePhotoBackgroundsEvenInSystemDarkMode() {
        val configuration =
            android.content.res.Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
        val darkContext = context.createConfigurationContext(configuration)
        val photo = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        try {
            for (kind in listOf(BackgroundKind.TRANSPARENT, BackgroundKind.PHOTO)) {
                val bitmap =
                    ShareCardRenderer.render(
                        darkContext,
                        fixture,
                        Background(kind, inkText = true),
                        AspectRatio.SQUARE,
                        ShareLayout.OVERLAY_MINIMAL,
                        photo = photo,
                    )
                try {
                    val logoWidth = 378
                    val logoHeight = (logoWidth * 132f / 799f).toInt()
                    val top = bitmap.height - 68 - logoHeight
                    var darkPixels = 0
                    for (y in top until top + logoHeight) for (x in 72 until 72 + logoWidth) {
                        val pixel = bitmap.getPixel(x, y)
                        if (Color.alpha(pixel) > 240 && Color.red(pixel) < 45 &&
                            Color.green(pixel) < 45 && Color.blue(pixel) < 45
                        ) {
                            darkPixels++
                        }
                    }
                    assertTrue("$kind logo must be dark instead of white", darkPixels > 500)
                    if (kind == BackgroundKind.PHOTO) assertEquals(Color.WHITE, bitmap.getPixel(65, top - 7))
                } finally {
                    bitmap.recycle()
                }
            }
        } finally {
            photo.recycle()
        }
    }
}

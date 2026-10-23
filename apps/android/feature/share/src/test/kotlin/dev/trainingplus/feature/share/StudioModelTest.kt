package dev.trainingplus.feature.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Graphics & Media Engineer: deterministic policy tests, independent of media codecs. */
class StudioModelTest {
    private val wod = ShareCardData("Amber Circuit", "2026-10-22", "4:32")

    @Test fun layoutsSkipMissingFactsAndChooseContextDefaults() {
        assertEquals(listOf(ShareLayout.SCORE_HERO, ShareLayout.OVERLAY_MINIMAL, ShareLayout.OVERLAY_STATS), applicableLayouts(wod))
        assertEquals(ShareLayout.SCORE_HERO, defaultLayout(wod))
        val gps = wod.copy(gps = true, rows = listOf(CardRow("Squat", "5 × 80 kg")), splits = listOf(CardSplit("1", 30.0)))
        assertEquals(ShareLayout.entries, applicableLayouts(gps))
        assertEquals(ShareLayout.ROUTE, defaultLayout(gps))
        assertFalse(
            ShareLayout.SPLITS in applicableLayouts(wod.copy(splits = listOf(CardSplit("bad", Double.NaN), CardSplit("zero", 0.0)))),
        )
    }

    @Test fun fullSizeDimensionsAndPreviewBudgetsAreExact() {
        val expected = listOf(1080 to 1920, 1080 to 1350, 1080 to 1080, 1920 to 1080)
        assertEquals(expected, AspectRatio.entries.map { it.dimensions() })
        AspectRatio.entries.forEach {
            val (w, h) = it.dimensions(preview = true)
            assertTrue(maxOf(w, h) <= 360)
            assertTrue(w % 2 == 0 && h % 2 == 0)
            assertEquals(it.width.toDouble() / it.height, w.toDouble() / h, 0.000001)
            val lower = it.dimensions(lowerResolution = true)
            assertEquals(720, minOf(lower.first, lower.second))
        }
        assertEquals(1280 to 720, AspectRatio.LANDSCAPE.dimensions(lowerResolution = true))
    }

    @Test fun breakdownShrinksThenSummarizesThenReportsOmission() {
        val rows = (1..30).map { CardRow("Movement $it", "$it reps") }
        val compact = planBreakdown(rows, 240f)
        assertEquals(14f, compact.textSize, 0f)
        assertTrue(compact.summarized)
        assertTrue(compact.omitted > 0)
        assertEquals(30, compact.rows.size + compact.omitted)
        assertTrue((compact.rows.size + 1) * compact.textSize * 2.4f <= 240)
        val grouped = planBreakdown(List(30) { CardRow("Squat", "5 reps") }, 240f)
        assertEquals(1, grouped.rows.size)
        assertEquals(0, grouped.omitted)
        val simple = planBreakdown(rows.take(2), 400f)
        assertFalse(simple.summarized)
        assertEquals(32f, simple.textSize, 0f)
    }

    @Test fun scrimMeetsSmallTextAndHeroContrastAcrossRgbCube() {
        assertEquals(21.0, CardContrast.ratio(-1, -16777216), .001)
        val colors =
            buildList {
                for (r in 0..255 step 51) for (g in 0..255 step 51) for (b in 0..255 step 51) {
                    add((255 shl 24) or (r shl 16) or (g shl 8) or b)
                }
            }
        listOf(false, true).forEach { ink ->
            val alpha = CardContrast.scrimAlpha(listOf(-1, -16777216), ink)
            colors.forEach { color ->
                val adjusted = CardContrast.composite(color, if (ink) -1 else -16777216, alpha)
                val contrast = CardContrast.ratio(if (ink) CardContrast.INK else -1, adjusted)
                assertTrue("contrast=$contrast ink=$ink color=$color", contrast >= 4.5)
                assertTrue(contrast >= 3)
            }
        }
        assertTrue(CardContrast.suggestedInk(listOf(-1)))
        assertFalse(CardContrast.suggestedInk(listOf(-16777216)))
    }

    @Test fun clipBoundsDefaultAndLimits() {
        assertEquals(ClipTrim(0, 10_000), ClipTrim.initial(60_000))
        assertEquals(ClipTrim(0, 3_000), ClipTrim.initial(3_000))
        assertTrue(ClipTrim(45_000, 60_000).valid(60_000))
        assertFalse(ClipTrim(0, 2_999).valid(60_000))
        assertFalse(ClipTrim(0, 15_001).valid(60_000))
        assertFalse(ClipTrim(0, 10_000).valid(60_001))
        assertFalse(ClipTrim(-1, 10_000).valid(60_000))
        assertFalse(ClipTrim(9_000, 15_000).valid(10_000))
        assertTrue(shouldRetryVideoAt720p(4001, 0))
        assertFalse(shouldRetryVideoAt720p(4001, 1))
        assertFalse(shouldRetryVideoAt720p(2001, 0))
    }

    @Test fun privacyAndElevationNeverBridgeNewSegmentsAfterClockRestart() {
        val route =
            (0..20).map { index ->
                RoutePoint(
                    0.0,
                    index * .001,
                    index,
                    (if (index < 10) index else index - 10) * 1_000_000_000L,
                    100.0 + index,
                    if (index < 10) 0 else 1,
                )
            }
        val segments = RoutePrivacy.trim(route)
        assertEquals(2, segments.size)
        assertTrue(segments.all { points -> points.map { it.segment }.distinct().size == 1 })
        assertTrue(segments.all { points -> points.zipWithNext().all { (a, b) -> b.elapsedNanos > a.elapsedNanos } })
        val smallSegments = listOf(route.take(2), route.drop(10).take(2))
        assertEquals(null, RouteElevation.gain(smallSegments))
    }

    @Test fun visibleKilometresNeverIncludePrivacyOrPauseGaps() {
        val short = (0..8).map { index -> RoutePoint(0.0, index * .001, index, index * 10_000_000_000L) }
        assertTrue(measuredKilometreSplits(listOf(short, short.map { it.copy(segment = 1) })).isEmpty())
        val long =
            (0..20).map { index ->
                RoutePoint(
                    0.0,
                    index * .001,
                    index,
                    index * 10_000_000_000L,
                    distanceM = index * 111.1949266,
                    movingMs = index * 10_000L,
                )
            }
        val splits = measuredKilometreSplits(listOf(long))
        assertEquals(2, splits.size)
        assertTrue(splits.all { it.seconds in 89.0..91.0 })
    }
}

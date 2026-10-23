package dev.trainingplus.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GpsSplitsTest {
    @Test
    fun averageSpeedUsesEachSplitsOwnDistanceAndMovingTime() {
        assertEquals(12.0, requireNotNull(GpsSplit(1, 1000.0, 300_000, true).averageSpeedKmh), 0.0001)
        assertEquals(10.0, requireNotNull(GpsSplit(2, 1000.0, 360_000, true).averageSpeedKmh), 0.0001)
        assertEquals(10.0, requireNotNull(GpsSplit(3, 500.0, 180_000, false).averageSpeedKmh), 0.0001)
    }

    @Test
    fun invalidMovingSpeedNeverReturnsNaNInfinityOrInventedZero() {
        assertEquals(null, averageMovingSpeedKmh(1000.0, 0))
        assertEquals(null, averageMovingSpeedKmh(1000.0, null))
        assertEquals(null, averageMovingSpeedKmh(1000.0, -1))
        assertEquals(null, averageMovingSpeedKmh(Double.NaN, 1000))
        assertEquals(null, averageMovingSpeedKmh(Double.POSITIVE_INFINITY, 1000))
        assertEquals(null, averageMovingSpeedKmh(-1.0, 1000))
        assertEquals(0.0, averageMovingSpeedKmh(0.0, 1000))
    }

    @Test
    fun subMetreFinalPartialIsNotSilentlyDiscarded() {
        val result = GpsSplits.calculate(listOf(point(0, 0.0, 0), point(1, 0.5, 1000)))
        assertEquals(1, result.size)
        assertFalse(result.single().complete)
        assertEquals(0.5, result.single().distanceM)
        assertEquals(1.8, requireNotNull(result.single().averageSpeedKmh), 0.0001)
    }

    private fun point(
        n: Int,
        distance: Double?,
        moving: Long?,
        segment: Int = 0,
        seconds: Long = n * 10L,
    ) = GpsProgressPoint(n, segment, seconds * 1_000_000_000, distance, moving)

    @Test
    fun interpolatesMeasuredMovingCountersAndPreservesFinalPartial() {
        val result = GpsSplits.calculate((0..25).map { point(it, it * 100.0, it * 10_000L) })
        assertEquals(listOf(100_000L, 100_000L, 50_000L), result.map { it.movingMs })
        assertEquals(500.0, result.last().distanceM)
        assertFalse(result.last().complete)
    }

    @Test
    fun legacyOrPartialInputNeverInventsMovingSplits() {
        assertTrue(GpsSplits.calculate(listOf(point(0, null, null), point(1, null, null))).isEmpty())
        assertTrue(GpsSplits.calculate(listOf(point(1, 100.0, 10_000), point(2, 200.0, 20_000))).isEmpty())
    }

    @Test
    fun globalKilometresContinueAcrossPausesWithoutCountingPauseTimeOrGap() {
        val points =
            (0..14).map {
                val resumed = it >= 7
                point(
                    it,
                    (it - if (resumed) 1 else 0) * 100.0,
                    (it - if (resumed) 1 else 0) * 10_000L,
                    if (resumed) 1 else 0,
                    it * 10L + if (resumed) 300 else 0,
                )
            }
        val result = GpsSplits.calculate(points)
        assertEquals(100_000L, result.first().movingMs)
        assertEquals(300.0, result.last().distanceM)
        assertEquals(30_000L, result.last().movingMs)
    }

    @Test
    fun missingBoundaryIsNotInterpolatedAcrossAnUnobservedGap() {
        val points =
            (0..25).map {
                point(it, it * 100.0, it * 10_000L, if (it >= 10) 1 else 0, it * 10L + if (it >= 10) 100 else 0)
            }
        val result = GpsSplits.calculate(points)
        assertEquals(1, result.size)
        assertFalse(result.single().complete)
        assertEquals(500.0, result.single().distanceM)
        assertEquals(50_000L, result.single().movingMs)
    }

    @Test
    fun stationaryTimeDoesNotChangeMovingPace() {
        val points =
            (0..11).map {
                val moved = (it - if (it >= 5) 1 else 0).coerceAtLeast(0)
                point(it, moved * 100.0, moved * 10_000L)
            }
        assertEquals(100_000L, GpsSplits.calculate(points).single().movingMs)
    }
}

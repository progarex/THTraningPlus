package dev.trainingplus.feature.gps

import dev.trainingplus.core.database.TrackPointRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityAnalysisTest {
    private fun point(
        n: Long,
        distance: Double?,
        moving: Long?,
        altitude: Double? = null,
        segment: Int = 0,
        seconds: Long = n * 10,
    ) = TrackPointRow(
        "analysis-fixture", n.toInt(), 0.0, 0.0, 4f, seconds * 1_000_000_000L,
        altitudeM = altitude, segment = segment, distanceM = distance, movingMs = moving,
    )

    @Test fun splitsInterpolateUsingPersistedDistanceAndMovingTime() {
        val points = (0L..25L).map { point(it, it * 100.0, it * 10_000L) }
        val result = analyzeActivity(points)
        assertEquals(3, result.splits.size)
        assertEquals(100_000L, result.splits[0].movingMs)
        assertEquals(100_000L, result.splits[1].movingMs)
        assertEquals(500.0, result.splits[2].distanceM, 0.01)
        assertEquals(50_000L, result.splits[2].movingMs)
        assertFalse(result.splits[2].complete)
        assertEquals(1, result.fastest?.number)
    }

    @Test fun legacyDataDoesNotInventSplitsOrElevation() {
        val result = analyzeActivity(listOf(point(0, null, null), point(1, null, null)))
        assertTrue(result.splits.isEmpty())
        assertTrue(result.pace.isEmpty())
        assertNull(result.gainM)
    }

    @Test fun pauseAndRestartBreakChartsAndDoNotInventGapDistance() {
        val result =
            analyzeActivity(
                listOf(
                    point(0, 0.0, 0, 10.0),
                    point(1, 100.0, 10_000, 15.0),
                    point(2, 100.0, 10_000, 100.0, segment = 1, seconds = 500),
                    point(3, 200.0, 20_000, 105.0, segment = 1, seconds = 510),
                ),
            )
        assertEquals(2, result.pace.size)
        assertEquals(2, result.elevation.size)
        assertNull(result.gainM)
        assertEquals(200.0, result.splits.single().distanceM, 0.01)
        assertEquals(20_000L, result.splits.single().movingMs)
    }

    @Test fun skippedSequenceCannotBridgeMissingAltitude() {
        val result = analyzeActivity(listOf(point(0, 0.0, 0, 0.0), point(2, 100.0, 10_000, 200.0)))
        assertTrue(result.pace.isEmpty())
        assertNull(result.gainM)
    }

    @Test fun exactKilometreHasNoZeroLengthPartial() {
        val result = analyzeActivity((0L..10L).map { point(it, it * 100.0, it * 10_000) })
        assertEquals(1, result.splits.size)
        assertTrue(result.splits.single().complete)
    }

    @Test fun verticalSpikeIsNotCountedAsAscent() {
        val result =
            analyzeActivity(
                listOf(point(0, 0.0, 0, 10.0), point(1, 10.0, 10_000, 5000.0), point(2, 20.0, 20_000, 11.0)),
            )
        assertNull(result.gainM)
    }

    @Test fun summaryAscentUsesTheSameFullRecordedFactsAsStudio() {
        val result = analyzeActivity((0L..4L).map { point(it, it * 100.0, it * 10_000, 100.0 + it * 5) })
        assertEquals(20.0, requireNotNull(result.gainM), 0.01)
    }
}

package dev.trainingplus.core.domain

import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DistanceAndResultMetricsTest {
    @Test fun roundsUpMetresAndSwitchesAtOneKilometreWithTwoDecimals() {
        assertEquals("0 m", DistanceFormat.display(0.0))
        assertEquals("43 m", DistanceFormat.display(42.01))
        assertEquals("999 m", DistanceFormat.display(999.0))
        assertEquals("1.00 km", DistanceFormat.display(1000.0))
        assertEquals("1.55 km", DistanceFormat.display(1549.01))
        assertEquals("1,55 km", DistanceFormat.display(1549.01, true))
        listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY).forEach {
            assertThrows(IllegalArgumentException::class.java) { DistanceFormat.display(it) }
        }
    }

    @Test fun prefillPreservesWholeMetresWithoutRoundingToDisplayedKilometres() {
        val workout = TrackingRules.activities.first()
        val score = TrackingRules.prefill(workout, 60_000, 1549.12).single()
        assertEquals("1550", score.primary)
        assertEquals("m", score.distanceUnit)
        assertTrue(TrackingRules.gpsDistanceLocked(workout, 0))
        val ambiguous = workout.copy(blocks = workout.blocks + workout.blocks)
        assertFalse(TrackingRules.gpsDistanceLocked(ambiguous, 0))
        assertFalse(TrackingRules.gpsDistanceLocked(ambiguous, 1))
    }

    @Test fun distanceTimeMetricsAreSeparateAlignedFacts() {
        val block = TrackingRules.activities.first().blocks.single()
        val metrics = ResultMetrics.forBlock(block, PerformedScore.DistanceTime(1551.0, 600), false, false).toMap()
        assertEquals("1.55 km", metrics["Distance"])
        assertEquals("10:00", metrics["Time"])
        assertEquals("9.31 km/h", metrics["Average speed"])
        assertEquals(4, metrics.size)
    }

    @Test fun everyScoreTypeHasGridMetricsAndNoUnsupportedFallback() {
        val block = WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(Prescription("run")))
        val scores =
            listOf(
                PerformedScore.Time(60), PerformedScore.Capped(false, reps = 50),
                PerformedScore.RoundsReps(5, 3), PerformedScore.Count(50),
                PerformedScore.Load(80.0), PerformedScore.LoadSets(listOf(60.0, 80.0)),
                PerformedScore.Distance(1550.0), PerformedScore.DistanceTime(1550.0, 600),
                PerformedScore.RoundReps(listOf(10, 15)), PerformedScore.RoundTimes(listOf(60, 90)),
                PerformedScore.Completion(true),
            )
        scores.forEach {
            val metrics = ResultMetrics.forBlock(block, it, false, false)
            assertTrue(metrics.isNotEmpty())
            assertTrue(metrics.all { metric -> metric.first.isNotBlank() && metric.second.isNotBlank() })
        }
    }
}

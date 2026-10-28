package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.TrainingResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EndurancePrTest {
    private val run = TrackingRules.activities.first { it.id == "live-free-run" }
    private val walk = TrackingRules.activities.first { it.id == "live-walk" }

    @Test
    fun pacePrRequiresAnImprovementWithinExactlyOnePercentDistance() {
        val block = run.blocks.single()
        val previous = PerformedScore.DistanceTime(5000.0, 1800)
        assertEquals(1, ScoreRules.compare(block, PerformedScore.DistanceTime(5050.0, 1790), previous))
        assertNull(ScoreRules.compare(block, PerformedScore.DistanceTime(5050.001, 1790), previous))
        assertNull(ScoreRules.compare(block, previous, PerformedScore.DistanceTime(5050.001, 1790)))
        assertEquals(0, ScoreRules.compare(block, PerformedScore.DistanceTime(5025.0, 1809), previous))
        assertEquals(-1, ScoreRules.compare(block, PerformedScore.DistanceTime(5000.0, 1801), previous))
    }

    @Test
    fun unrelatedDistancesDoNotBlockAFiveKilometrePr() {
        val previous = result("old", 5000.0, 1800, 1)
        val fastShortRun = result("short", 1000.0, 120, 2)
        val candidate = result("new", 5025.0, 1700, 3)
        assertTrue(ScoreRules.isPr(candidate, 0, listOf(previous, fastShortRun, candidate)))
        assertFalse(ScoreRules.isPr(candidate.copy(blocks = previous.blocks), 0, listOf(previous, candidate)))
    }

    @Test
    fun walkingAndRunningHaveSeparateRecords() {
        val running = result("run", 5000.0, 1000, 1)
        val walking = result("walk", 5000.0, 3000, 2).copy(workout = walk)
        assertFalse(ScoreRules.comparable(running, walking, 0))
        assertTrue(ScoreRules.isPr(walking, 0, listOf(running, walking)))
        assertTrue(ScoreRules.isRanked(walk.blocks.single()))
    }

    @Test
    fun bestPaceUsesTheEnteredDistanceAsItsComparisonWindow() {
        val lower = PerformedScore.DistanceTime(4951.0, 1800)
        val upper = PerformedScore.DistanceTime(5050.0, 1700)
        val unrelated = PerformedScore.DistanceTime(1000.0, 60)
        assertNull(ScoreRules.compare(run.blocks.single(), lower, upper))
        assertEquals(upper, ScoreRules.best(run.blocks.single(), listOf(lower, upper, unrelated), 5000.0))
        assertNull(ScoreRules.best(run.blocks.single(), listOf(lower, upper)))
    }

    @Test
    fun scannedDurationOnlyAndOtherEnduranceWorkoutsRemainUnranked() {
        val scanned = FreeformWorkouts.build("custom-scan", "Activity", "Text", FreeformType.FOR_TIME, null)
        assertFalse(ScoreRules.isRanked(scanned.blocks.single()))
        assertFalse(ScoreRules.isRanked(run.blocks.single().copy(items = run.blocks.single().items.map { it.copy(movement = "row") })))
        assertFalse(ScoreRules.isRanked(run.blocks.single().copy(items = run.blocks.single().items.map { it.copy(distanceM = 5000.0) })))
    }

    private fun result(
        id: String,
        metres: Double,
        seconds: Long,
        savedAt: Long,
    ) = TrainingResult(
        id,
        run,
        LocalProfile("Test"),
        listOf(BlockResult(PerformedScore.DistanceTime(metres, seconds), Division.RX)),
        "2026-10-25",
        savedAt,
    )
}

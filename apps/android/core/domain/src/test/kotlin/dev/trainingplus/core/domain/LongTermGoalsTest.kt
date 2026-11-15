package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class LongTermGoalsTest {
    private val today = LocalDate.of(2026, 11, 15)

    private fun lift(
        movement: String,
        kg: Double,
        date: String = "2026-10-01",
    ): TrainingResult {
        val workout =
            LibraryWorkout(
                movement,
                movement,
                "CUSTOM",
                blocks = listOf(WorkoutBlock(WorkoutFormat.STRENGTH, ScoreType.LOAD, listOf(Prescription(movement, reps = 1)))),
                tags = emptyList(),
            )
        return TrainingResult(
            "r-$date-$kg",
            workout,
            LocalProfile("Athlete", bodyweightKg = 80.0),
            listOf(BlockResult(PerformedScore.Load(kg), Division.RX)),
            date,
            1,
        )
    }

    private fun data(vararg goals: LongTermGoal) = TrainingToolsData(longTerm = goals.toList())

    @Test fun targetsMustBeSupportedLiftsOrRunsWithinSaneLimits() {
        val squat = LongTermGoal("a", LongTermKind.LOAD, 150.0, "2026-11-01", "back_squat")
        val run = LongTermGoal("b", LongTermKind.DISTANCE, 20_000.0, "2026-11-01")
        TrainingTools.validate(data(squat, run), today)
        listOf(
            squat.copy(movement = "air_squat"),
            squat.copy(movement = null),
            squat.copy(target = 0.0),
            squat.copy(target = Double.NaN),
            squat.copy(createdOn = "2026-11-16"),
            run.copy(movement = "back_squat"),
            run.copy(target = 50.0),
            run.copy(id = " "),
        ).forEach { bad ->
            assertThrows(IllegalArgumentException::class.java, { TrainingTools.validate(data(bad), today) }, bad.toString())
        }
        assertThrows(IllegalArgumentException::class.java) { TrainingTools.validate(data(squat, run.copy(id = "a")), today) }
        val max = OneRmReference("back_squat", 140.0, "2026-11-01")
        TrainingTools.validate(TrainingToolsData(maxes = listOf(max)), today)
        assertThrows(IllegalArgumentException::class.java) {
            TrainingTools.validate(TrainingToolsData(maxes = listOf(max, max.copy(kg = 150.0))), today)
        }
        assertThrows(IllegalArgumentException::class.java) {
            TrainingTools.validate(TrainingToolsData(maxes = listOf(max.copy(kg = 0.0))), today)
        }
    }

    @Test fun loadProgressUsesTheHeaviestConfirmedLoadOnly() {
        val goal = LongTermGoal("a", LongTermKind.LOAD, 150.0, "2026-11-01", "back_squat")
        assertEquals(LongTermProgress(null, 0.0, false), LongTermGoals.progress(goal, emptyList(), emptyList()))
        val results = listOf(lift("back_squat", 120.0), lift("back_squat", 135.0, "2026-10-05"), lift("bench_press", 200.0))
        val partial = LongTermGoals.progress(goal, results, emptyList())
        assertEquals(135.0, partial.current)
        assertEquals(0.9, partial.fraction, 1e-9)
        assertFalse(partial.achieved)
        val done = LongTermGoals.progress(goal, results + lift("back_squat", 155.0), emptyList())
        assertTrue(done.achieved)
        assertEquals(1.0, done.fraction)
    }

    @Test fun distanceProgressUsesTheLongestRun() {
        val goal = LongTermGoal("b", LongTermKind.DISTANCE, 20_000.0, "2026-11-01")
        assertNull(LongTermGoals.progress(goal, emptyList(), emptyList()).current)
        val track =
            RunTrack("t1", "2026-11-02", 12_000.0, 4_000_000, listOf(RunPoint(0.0, 0), RunPoint(12_000.0, 4_000_000)), sport = "free-run")
        val partial = LongTermGoals.progress(goal, emptyList(), listOf(track))
        assertEquals(12_000.0, partial.current)
        assertEquals(0.6, partial.fraction, 1e-9)
        assertTrue(LongTermGoals.progress(goal, emptyList(), listOf(track.copy(id = "t2", distanceM = 21_000.0))).achieved)
    }
}

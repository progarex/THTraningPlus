package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ScoreFormatterTest {
    private fun result(
        type: ScoreType,
        score: PerformedScore,
    ): TrainingResult =
        TrainingResult(
            "result",
            LibraryWorkout(
                "workout",
                "Test",
                "TEST",
                blocks = listOf(WorkoutBlock(WorkoutFormat.EMOM, type, emptyList())),
                tags = emptyList(),
            ),
            LocalProfile("Athlete"),
            listOf(BlockResult(score, Division.RX)),
            "2026-01-01",
            1,
        )

    @Test
    fun `all thirteen score types in English and Spanish`() {
        val cases =
            listOf(
                Triple(ScoreType.TIME, PerformedScore.Time(65), "01:05" to "01:05"),
                Triple(ScoreType.TIME_OR_REPS, PerformedScore.Capped(false, reps = 30), "30 reps (cap)" to "30 repeticiones (límite)"),
                Triple(ScoreType.ROUNDS_REPS, PerformedScore.RoundsReps(4, 2), "4 rounds + 2 reps" to "4 rondas + 2 repeticiones"),
                Triple(ScoreType.ROUNDS, PerformedScore.Count(4), "4 rounds" to "4 rondas"),
                Triple(ScoreType.REPS, PerformedScore.Count(30), "30 reps" to "30 repeticiones"),
                Triple(ScoreType.LOAD, PerformedScore.Load(50.5), "50.5 kg" to "50,5 kg"),
                Triple(ScoreType.LOAD_SETS, PerformedScore.LoadSets(listOf(40.0, 50.0)), "40 kg / 50 kg" to "40 kg / 50 kg"),
                Triple(ScoreType.DISTANCE, PerformedScore.Distance(1000.0), "1.00 km" to "1,00 km"),
                Triple(
                    ScoreType.DISTANCE_TIME,
                    PerformedScore.DistanceTime(1000.0, 300),
                    "1.00 km / 05:00 / 05:00/km" to "1,00 km / 05:00 / 05:00/km",
                ),
                Triple(ScoreType.CALORIES, PerformedScore.Count(20), "20 calories" to "20 calorías"),
                Triple(ScoreType.EACH_ROUND_REPS, PerformedScore.RoundReps(listOf(3, 4)), "3 / 4 = 7 reps" to "3 / 4 = 7 repeticiones"),
                Triple(
                    ScoreType.EACH_ROUND_TIME,
                    PerformedScore.RoundTimes(listOf(60, 80)),
                    "01:00 / 01:20 (avg 01:10)" to "01:00 / 01:20 (media 01:10)",
                ),
                Triple(ScoreType.COMPLETION, PerformedScore.Completion(true), "Done" to "Completado"),
            )
        assertEquals(ScoreType.entries.size, cases.size)
        cases.forEach { (type, score, text) ->
            assertEquals(text.first, ScoreFormatter.session(result(type, score)), type.name)
            assertEquals(text.second, ScoreFormatter.session(result(type, score), spanish = true), type.name)
            val block = result(type, score).workout.blocks.single()
            assertEquals(text.first, ScoreFormatter.block(block, score), type.name)
            assertEquals(text.second, ScoreFormatter.block(block, score, spanish = true), type.name)
        }
    }

    @Test
    fun `loads convert to pounds and capped finish uses clock`() {
        assertEquals("100 lb", ScoreFormatter.score(PerformedScore.Load(45.359237), pounds = true))
        assertEquals("100 lb / 200 lb", ScoreFormatter.score(PerformedScore.LoadSets(listOf(45.359237, 90.718474)), pounds = true))
        assertEquals("01:05", ScoreFormatter.score(PerformedScore.Capped(true, seconds = 65), spanish = true))
        assertEquals("Sin completar", ScoreFormatter.score(PerformedScore.Completion(false), spanish = true))
    }

    @Test
    fun `three strength blocks sum load only for total and retain individual scores`() {
        val base = result(ScoreType.LOAD, PerformedScore.Load(50.0))
        val total =
            base.copy(
                workout = base.workout.copy(blocks = List(3) { WorkoutBlock(WorkoutFormat.STRENGTH, ScoreType.LOAD, emptyList()) }),
                blocks = listOf(50.0, 60.0, 70.0).map { BlockResult(PerformedScore.Load(it), Division.RX) },
            )
        assertEquals("Total: 180 kg", ScoreFormatter.session(total))
        assertEquals("Total: 396.83 lb", ScoreFormatter.session(total, pounds = true))
        assertEquals(listOf("50 kg", "60 kg", "70 kg"), ScoreFormatter.blocks(total))
        val mixed = total.copy(workout = total.workout.copy(blocks = total.workout.blocks.map { it.copy(format = WorkoutFormat.EMOM) }))
        assertEquals("50 kg · 60 kg · 70 kg", ScoreFormatter.session(mixed))
    }
}

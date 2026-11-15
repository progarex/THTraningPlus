package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.LogDraft
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreDraft
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.StrengthSetDraft
import dev.trainingplus.core.model.StrengthSetStatus
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import kotlinx.serialization.encodeToString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StrengthSetsTest {
    private val block =
        WorkoutBlock(
            WorkoutFormat.STRENGTH,
            ScoreType.LOAD_SETS,
            listOf(Prescription("back_squat", reps = 8)),
            rounds = 4,
            recordActualSets = true,
        )
    private val draft =
        ScoreDraft(
            sets =
                listOf(
                    StrengthSetDraft("60", "8", "2", status = StrengthSetStatus.COMPLETED),
                    StrengthSetDraft("60", "6", status = StrengthSetStatus.COMPLETED),
                    StrengthSetDraft(status = StrengthSetStatus.SKIPPED),
                    StrengthSetDraft("20", "10", warmUp = true, status = StrengthSetStatus.COMPLETED),
                ),
        )

    @Test fun onlyConfirmedWorkContributesToVolumeAndPreservesOmissions() {
        val sets = StrengthSets.parse(draft.sets, false)
        assertEquals(840.0, StrengthSets.volumeKg(sets), 0.0)
        assertEquals(2, StrengthSets.work(sets).size)
        assertNull(sets[2].reps)
        assertEquals(PerformedScore.LoadSets(listOf(60.0, 60.0, 20.0)), ScoreRules.parse(block, draft, false))
        assertFalse(ScoreRules.isRanked(block))
        val workout = LibraryWorkout("custom-sets", "Sets", "STRENGTH", blocks = listOf(block), tags = emptyList())
        val log = LogDraft(workout, blocks = listOf(draft), date = "2026-01-01")
        val result = TrainingResult("result", workout, LocalProfile("Test"), ScoreRules.blocks(log), log.date, 1L)
        ScoreRules.validate(result)
        assertEquals("2 work sets · 14 reps", ScoreFormatter.session(result))
        assertTrue(ScoreFormatter.blocks(result).single().contains("× 6"))
        assertTrue(ScoreFormatter.blocks(result).single().contains("Skipped"))
        val converter =
            ExchangeConverter(
                listOf(
                    dev.trainingplus.core.model.CatalogMovement(
                        "back_squat",
                        "Back squat",
                        "Sentadilla",
                        dev.trainingplus.core.model.Measure.REPS,
                        "WEIGHTLIFTING",
                    ),
                ),
            )
        val exchange = ExchangeEnvelope(contents = ExchangeContents(workouts = listOf(converter.export(workout)), results = listOf(result)))
        val imported = ExchangeText.parse(exchange.encode())
        assertEquals(2, imported.schemaVersion)
        assertEquals(result, imported.contents.results.single())
        assertEquals(workout, converter.workout(imported.contents.workouts.single(), workout.id, "STRENGTH").workout)
        assertEquals(result, LibraryJson.decodeFromString<TrainingResult>(LibraryJson.encodeToString(result)))
        assertThrows(IllegalArgumentException::class.java) {
            ScoreRules.validate(result.copy(blocks = listOf(result.blocks.single().copy(score = PerformedScore.LoadSets(listOf(500.0))))))
        }
    }

    @Test fun pendingInvalidAndAllSkippedDoNotProduceSuccessfulScores() {
        listOf(
            listOf(StrengthSetDraft("50", "8")),
            listOf(StrengthSetDraft(status = StrengthSetStatus.SKIPPED)),
            listOf(StrengthSetDraft("NaN", "8", status = StrengthSetStatus.COMPLETED)),
            listOf(StrengthSetDraft("50", "0", status = StrengthSetStatus.COMPLETED)),
            listOf(StrengthSetDraft("50", "8", "11", status = StrengthSetStatus.COMPLETED)),
        ).forEach { rows ->
            assertThrows(IllegalArgumentException::class.java) { StrengthSets.parse(rows, false) }
        }
        val bodyweight = StrengthSets.parse(listOf(StrengthSetDraft("0", "8", status = StrengthSetStatus.COMPLETED)), false)
        assertEquals(0.0, StrengthSets.volumeKg(bodyweight), 0.0)
        assertEquals(
            45.359237,
            StrengthSets.parse(listOf(StrengthSetDraft("100", "8", status = StrengthSetStatus.COMPLETED)), true)[0].loadKg!!,
            0.000001,
        )
    }

    @Test fun legacyPayloadsStayLegacyWithoutInventingReps() {
        val legacy =
            LibraryJson.decodeFromString<BlockResult>(
                """{"score":{"type":"dev.trainingplus.core.model.PerformedScore.LoadSets","kg":[40.0,50.0]},"division":"RX"}""",
            )
        assertTrue(legacy.performedSets.isEmpty())
        assertFalse(LibraryJson.encodeToString(legacy).contains("performedSets"))
        ScoreRules.validate(block.copy(recordActualSets = false, rounds = 2), legacy.score)
        assertThrows(IllegalArgumentException::class.java) {
            ScoreRules.validate(block.copy(recordActualSets = false), legacy.score)
        }
    }
}

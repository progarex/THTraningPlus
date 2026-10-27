package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScanBlock
import dev.trainingplus.core.model.ScoreDraft
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import dev.trainingplus.core.model.WorkoutScanDraft
import kotlinx.serialization.encodeToString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class FreeformWorkoutsTest {
    private val text = "21-15-9\nThrusters 43/30\nPull-ups"

    private fun result(
        workout: LibraryWorkout,
        score: PerformedScore,
        id: String,
        saved: Long,
    ) = TrainingResult(
        id,
        workout,
        LocalProfile("Athlete", bodyweightKg = 80.0),
        listOf(BlockResult(score, Division.RX)),
        LocalDate.now().toString(),
        saved,
    )

    @Test
    fun buildsOneUnrankedBlockPerTypeAndKeepsTheReviewedTextAsDescription() {
        val forTime = FreeformWorkouts.build("custom-a", " Fran-ish ", text, FreeformType.FOR_TIME, 600)
        assertEquals("Fran-ish", forTime.name)
        assertEquals(text, forTime.description)
        assertTrue(FreeformWorkouts.isFreeform(forTime))
        assertTrue(FreeformWorkouts.TAG in forTime.tags && "photo-import" in forTime.tags)
        with(forTime.blocks.single()) {
            assertTrue(items.isEmpty())
            assertEquals(600, timeCapSec)
            assertEquals(ScoreType.TIME_OR_REPS, effectiveScoreType)
        }
        assertEquals(
            ScoreType.TIME,
            FreeformWorkouts.build("custom-b", "N", text, FreeformType.FOR_TIME, null).blocks[0].effectiveScoreType,
        )
        val amrap = FreeformWorkouts.build("custom-c", "N", text, FreeformType.AMRAP, 1200).blocks.single()
        assertEquals(1200, amrap.durationSec)
        assertEquals(ScoreType.ROUNDS_REPS, amrap.scoreType)
        val lift = FreeformWorkouts.build("custom-d", "N", text, FreeformType.MAX_LOAD, null).blocks.single()
        assertEquals(WorkoutFormat.STRENGTH, lift.format)
        assertEquals(ScoreType.LOAD, lift.scoreType)
        TrackingRules.validateCustom(forTime, emptySet())
    }

    @Test
    fun rejectsMissingNameTextOrAmrapDuration() {
        assertThrows(IllegalArgumentException::class.java) { FreeformWorkouts.build("custom-a", " ", text, FreeformType.FOR_TIME, null) }
        assertThrows(IllegalArgumentException::class.java) { FreeformWorkouts.build("custom-a", "N", " ", FreeformType.FOR_TIME, null) }
        assertThrows(IllegalArgumentException::class.java) { FreeformWorkouts.build("custom-a", "N", text, FreeformType.AMRAP, null) }
        assertThrows(IllegalArgumentException::class.java) { FreeformWorkouts.build("library-a", "N", text, FreeformType.MAX_LOAD, null) }
        val workout = FreeformWorkouts.build("custom-a", "N", text, FreeformType.FOR_TIME, null)
        val mixed = workout.copy(blocks = workout.blocks + workout.blocks)
        assertThrows(IllegalArgumentException::class.java) { TrackingRules.validateCustom(mixed, emptySet()) }
        val withRows = workout.copy(blocks = listOf(workout.blocks[0].copy(items = listOf(Prescription("run", distanceM = 1.0)))))
        assertThrows(IllegalArgumentException::class.java) { TrackingRules.validateCustom(withRows, setOf("run")) }
    }

    @Test
    fun scoresParseButNeverCountAsPersonalRecords() {
        val amrap = FreeformWorkouts.build("custom-a", "N", text, FreeformType.AMRAP, 1200)
        val block = amrap.blocks.single()
        val score = ScoreRules.parse(block, ScoreDraft(primary = "7", secondary = "35"), pounds = false)
        assertEquals(PerformedScore.RoundsReps(7, 35), score)
        val first = result(amrap, score, "first", 1)
        val better = result(amrap, PerformedScore.RoundsReps(9, 0), "better", 2)
        ScoreRules.validate(first)
        assertNull(ScoreRules.compare(block, better.blocks[0].score, first.blocks[0].score))
        assertFalse(ScoreRules.isPr(first, 0, listOf(first, better)))
        assertFalse(ScoreRules.isPr(better, 0, listOf(first, better)))
        val lift = FreeformWorkouts.build("custom-b", "N", text, FreeformType.MAX_LOAD, null)
        val load = ScoreRules.parse(lift.blocks[0], ScoreDraft(primary = "120"), pounds = false)
        assertFalse(ScoreRules.isPr(result(lift, load, "lift", 3), 0, emptyList()))
    }

    @Test
    fun legacyBlocksSerialiseUnchangedAndFreeformRoundTrips() {
        val legacy = WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(Prescription("run", distanceM = 400.0)))
        assertFalse("freeform" in LibraryJson.encodeToString(legacy))
        val workout = FreeformWorkouts.build("custom-a", "N", text, FreeformType.FOR_TIME, 300)
        val restored = LibraryJson.decodeFromString<LibraryWorkout>(LibraryJson.encodeToString(workout))
        assertEquals(workout, restored)
        assertTrue(restored.blocks.single().freeform)
    }

    @Test
    fun energyUsesTheEnteredDurationOrFinishTime() {
        val amrap = FreeformWorkouts.build("custom-a", "N", text, FreeformType.AMRAP, 1200)
        val estimate = EnergyEstimates.forResult(result(amrap, PerformedScore.RoundsReps(5, 0), "a", 1))
        assertEquals(1200L, estimate.inputs.durationSec)
        assertTrue(requireNotNull(estimate.grossKcal) > 0)
        val capped = FreeformWorkouts.build("custom-b", "N", text, FreeformType.FOR_TIME, 900)
        val unfinished = EnergyEstimates.forResult(result(capped, PerformedScore.Capped(false, reps = 120), "b", 2))
        assertEquals(900L, unfinished.inputs.durationSec)
    }

    @Test
    fun suggestionsComeFromTheParsedDraft() {
        val draft = WorkoutScanDraft(blocks = listOf(ScanBlock(format = "AMRAP", durationSec = "720")))
        val type = FreeformWorkouts.suggestedType(draft)
        assertEquals(FreeformType.AMRAP, type)
        assertEquals("720", FreeformWorkouts.suggestedDuration(draft, type))
        assertNull(FreeformWorkouts.suggestedType(WorkoutScanDraft(blocks = listOf(ScanBlock(format = "EMOM")))))
    }
}

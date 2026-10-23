package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.LogDraft
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScoreDraft
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import kotlinx.serialization.encodeToString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WorkoutSchemesTest {
    private val items = listOf(Prescription("thruster", rxLoadKg = RxLoad(40.0, 30.0)), Prescription("pull_up"))

    private fun workout(block: WorkoutBlock) =
        LibraryWorkout("custom-scheme", "Scheme", "CUSTOM", blocks = listOf(block), tags = listOf("custom"))

    @Test
    fun descendingAndIncreasingSchemesSurviveDraftAndResultSnapshotsAndLogTimeOrCappedReps() {
        for (raw in listOf("21-15-9", "3, 6, 9, 12")) {
            val scheme = requireNotNull(WorkoutSchemes.parse(raw))
            val block = WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, items, repScheme = scheme)
            val workout = workout(block)
            TrackingRules.validateCustom(workout, setOf("thruster", "pull_up"))
            scheme.forEachIndexed { round, reps -> assertEquals(reps * 2, block.repsInRound(round)) }
            assertNull(block.repsInRound(scheme.size))
            val draft = LogDraft(workout, date = "2026-10-20", blocks = listOf(ScoreDraft(primary = "432")))
            assertEquals(draft, LibraryJson.decodeFromString<LogDraft>(LibraryJson.encodeToString(draft)))
            val score = ScoreRules.parse(block, draft.blocks.single(), false)
            assertEquals(PerformedScore.Time(272), score)
            val result =
                TrainingResult(
                    "result",
                    workout,
                    LocalProfile("Athlete"),
                    listOf(BlockResult(score, Division.RX)),
                    "2026-10-20",
                    1,
                )
            ScoreRules.validate(result, checkFutureDate = false)
            assertEquals(result, LibraryJson.decodeFromString<TrainingResult>(LibraryJson.encodeToString(result)))
            val capped = block.copy(timeCapSec = 600)
            assertEquals(
                PerformedScore.Capped(false, reps = 37),
                ScoreRules.parse(capped, ScoreDraft(primary = "37", finished = false), false),
            )
            assertEquals(
                PerformedScore.Capped(true, seconds = 272),
                ScoreRules.parse(capped, ScoreDraft(primary = "432"), false),
            )
        }
    }

    @Test
    fun repeatedChipperOccurrencesRetainIndependentRepsLoadsAndOrdering() {
        val ordered =
            listOf(
                Prescription("thruster", reps = 21, rxLoadKg = RxLoad(40.0, 30.0)),
                Prescription("pull_up", reps = 15),
                Prescription("thruster", reps = 9, rxLoadKg = RxLoad(50.0, 35.0)),
                Prescription("thruster", reps = 3),
            )
        val block = WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, ordered)
        val original = workout(block)
        TrackingRules.validateCustom(original, setOf("thruster", "pull_up"))
        val restored = LibraryJson.decodeFromString<LibraryWorkout>(LibraryJson.encodeToString(original))
        assertEquals(ordered, restored.blocks.single().items)
        assertEquals(48, restored.blocks.single().repsInRound(0))
        assertEquals(
            PerformedScore.Time(600),
            ScoreRules.parse(restored.blocks.single(), ScoreDraft(primary = "1000"), false),
        )
        assertEquals(
            PerformedScore.Capped(false, reps = 35),
            ScoreRules.parse(block.copy(timeCapSec = 600), ScoreDraft(primary = "35", finished = false), false),
        )
    }

    @Test
    fun schemeRoundScoresCountCompletedRoundsRatherThanMultiplyingTheNextRound() {
        for (scheme in listOf(listOf(21, 15, 9), listOf(3, 6, 9))) {
            val block =
                WorkoutBlock(
                    WorkoutFormat.AMRAP,
                    ScoreType.ROUNDS_REPS,
                    items,
                    durationSec = 600,
                    repScheme = scheme,
                )
            val almostFirstRound = PerformedScore.RoundsReps(0, scheme.first() * 2 - 1)
            val firstRound = PerformedScore.RoundsReps(1, 0)
            ScoreRules.validate(block, almostFirstRound)
            ScoreRules.validate(block, firstRound)
            assertTrue(requireNotNull(ScoreRules.compare(block, firstRound, almostFirstRound)) > 0)
            ScoreRules.validate(block, PerformedScore.RoundsReps(scheme.size, 0))
            assertThrows(IllegalArgumentException::class.java) {
                ScoreRules.validate(block, PerformedScore.RoundsReps(scheme.size, 1))
            }
        }
    }

    @Test
    fun customAmrapLadderUsesSchemeRepsAndRoundsMustMatchSchemeLength() {
        val known = setOf("thruster", "pull_up")
        val ladder =
            WorkoutBlock(
                WorkoutFormat.AMRAP,
                ScoreType.ROUNDS_REPS,
                items,
                durationSec = 720,
                repScheme = listOf(3, 6, 9, 12),
            )
        TrackingRules.validateCustom(workout(ladder), known)
        TrackingRules.validateCustom(workout(ladder.copy(rounds = 4)), known)
        ScoreRules.validate(ladder, PerformedScore.RoundsReps(2, 17))
        for (invalid in listOf(ladder.copy(repScheme = null), ladder.copy(rounds = 3))) {
            assertThrows(IllegalArgumentException::class.java) { TrackingRules.validateCustom(workout(invalid), known) }
        }
    }

    @Test
    fun schemeDoesNotReplaceDistanceCaloriesOrDurationAndLegacyPayloadStillDecodes() {
        val block =
            WorkoutBlock(
                WorkoutFormat.FOR_TIME,
                ScoreType.TIME,
                listOf(
                    Prescription("run", distanceM = 400.0),
                    Prescription("thruster"),
                    Prescription("row_cal", calories = 12),
                    Prescription("plank", durationSec = 30),
                ),
                repScheme = listOf(21, 15, 9),
            )
        val result =
            TrainingResult(
                "result",
                workout(block),
                LocalProfile("Athlete"),
                listOf(BlockResult(PerformedScore.Time(600), Division.RX)),
                "2026-10-20",
                1,
            )
        assertEquals(1200.0, SessionFacts.calculate(result).distanceM)
        val restoredResult = LibraryJson.decodeFromString<TrainingResult>(LibraryJson.encodeToString(result))
        assertEquals(block.items, restoredResult.workout.blocks.single().items)
        val legacy = """{"format":"FOR_TIME","scoreType":"TIME","items":[{"movement":"thruster","reps":10}]}"""
        val restored = LibraryJson.decodeFromString<WorkoutBlock>(legacy)
        assertNull(restored.repScheme)
        assertEquals(10, restored.repsInRound(0))
    }

    @Test
    fun emptyMalformedNonpositiveAndOversizedSchemesAreRejected() {
        assertNull(WorkoutSchemes.parse(" "))
        for (raw in listOf("0", "-3-6", "21--9", "3-", "3.5-6", "3 words", "100001", "999999999999999")) {
            assertThrows(IllegalArgumentException::class.java) { WorkoutSchemes.parse(raw) }
        }
        for (scheme in listOf(emptyList(), listOf(0, 3), List(1001) { 1 })) {
            assertThrows(IllegalArgumentException::class.java) { WorkoutSchemes.validate(scheme) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            WorkoutSchemes.validate(WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, items, rounds = 5, repScheme = listOf(21, 15, 9)))
        }
    }
}

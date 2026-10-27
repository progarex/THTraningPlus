package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxSex
import dev.trainingplus.core.model.ScoreDraft
import dev.trainingplus.core.model.ScoreType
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
import java.time.LocalDate

class ScoreRulesTest {
    private fun block(type: ScoreType) =
        WorkoutBlock(
            WorkoutFormat.AMRAP,
            type,
            listOf(Prescription("pull_up", reps = 5), Prescription("push_up", reps = 10)),
        )

    private fun result(
        score: PerformedScore,
        block: WorkoutBlock = block(ScoreType.TIME),
        id: String = "first",
        saved: Long = 1,
    ) = TrainingResult(
        id,
        LibraryWorkout("test", "Test", "GIRL", blocks = listOf(block), tags = emptyList()),
        LocalProfile("Athlete"),
        listOf(BlockResult(score, Division.RX)),
        LocalDate.now().toString(),
        saved,
    )

    @Test
    fun allThirteenScoreTypesParseValidateAndRoundTripWithoutLosingUnits() {
        val drafts =
            mapOf(
                ScoreType.TIME to ScoreDraft(primary = "432"),
                ScoreType.TIME_OR_REPS to ScoreDraft(primary = "432"),
                ScoreType.ROUNDS_REPS to ScoreDraft(primary = "10", secondary = "14"),
                ScoreType.ROUNDS to ScoreDraft(primary = "3"),
                ScoreType.REPS to ScoreDraft(primary = "100"),
                ScoreType.LOAD to ScoreDraft(primary = "100"),
                ScoreType.LOAD_SETS to ScoreDraft(rows = listOf("100", "110")),
                ScoreType.DISTANCE to ScoreDraft(primary = "5000"),
                ScoreType.DISTANCE_TIME to ScoreDraft(primary = "5000", secondary = "2500"),
                ScoreType.CALORIES to ScoreDraft(primary = "60"),
                ScoreType.EACH_ROUND_REPS to ScoreDraft(rows = listOf("10", "20")),
                ScoreType.EACH_ROUND_TIME to ScoreDraft(rows = listOf("130", "135")),
                ScoreType.COMPLETION to ScoreDraft(finished = true),
            )
        assertEquals(ScoreType.entries.toSet(), drafts.keys)
        drafts.forEach { (type, raw) ->
            val prescription = block(type)
            val score = ScoreRules.parse(prescription, raw, false)
            val record = result(score, prescription)
            ScoreRules.validate(record)
            assertEquals(record, LibraryJson.decodeFromString<TrainingResult>(LibraryJson.encodeToString(record)))
            assertTrue(ScoreRules.summary(score, false).isNotEmpty())
        }
        assertEquals(
            45.359237,
            (ScoreRules.parse(block(ScoreType.LOAD), ScoreDraft(primary = "100"), true) as PerformedScore.Load).kg,
            0.000001,
        )
    }

    @Test
    fun microwaveTimeAcceptsHoursAndRejectsImpossibleOrMissingTimes() {
        assertEquals(272, ScoreRules.time("432"))
        assertEquals(3735, ScoreRules.time("10215"))
        assertEquals("04:32", ScoreRules.previewTime("432"))
        assertEquals("01:02:15", ScoreRules.previewTime("10215"))
        assertEquals("00:05", ScoreRules.previewTime("5"))
        assertEquals("35:10", ScoreRules.clock(2110))
        assertEquals("01:09:30", ScoreRules.clock(4170))
        assertEquals("00:45", ScoreRules.clock(45))
        assertEquals("10930", ScoreRules.timeDigits(4170))
        assertEquals(4170L, ScoreRules.time(ScoreRules.timeDigits(4170)))
        for (raw in listOf("", "0", "60", "160", "1.5", "-1", "999999", "1000000")) {
            assertThrows(IllegalArgumentException::class.java) { ScoreRules.time(raw) }
        }
    }

    @Test
    fun extraRepsAndEmomRoundsRespectThePrescription() {
        val amrap = block(ScoreType.ROUNDS_REPS)
        ScoreRules.validate(amrap, PerformedScore.RoundsReps(10, 14))
        assertThrows(IllegalArgumentException::class.java) { ScoreRules.validate(amrap, PerformedScore.RoundsReps(10, 15)) }
        val death = amrap.copy(format = WorkoutFormat.DEATH_BY)
        ScoreRules.validate(death, PerformedScore.RoundsReps(5, 5))
        assertThrows(IllegalArgumentException::class.java) { ScoreRules.validate(death, PerformedScore.RoundsReps(5, 6)) }
        val emom = block(ScoreType.ROUNDS).copy(rounds = 10)
        assertThrows(IllegalArgumentException::class.java) { ScoreRules.validate(emom, PerformedScore.Count(11)) }
        assertThrows(IllegalArgumentException::class.java) { ScoreRules.validate(emom, PerformedScore.Count(-1)) }
    }

    @Test
    fun finishedBeatsCappedAndTimesOrRepsBreakTheCorrectTies() {
        val capped = block(ScoreType.TIME).copy(format = WorkoutFormat.FOR_TIME, timeCapSec = 600)
        val done = PerformedScore.Capped(true, seconds = 500)
        val reps = PerformedScore.Capped(false, reps = 200)
        assertEquals(1, ScoreRules.compare(capped, done, reps))
        assertEquals(-1, ScoreRules.compare(capped, reps, done))
        assertEquals(1, ScoreRules.compare(capped, done, done.copy(seconds = 550)))
        assertEquals(1, ScoreRules.compare(capped, reps, reps.copy(reps = 199)))
        assertEquals(0, ScoreRules.compare(capped, reps, reps))
        assertThrows(IllegalArgumentException::class.java) { ScoreRules.validate(capped, done.copy(seconds = 601)) }
    }

    @Test
    fun scoreShapeAndFinitePositiveQuantitiesAreEnforced() {
        assertThrows(IllegalArgumentException::class.java) { ScoreRules.validate(block(ScoreType.REPS), PerformedScore.Time(123)) }
        for (invalid in listOf(Double.NaN, Double.POSITIVE_INFINITY, -1.0, 0.0, 1_000_001.0)) {
            assertThrows(IllegalArgumentException::class.java) { ScoreRules.validate(block(ScoreType.LOAD), PerformedScore.Load(invalid)) }
        }
        assertThrows(
            IllegalArgumentException::class.java,
        ) { ScoreRules.validate(block(ScoreType.COMPLETION), PerformedScore.Completion(false)) }
        assertThrows(IllegalArgumentException::class.java) { ScoreRules.parse(block(ScoreType.REPS), ScoreDraft(primary = "1.5"), false) }
    }

    @Test
    fun setAndIntervalLengthsAreValidatedAndVolumeDoesNotBreakLoadTies() {
        val strength = block(ScoreType.LOAD_SETS).copy(rounds = 2)
        assertEquals(
            0,
            ScoreRules.compare(strength, PerformedScore.LoadSets(listOf(100.0, 100.0)), PerformedScore.LoadSets(listOf(50.0, 100.0))),
        )
        assertEquals(
            1,
            ScoreRules.compare(strength, PerformedScore.LoadSets(listOf(100.0, 101.0)), PerformedScore.LoadSets(listOf(100.0, 100.0))),
        )
        assertThrows(IllegalArgumentException::class.java) { ScoreRules.validate(strength, PerformedScore.LoadSets(listOf(100.0))) }
        assertThrows(IllegalArgumentException::class.java) {
            ScoreRules.validate(block(ScoreType.EACH_ROUND_REPS), PerformedScore.RoundReps(emptyList()))
        }
        assertEquals(
            1,
            ScoreRules.compare(
                block(ScoreType.EACH_ROUND_REPS),
                PerformedScore.RoundReps(listOf(20, 30)),
                PerformedScore.RoundReps(listOf(10, 20)),
            ),
        )
        assertEquals(
            1,
            ScoreRules.compare(
                block(ScoreType.EACH_ROUND_TIME),
                PerformedScore.RoundTimes(listOf(90, 100)),
                PerformedScore.RoundTimes(listOf(100, 110)),
            ),
        )
    }

    @Test
    fun lowerTimeAndHigherCountsLoadsDistanceAndRoundsWin() {
        assertEquals(1, ScoreRules.compare(block(ScoreType.TIME), PerformedScore.Time(100), PerformedScore.Time(110)))
        for (type in listOf(ScoreType.REPS, ScoreType.ROUNDS, ScoreType.CALORIES)) {
            assertEquals(1, ScoreRules.compare(block(type), PerformedScore.Count(10), PerformedScore.Count(9)))
        }
        assertEquals(1, ScoreRules.compare(block(ScoreType.LOAD), PerformedScore.Load(100.0), PerformedScore.Load(90.0)))
        assertEquals(1, ScoreRules.compare(block(ScoreType.DISTANCE), PerformedScore.Distance(5000.0), PerformedScore.Distance(4900.0)))
        assertEquals(
            1,
            ScoreRules.compare(block(ScoreType.ROUNDS_REPS), PerformedScore.RoundsReps(10, 1), PerformedScore.RoundsReps(10, 0)),
        )
        val death = block(ScoreType.ROUNDS_REPS).copy(format = WorkoutFormat.DEATH_BY)
        assertEquals(1, ScoreRules.compare(death, PerformedScore.RoundsReps(6, 0), PerformedScore.RoundsReps(5, 5)))
    }

    @Test
    fun distanceTimeAndCompletionAreTrackedButNeverAwardAutomaticPr() {
        val run = result(PerformedScore.DistanceTime(5000.0, 1500), block(ScoreType.DISTANCE_TIME))
        assertFalse(ScoreRules.isPr(run, 0, listOf(run)))
        assertNull(ScoreRules.compare(run.workout.blocks.single(), run.blocks.single().score, run.blocks.single().score))
        val completion = result(PerformedScore.Completion(true), block(ScoreType.COMPLETION))
        assertFalse(ScoreRules.isPr(completion, 0, listOf(completion)))
    }

    @Test
    fun prTiesBackdatedEntriesAndDeletionRecomputeFromDurableHistory() {
        val first = result(PerformedScore.Time(300))
        val tie = result(PerformedScore.Time(300), id = "tie", saved = 2)
        val better = result(PerformedScore.Time(272), id = "better", saved = 3)
        val all = listOf(first, tie, better)
        assertTrue(ScoreRules.isPr(first, 0, all))
        assertFalse(ScoreRules.isPr(tie, 0, all))
        assertTrue(ScoreRules.isPr(better, 0, all))
        assertTrue(ScoreRules.isPr(tie, 0, listOf(tie, better)))
        val backdated = better.copy(date = LocalDate.now().minusDays(1).toString())
        assertFalse(ScoreRules.isPr(first, 0, listOf(backdated, first)))
    }

    @Test
    fun sexDivisionModificationsAndFrozenPrescriptionSeparateComparisons() {
        val baseline = result(PerformedScore.Time(300))
        assertFalse(ScoreRules.comparable(baseline, baseline.copy(profile = LocalProfile("Athlete", RxSex.FEMALE)), 0))
        assertFalse(
            ScoreRules.comparable(
                baseline,
                baseline.copy(blocks = listOf(BlockResult(PerformedScore.Time(300), Division.SCALED, "20 kg"))),
                0,
            ),
        )
        assertFalse(
            ScoreRules.comparable(
                baseline,
                baseline.copy(workout = baseline.workout.copy(blocks = listOf(block(ScoreType.TIME).copy(rounds = 3)))),
                0,
            ),
        )
        val scaled = baseline.copy(blocks = listOf(BlockResult(PerformedScore.Time(300), Division.SCALED, "20 kg")))
        assertTrue(ScoreRules.comparable(scaled, scaled, 0))
        assertFalse(ScoreRules.comparable(scaled, scaled.copy(blocks = listOf(scaled.blocks.single().copy(modifications = "25 kg"))), 0))
        assertThrows(IllegalArgumentException::class.java) {
            ScoreRules.parse(block(ScoreType.TIME), ScoreDraft(primary = "500", division = Division.SCALED), false)
        }
    }

    @Test
    fun datesRpeNamesAndBodyweightsMustBeValid() {
        val baseline = result(PerformedScore.Time(300))
        assertThrows(
            IllegalArgumentException::class.java,
        ) { ScoreRules.validate(baseline.copy(date = LocalDate.now().plusDays(1).toString())) }
        assertThrows(IllegalArgumentException::class.java) { ScoreRules.validate(baseline.copy(rpe = 11)) }
        assertThrows(IllegalArgumentException::class.java) { LocalProfile(" ") }
        assertThrows(IllegalArgumentException::class.java) { LocalProfile("Athlete", bodyweightKg = Double.NaN) }
    }

    @Test
    fun decimalDistanceUnitsConvertOnlyWhenScoringAndSavedHistoryToleratesClockChanges() {
        assertEquals(
            PerformedScore.Distance(1500.0),
            ScoreRules.parse(block(ScoreType.DISTANCE), ScoreDraft(primary = "1.5", distanceUnit = "km"), false),
        )
        assertEquals(
            PerformedScore.Distance(1609.344),
            ScoreRules.parse(block(ScoreType.DISTANCE), ScoreDraft(primary = "1", distanceUnit = "mi"), false),
        )
        assertThrows(IllegalArgumentException::class.java) {
            ScoreRules.parse(block(ScoreType.DISTANCE), ScoreDraft(primary = "1", distanceUnit = "yards"), false)
        }
        ScoreRules.validate(result(PerformedScore.Time(300)).copy(date = LocalDate.now().plusDays(1).toString()), checkFutureDate = false)
    }
}

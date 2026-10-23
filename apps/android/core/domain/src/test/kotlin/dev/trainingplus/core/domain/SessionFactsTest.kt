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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class SessionFactsTest {
    private fun result(
        score: PerformedScore,
        block: WorkoutBlock,
    ) = TrainingResult(
        "id",
        LibraryWorkout("run", "Run", "ENDURANCE", blocks = listOf(block), tags = emptyList()),
        LocalProfile("Athlete"),
        listOf(BlockResult(score, Division.RX)),
        "2020-01-01",
        999999L,
    )

    private val distanceBlock =
        WorkoutBlock(
            WorkoutFormat.FOR_TIME,
            ScoreType.TIME,
            listOf(Prescription("run", distanceM = 400.0)),
            rounds = 3,
        )

    @Test
    fun completedRoundsAndGpsReplacementNeverDoubleCountDistance() {
        val result = result(PerformedScore.Time(600), distanceBlock)
        assertEquals(SessionMetrics(600, 1200.0), SessionFacts.calculate(result))
        assertEquals(SessionMetrics(650, 1250.0), SessionFacts.calculate(result, 650, 1250.0))
        assertEquals(SessionMetrics(0, 0.0), SessionFacts.calculate(result, 0, 0.0))
    }

    @Test
    fun gpsMovingTimeOverridesElapsedWhileLegacyUnknownStillUsesRecordedElapsed() {
        val result = result(PerformedScore.Time(600), distanceBlock)
        assertEquals(400L, SessionFacts.calculate(result, 650, 1250.0, gpsMovingSec = 400).durationSec)
        assertEquals(0L, SessionFacts.calculate(result, 650, 1250.0, gpsMovingSec = 0).durationSec)
        assertEquals(650L, SessionFacts.calculate(result, 650, 1250.0, gpsMovingSec = null).durationSec)
        assertThrows(IllegalArgumentException::class.java) {
            SessionFacts.calculate(result, gpsMovingSec = -1)
        }
    }

    @Test
    fun actualRoundsAndPartialRepsNotPrescribedMaximumAreCounted() {
        val block =
            distanceBlock.copy(
                scoreType = ScoreType.ROUNDS_REPS,
                items = listOf(Prescription("run", reps = 10, distanceM = 100.0), Prescription("push_up", reps = 10)),
                rounds = 20,
            )
        assertEquals(250.0, SessionFacts.calculate(result(PerformedScore.RoundsReps(2, 5), block)).distanceM)
        assertEquals(300.0, SessionFacts.calculate(result(PerformedScore.RoundsReps(2, 15), block)).distanceM)
        assertEquals(250.0, SessionFacts.calculate(result(PerformedScore.Capped(false, reps = 45), block)).distanceM)
        assertEquals(300.0, SessionFacts.calculate(result(PerformedScore.Count(3), block.copy(scoreType = ScoreType.ROUNDS))).distanceM)
    }

    @Test
    fun missingTimeAndAmbiguousPartialDistanceAreNotInvented() {
        val capped = result(PerformedScore.Capped(false, reps = 30), distanceBlock.copy(timeCapSec = 1200))
        assertEquals(SessionMetrics(null, 0.0), SessionFacts.calculate(capped))
        val amrap = result(PerformedScore.RoundsReps(2, 0), distanceBlock.copy(durationSec = 1200))
        assertNull(SessionFacts.calculate(amrap).durationSec)
        assertEquals(800.0, SessionFacts.calculate(amrap).distanceM)
    }

    @Test
    fun directDistanceAndRoundTimeAreFacts() {
        assertEquals(1234.0, SessionFacts.calculate(result(PerformedScore.Distance(1234.0), distanceBlock)).distanceM)
        assertEquals(SessionMetrics(50, 1234.0), SessionFacts.calculate(result(PerformedScore.DistanceTime(1234.0, 50), distanceBlock)))
        assertEquals(SessionMetrics(35, 800.0), SessionFacts.calculate(result(PerformedScore.RoundTimes(listOf(15, 20)), distanceBlock)))
    }

    @Test
    fun unknownBlockTimeDoesNotProduceMisleadingPartialSessionTime() {
        val one = result(PerformedScore.Time(60), distanceBlock)
        val mixed =
            one.copy(
                workout = one.workout.copy(blocks = listOf(distanceBlock, distanceBlock)),
                blocks = one.blocks + BlockResult(PerformedScore.Load(100.0), Division.RX),
            )
        assertNull(SessionFacts.calculate(mixed).durationSec)
        assertEquals(120L, SessionFacts.calculate(one.copy(startedAt = 1000, endedAt = 121000)).durationSec)
        assertThrows(IllegalArgumentException::class.java) {
            SessionFacts.calculate(one.copy(startedAt = 1000, endedAt = 500))
        }
    }

    @Test
    fun textualPrescriptionChangesDoNotPretendOriginalDistanceWasPerformed() {
        val original = result(PerformedScore.Time(60), distanceBlock)
        val changed = original.copy(blocks = original.blocks.map { it.copy(modifications = "Run shortened") })
        assertEquals(0.0, SessionFacts.calculate(changed).distanceM)
        assertEquals(350.0, SessionFacts.calculate(changed, gpsDistanceM = 350.0).distanceM)
    }

    @Test
    fun sportBreakdownPreservesPartialItemOrderAndMatchesTotal() {
        val block =
            distanceBlock.copy(
                items =
                    listOf(
                        Prescription("run", reps = 10, distanceM = 100.0),
                        Prescription("row", reps = 10, distanceM = 200.0),
                    ),
            )
        val performed = result(PerformedScore.RoundsReps(2, 15), block)
        assertEquals(mapOf("run" to 300.0, "row" to 500.0), SessionFacts.sports(performed))
        assertEquals(800.0, SessionFacts.calculate(performed).distanceM)
        assertEquals(mapOf("mixed" to 850.0), SessionFacts.sports(performed, 850.0))
        assertEquals(
            mapOf("run" to 150.0, "row" to 100.0),
            SessionFacts.sports(result(PerformedScore.RoundReps(listOf(5, 15)), block)),
        )
    }

    @Test
    fun gpsReplacesOnlyMarkedBlockAndPreservesOtherActualDistance() {
        val run = distanceBlock.copy(autoFillFromGps = true)
        val row =
            distanceBlock.copy(
                items = listOf(Prescription("row", distanceM = 500.0)),
                rounds = 2,
            )
        val first = result(PerformedScore.Time(60), run)
        val multi =
            first.copy(
                workout = first.workout.copy(blocks = listOf(run, row)),
                blocks = first.blocks + BlockResult(PerformedScore.Time(80), Division.RX),
            )
        assertEquals(mapOf("run" to 1250.0, "row" to 1000.0), SessionFacts.sports(multi, 1250.0))
        assertEquals(2250.0, SessionFacts.calculate(multi, gpsDistanceM = 1250.0).distanceM)
        assertEquals(mapOf("outdoor-bike" to 1250.0, "row" to 1000.0), SessionFacts.sports(multi, 1250.0, "bike"))
        assertEquals(mapOf("outdoor-hike" to 1250.0, "row" to 1000.0), SessionFacts.sports(multi, 1250.0, "hike"))
        assertEquals(mapOf("row" to 1000.0), SessionFacts.sports(multi, 0.0))
        val ambiguous = multi.copy(workout = multi.workout.copy(blocks = listOf(run.copy(autoFillFromGps = false), row)))
        assertEquals(mapOf("mixed" to 1250.0), SessionFacts.sports(ambiguous, 1250.0))
        val multipleGps =
            multi.copy(
                workout = multi.workout.copy(blocks = listOf(run, run, row)),
                blocks = first.blocks + first.blocks + BlockResult(PerformedScore.Time(80), Division.RX),
            )
        assertEquals(mapOf("mixed" to 1250.0, "row" to 1000.0), SessionFacts.sports(multipleGps, 1250.0))
    }
}

package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.PerformedStrengthSet
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.StrengthSetStatus
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PersonalBestsTest {
    private fun workout(
        id: String,
        vararg blocks: WorkoutBlock,
        category: String = "CUSTOM",
    ) = LibraryWorkout(id, id, category, blocks = blocks.toList(), tags = emptyList())

    private fun result(
        workout: LibraryWorkout,
        vararg scores: PerformedScore,
        date: String = "2025-01-01",
        id: String = "r-$date-${workout.id}",
        trackId: String? = null,
    ) = TrainingResult(
        id,
        workout,
        LocalProfile("Athlete", bodyweightKg = 80.0),
        scores.map { BlockResult(it, Division.RX) },
        date,
        1,
        trackId = trackId,
    )

    private fun lift(movement: String) =
        workout(movement, WorkoutBlock(WorkoutFormat.STRENGTH, ScoreType.LOAD, listOf(Prescription(movement, reps = 1))))

    private fun run(metres: Double) =
        workout("run-$metres", WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(Prescription("run", distanceM = metres))))

    @Test
    fun bestEffortFindsTheFastestWindowInsideALongerRun() {
        // 0-1 km at 5:00/km, 1-2 km at 4:00/km, 2-3 km at 6:00/km.
        val points = listOf(RunPoint(0.0, 0), RunPoint(1000.0, 300_000), RunPoint(2000.0, 540_000), RunPoint(3000.0, 900_000))
        assertEquals(240L, PersonalBests.bestEffortSeconds(points, 1000.0))
        assertEquals(540L, PersonalBests.bestEffortSeconds(points, 2000.0))
        assertNull(PersonalBests.bestEffortSeconds(points, 5000.0))
        // Interpolated start: 1.5 km window ending at 2 km starts halfway through the first km.
        assertEquals(390L, PersonalBests.bestEffortSeconds(points, 1500.0))
    }

    @Test
    fun runningTargetsAcceptSlightlyLongResultsAndTrackLongestDistance() {
        val fiveK = result(run(5100.0), PerformedScore.Time(1500))
        val tooLong = result(run(5400.0), PerformedScore.Time(1400), date = "2025-01-02")
        val track =
            RunTrack("t1", "2025-02-01", 10_000.0, 3_000_000, listOf(RunPoint(0.0, 0), RunPoint(10_000.0, 3_000_000)), sport = "free-run")
        val ride = track.copy(id = "t2", distanceM = 80_000.0, sport = "bike")
        val bests = PersonalBests.compute(listOf(fiveK, tooLong), listOf(track, ride)).filter { it.section == PbSection.RUNNING }
        assertEquals(1500L, bests.single { it.group == "5k" }.seconds)
        assertEquals(3000L, bests.single { it.group == "10k" }.seconds)
        assertTrue(bests.single { it.group == "10k" }.gps)
        assertEquals(300L, bests.single { it.group == "1k" }.seconds)
        assertEquals(10_000.0, bests.single { it.group == PersonalBests.LONGEST }.metres)
        // The 5.1 km log and the GPS effort tie at 25:00; the earlier one is kept. The 5.4 km log is too long to count.
        assertEquals(2, bests.single { it.group == "5k" }.attempts)
        assertEquals("2025-01-01", bests.single { it.group == "5k" }.date)
    }

    @Test
    fun liftsAreGroupedByFamilyKeepingTheHeaviestPerMovement() {
        val results =
            listOf(
                result(lift("power_clean"), PerformedScore.Load(90.0)),
                result(lift("power_clean"), PerformedScore.Load(100.0), date = "2025-03-01"),
                result(lift("split_jerk"), PerformedScore.LoadSets(listOf(80.0, 95.0))),
                result(lift("back_squat"), PerformedScore.Load(140.0)),
                result(lift("thruster"), PerformedScore.Load(70.0)),
            )
        val bests = PersonalBests.compute(results)
        with(bests.single { it.key == "power_clean" }) {
            assertEquals("clean", group)
            assertEquals(100.0, kg)
            assertEquals("2025-03-01", date)
            assertEquals(2, attempts)
        }
        assertEquals(95.0, bests.single { it.key == "split_jerk" }.kg)
        assertEquals(PbSection.CLASSIC_LIFTS, bests.single { it.key == "back_squat" }.section)
        assertEquals(PbSection.OTHER_LIFTS, bests.single { it.key == "thruster" }.section)
    }

    @Test
    fun freeformScansNeverBecomeRecords() {
        val scanned = FreeformWorkouts.build("custom-a", "Max clean", "Find a heavy clean", FreeformType.MAX_LOAD, null)
        assertTrue(PersonalBests.compute(listOf(result(scanned, PerformedScore.Load(150.0)))).isEmpty())
    }

    @Test
    fun confirmedSetsContributeExplicitlyEstimatedOneRmRecords() {
        val block =
            WorkoutBlock(
                WorkoutFormat.STRENGTH,
                ScoreType.LOAD_SETS,
                listOf(Prescription("back_squat", reps = 5)),
                rounds = 2,
                recordActualSets = true,
            )
        val performed =
            listOf(
                PerformedStrengthSet(100.0, 5, status = StrengthSetStatus.COMPLETED),
                PerformedStrengthSet(105.0, 5, status = StrengthSetStatus.COMPLETED),
            )
        val strength =
            workout("squat-sets", block)
        val result =
            TrainingResult(
                "actual-set-result",
                strength,
                LocalProfile("Athlete"),
                listOf(
                    BlockResult(
                        PerformedScore.LoadSets(listOf(100.0, 105.0)),
                        Division.RX,
                        performedSets = performed,
                    ),
                ),
                "2025-04-01",
                1,
            )
        val best = PersonalBests.compute(listOf(result)).single { it.key == "back_squat" }
        assertEquals(122.5, best.kg ?: 0.0, 0.000001)
        assertTrue(best.estimated)
    }

    @Test
    fun hybridEventsAlwaysListHyroxAndRankFinishTimes() {
        assertThrows(IllegalArgumentException::class.java) { PersonalBests.hybridEvent("custom-x", " ") }
        val deka = PersonalBests.hybridEvent("custom-deka", "DEKA FIT")
        TrackingRules.validateCustom(deka, emptySet())
        val events = PersonalBests.hybridEvents(listOf(deka))
        assertEquals(listOf(PersonalBests.HYROX_EVENT_ID, "custom-deka"), events.map { it.id })
        val hyrox = PersonalBests.hybridEvent(PersonalBests.HYROX_EVENT_ID, "HYROX")
        val sim =
            workout(
                "hyrox-sim",
                WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(Prescription("run", distanceM = 1000.0)), label = "Race"),
                category = "HYROX_SIM",
            )
        val bests =
            PersonalBests.compute(
                listOf(
                    result(hyrox, PerformedScore.Time(5400)),
                    result(hyrox, PerformedScore.Time(5100), date = "2025-02-01"),
                    result(deka, PerformedScore.Time(1800)),
                    result(sim, PerformedScore.Time(1500)),
                ),
                workouts = listOf(deka),
            ).filter { it.section == PbSection.HYBRID }
        assertEquals(5100L, bests.single { it.key == PersonalBests.HYROX_EVENT_ID }.seconds)
        assertEquals(1800L, bests.single { it.key == "custom-deka" }.seconds)
        assertEquals(1500L, bests.single { it.key == "hyrox-sim" }.seconds)
        assertEquals(PersonalBests.HYROX_EVENT_ID, bests.first().key)
    }
}

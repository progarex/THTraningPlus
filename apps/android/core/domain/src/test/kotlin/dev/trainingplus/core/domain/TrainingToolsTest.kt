package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class TrainingToolsTest {
    private val today = LocalDate.of(2026, 11, 15)
    private val home = MaterialProfile("home", "Home", RoutinePlace.INDOOR, setOf(TrainingEquipment.DUMBBELL))

    @Test fun weeklyGoalsUseLocalWeeksUniqueDaysAndOnlyKnownDurations() {
        val monday = TrainingTools.week(today)
        val activities =
            listOf(
                GoalActivity("one", monday, 600),
                GoalActivity("one", monday, 600),
                GoalActivity("two", monday, null),
                GoalActivity("three", today, 1200),
                GoalActivity("future", today.plusDays(1), 9000),
                GoalActivity("old", monday.minusDays(1), 9000),
            )
        assertEquals(GoalProgress(2, 1800, 1, true), TrainingTools.progress(activities, monday, today))
        assertFalse(TrainingTools.progress(activities, monday, today.minusDays(1)).trainedToday)
        assertEquals(LocalDate.of(2025, 12, 29), TrainingTools.week(LocalDate.of(2026, 1, 1)))
        val data = TrainingToolsData(goals = listOf(WeeklyGoal(monday.toString(), 3, 150)))
        TrainingTools.validate(data, today)
        assertThrows(IllegalArgumentException::class.java) {
            TrainingTools.validate(data.copy(goals = listOf(WeeklyGoal(monday.toString(), 8))), today)
        }
    }

    @Test fun dailyMinutesBecomeTheWeeklyTotalAndLegacyTotalsStillWork() {
        val monday = TrainingTools.week(today)
        assertEquals(90, WeeklyGoal(monday.toString(), days = 3, minutesPerDay = 30).weeklyMinutes)
        assertEquals(150, WeeklyGoal(monday.toString(), minutes = 150).weeklyMinutes)
        assertNull(WeeklyGoal(monday.toString(), days = 3).weeklyMinutes)
        assertTrue(WeeklyGoal(monday.toString()).isRemoval)
        TrainingTools.validate(TrainingToolsData(goals = listOf(WeeklyGoal(monday.toString(), 4, minutesPerDay = 45))), today)
        listOf(WeeklyGoal(monday.toString(), minutesPerDay = 30), WeeklyGoal(monday.toString(), 3, minutesPerDay = 601)).forEach {
            assertThrows(IllegalArgumentException::class.java) { TrainingTools.validate(TrainingToolsData(goals = listOf(it)), today) }
        }
        val legacy =
            LibraryJson.decodeFromString<TrainingToolsData>(
                """{"version":1,"goals":[{"week":"$monday","days":3,"minutes":150}]}""",
            )
        TrainingTools.validate(legacy, today)
        assertTrue(legacy.longTerm.isEmpty() && legacy.maxes.isEmpty())
    }

    @Test fun aGoalRemovalEndsTheGoalFromThatWeekOnwards() {
        val monday = TrainingTools.week(today)
        val goals = listOf(WeeklyGoal(monday.minusWeeks(1).toString(), 3, minutesPerDay = 30), WeeklyGoal(monday.toString()))
        assertNull(TrainingTools.goalFor(goals, monday.minusWeeks(2)))
        assertEquals(goals[0], TrainingTools.goalFor(goals, monday.minusWeeks(1)))
        assertNull(TrainingTools.goalFor(goals, monday))
        assertNull(TrainingTools.goalFor(goals, monday.plusWeeks(1)))
    }

    @Test fun paceCountsTodayOnlyUntilYouTrainAndFlagsGoalsThatCannotBeReached() {
        val monday = TrainingTools.week(today)
        val goal = WeeklyGoal(monday.toString(), 3, minutesPerDay = 30)
        val sunday = monday.plusDays(6)

        fun pace(
            days: Int,
            minutes: Int,
            trainedToday: Boolean = false,
            unknown: Int = 0,
            at: LocalDate = sunday,
        ) = TrainingTools.pace(goal, GoalProgress(days, minutes * 60L, unknown, trainedToday), monday, at)
        assertEquals(GoalStatus.ACHIEVED, pace(3, 90).status)
        assertEquals(GoalStatus.ON_TRACK, pace(2, 60).status)
        assertEquals(1, pace(2, 60).needDays)
        assertEquals(1, pace(2, 60).daysLeft)
        assertEquals(GoalStatus.BEHIND, pace(1, 30).status)
        assertTrue(pace(1, 30).unreachable)
        assertEquals(0, pace(2, 60, trainedToday = true).daysLeft)
        assertTrue(pace(2, 60, trainedToday = true).unreachable)
        assertEquals(GoalStatus.ON_TRACK, pace(0, 0, at = monday).status)
        assertEquals(7, pace(0, 0, at = monday).daysLeft)
        assertTrue(pace(2, 0, unknown = 2).minutesIncomplete)
        assertEquals(GoalStatus.ON_TRACK, pace(2, 0, unknown = 2).status)
        assertEquals(90, pace(1, 30).targetMinutes)
        assertEquals(30, pace(1, 30).doneMinutes)
    }

    @Test fun bodyMeasurementsRejectUnknownAsZeroNonfiniteAndFutureDates() {
        val valid = TrainingToolsData(body = listOf(BodyEntry(today.toString(), waistCm = 85.0)))
        TrainingTools.validate(valid, today)
        listOf(
            BodyEntry(today.toString()),
            BodyEntry(today.toString(), 0.0),
            BodyEntry(today.toString(), Double.NaN),
            BodyEntry(today.plusDays(1).toString(), 80.0),
        ).forEach { entry ->
            assertThrows(IllegalArgumentException::class.java) { TrainingTools.validate(valid.copy(body = listOf(entry)), today) }
        }
    }

    @Test fun equipmentNeedsSupportsAndExplicitMachineMovementsAndUnknownFailsClosed() {
        assertTrue(MaterialRules.fits("db_floor_press", home))
        assertFalse(MaterialRules.fits("db_bench_press", home))
        assertFalse(MaterialRules.fits("unknown", home))
        val gym = home.copy(equipment = setOf(TrainingEquipment.MACHINE))
        assertFalse(MaterialRules.fits("leg_press", gym))
        assertTrue(MaterialRules.fits("leg_press", gym.copy(machineMovements = setOf("leg_press"))))
        assertFalse(MaterialRules.alternatives("bench_press", home).contains("db_bench_press"))
        assertTrue(MaterialRules.alternatives("bench_press", home).contains("db_floor_press"))
    }

    @Test fun adaptedCopyIsNotTheOriginalBenchmarkAndNeverCopiesReplacementLoad() {
        val original =
            LibraryWorkout(
                "benchmark",
                "Original",
                "CLASSIC",
                "benchmark",
                listOf(
                    WorkoutBlock(
                        WorkoutFormat.STRENGTH,
                        ScoreType.LOAD_SETS,
                        listOf(Prescription("bench_press", 8, rxLoadKg = RxLoad(80.0, 60.0))),
                        rounds = 3,
                    ),
                ),
                emptyList(),
            )
        val copy = MaterialRules.substitute(original, 0, 0, "db_floor_press", home, "custom-new", "Adapted")
        assertNull(copy.benchmarkKey)
        assertNull(copy.blocks.single().items.single().rxLoadKg)
        assertEquals("bench_press", original.blocks.single().items.single().movement)
        assertEquals("db_floor_press", copy.blocks.single().items.single().movement)
        TrackingRules.validateCustom(copy, setOf("db_floor_press"))
        assertThrows(IllegalArgumentException::class.java) {
            MaterialRules.substitute(original, 0, 0, "db_bench_press", home, "custom-new", "Adapted")
        }
    }
}

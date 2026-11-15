package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class RoutineSuggestionsTest {
    private val seed = LibraryRules.decode(File(requireNotNull(System.getProperty("library.seed"))).readText())
    private val movements = seed.movements + ExpansionLibrary.movements
    private val keys = movements.map { it.key }.toSet()
    private val percentLifts = setOf("back_squat", "bench_press", "deadlift", "strict_press")
    private val impact =
        setOf(
            "run", "jumping_jack", "high_knees", "mountain_climber", "easy_jog", "tempo_run", "track_repeat", "hill_repeat",
            "fartlek_run", "recovery_jog", "treadmill_run",
        )

    private fun allAnswers(): List<RoutineAnswers> =
        buildList {
            RoutineGoal.entries.forEach { goal ->
                val focuses = if (goal == RoutineGoal.CARDIO) listOf(null) else RoutineFocus.entries
                focuses.forEach { focus ->
                    RoutinePlace.entries.forEach { place ->
                        val base = RoutineAnswers(goal, focus, place)
                        RoutineSuggestions.equipmentOptions(base).forEach { equipment ->
                            RoutineSuggestions.durations.forEach { minutes ->
                                RoutineIntensity.entries.forEach { intensity ->
                                    listOf(true, false).forEach { avoid ->
                                        add(base.copy(equipment = equipment, minutes = minutes, intensity = intensity, avoidImpact = avoid))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

    private fun allowed(equipment: RoutineEquipment?): Set<TrainingEquipment> =
        when (equipment) {
            RoutineEquipment.DUMBBELLS -> setOf(TrainingEquipment.DUMBBELL, TrainingEquipment.BENCH)
            RoutineEquipment.BARBELL -> setOf(TrainingEquipment.BARBELL, TrainingEquipment.BENCH, TrainingEquipment.RACK)
            RoutineEquipment.GYM_MACHINES -> setOf(TrainingEquipment.MACHINE, TrainingEquipment.CABLE)
            RoutineEquipment.PULL_UP_BAR -> setOf(TrainingEquipment.PULL_UP_BAR)
            RoutineEquipment.STATIONARY_BIKE -> setOf(TrainingEquipment.STATIONARY_BIKE)
            RoutineEquipment.ROWER -> setOf(TrainingEquipment.ROWER)
            RoutineEquipment.TREADMILL -> setOf(TrainingEquipment.TREADMILL)
            RoutineEquipment.BICYCLE -> setOf(TrainingEquipment.BICYCLE)
            RoutineEquipment.NONE, null -> emptySet()
        }

    @Test
    fun everySupportedBranchIsValidRespectsEquipmentImpactAndTimeBudget() {
        val ids = mutableSetOf<String>()
        val answers = allAnswers()
        answers.forEach { a ->
            val minutes = requireNotNull(a.minutes)
            val result = RoutineSuggestions.generate(a, keys, AppLanguage.ENGLISH)
            assertEquals(2, result.size)
            result.forEach { s ->
                assertTrue(ids.add(s.workout.id), s.workout.id)
                val planned = ExpansionWorkouts.plannedMinutes(s.workout)
                assertTrue(planned in (minutes - 2)..(minutes + 4), "$a planned $planned")
                assertTrue(ExpansionWorkouts.isWarmUp(s.workout.blocks.first()), "$a")
                assertEquals("Cool-down", s.workout.blocks.last().label)
                val duration =
                    if (minutes <= 25) {
                        "short"
                    } else if (minutes <= 45) {
                        "medium"
                    } else {
                        "long"
                    }
                assertTrue(duration in s.workout.tags)
                assertTrue(s.workout.blocks.flatMap { it.items }.all { it.rxLoadKg == null })
                val profile = MovementEquipment.forWorkout(s.workout)
                assertTrue(profile.complete, profile.toString())
                assertTrue(allowed(a.equipment).containsAll(profile.required), "$a: $profile")
                if (a.avoidImpact) {
                    assertTrue(s.workout.blocks.flatMap { it.items }.none { it.movement in impact }, "$a")
                }
                s.workout.blocks.forEach { b -> assertTrue(b.note.orEmpty().isNotBlank() && b.label.orEmpty().isNotBlank(), "$a") }
                TrackingRules.validateCustom(s.workout, keys)
            }
        }
        assertTrue(answers.size > 1000, "${answers.size} combinations")
    }

    @Test
    fun cardioUsesFartlekThresholdAndIntervalMethodsByEffort() {
        val expected =
            mapOf(
                RoutineIntensity.EASY to listOf(RoutineKind.AEROBIC, RoutineKind.FARTLEK),
                RoutineIntensity.MODERATE to listOf(RoutineKind.THRESHOLD, RoutineKind.FARTLEK),
                RoutineIntensity.CHALLENGING to listOf(RoutineKind.INTERVALS, RoutineKind.INTERVALS),
            )
        allAnswers().filter { it.goal == RoutineGoal.CARDIO }.forEach { a ->
            val result = RoutineSuggestions.generate(a, keys, AppLanguage.ENGLISH)
            assertEquals(expected.getValue(requireNotNull(a.intensity)), result.map { it.kind }, "$a")
            result.forEach { s ->
                val cardio = s.workout.blocks[1]
                assertEquals(1, s.workout.blocks.size - 2, "$a")
                assertTrue(s.summary.contains("RPE"), s.summary)
                assertTrue(cardio.note.orEmpty().contains("RPE"), "$a")
                assertTrue(s.lifts.isEmpty())
            }
        }
        val outdoor =
            RoutineAnswers(RoutineGoal.CARDIO, null, RoutinePlace.OUTDOOR, RoutineEquipment.NONE, 60, RoutineIntensity.CHALLENGING)
        val repeats = RoutineSuggestions.generate(outdoor, keys, AppLanguage.ENGLISH)[0].workout.blocks[1]
        assertEquals(6, repeats.rounds)
        assertEquals(listOf(240, 180), repeats.items.map { it.durationSec })
        val threshold = outdoor.copy(intensity = RoutineIntensity.MODERATE)
        assertEquals(RoutineKind.THRESHOLD, RoutineSuggestions.generate(threshold, keys, AppLanguage.ENGLISH)[0].kind)
    }

    @Test
    fun strengthPrescribesPercentOfOneRepMaxOnlyForBarbellBasicsAndRpeForTheRest() {
        allAnswers().filter { it.goal != RoutineGoal.CARDIO }.forEach { a ->
            RoutineSuggestions.generate(a, keys, AppLanguage.ENGLISH).forEach { s ->
                val strength = s.workout.blocks.filter { it.format == WorkoutFormat.STRENGTH }
                assertTrue(strength.isNotEmpty(), "$a")
                assertEquals(s.lifts.map { it.movement }, strength.map { it.items.single().movement }.filter { it in percentLifts }, "$a")
                s.lifts.forEach { lift ->
                    assertTrue(lift.percent in 50..90 && lift.sets in 2..6 && lift.reps in 3..10, "$lift")
                    assertEquals(
                        "${lift.sets} × ${lift.reps} @ ${lift.percent} % 1RM",
                        strength.first { it.items[0].movement == lift.movement }.label,
                    )
                }
                if (a.equipment != RoutineEquipment.BARBELL) assertTrue(s.lifts.isEmpty(), "$a")
                strength.filter { it.items[0].movement !in percentLifts }.forEach { block ->
                    assertTrue(block.label.orEmpty().contains("RPE"), "$a ${block.label}")
                    assertFalse(block.label.orEmpty().contains("%"))
                }
                strength.forEach { assertTrue(it.recordActualSets && it.restBetweenRoundsSec!! >= 90, "$a") }
            }
        }
        val gym =
            RoutineAnswers(
                RoutineGoal.STRENGTH,
                RoutineFocus.FULL,
                RoutinePlace.INDOOR,
                RoutineEquipment.BARBELL,
                60,
                RoutineIntensity.CHALLENGING,
            )
        val heavy = RoutineSuggestions.generate(gym, keys, AppLanguage.ENGLISH)[0]
        assertEquals("back_squat", heavy.lifts.first().movement)
        assertEquals(85, heavy.lifts.first().percent)
        assertEquals(3, heavy.lifts.first().reps)
        assertEquals(180, heavy.workout.blocks[1].restBetweenRoundsSec)
        assertTrue(heavy.lifts.size >= 2)
    }

    @Test
    fun mixedSessionsCombineStrengthSetsWithOneCardioBlock() {
        allAnswers().filter { it.goal == RoutineGoal.MIXED }.forEach { a ->
            RoutineSuggestions.generate(a, keys, AppLanguage.ENGLISH).forEach { s ->
                assertEquals(RoutineKind.MIXED, s.kind)
                val blocks = s.workout.blocks
                assertEquals(WorkoutFormat.ENDURANCE, blocks[blocks.size - 2].format, "$a")
                assertTrue(blocks.subList(1, blocks.size - 2).all { it.format == WorkoutFormat.STRENGTH }, "$a")
            }
        }
    }

    @Test
    fun newCatalogueAndSixPlansAreOriginalLinkedAndTranslated() {
        assertEquals(36, RoutineCatalog.workouts.size)
        assertEquals(36, RoutineCatalog.workouts.map { it.id }.toSet().size)
        assertTrue(RoutineCatalog.workouts.all { it.id.startsWith("rs2-") })
        assertTrue(RoutineCatalog.workouts.none { row -> seed.workouts.any { it.id == row.id } })
        val tags = RoutineCatalog.workouts.flatMap { it.tags }.toSet()
        assertTrue(tags.containsAll(listOf("fartlek", "threshold", "intervals", "aerobic", "strength", "mixed")), tags.toString())
        RoutineCatalog.workouts.forEach { workout ->
            assertTrue(workout.blocks.flatMap { it.items }.all { it.movement in keys }, workout.id)
            assertTrue(MovementEquipment.forWorkout(workout).complete, workout.id)
            assertTrue(workout.blocks.size >= 3)
            assertNull(workout.benchmarkKey)
            assertEquals(workout, ContentLocalization.workout(workout, AppLanguage.ENGLISH))
            assertEquals("My edit", ContentLocalization.workout(workout.copy(name = "My edit"), AppLanguage.SPANISH).name)
            AppLanguage.entries.forEach { language ->
                val translated = ContentLocalization.workout(workout, language)
                assertEquals(workout.blocks.size, translated.blocks.size)
                assertEquals(workout.blocks.map { it.items }, translated.blocks.map { it.items })
                if (language != AppLanguage.ENGLISH) assertNotEquals(workout.name, translated.name, workout.id)
            }
        }
        val plans = RoutineCatalog.programs(AppLanguage.ENGLISH)
        assertEquals(6, plans.size)
        plans.forEach { program ->
            assertEquals(4, program.weeks)
            assertEquals(12, program.sessions.size)
            assertFalse(program.reviewed)
            assertTrue(program.sessions.all { s -> RoutineCatalog.workouts.any { it.id == s.workoutId } })
            assertEquals(setOf(1, 3, 5), program.sessions.map { it.suggestedDay }.toSet())
            assertNotEquals(program.name, ContentLocalization.program(program, AppLanguage.SPANISH).name)
        }
    }

    @Test
    fun knownEquipmentIncludesAuxiliarySupportsAndUnknownNeverMeansBodyweight() {
        fun workout(vararg keys: String) =
            LibraryWorkout(
                "example",
                "Example",
                "CUSTOM",
                blocks = listOf(WorkoutBlock(WorkoutFormat.EMOM, ScoreType.COMPLETION, keys.map { Prescription(it, reps = 8) })),
                tags = emptyList(),
            )
        val bench = MovementEquipment.forWorkout(workout("db_bench_press", "pull_up"))
        assertTrue(bench.complete)
        assertEquals(setOf(TrainingEquipment.DUMBBELL, TrainingEquipment.BENCH, TrainingEquipment.PULL_UP_BAR), bench.required)
        assertTrue(MovementEquipment.matches(workout("air_squat", "push_up"), "NONE"))
        assertFalse(MovementEquipment.matches(workout("unknown-movement"), "NONE"))
        assertTrue(MovementEquipment.matches(workout("unknown-movement"), "UNKNOWN"))
        assertFalse(MovementEquipment.matches(workout("db_bench_press"), "NONE"))
        val coverage = movements.count { MovementEquipment.forMovement(it.key).complete }
        println("Equipment coverage: $coverage complete / ${movements.size}; other entries remain explicit partial/unknown.")
        assertTrue(coverage >= 350, "$coverage complete")
        assertTrue(movements.all { it.key in MovementEquipment.entries }, "Every bundled movement needs an explicit equipment record.")
    }

    @Test
    fun changingBranchesClearsIncompatibleAnswersAndInvalidOrIncompleteInputFails() {
        val bike = RoutineAnswers(RoutineGoal.CARDIO, null, RoutinePlace.OUTDOOR, RoutineEquipment.BICYCLE, 30, RoutineIntensity.MODERATE)
        assertNull(bike.withPlace(RoutinePlace.INDOOR).equipment)
        assertNull(bike.withGoal(RoutineGoal.STRENGTH).equipment)
        assertThrows(RoutineSuggestionException::class.java) { RoutineSuggestions.generate(RoutineAnswers(), keys, AppLanguage.ENGLISH) }
        assertThrows(RoutineSuggestionException::class.java) {
            RoutineSuggestions.generate(bike.copy(place = RoutinePlace.INDOOR), keys, AppLanguage.ENGLISH)
        }
        assertThrows(RoutineSuggestionException::class.java) { RoutineSuggestions.generate(bike, emptySet(), AppLanguage.ENGLISH) }
        val library = RoutineCatalog.recommendations(bike, setOf("not-a-visible-workout"), AppLanguage.ENGLISH)
        assertTrue(library.isEmpty(), "Hidden/removed catalogue rows must not be suggested.")
    }
}

package dev.trainingplus.core.domain

import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class ExpansionLibraryTest {
    private val seed = LibraryRules.decode(File(requireNotNull(System.getProperty("library.seed"))).readText())
    private val library = ExpansionLibrary.validated(seed.movements)

    @Test
    fun addsBetween400And550NewLocalizedMovementsWithoutTouchingTheSeed() {
        val added = ExpansionLibrary.movements
        assertTrue(added.size in 400..550, "${added.size} movements")
        assertEquals(added.size, added.map { it.key }.distinct().size)
        assertTrue(added.none { movement -> seed.movements.any { it.key == movement.key } })
        assertTrue(added.all { it.nameEn.isNotBlank() && it.nameEs.isNotBlank() && it.key.matches(Regex("[a-z0-9_]+")) })
        val disciplines = ExpansionMovements.all.flatMap { it.disciplines }.groupingBy { it }.eachCount()
        assertTrue(Discipline.entries.all { (disciplines[it] ?: 0) >= 6 }, disciplines.toString())
    }

    @Test
    fun providesAboutThreeHundredFullSessionsWithWarmUps() {
        val workouts = ExpansionWorkouts.all
        assertEquals(300, workouts.size)
        assertEquals(workouts.size, workouts.map { it.id }.distinct().size)
        assertEquals(workouts.size, workouts.map { it.name }.distinct().size)
        assertTrue(workouts.none { workout -> seed.workouts.any { it.id == workout.id } })
        val categories = workouts.groupingBy { it.category }.eachCount()
        assertEquals(
            setOf("FUNCTIONAL", "HYROX_SIM", "BODYBUILDING", "CALISTHENICS", "RUNNING", "CYCLING", "ROWING"),
            categories.keys,
        )
        workouts.forEach { workout ->
            assertTrue(ExpansionWorkouts.isWarmUp(workout.blocks.first()), workout.id)
            assertTrue(workout.blocks.size >= 2, workout.id)
            val minutes = ExpansionWorkouts.plannedMinutes(workout)
            assertTrue(minutes in 15..150, "${workout.id} lasts $minutes min")
            assertTrue(workout.tags.first() in setOf("short", "medium", "long"), workout.id)
            assertTrue(workout.benchmarkKey == null)
        }
        assertTrue(workouts.count { ExpansionWorkouts.plannedMinutes(it) >= 60 } >= 20)
        assertTrue(workouts.count { ExpansionWorkouts.plannedMinutes(it) <= 25 } >= 20)
    }

    @Test
    fun everyBlockIsLoggableAndEveryRowHasAQuantity() {
        val movements = library.movements.associateBy { it.key }
        library.workouts.flatMap { workout -> workout.blocks.map { workout to it } }.forEach { (workout, block) ->
            assertTrue(block.effectiveScoreType in LibraryRules.allowedScores(block.format, block.timeCapSec != null), workout.id)
            if (block.format == WorkoutFormat.AMRAP) assertTrue(block.durationSec != null, workout.id)
            if (block.format in setOf(WorkoutFormat.INTERVALS, WorkoutFormat.STRENGTH, WorkoutFormat.EMOM)) {
                assertTrue(ScoreRules.rowCount(block) != null, workout.id)
            }
            block.items.forEach { item ->
                val movement = movements.getValue(item.movement)
                val quantity =
                    item.durationSec?.toDouble() ?: when (movement.measure) {
                        Measure.REPS -> item.reps?.toDouble() ?: block.repScheme?.first()?.toDouble()
                        Measure.DISTANCE -> item.distanceM
                        Measure.CALORIES -> item.calories?.toDouble()
                        Measure.TIME -> item.durationSec?.toDouble()
                    }
                assertTrue(quantity != null && quantity > 0, "${workout.id}: ${item.movement}")
            }
        }
    }

    @Test
    fun gpsSessionsExposeExactlyOneAutoFilledEnduranceBlock() {
        val gps = library.workouts.filter { it.supportsGps }
        assertTrue(gps.size >= 20)
        gps.forEach { workout ->
            assertTrue(!workout.gpsTracking)
            val index = requireNotNull(TrackingRules.gpsScoreIndex(workout)) { workout.id }
            assertEquals(ScoreType.DISTANCE_TIME, workout.blocks[index].effectiveScoreType)
        }
    }

    @Test
    fun expansionMovementsGetConservativeMuscleRoles() {
        assertEquals(MuscleMappingStatus.REVIEWED, MovementMuscles.forMovement("db_biceps_curl").status)
        assertTrue(MuscleGroup.BICEPS in MovementMuscles.forMovement("hammer_curl").primary)
        assertTrue(MuscleGroup.CHEST in MovementMuscles.forMovement("incline_db_press").primary)
        assertEquals(MuscleMappingStatus.REVIEWED, MovementMuscles.forMovement("db_snatch").status)
        assertEquals(MuscleMappingStatus.REVIEWED, MovementMuscles.forMovement("back_squat").status)
    }

    @Test
    fun gymCatalogueCoversEveryEquipmentGroupWithUniqueNames() {
        val gym = GymMovements.all
        assertTrue(gym.size in 120..180, "${gym.size} gym movements")
        val perGroup = gym.groupingBy { it.equipment }.eachCount()
        val minimum =
            mapOf(
                GymEquipment.MACHINE to 30,
                GymEquipment.CABLE to 15,
                GymEquipment.DUMBBELL to 20,
                GymEquipment.KETTLEBELL to 15,
                GymEquipment.BARBELL to 15,
                GymEquipment.PULL_UP_BAR to 15,
            )
        GymEquipment.entries.forEach { assertTrue((perGroup[it] ?: 0) >= minimum.getValue(it), perGroup.toString()) }
        val others = seed.movements + ExpansionLibrary.movements.filter { added -> gym.none { it.key == added.key } }
        val otherKeys = others.map { it.key }.toSet()
        val otherNames = others.flatMap { listOf(it.nameEn.lowercase(), it.nameEs.lowercase()) }.toSet()
        gym.forEach { move ->
            val movement = move.expansion.movement
            assertTrue(movement.key !in otherKeys, movement.key)
            assertTrue(movement.nameEn.lowercase() !in otherNames, movement.nameEn)
            assertTrue(movement.nameEs.lowercase() !in otherNames, movement.nameEs)
        }
        assertEquals(gym.size, gym.map { it.expansion.movement.nameEn.lowercase() }.distinct().size)
        assertEquals(gym.size, gym.map { it.expansion.movement.nameEs.lowercase() }.distinct().size)
        val stackLoaded = gym.filter { it.equipment == GymEquipment.MACHINE || it.equipment == GymEquipment.CABLE }
        assertTrue(stackLoaded.all { it.expansion.rxLoadKg == null })
    }

    @Test
    fun everyExpansionMovementHasAReviewedMuscleMapping() {
        ExpansionMovements.all.forEach { move ->
            val profile = MovementMuscles.forMovement(move.movement.key)
            assertEquals(MuscleMappingStatus.REVIEWED, profile.status, move.movement.key)
            assertTrue(profile.primary.isNotEmpty(), move.movement.key)
        }
        GymMovements.all.forEach { move ->
            val profile = MovementMuscles.forMovement(move.key)
            assertEquals(move.primary, profile.primary, move.key)
            assertEquals(move.secondary, profile.secondary, move.key)
        }
    }

    @Test
    fun gymMovementsUseMovementSpecificMuscleRoles() {
        fun primary(id: String) = MovementMuscles.forMovement(id).primary
        assertEquals(setOf(MuscleGroup.QUADRICEPS), primary("single_leg_extension"))
        assertTrue(MuscleGroup.QUADRICEPS in primary("pendulum_squat"))
        assertEquals(setOf(MuscleGroup.ADDUCTORS), primary("cable_hip_adduction"))
        assertEquals(setOf(MuscleGroup.GLUTES), primary("cable_hip_abduction"))
        assertEquals(setOf(MuscleGroup.CALVES), primary("seated_calf_raise_machine"))
        assertTrue(MuscleGroup.CHEST in primary("single_arm_cable_fly"))
        assertTrue(MuscleGroup.UPPER_BACK in primary("cable_reverse_fly"))
        assertTrue(MuscleGroup.FOREARMS in primary("zottman_curl"))
        assertTrue(MuscleGroup.OBLIQUES in primary("hanging_windshield_wiper"))
        assertTrue(MuscleGroup.HIP_FLEXORS in primary("hanging_leg_raise"))
        assertTrue(MuscleGroup.LATS in primary("weighted_pull_up"))
        assertTrue(MuscleGroup.GLUTES in primary("russian_kb_swing"))
        assertEquals(Measure.TIME, GymMovements.all.first { it.key == "one_arm_dead_hang" }.expansion.movement.measure)
        assertTrue(GymMovements.all.first { it.key == "weighted_pull_up" }.expansion.movement.supportsLoad)
    }
}

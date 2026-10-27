package dev.trainingplus.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class MovementMusclesTest {
    private val seed = File(requireNotNull(System.getProperty("library.seed")))
    private val library = LibraryRules.decode(seed.readText())

    @Test
    fun sidecarCoversExactlyTheCanonicalAndLocalMovementIdsWithoutTypos() {
        val expectedIds = library.movements.map { it.key }.toSet() + TrackingRules.movements.map { it.key }
        assertEquals(3, MovementMuscles.VERSION)
        assertEquals(70, expectedIds.size)
        assertEquals(expectedIds + ExpansionLibrary.movements.map { it.key }, MovementMuscles.entries.keys)
        val prescribedIds =
            (library.workouts + TrackingRules.activities).flatMap { it.blocks }.flatMap { it.items }.map { it.movement }.toSet()
        assertTrue(MovementMuscles.entries.keys.containsAll(prescribedIds))
        val catalogIds = expectedIds + ExpansionLibrary.movements.map { it.key }
        assertTrue(catalogIds.all { MovementMuscles.forMovement(it).status != MuscleMappingStatus.UNKNOWN })
        assertTrue(
            TrackingRules.activities.all { activity ->
                activity.blocks.flatMap { it.items }.all { MovementMuscles.entries.containsKey(it.movement) }
            },
        )
    }

    @Test
    fun regeneratedSeedRetainsAllCanonicalMovementIds() {
        assertTrue(library.workouts.isNotEmpty())
        assertEquals(66, library.movements.size)
        assertEquals(
            library.movements.map { it.key }.toSet(),
            library.workouts.flatMap { it.blocks }.flatMap { it.items }.map { it.movement }.toSet(),
        )
    }

    @Test
    fun everyReviewedEntryHasReferencesAndDisjointNonemptyPrimaryGroups() {
        MovementMuscles.entries.forEach { (id, profile) ->
            assertTrue(profile.reviewNote.isNotBlank(), id)
            assertTrue(profile.primary.intersect(profile.secondary).isEmpty(), id)
            when (profile.status) {
                MuscleMappingStatus.REVIEWED -> {
                    assertTrue(profile.primary.isNotEmpty(), id)
                    assertTrue(profile.references.isNotEmpty(), id)
                    assertTrue(profile.references.all { it.url.startsWith("https://") }, id)
                }
                MuscleMappingStatus.UNKNOWN, MuscleMappingStatus.NOT_APPLICABLE -> {
                    assertTrue(profile.primary.isEmpty(), id)
                    assertTrue(profile.secondary.isEmpty(), id)
                }
            }
        }
        assertEquals(
            setOf("rest"),
            MovementMuscles.entries.filterValues { it.status == MuscleMappingStatus.NOT_APPLICABLE }.keys,
        )
    }

    @Test
    fun unknownCustomAndTranslatedNamesNeverAcquireInferredMuscles() {
        listOf("custom-movement", "Sentadilla", "Push-up", "outdoor-bkie", "").forEach { id ->
            val profile = MovementMuscles.forMovement(id)
            assertEquals(MuscleMappingStatus.UNKNOWN, profile.status)
            assertTrue(profile.primary.isEmpty())
            assertTrue(profile.secondary.isEmpty())
        }
        assertEquals(MuscleMappingStatus.REVIEWED, MovementMuscles.forMovement("snatch").status)
        assertEquals(MuscleMappingStatus.REVIEWED, MovementMuscles.forMovement("outdoor-trail-run").status)
        assertEquals(MuscleMappingStatus.REVIEWED, MovementMuscles.forMovement("outdoor-bike").status)
    }

    @Test
    fun representativeMappingsRemainConservativeAndVariationSpecific() {
        assertEquals(
            setOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS),
            MovementMuscles.forMovement("push_up").primary,
        )
        assertEquals(
            setOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
            MovementMuscles.forMovement("kb_swing").primary,
        )
        assertFalse(MuscleGroup.SHOULDERS in MovementMuscles.forMovement("kb_swing").primary)
        assertTrue(MuscleGroup.SHOULDERS in MovementMuscles.forMovement("plate_oh_lunge").secondary)
        assertFalse(MuscleGroup.SHOULDERS in MovementMuscles.forMovement("walking_lunge").secondary)
        assertEquals(MuscleMappingStatus.REVIEWED, MovementMuscles.forMovement("bike_cal").status)
    }

    @Test
    fun overviewDeduplicatesMovementsAndGroupsWithoutTreatingRestAsUnknown() {
        val ids = listOf("push_up", "push_up", "sit_up", "custom-new", "custom-new", "rest")
        val overview = MovementMuscles.overview(ids)
        assertEquals(
            setOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.CORE, MuscleGroup.HIP_FLEXORS),
            overview.primary,
        )
        assertEquals(setOf(MuscleGroup.SHOULDERS), overview.secondary)
        assertEquals(1, overview.unknownMovements)
        assertEquals(overview, MovementMuscles.overview(ids.reversed()))
        assertEquals(WorkoutMuscleOverview(emptySet(), emptySet(), 0), MovementMuscles.overview(listOf("rest")))
        assertEquals(WorkoutMuscleOverview(emptySet(), emptySet(), 0), MovementMuscles.overview(emptyList()))
    }

    @Test
    fun sessionOverviewCombinesBlocksExcludesRestAndLetsPrimaryWin() {
        val result =
            MovementMuscles.forSession(
                listOf(
                    dev.trainingplus.core.model.WorkoutBlock(
                        format = dev.trainingplus.core.model.WorkoutFormat.FOR_TIME,
                        scoreType = dev.trainingplus.core.model.ScoreType.TIME,
                        items =
                            listOf(
                                dev.trainingplus.core.model.Prescription("push_up"),
                                dev.trainingplus.core.model.Prescription("strict_press"),
                                dev.trainingplus.core.model.Prescription("rest"),
                            ),
                    ),
                ),
            )
        assertEquals(setOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS), result.primary)
        assertEquals(setOf(MuscleGroup.CORE, MuscleGroup.UPPER_BACK), result.secondary)
        assertEquals(0, result.unknownMovements)
    }

    @Test
    fun taxonomyHasNonblankEnglishAndSpanishLabels() {
        MuscleGroup.entries.forEach {
            assertTrue(it.label(false).isNotBlank())
            assertTrue(it.label(true).isNotBlank())
        }
        assertEquals(MuscleGroup.entries.size, MuscleGroup.entries.map { it.label(false) }.distinct().size)
        assertEquals(MuscleGroup.entries.size, MuscleGroup.entries.map { it.label(true) }.distinct().size)
        assertEquals("Cuádriceps", MuscleGroup.QUADRICEPS.label(true))
    }

    @Test
    fun profileRejectsUnsupportedOrOverlappingClaims() {
        assertThrows(IllegalArgumentException::class.java) {
            MovementMuscleProfile(MuscleMappingStatus.REVIEWED, reviewNote = "Missing evidence.")
        }
        assertThrows(IllegalArgumentException::class.java) {
            MovementMuscleProfile(
                MuscleMappingStatus.UNKNOWN,
                primary = setOf(MuscleGroup.CHEST),
                reviewNote = "Unknown must not imply groups.",
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            MovementMuscleProfile(
                MuscleMappingStatus.REVIEWED,
                setOf(MuscleGroup.CHEST),
                setOf(MuscleGroup.CHEST),
                setOf(MuscleReference.PUSH_UP),
                "Roles must not overlap.",
            )
        }
    }
}

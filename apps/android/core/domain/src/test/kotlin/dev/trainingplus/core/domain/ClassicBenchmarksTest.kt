package dev.trainingplus.core.domain

import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class ClassicBenchmarksTest {
    private val seed = LibraryRules.decode(File(requireNotNull(System.getProperty("library.seed"))).readText())

    @Test
    fun includesTheRequestedClassicGirlsAndHeroes() {
        val girls = ClassicBenchmarks.girls.map { it.name }
        val heroes = ClassicBenchmarks.heroes.map { it.name }
        assertTrue(girls.containsAll(listOf("Fran", "Grace", "Annie", "Isabel", "Cindy", "Helen", "Diane", "Karen")), girls.toString())
        assertTrue(heroes.containsAll(listOf("Murph", "DT", "JT", "Randy")), heroes.toString())
        assertTrue(ClassicBenchmarks.girls.all { it.category == "GIRL" })
        assertTrue(ClassicBenchmarks.heroes.all { it.category == "HERO" })

        val fran = ClassicBenchmarks.girls.single { it.name == "Fran" }.blocks.single()
        assertEquals(listOf(21, 15, 9), fran.repScheme)
        assertEquals(listOf("thruster", "pull_up"), fran.items.map { it.movement })
        assertEquals(43.0, fran.items.first().rxLoadKg?.male)

        val murph = ClassicBenchmarks.heroes.single { it.name == "Murph" }
        assertEquals(listOf(1600.0, 1600.0), murph.blocks.single().items.mapNotNull { it.distanceM })
        assertEquals(listOf(100, 200, 300), murph.blocks.single().items.mapNotNull { it.reps })
        assertTrue(murph.optionalVestKg != null)
    }

    @Test
    fun raceSimulationsFollowRaceOrderAndAreNotRankedAsHyroxWhenDeka() {
        val sims = ClassicBenchmarks.raceSimulations.associateBy { it.id }
        val hyrox = sims.getValue("race-hyrox-full").blocks.last()
        assertEquals(16, hyrox.items.size)
        assertEquals(8000.0, hyrox.items.filter { it.movement == "run" }.sumOf { it.distanceM ?: 0.0 })
        assertEquals("wall_ball", hyrox.items.last().movement)

        val fit = sims.getValue("race-deka-fit").blocks.last().items
        val mile = sims.getValue("race-deka-mile").blocks.last().items
        val strong = sims.getValue("race-deka-strong").blocks.last().items
        assertEquals(5000.0, fit.filter { it.movement == "run" }.sumOf { it.distanceM ?: 0.0 })
        assertEquals(1600.0, mile.filter { it.movement == "run" }.sumOf { it.distanceM ?: 0.0 })
        assertTrue(strong.none { it.movement == "run" })
        assertEquals(10, strong.size)

        ClassicBenchmarks.raceSimulations.forEach { sim ->
            assertTrue(ExpansionWorkouts.isWarmUp(sim.blocks.first()), sim.id)
            assertEquals(WorkoutFormat.FOR_TIME, sim.blocks.last().format)
            assertEquals(ScoreType.TIME_OR_REPS, sim.blocks.last().effectiveScoreType)
        }
        assertEquals(3, ClassicBenchmarks.raceSimulations.count { ClassicBenchmarks.DEKA_TAG in it.tags })
    }

    @Test
    fun everyWorkoutIsValidAgainstTheCatalogueAndHasUniqueIds() {
        val library = ExpansionLibrary.validated(seed.movements)
        val keys = library.movements.map { it.key }.toSet()
        val all = seed.workouts + library.workouts
        assertEquals(all.size, all.map { it.id }.distinct().size)
        ClassicBenchmarks.all.forEach { workout ->
            assertTrue(workout in library.workouts, workout.id)
            assertTrue(workout.description.orEmpty().contains("\u2063"), workout.id)
            workout.blocks.forEach { block ->
                assertTrue(block.effectiveScoreType in LibraryRules.allowedScores(block.format, block.timeCapSec != null), workout.id)
                block.items.forEach { assertTrue(it.movement in keys, "${workout.id}: ${it.movement}") }
            }
        }
    }
}

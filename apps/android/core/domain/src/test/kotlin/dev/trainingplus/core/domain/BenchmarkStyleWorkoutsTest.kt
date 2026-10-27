package dev.trainingplus.core.domain

import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class BenchmarkStyleWorkoutsTest {
    private val seed = LibraryRules.decode(File(requireNotNull(System.getProperty("library.seed"))).readText())

    @Test
    fun originalSetsHaveValidUniqueWorkoutsAndOnlyOriginalNames() {
        val all = ExpansionLibrary.validated(seed.movements).workouts
        val girls = all.filter { it.category == "GIRL" }
        val heroes = all.filter { it.category == "HERO" }
        assertTrue(girls.size >= 15)
        assertTrue(heroes.size >= 15)
        assertEquals(all.size, all.map { it.id }.distinct().size)
        assertEquals((seed.workouts + all).size, (seed.workouts + all).map { it.id }.distinct().size)

        val movementKeys = (seed.movements + ExpansionLibrary.movements).map { it.key }.toSet()
        all.forEach { workout ->
            workout.blocks.forEach { block ->
                assertTrue(block.effectiveScoreType in LibraryRules.allowedScores(block.format, block.timeCapSec != null), workout.id)
                block.items.forEach { assertTrue(it.movement in movementKeys, "${workout.id}: ${it.movement}") }
            }
            if (workout in BenchmarkStyleWorkouts.all) {
                assertFalse(workout.name.lowercase() in CLASSIC_BENCHMARK_NAMES, workout.name)
                assertTrue(workout.description.orEmpty().contains("\u2063"), workout.id)
            }
        }
    }

    @Test
    fun generatedTextIsTaggedAndLegacyTextPicksOnlyTheRequestedLanguage() {
        val generated = ExpansionWorkouts.all + BenchmarkStyleWorkouts.all
        generated.forEach { workout ->
            assertTrue(workout.description.orEmpty().contains("\u2063"), workout.id)
            assertFalse(LocalizedText.pick(workout.description.orEmpty(), false).contains("\u2063"))
            assertFalse(LocalizedText.pick(workout.description.orEmpty(), true).contains("\u2063"))
            workout.blocks.forEach { block ->
                block.note?.let { assertTrue(it.contains("\u2063"), workout.id) }
                block.items.forEach { item -> item.note?.let { assertTrue(it.contains("\u2063"), workout.id) } }
            }
        }

        val legacy =
            listOf(
                "Alternate 1 min hard / 2 min easy by feel. / Alterna 1 min fuerte / 2 min suave.",
                "RPE 6-7. / RPE 6-7.",
                "~30 min incl. warm-up / con calentamiento. Scale to your ability. / Adapta a tu nivel.",
                "Per hand / por mano",
            )
        assertEquals("Alternate 1 min hard / 2 min easy by feel.", LocalizedText.pick(legacy[0], false))
        assertEquals("Alterna 1 min fuerte / 2 min suave.", LocalizedText.pick(legacy[0], true))
        assertEquals("RPE 6-7.", LocalizedText.pick(legacy[1], false))
        assertEquals("RPE 6-7.", LocalizedText.pick(legacy[1], true))
        assertEquals("~30 min incl. warm-up. Scale to your ability.", LocalizedText.pick(legacy[2], false))
        assertEquals("con calentamiento. Adapta a tu nivel.", LocalizedText.pick(legacy[2], true))
        assertEquals("por mano", LocalizedText.pick(legacy[3], true))
        assertEquals("Open club / WOD feed", LocalizedText.pick("Open club / WOD feed", true))
    }

    @Test
    fun categoriesAndFormatsAreCorrect() {
        assertEquals(20, BenchmarkStyleWorkouts.girls.size)
        assertEquals(20, BenchmarkStyleWorkouts.heroes.size)
        assertTrue(BenchmarkStyleWorkouts.girls.all { it.category == "GIRL" })
        assertTrue(BenchmarkStyleWorkouts.heroes.all { it.category == "HERO" })
        assertTrue(BenchmarkStyleWorkouts.heroes.all { it.blocks.single().format == WorkoutFormat.FOR_TIME })
        assertTrue(BenchmarkStyleWorkouts.girls.any { it.blocks.single().format == WorkoutFormat.AMRAP })
        assertTrue(BenchmarkStyleWorkouts.girls.any { it.blocks.single().format == WorkoutFormat.EMOM })
        assertTrue(BenchmarkStyleWorkouts.heroes.any { it.optionalVestKg != null })
        assertTrue(BenchmarkStyleWorkouts.heroes.all { it.blocks.single().effectiveScoreType == ScoreType.TIME_OR_REPS })
    }

    private companion object {
        val CLASSIC_BENCHMARK_NAMES =
            setOf(
                "amanda", "angie", "annie", "barbara", "chelsea", "christine", "cindy", "diane", "elizabeth", "eva",
                "fran", "grace", "gwen", "helen", "hope", "isabel", "jackie", "karen", "kelly", "linda", "maggie",
                "mary", "nancy", "nicole", "murph", "josie", "josh", "michael", "murphy", "randy", "ryan", "tommy",
                "j.t.", "dt", "dg", "jerry", "luke", "morrison", "nate", "nick", "daniel", "badger", "hawaii",
            )
    }
}

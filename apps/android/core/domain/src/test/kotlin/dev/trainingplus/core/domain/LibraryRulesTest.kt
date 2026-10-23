package dev.trainingplus.core.domain

import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class LibraryRulesTest {
    private val source = File(requireNotNull(System.getProperty("library.seed"))).readText()

    @Test
    fun originalSeedCoversEveryFormatScoreAndLocalizedMovement() {
        val library = LibraryRules.decode(source)
        assertTrue(library.workouts.isNotEmpty())
        assertEquals(library.workouts.size, library.workouts.map { it.id }.distinct().size)
        assertEquals(66, library.movements.size)
        assertTrue(library.movements.all { it.nameEn.isNotBlank() && it.nameEs.isNotBlank() })
        assertTrue(library.workouts.none { it.category in setOf("GIRL", "HERO", "HYROX_SIM") || it.benchmarkKey != null })
        val blocks = library.workouts.flatMap { it.blocks }
        assertEquals(WorkoutFormat.entries.toSet(), blocks.map { it.format }.toSet())
        assertEquals(ScoreType.entries.toSet(), blocks.map { it.effectiveScoreType }.toSet())
        blocks.forEach { block ->
            assertTrue(block.effectiveScoreType in LibraryRules.allowedScores(block.format, block.timeCapSec != null))
            block.items.forEach { item ->
                val movement = library.movements.single { it.key == item.movement }
                val quantity =
                    when (movement.measure) {
                        dev.trainingplus.core.model.Measure.REPS -> item.reps?.toDouble()
                        dev.trainingplus.core.model.Measure.DISTANCE -> item.distanceM
                        dev.trainingplus.core.model.Measure.CALORIES -> item.calories?.toDouble()
                        dev.trainingplus.core.model.Measure.TIME -> item.durationSec?.toDouble()
                    }
                assertTrue(quantity != null && quantity > 0, item.movement)
            }
        }
        val meadow = library.workouts.single { it.id == "meadow-loop" }
        assertEquals(30, meadow.blocks.single().repsInRound(0))
    }

    @Test
    fun capsSelectRepsOrTimeWithoutChangingTheSeed() {
        val amber = LibraryRules.decode(source).workouts.single { it.id == "amber-circuit" }.blocks.single()
        assertEquals(ScoreType.TIME, amber.effectiveScoreType)
        assertEquals(ScoreType.TIME_OR_REPS, amber.copy(timeCapSec = 600).effectiveScoreType)
        assertEquals(setOf(ScoreType.TIME_OR_REPS), LibraryRules.allowedScores(WorkoutFormat.FOR_TIME, true))
    }

    @Test
    fun searchNormalizesSpanishAccentsAndCase() {
        assertEquals("cajon", LibraryRules.searchable("CAJÓN"))
    }

    @Test
    fun unknownVersionsAndReferencesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            LibraryRules.decode(source.replaceFirst("\"schemaVersion\": 1", "\"schemaVersion\": 99"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            LibraryRules.decode(source.replace("\"movement\": \"thruster\"", "\"movement\": \"missing\""))
        }
    }
}

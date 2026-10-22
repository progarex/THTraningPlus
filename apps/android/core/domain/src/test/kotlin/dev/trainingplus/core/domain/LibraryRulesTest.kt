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
    fun suppliedSeedHasExactly135WorkoutsAnd66LocalizedMovements() {
        val library = LibraryRules.decode(source)
        assertEquals(135, library.workouts.size)
        assertEquals(66, library.movements.size)
        assertTrue(library.movements.all { it.nameEn.isNotBlank() && it.nameEs.isNotBlank() })
        assertEquals(30, library.workouts.count { it.category == "GIRL" })
        assertEquals(43, library.workouts.count { it.category == "HERO" })
        assertEquals(13, library.workouts.count { it.category == "HYROX_SIM" })
        val cindy = library.workouts.single { it.id == "cindy" }
        assertEquals(30, cindy.blocks.single().repsInRound(0))
        val intervals = library.workouts.single { it.id == "run_30_30" }.blocks.single()
        assertEquals(ScoreType.DISTANCE, intervals.scoreType)
    }

    @Test
    fun capsSelectRepsOrTimeWithoutChangingTheSeed() {
        val fran = LibraryRules.decode(source).workouts.single { it.id == "fran" }.blocks.single()
        assertEquals(ScoreType.TIME, fran.effectiveScoreType)
        assertEquals(ScoreType.TIME_OR_REPS, fran.copy(timeCapSec = 600).effectiveScoreType)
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

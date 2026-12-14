package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.Measure
import kotlinx.serialization.encodeToString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class UserMovementsTest {
    private val seed = LibraryRules.decode(File(requireNotNull(System.getProperty("library.seed"))).readText())

    @Test fun createUsesTheTrimmedNameInEveryLanguageAndAnAsciiSlug() {
        val movement = UserMovements.create("  Pistola Búlgara  ", UserMovements.Kind.WEIGHT, emptySet())
        assertEquals("user-pistola_bulgara", movement.key)
        assertEquals(listOf("Pistola Búlgara"), listOf(movement.nameEn, movement.nameEs, movement.nameCa, movement.nameIt).distinct())
        AppLanguage.entries.forEach { assertEquals("Pistola Búlgara", movement.name(it)) }
        assertEquals("WEIGHTLIFTING", movement.category)
        assertEquals(Measure.REPS, movement.measure)
        assertTrue(movement.supportsLoad)
        assertNull(movement.detail)
        assertTrue(UserMovements.isUserMovement(movement.key))
        assertFalse(UserMovements.isUserMovement("back_squat"))
        assertEquals(movement, LibraryJson.decodeFromString<CatalogMovement>(LibraryJson.encodeToString(movement)))
        assertEquals(
            "user-db_snatch_alt_22kg",
            UserMovements.create("DB Snatch (alt.) -- 22kg!", UserMovements.Kind.WEIGHT, emptySet()).key,
        )
        assertEquals("user-movement", UserMovements.create("跑步", UserMovements.Kind.DISTANCE, emptySet()).key)
    }

    @Test fun kindsMapToCategoryAndMeasure() {
        val expected =
            mapOf(
                UserMovements.Kind.WEIGHT to ("WEIGHTLIFTING" to Measure.REPS),
                UserMovements.Kind.BODYWEIGHT to ("GYMNASTICS" to Measure.REPS),
                UserMovements.Kind.CALORIES to ("MONOSTRUCTURAL" to Measure.CALORIES),
                UserMovements.Kind.DISTANCE to ("MONOSTRUCTURAL" to Measure.DISTANCE),
                UserMovements.Kind.TIME to ("MONOSTRUCTURAL" to Measure.TIME),
            )
        UserMovements.Kind.entries.forEach { kind ->
            val movement = UserMovements.create("Move", kind, emptySet())
            assertEquals(expected.getValue(kind), movement.category to movement.measure)
        }
        assertFalse(UserMovements.create("Ring row", UserMovements.Kind.BODYWEIGHT, emptySet()).supportsLoad)
    }

    @Test fun keysAvoidCollisionsWithANumericSuffix() {
        assertEquals("user-sled_drag_2", UserMovements.create("Sled drag", UserMovements.Kind.DISTANCE, setOf("user-sled_drag")).key)
        assertEquals(
            "user-sled_drag_3",
            UserMovements.create("Sled Drag", UserMovements.Kind.DISTANCE, setOf("user-sled_drag", "user-sled_drag_2")).key,
        )
        // Library keys never collide because user keys are prefixed.
        val keys = seed.movements.map { it.key }.toSet()
        assertEquals("user-back_squat", UserMovements.create("Back squat", UserMovements.Kind.WEIGHT, keys).key)
    }

    @Test fun namesMustBeOneToSixtyCharacters() {
        assertThrows(IllegalArgumentException::class.java) { UserMovements.create("   ", UserMovements.Kind.WEIGHT, emptySet()) }
        assertThrows(IllegalArgumentException::class.java) { UserMovements.create("x".repeat(61), UserMovements.Kind.WEIGHT, emptySet()) }
        assertEquals(60, UserMovements.create(" ${"x".repeat(60)} ", UserMovements.Kind.WEIGHT, emptySet()).nameEn.length)
        assertEquals("X", UserMovements.create("X", UserMovements.Kind.TIME, emptySet()).nameEs)
    }

    @Test fun findExistingMatchesAnyLanguageIgnoringCaseAccentsAndSpaces() {
        val squat = seed.movements.single { it.key == "back_squat" }
        assertEquals(squat, UserMovements.findExisting("  BACK SQUAT ", seed.movements))
        assertEquals(squat, UserMovements.findExisting("sentadilla trasera", seed.movements))
        val custom = UserMovements.create("Pistola Búlgara", UserMovements.Kind.WEIGHT, emptySet())
        val catalan = custom.copy(key = "user-ca", nameEn = "Bulgarian pistol", nameEs = "Pistola", nameCa = "Pistola Búlgara Catalana")
        assertEquals(custom, UserMovements.findExisting("pistola bulgara", seed.movements + custom))
        assertEquals(catalan, UserMovements.findExisting("PISTOLA BULGARA CATALANA", listOf(catalan)))
        assertNull(UserMovements.findExisting("pistola", seed.movements))
        assertNull(UserMovements.findExisting("   ", seed.movements + custom))
        assertNull(UserMovements.findExisting("Back squats", seed.movements))
    }
}

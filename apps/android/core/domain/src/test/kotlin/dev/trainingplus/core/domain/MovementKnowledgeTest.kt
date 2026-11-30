package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.MovementReviewStatus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class MovementKnowledgeTest {
    private val seed = LibraryRules.decode(File(requireNotNull(System.getProperty("library.seed"))).readText())
    private val coreExpansion =
        ExpansionLibrary.movements.filterNot { movement ->
            movement.key == "march_in_place" || movement.key in GymMovements.all.map { it.key }.toSet()
        }

    @Test
    fun auditsThe367OriginalMovementIdsAndTheCompleteCatalogue() {
        assertEquals(66, seed.movements.size)
        assertEquals(301, coreExpansion.size)
        val original = seed.movements + coreExpansion
        assertEquals(367, original.size)
        assertEquals(367, original.map { it.key }.distinct().size)

        val originalAudit = MovementKnowledge.validate(original)
        assertTrue(originalAudit.complete)
        val completeAudit = MovementKnowledge.validate(ExpansionLibrary.validated(seed.movements).movements)
        assertTrue(completeAudit.complete)
        assertEquals(completeAudit.movementCount, completeAudit.completeCount)
        assertTrue(completeAudit.movementCount > 500)
        assertTrue(MovementKnowledge.validate(ExpansionLibrary.validated(seed.movements).movements + TrackingRules.movements).complete)
    }

    @Test
    fun everyMovementHasOriginalLocalizedStructuredDetails() {
        val movements = ExpansionLibrary.validated(seed.movements).movements
        movements.forEach { movement ->
            val detail = MovementKnowledge.forMovement(movement)
            assertEquals(1, detail.schemaVersion, movement.key)
            assertEquals(MovementKnowledge.CONTENT_VERSION, detail.contentVersion, movement.key)
            assertEquals(MovementReviewStatus.REVIEWED, detail.reviewStatus, movement.key)
            assertTrue(detail.provenance.original, movement.key)
            assertFalse(detail.provenance.copiedText, movement.key)
            assertFalse(detail.provenance.copiedMedia, movement.key)
            assertTrue(detail.muscles.primary.isNotEmpty(), movement.key)
            assertTrue(detail.equipment.isNotEmpty(), movement.key)
            assertTrue(detail.problems().isEmpty(), "${movement.key}: ${detail.problems()}")
            AppLanguage.entries.forEach { language ->
                val localized = detail.localized.forLanguage(language)
                assertTrue(localized.description.isNotBlank(), "${movement.key}: ${language.tag}")
                assertTrue(localized.steps.size >= 3, "${movement.key}: ${language.tag}")
                assertTrue(localized.cues.size >= 2, "${movement.key}: ${language.tag}")
                assertTrue(localized.mistakes.size >= 2, "${movement.key}: ${language.tag}")
                assertTrue(localized.aliases.any { it.equals(movement.name(language), true) }, "${movement.key}: ${language.tag}")
            }
        }
    }

    @Test
    fun movementDetailRemainsBackwardCompatibleWithVersionOnePayloads() {
        val legacy =
            CatalogMovement(
                "air_squat",
                "Air squat",
                "Sentadilla sin peso",
                Measure.REPS,
                "GYMNASTICS",
            )
        val payload =
            """{"key":"air_squat","nameEn":"Air squat","nameEs":"Sentadilla sin peso",
                |"measure":"REPS","category":"GYMNASTICS","nameCa":null,"nameIt":null}
            """.trimMargin()
                .replace("\n", "")
        val encoded = LibraryJson.encodeToString(legacy)
        assertFalse("detail" in dev.trainingplus.core.model.LibraryJson.parseToJsonElement(encoded).jsonObject)
        assertEquals(payload, encoded)
        assertEquals(legacy, LibraryJson.decodeFromString<CatalogMovement>(payload))
        assertEquals(MovementKnowledge.forMovement(legacy), MovementKnowledge.withLocalDetail(legacy).detail)
        val enriched = MovementKnowledge.withLocalDetail(legacy)
        assertEquals(enriched, LibraryJson.decodeFromString<CatalogMovement>(LibraryJson.encodeToString(enriched)))
    }
}

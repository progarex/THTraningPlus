package dev.trainingplus.feature.workouts

import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.MetabolicSex
import dev.trainingplus.core.model.TrainingResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LocalDataExporterTest {
    @Test fun exportsMetabolicProfileAndTrackSummaryWithoutCredentialsOrCoordinates() {
        val profile = LocalProfile("Athlete", bodyweightKg = 72.0, metabolicSex = MetabolicSex.FEMALE, ageYears = 30, heightCm = 170.0)
        val track = LiveTrackRow("track", "{}", 1_000L, elapsedMs = 60_000L, distanceM = 100.0, status = "FINISHED")
        val workout = LibraryWorkout("workout", "Workout", "CUSTOM", blocks = emptyList(), tags = emptyList())
        val result = TrainingResult("result", workout, profile, emptyList(), "2026-10-23", 1_000L, notes = "Personal result")
        val output = LocalDataExporter().assemble(profile, listOf(result), listOf(track))
        val json = Json.parseToJsonElement(output).jsonObject
        assertEquals("72.0", json.getValue("profile").jsonObject.getValue("bodyweightKg").jsonPrimitive.content)
        assertEquals("FEMALE", json.getValue("profile").jsonObject.getValue("metabolicSex").jsonPrimitive.content)
        assertEquals("100.0", json.getValue("liveTracks").jsonArray.single().jsonObject.getValue("distanceM").jsonPrimitive.content)
        assertEquals("Personal result", json.getValue("results").jsonArray.single().jsonObject.getValue("notes").jsonPrimitive.content)
        assertFalse(output.contains("accessToken"))
        assertFalse(output.contains("latitude"))
    }
}

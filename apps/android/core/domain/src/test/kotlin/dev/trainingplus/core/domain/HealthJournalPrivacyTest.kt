package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.HealthConnectSource
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.TrainingResult
import kotlinx.serialization.encodeToString
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HealthJournalPrivacyTest {
    private val source = HealthConnectSource("private-record", "com.garmin.android.apps.connectmobile", "Garmin", 56)
    private val workout =
        FreeformWorkouts.build("custom-health-test", "Private activity", "Source: Garmin", FreeformType.FOR_TIME, null)
            .copy(tags = listOf(HealthConnectSource.WORKOUT_TAG, FreeformWorkouts.TAG))
    private val imported =
        TrainingResult(
            "health-result",
            workout,
            LocalProfile("Test"),
            listOf(BlockResult(PerformedScore.Time(1800), Division.RX)),
            "2026-10-25",
            1,
            healthConnect = source,
        )

    @Test
    fun importedResultsAndRepeatedHealthTemplatesAreExcludedFromCsv() {
        val repeated = imported.copy(id = "repeated", healthConnect = null)
        val manual = imported.copy(id = "manual", healthConnect = null, workout = workout.copy(name = "Manual", tags = emptyList()))
        val csv = ResultsCsv.encode(listOf(imported, repeated, manual))
        assertFalse(csv.contains("Private activity"))
        assertFalse(csv.contains("Garmin"))
        assertTrue(csv.contains("Manual"))
    }

    @Test
    fun healthTemplatesAreExcludedFromAiPromptsAndExplicitExports() {
        val prompt = AiInstructions.fill(AiInstructions.WORKOUTS, listOf(workout), emptyList(), true)
        assertFalse(prompt.contains(workout.name))
        assertFalse(prompt.contains(workout.id))
        assertThrows(IllegalArgumentException::class.java) { ExchangeConverter(emptyList()).export(workout) }
    }

    @Test
    fun noCalorieEstimateIsInventedForProviderActivities() {
        assertNull(EnergyEstimates.forResult(imported).activeKcal)
        assertNull(EnergyEstimates.forResult(imported).grossKcal)
    }

    @Test
    fun legacyResultsDoNotAcquireANewSerializedProvenanceField() {
        val manual = imported.copy(healthConnect = null, workout = workout.copy(tags = emptyList()))
        assertFalse(LibraryJson.encodeToString(manual).contains("\"healthConnect\""))
        assertTrue(LibraryJson.encodeToString(imported).contains("\"healthConnect\""))
        assertFalse(LibraryJson.encodeToString(imported).contains("\"isHealthConnect\""))
    }
}

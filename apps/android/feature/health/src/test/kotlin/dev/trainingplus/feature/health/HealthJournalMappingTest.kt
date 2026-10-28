package dev.trainingplus.feature.health

import androidx.health.connect.client.records.ExerciseSessionRecord
import dev.trainingplus.core.database.HealthActivityRow
import dev.trainingplus.core.database.HealthWorkoutKind
import org.junit.Assert.assertEquals
import org.junit.Test

class HealthJournalMappingTest {
    @Test
    fun runningTreadmillAndWalkingUseTheirCanonicalActivityKinds() {
        assertEquals(HealthWorkoutKind.RUNNING, HealthJournalMapping.kind(row(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING)))
        assertEquals(HealthWorkoutKind.RUNNING, HealthJournalMapping.kind(row(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL)))
        assertEquals(HealthWorkoutKind.WALKING, HealthJournalMapping.kind(row(ExerciseSessionRecord.EXERCISE_TYPE_WALKING)))
        assertEquals(HealthWorkoutKind.OTHER, HealthJournalMapping.kind(row(ExerciseSessionRecord.EXERCISE_TYPE_YOGA)))
    }

    @Test
    fun explicitTrailRunTitlesAreRecognizedWhenTheProviderUsesOtherWorkout() {
        for (title in listOf("Morning trail run", "Trail running", "Carrera de montaña", "Cursa de muntanya", "Corsa in montagna")) {
            assertEquals(
                HealthWorkoutKind.RUNNING,
                HealthJournalMapping.kind(row(ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT, title)),
            )
        }
        assertEquals(HealthWorkoutKind.OTHER, HealthJournalMapping.kind(row(ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT, "Yoga")))
    }

    @Test
    fun explicitLinksToDifferentManualResultsAreNeverCollapsed() {
        val first = row(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING).copy(manualResultId = "manual-one")
        val second = first.copy(id = "other", origin = "other.source", manualResultId = "manual-two")
        assertEquals(2, HealthImportPolicy.preferredActivities(listOf(first, second)).size)
    }

    private fun row(
        type: Int,
        title: String? = null,
    ) = HealthActivityRow("test", "com.garmin.android.apps.connectmobile", null, title, type, 1000, 2000, null, null, null, null, null)
}

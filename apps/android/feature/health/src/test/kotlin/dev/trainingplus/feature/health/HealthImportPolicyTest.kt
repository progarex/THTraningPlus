package dev.trainingplus.feature.health

import dev.trainingplus.core.database.HealthActivityRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthImportPolicyTest {
    private fun activity(
        id: String,
        origin: String,
        start: Long = 1000,
        end: Long = 2000,
    ) = HealthActivityRow(id, origin, null, null, 0, start, end, null, null, null, null, null)

    @Test
    fun exactIdsAndMirroredSourcesAreNotAddedTogether() {
        val a = activity("a", "provider.a")
        val b = activity("b", "provider.b").copy(steps = 500)
        assertEquals(listOf(a), HealthImportPolicy.preferredActivities(listOf(b, a, a)))
        assertNull(HealthImportPolicy.preferredActivities(listOf(b, a)).single().steps)
    }

    @Test
    fun explicitManualLinkWinsSourcePreferenceWithoutMutatingValues() {
        val a = activity("a", "provider.a")
        val b = activity("b", "provider.b").copy(manualResultId = "manual", averageHeartRate = 100)
        assertEquals(listOf(b), HealthImportPolicy.preferredActivities(listOf(a, b)))
        assertEquals(100L, b.averageHeartRate)
    }

    @Test
    fun separateActivitiesAndInvalidIntervalsAreNotDeduplicated() {
        val a = activity("a", "provider")
        val b = activity("b", "provider", 2000, 3000)
        assertEquals(2, HealthImportPolicy.preferredActivities(listOf(a, b)).size)
        assertFalse(HealthImportPolicy.overlaps(a, a.copy(endMillis = a.startMillis)))
    }

    @Test
    fun overlappingDifferentSportsAndNestedSessionsArePreserved() {
        val run = activity("run", "watch", 0, 3_600_000).copy(exerciseType = 1)
        val cycle = run.copy(id = "cycle", origin = "phone", exerciseType = 2)
        val warmup = run.copy(id = "warmup", origin = "third", endMillis = 600_000)
        assertEquals(3, HealthImportPolicy.preferredActivities(listOf(run, cycle, warmup)).size)
    }

    @Test
    fun sameWriterAndDistinctDistancesAreNotMirrors() {
        val run = activity("run", "watch").copy(distanceMeters = 5000.0)
        assertFalse(HealthImportPolicy.overlaps(run, run.copy(id = "other")))
        assertFalse(HealthImportPolicy.overlaps(run, run.copy(id = "phone", origin = "phone", distanceMeters = 5500.0)))
    }

    @Test
    fun mirrorToleranceRequiresBothEndpointsAndSimilarDurations() {
        val run = activity("run", "watch", 0, 3_600_000)
        assertTrue(HealthImportPolicy.overlaps(run, run.copy(id = "phone", origin = "phone", startMillis = 60_000)))
        assertFalse(HealthImportPolicy.overlaps(run, run.copy(id = "late", origin = "phone", startMillis = 180_000)))
        assertFalse(
            HealthImportPolicy.overlaps(
                activity("short", "watch", 0, 1000),
                activity("nested", "phone", 0, 500),
            ),
        )
    }
}

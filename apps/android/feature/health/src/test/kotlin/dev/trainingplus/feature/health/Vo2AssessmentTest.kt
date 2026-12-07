package dev.trainingplus.feature.health

import androidx.health.connect.client.records.ExerciseSessionRecord
import dev.trainingplus.core.database.HealthActivityRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Vo2AssessmentTest {
    private val now = 2_000_000L
    private val access = Vo2AssessmentAccess(true, true, true, true)
    private val source = Vo2AssessmentSource("test", "watch", 1_000_000, 1_720_000, 2400.0, true)

    @Test
    fun originalCooperFormulaUsesKilometersWithoutRounding() {
        assertEquals(42.3544, CooperVo2Assessment.predict(2400.0), 0.000001)
        assertEquals(55.765, CooperVo2Assessment.predict(3000.0), 0.000001)
    }

    @Test
    fun refusesMissingAndInvalidDistancesAndNonpositivePredictions() {
        listOf(null, 0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 100.0)
            .forEach { distance ->
                assertFalse(CooperVo2Assessment.eligible(source.copy(distanceMeters = distance), access, now))
            }
    }

    @Test
    fun requiresAllAccessFlagsAndExplicitCompletedProtocol() {
        listOf(
            access.copy(enabled = false),
            access.copy(exerciseGranted = false),
            access.copy(distanceGranted = false),
            access.copy(sourceDataReady = false),
        ).forEach { denied ->
            assertFalse(CooperVo2Assessment.eligible(source, denied, now))
        }
        assertIllegalArgument { CooperVo2Assessment.create(source, access, false, now) }
        assertEquals(2400.0, CooperVo2Assessment.create(source, access, true, now).distanceMeters, 0.0)
    }

    @Test
    fun onlyCompletedOutdoorRunningWithUsableSourceIdentityQualifies() {
        listOf(
            source.copy(id = ""),
            source.copy(origin = " "),
            source.copy(outdoorRunning = false),
            source.copy(startMillis = -1),
            source.copy(startMillis = source.endMillis),
            source.copy(startMillis = source.endMillis + 1),
            source.copy(startMillis = now, endMillis = now + 720_000),
        ).forEach { invalid -> assertFalse(CooperVo2Assessment.eligible(invalid, access, now)) }
    }

    @Test
    fun recordingLatencyIsBoundedAndNeverConvertsWholeRunPace() {
        listOf(715_000L, 720_000L, 725_000L).forEach { duration ->
            assertTrue(CooperVo2Assessment.eligible(source.copy(endMillis = source.startMillis + duration), access, now))
        }
        listOf(714_999L, 725_001L, 600_000L, 3_600_000L).forEach { duration ->
            assertFalse(
                CooperVo2Assessment.eligible(source.copy(startMillis = 0, endMillis = duration), access, 10_000_000),
            )
        }
        assertIllegalArgument {
            CooperVo2Assessment.create(
                source.copy(startMillis = 0, endMillis = 3_600_000, distanceMeters = 10_000.0),
                access,
                true,
                10_000_000,
            )
        }
    }

    @Test
    fun historicalPredictionIsHiddenForDeletedOrChangedSourcesAndRevokedAccess() {
        val saved = CooperVo2Assessment.create(source, access, true, now)
        assertEquals(listOf(saved), CooperVo2Assessment.eligibleHistory(listOf(saved), listOf(source), access, now))
        assertTrue(CooperVo2Assessment.eligibleHistory(listOf(saved), emptyList(), access, now).isEmpty())
        listOf(
            source.copy(origin = "another"),
            source.copy(startMillis = source.startMillis + 1),
            source.copy(endMillis = source.endMillis + 1),
            source.copy(distanceMeters = 2401.0),
            source.copy(distanceMeters = null),
            source.copy(outdoorRunning = false),
        ).forEach { changed ->
            assertTrue(CooperVo2Assessment.eligibleHistory(listOf(saved), listOf(changed), access, now).isEmpty())
        }
        assertTrue(
            CooperVo2Assessment.eligibleHistory(
                listOf(saved),
                listOf(source),
                access.copy(distanceGranted = false),
                now,
            ).isEmpty(),
        )
    }

    @Test
    fun improvementUsesTestDatesNotSaveOrderAndSupportsOldAccessibleTests() {
        val olderSource = source.copy(id = "older", startMillis = 100_000, endMillis = 820_000, distanceMeters = 2300.0)
        val older = CooperVo2Assessment.create(olderSource, access, true, now + 1)
        val newer = CooperVo2Assessment.create(source, access, true, now)
        val muchLater = now + 100L * 24 * 60 * 60 * 1000
        val history = CooperVo2Assessment.eligibleHistory(listOf(older, newer), listOf(source, olderSource), access, muchLater)
        assertEquals(listOf(newer, older), history)
        val change = requireNotNull(CooperVo2Assessment.change(history))
        assertEquals(2.2351, change.delta, 0.000001)
        assertEquals(older.startMillis, change.previous.startMillis)
        assertNull(CooperVo2Assessment.change(listOf(newer)))
    }

    @Test
    fun healthStateAdapterRequiresEnabledFreshExerciseAndDistanceAndTrueOutdoorRunType() {
        val row =
            HealthActivityRow(
                source.id, source.origin, null, null, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
                source.startMillis, source.endMillis, source.distanceMeters, null, null, null, null,
            )
        val state =
            HealthConnectState(
                available = true,
                connected = true,
                lastRefreshEpochMillis = now,
                grantedPermissions = setOf(Vo2AssessmentEligibility.READ_EXERCISE, Vo2AssessmentEligibility.READ_DISTANCE),
                activities = listOf(row),
            )
        assertEquals(listOf(row), Vo2AssessmentEligibility.sources(state, now))
        listOf(
            state.copy(available = false),
            state.copy(connected = false),
            state.copy(refreshing = true),
            state.copy(error = "refresh"),
            state.copy(lastRefreshEpochMillis = null),
            state.copy(grantedPermissions = setOf(Vo2AssessmentEligibility.READ_EXERCISE)),
            state.copy(grantedPermissions = setOf(Vo2AssessmentEligibility.READ_DISTANCE)),
            state.copy(activities = listOf(row.copy(exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL))),
            state.copy(activities = listOf(row.copy(exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_BIKING))),
        ).forEach { denied -> assertTrue(Vo2AssessmentEligibility.sources(denied, now).isEmpty()) }
    }

    private fun assertIllegalArgument(action: () -> Unit) {
        try {
            action()
            throw AssertionError("Expected IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
            // Expected protocol or source rejection.
        }
    }
}

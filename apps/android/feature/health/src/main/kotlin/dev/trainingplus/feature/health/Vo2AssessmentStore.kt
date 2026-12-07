package dev.trainingplus.feature.health

import android.content.Context
import androidx.health.connect.client.records.ExerciseSessionRecord
import dev.trainingplus.core.database.HealthActivityRow

/** No exporter, Health Connect writer or AI access. Call blocking operations on Dispatchers.IO. */
class Vo2AssessmentStore(context: Context) {
    private val repository = Vo2AssessmentRepository(context.applicationContext.noBackupFilesDir)

    /** Returns only currently permitted, accessible, unchanged sources; never expose raw saved rows. */
    fun listEligible(
        healthState: HealthConnectState,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<Vo2AssessmentResult> {
        val access = Vo2AssessmentEligibility.access(healthState)
        if (!access.allowed) return emptyList()
        return CooperVo2Assessment.eligibleHistory(
            repository.read(),
            healthState.activities.map { it.vo2Source() },
            access,
            nowMillis,
        )
    }

    fun latestEligible(
        healthState: HealthConnectState,
        nowMillis: Long = System.currentTimeMillis(),
    ): Vo2AssessmentResult? = listEligible(healthState, nowMillis).firstOrNull()

    fun save(
        healthState: HealthConnectState,
        sourceId: String,
        protocolConfirmed: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
    ): Vo2AssessmentResult {
        val source = requireNotNull(healthState.activities.singleOrNull { it.id == sourceId }) { "Source is unavailable" }
        return repository.save(
            CooperVo2Assessment.create(
                source.vo2Source(),
                Vo2AssessmentEligibility.access(healthState),
                protocolConfirmed,
                nowMillis,
            ),
        )
    }

    fun delete(sourceId: String): Boolean = repository.delete(sourceId)

    /** Use for remove-local-health-data and app reset; failures are explicit, not ignored. */
    fun clear() = repository.clear()
}

object Vo2AssessmentEligibility {
    const val READ_EXERCISE = "android.permission.health.READ_EXERCISE"
    const val READ_DISTANCE = "android.permission.health.READ_DISTANCE"

    fun access(state: HealthConnectState): Vo2AssessmentAccess =
        Vo2AssessmentAccess(
            enabled = state.available && state.connected,
            exerciseGranted = READ_EXERCISE in state.grantedPermissions,
            distanceGranted = READ_DISTANCE in state.grantedPermissions,
            sourceDataReady = !state.refreshing && state.error == null && state.lastRefreshEpochMillis != null,
        )

    fun sources(
        state: HealthConnectState,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<HealthActivityRow> {
        val access = access(state)
        return state.activities.filter { CooperVo2Assessment.eligible(it.vo2Source(), access, nowMillis) }
            .distinctBy { it.id }.sortedByDescending { it.startMillis }
    }
}

private fun HealthActivityRow.vo2Source(): Vo2AssessmentSource =
    Vo2AssessmentSource(
        id,
        origin,
        startMillis,
        endMillis,
        distanceMeters,
        outdoorRunning = exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
    )

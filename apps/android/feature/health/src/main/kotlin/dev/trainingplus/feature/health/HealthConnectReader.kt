package dev.trainingplus.feature.health

import android.content.Context
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.changes.DeletionChange
import androidx.health.connect.client.changes.UpsertionChange
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ChangesTokenRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import dev.trainingplus.core.database.HealthActivityRow
import dev.trainingplus.core.database.HealthSyncRow
import dev.trainingplus.core.database.HealthWorkoutKind
import dev.trainingplus.core.domain.PersonalBests
import dev.trainingplus.core.domain.RunningEfforts
import dev.trainingplus.core.domain.TimedRunDistance
import dev.trainingplus.core.model.HealthRunningEffort
import dev.trainingplus.core.model.LibraryJson
import kotlinx.serialization.encodeToString
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.reflect.KClass

internal class HealthConnectReader(context: Context) {
    private val context = context.applicationContext

    fun available(): Boolean =
        Build.VERSION.SDK_INT >= 28 &&
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    fun client(): HealthConnectClient {
        check(available()) { "Health Connect is unavailable" }
        return HealthConnectClient.getOrCreate(context)
    }

    suspend fun read(
        client: HealthConnectClient,
        permissions: Set<String>,
        previous: HealthSyncRow,
        cached: List<HealthActivityRow>,
    ): HealthReadBatch {
        val permissionKey = permissions.sorted().joinToString(",")
        val types = recordTypes.filter { permission(it) in permissions }.toSet()
        val now = Instant.now()
        val readFrom = previous.readFromMillis?.let(Instant::ofEpochMilli) ?: now.minus(30, ChronoUnit.DAYS)
        var replace = previous.token == null || previous.permissions != permissionKey
        var token = previous.token
        val sessions = linkedMapOf<String, ExerciseSessionRecord>()
        val deleted = mutableSetOf<String>()
        if (!replace && token != null) {
            do {
                val changes = client.getChanges(token!!)
                if (changes.changesTokenExpired) {
                    replace = true
                    break
                }
                changes.changes.forEach { change ->
                    when (change) {
                        is DeletionChange -> {
                            deleted += change.recordId
                            sessions.remove(change.recordId)
                        }
                        is UpsertionChange -> {
                            val record = change.record
                            if (record is ExerciseSessionRecord) {
                                sessions[record.metadata.id] = record
                                deleted -= record.metadata.id
                            }
                        }
                    }
                }
                token = changes.nextChangesToken
            } while (changes.hasMore)
            // Metric changes can affect aggregates and running efforts in any cached session.
            if (!replace) {
                cached.filterNot { it.id in deleted || it.id in sessions }.forEach { row ->
                    sessions[row.id] = client.readRecord(ExerciseSessionRecord::class, row.id).record
                }
            }
        }
        if (replace) {
            sessions.clear()
            deleted.clear()
            // Establish token BEFORE the paginated snapshot so concurrent writes are replayed next time.
            token = client.getChangesToken(ChangesTokenRequest(recordTypes = types))
            var page: String? = null
            do {
                val response =
                    client.readRecords(
                        ReadRecordsRequest(
                            recordType = ExerciseSessionRecord::class,
                            timeRangeFilter = TimeRangeFilter.between(readFrom, now),
                            pageToken = page,
                        ),
                    )
                response.records.forEach { sessions[it.metadata.id] = it }
                page = response.pageToken
            } while (page != null)
        }
        val completed = sessions.values.filter { it.endTime <= now && it.endTime > it.startTime }
        deleted += sessions.values.filter { it.endTime > now || it.endTime <= it.startTime }.map { it.metadata.id }
        val rows =
            completed.map { session ->
                aggregate(client, session, permissions)
            }
        return HealthReadBatch(
            rows,
            deleted,
            replace,
            HealthSyncRow(
                enabled = true,
                token = token,
                permissions = permissionKey,
                lastRefreshMillis = now.toEpochMilli(),
                readFromMillis = readFrom.toEpochMilli(),
            ),
        )
    }

    private suspend fun aggregate(
        client: HealthConnectClient,
        session: ExerciseSessionRecord,
        granted: Set<String>,
    ): HealthActivityRow {
        val distanceGranted = permission(DistanceRecord::class) in granted
        val metrics =
            buildSet {
                if (permission(HeartRateRecord::class) in granted) {
                    add(HeartRateRecord.BPM_AVG)
                    add(HeartRateRecord.BPM_MAX)
                }
                if (permission(ActiveCaloriesBurnedRecord::class) in granted) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
                if (permission(StepsRecord::class) in granted) add(StepsRecord.COUNT_TOTAL)
                if (distanceGranted) add(DistanceRecord.DISTANCE_TOTAL)
            }
        val result =
            if (metrics.isEmpty()) {
                null
            } else {
                client.aggregate(
                    AggregateRequest(
                        metrics = metrics,
                        timeRangeFilter = TimeRangeFilter.between(session.startTime, session.endTime),
                        dataOriginFilter = setOf(DataOrigin(session.metadata.dataOrigin.packageName)),
                    ),
                )
            }
        val row =
            HealthActivityRow(
                id = session.metadata.id,
                origin = session.metadata.dataOrigin.packageName,
                device = session.metadata.device?.let { listOfNotNull(it.manufacturer, it.model).joinToString(" ").ifBlank { null } },
                title = session.title,
                exerciseType = session.exerciseType,
                startMillis = session.startTime.toEpochMilli(),
                endMillis = session.endTime.toEpochMilli(),
                distanceMeters =
                    result?.get(DistanceRecord.DISTANCE_TOTAL)?.inMeters
                        ?: if (distanceGranted) completeLapDistance(session) else null,
                averageHeartRate = result?.get(HeartRateRecord.BPM_AVG),
                maximumHeartRate = result?.get(HeartRateRecord.BPM_MAX),
                activeKilocalories = result?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories,
                steps = result?.get(StepsRecord.COUNT_TOTAL),
            )
        val distance = row.distanceMeters
        if (HealthJournalMapping.kind(row) != HealthWorkoutKind.RUNNING || distance == null || distance <= 0 ||
            !distanceGranted
        ) {
            return row
        }
        val intervals = mutableListOf<DistanceRecord>()
        var page: String? = null
        do {
            val response =
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = DistanceRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(session.startTime, session.endTime),
                        dataOriginFilter = setOf(DataOrigin(row.origin)),
                        pageToken = page,
                    ),
                )
            intervals += response.records
            page = response.pageToken
        } while (page != null)
        val efforts = sourceRunningEfforts(session, intervals, distance)
        return row.copy(runningEffortsPayload = efforts.takeIf { it.isNotEmpty() }?.let { LibraryJson.encodeToString(it) })
    }

    companion object {
        val recordTypes: Set<KClass<out Record>> =
            setOf(
                ExerciseSessionRecord::class,
                HeartRateRecord::class,
                ActiveCaloriesBurnedRecord::class,
                StepsRecord::class,
                DistanceRecord::class,
            )

        fun permission(type: KClass<out Record>): String = HealthPermission.getReadPermission(type)

        val permissions: Set<String> = recordTypes.map(::permission).toSet()
    }
}

internal fun completeLapDistance(session: ExerciseSessionRecord): Double? {
    val laps = session.laps.sortedBy { it.startTime }
    if (laps.isEmpty() || laps.any { it.length == null } ||
        laps.first().startTime != session.startTime || laps.last().endTime != session.endTime ||
        laps.zipWithNext().any { (a, b) -> a.endTime != b.startTime }
    ) {
        return null
    }
    return laps.sumOf { requireNotNull(it.length).inMeters }.takeIf { it > 0 }
}

internal fun sourceRunningEfforts(
    session: ExerciseSessionRecord,
    records: List<DistanceRecord>,
    distance: Double,
): List<HealthRunningEffort> {
    val laps =
        session.laps.mapNotNull { lap ->
            lap.length?.inMeters?.let { TimedRunDistance(lap.startTime.toEpochMilli(), lap.endTime.toEpochMilli(), it) }
        }
    val intervals =
        records.filter {
            it.metadata.dataOrigin == session.metadata.dataOrigin && it.startTime >= session.startTime && it.endTime <= session.endTime
        }.map { TimedRunDistance(it.startTime.toEpochMilli(), it.endTime.toEpochMilli(), it.distance.inMeters) }
    val candidates = RunningEfforts.fromIntervals(laps, distance) + RunningEfforts.fromIntervals(intervals, distance)
    return PersonalBests.runTargets.mapNotNull { target ->
        candidates.filter { it.targetId == target.id }
            .minWithOrNull(compareBy<HealthRunningEffort> { it.seconds }.thenBy { it.estimated })
    }
}

internal data class HealthReadBatch(
    val rows: List<HealthActivityRow>,
    val deleted: Set<String>,
    val replace: Boolean,
    val state: HealthSyncRow,
)

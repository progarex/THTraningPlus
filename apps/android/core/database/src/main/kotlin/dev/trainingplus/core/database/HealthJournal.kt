package dev.trainingplus.core.database

import dev.trainingplus.core.domain.FreeformType
import dev.trainingplus.core.domain.FreeformWorkouts
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.HealthConnectSource
import dev.trainingplus.core.model.HealthRunningEffort
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import kotlinx.serialization.encodeToString
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

enum class HealthWorkoutKind { RUNNING, WALKING, OTHER }

data class HealthJournalActivity(
    val row: HealthActivityRow,
    val kind: HealthWorkoutKind,
    val name: String,
    val sourceName: String,
)

class HealthProfileRequiredException : IllegalStateException("Create a local profile before importing workouts.")

/** Reconciles only source-owned results. The caller commits this with the health page/checkpoint. */
object HealthJournal {
    fun reconcile(
        database: JournalDatabase,
        activities: List<HealthJournalActivity>,
    ) {
        database.runInTransaction {
            val training = database.training()
            val previous = training.results().map { LibraryJson.decodeFromString<TrainingResult>(it.payload) }
            val imported = previous.filter { it.healthConnect != null }
            val retained = mutableSetOf<String>()
            val profile = database.training().profile()?.let { LibraryJson.decodeFromString<LocalProfile>(it) }
            val workouts by lazy {
                (
                    database.library().workouts().map { LibraryJson.decodeFromString<LibraryWorkout>(it.payload) } +
                        database.tracking().customWorkouts().map { LibraryJson.decodeFromString<LibraryWorkout>(it.payload) } +
                        TrackingRules.activities
                ).toMutableList()
            }
            var changed = false
            activities.forEach { activity ->
                val row = activity.row
                if (row.manualResultId != null) return@forEach
                val old =
                    imported.firstOrNull {
                        it.id !in retained && (it.healthConnect?.recordId == row.id || row.isMirrorOf(sourceRow(it)))
                    }
                val seconds = ((row.endMillis - row.startMillis) / 1000).coerceAtLeast(1)
                require(seconds <= 359999) { "Health activity duration exceeds the supported score range." }
                require(
                    row.distanceMeters == null ||
                        (row.distanceMeters.isFinite() && row.distanceMeters in 0.0..1_000_000.0),
                ) { "Invalid health activity distance." }
                val distance = row.distanceMeters?.takeIf { it > 0 }
                val workout =
                    when {
                        distance != null && activity.kind == HealthWorkoutKind.RUNNING ->
                            TrackingRules.activities.first { it.id == "live-free-run" }
                        distance != null && activity.kind == HealthWorkoutKind.WALKING ->
                            TrackingRules.activities.first { it.id == "live-walk" }
                        else -> {
                            val matching = workouts.filter { key(it.name) == key(activity.name) && compatible(it, seconds, distance) }
                            matching.singleOrNull() ?: matching.singleOrNull { HealthConnectSource.WORKOUT_TAG in it.tags }
                                ?: namedWorkout(activity).let { generated ->
                                    val existing = database.tracking().customWorkout(generated.id)
                                    val unique =
                                        if (existing == null) generated else generated.copy(id = "custom-health-${UUID.randomUUID()}")
                                    database.tracking().insertWorkout(CustomWorkoutRow(unique.id, LibraryJson.encodeToString(unique)))
                                    workouts += unique
                                    unique
                                }
                        }
                    }
                val score =
                    when (workout.blocks.single().effectiveScoreType) {
                        ScoreType.DISTANCE_TIME -> PerformedScore.DistanceTime(requireNotNull(distance), seconds)
                        ScoreType.COMPLETION -> PerformedScore.Completion(true)
                        else -> PerformedScore.Time(seconds)
                    }
                val zone = old?.zoneId ?: ZoneId.systemDefault().id
                val result =
                    TrainingResult(
                        id = old?.id ?: "health-${UUID.nameUUIDFromBytes(row.id.toByteArray(Charsets.UTF_8))}",
                        workout =
                            workout.copy(
                                description = "Source: ${activity.sourceName}",
                                tags = (workout.tags + HealthConnectSource.WORKOUT_TAG).distinct(),
                            ),
                        profile = old?.profile ?: profile ?: throw HealthProfileRequiredException(),
                        blocks = listOf(BlockResult(score, Division.RX)),
                        date = Instant.ofEpochMilli(row.startMillis).atZone(ZoneId.of(zone)).toLocalDate().toString(),
                        savedAt = old?.savedAt ?: row.endMillis,
                        startedAt = row.startMillis,
                        endedAt = row.endMillis,
                        zoneId = zone,
                        performedDurationSec = seconds,
                        healthConnect =
                            HealthConnectSource(
                                row.id,
                                row.origin,
                                activity.sourceName,
                                row.exerciseType,
                                averageHeartRate = row.averageHeartRate,
                                maximumHeartRate = row.maximumHeartRate,
                                activeKilocalories = row.activeKilocalories,
                                steps = row.steps,
                                runningEfforts =
                                    if (activity.kind == HealthWorkoutKind.RUNNING && distance != null) {
                                        row.runningEffortsPayload?.let {
                                            LibraryJson.decodeFromString<List<HealthRunningEffort>>(it)
                                        }.orEmpty()
                                    } else {
                                        emptyList()
                                    },
                            ),
                    )
                ScoreRules.validate(result, checkFutureDate = false)
                if (old == null) {
                    training.insertResult(TrainingResultRow(result.id, result.savedAt, LibraryJson.encodeToString(result)))
                    changed = true
                } else if (old != result) {
                    training.updateResultPayload(result.id, LibraryJson.encodeToString(result))
                    changed = true
                }
                retained += result.id
            }
            imported.filter { it.id !in retained }.forEach {
                database.programs().unlinkResult(it.id)
                training.deleteResult(it.id)
                changed = true
            }
            if (changed) {
                SessionIndex.rebuild(database)
            }
        }
    }

    fun clear(database: JournalDatabase) {
        database.runInTransaction {
            reconcile(database, emptyList())
            pruneWorkouts(database)
        }
    }

    fun suppressResultImport(
        database: JournalDatabase,
        resultId: String,
    ) {
        database.training().results().firstOrNull { it.id == resultId }
            ?.let { LibraryJson.decodeFromString<TrainingResult>(it.payload).healthConnect }
            ?.let { database.health().remove(it.recordId) }
    }

    private fun sourceRow(result: TrainingResult): HealthActivityRow {
        val source = requireNotNull(result.healthConnect)
        return HealthActivityRow(
            source.recordId, source.origin, null, null, source.exerciseType,
            requireNotNull(result.startedAt), requireNotNull(result.endedAt),
            (result.blocks.single().score as? PerformedScore.DistanceTime)?.metres,
            null, null, null, null,
        )
    }

    private fun compatible(
        workout: LibraryWorkout,
        seconds: Long,
        distance: Double?,
    ): Boolean {
        val block = workout.blocks.singleOrNull() ?: return false
        if (block.rounds != null ||
            block.items.any {
                it.reps != null || it.rxLoadKg != null || it.relativeLoad != null || it.distanceM != null ||
                    it.durationSec != null || it.calories != null
            }
        ) {
            return false
        }
        return when (block.effectiveScoreType) {
            ScoreType.TIME -> block.timeCapSec == null || seconds <= requireNotNull(block.timeCapSec)
            ScoreType.DISTANCE_TIME -> distance != null
            ScoreType.COMPLETION -> true
            else -> false
        }
    }

    private fun namedWorkout(activity: HealthJournalActivity): LibraryWorkout =
        FreeformWorkouts.build(
            "custom-health-${UUID.nameUUIDFromBytes(key(activity.name).toByteArray(Charsets.UTF_8))}",
            activity.name,
            "Source: ${activity.sourceName}",
            FreeformType.FOR_TIME,
            null,
        ).copy(tags = listOf("custom", FreeformWorkouts.TAG, HealthConnectSource.WORKOUT_TAG))

    private fun key(name: String): String = name.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

    private fun pruneWorkouts(database: JournalDatabase) {
        val used =
            database.training().results().map { LibraryJson.decodeFromString<TrainingResult>(it.payload).workout.id }.toSet() +
                database.readPrograms().flatMap { it.sessions.mapNotNull { session -> session.workoutId } }
        database.tracking().customWorkouts().forEach { row ->
            val workout = LibraryJson.decodeFromString<LibraryWorkout>(row.payload)
            if (HealthConnectSource.WORKOUT_TAG in workout.tags && row.id !in used) database.tracking().deleteWorkout(row.id)
        }
    }
}

package dev.trainingplus.feature.workouts

import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.database.TrackPointRow
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

internal object QaFixtures {
    fun insert(
        database: JournalDatabase,
        workouts: List<LibraryWorkout>,
    ) {
        check(BuildConfig.DEBUG) { "QA fixtures are debug only." }
        val templates =
            ScoreType.entries.map { type ->
                if (type == ScoreType.TIME_OR_REPS) {
                    val base = workouts.first { it.blocks.size == 1 && it.blocks.single().effectiveScoreType == ScoreType.TIME }
                    base.copy(blocks = listOf(base.blocks.single().copy(timeCapSec = 600)))
                } else {
                    workouts.first { it.blocks.size == 1 && it.blocks.single().effectiveScoreType == type }
                }
            } + listOf(workouts.first { it.blocks.size > 1 }) + List(2) { TrackingRules.activities.first() }
        val random = Random(20261022)
        val today = LocalDate.now()
        val start = today.minusMonths(18)
        val days = java.time.temporal.ChronoUnit.DAYS.between(start, today).toInt()
        database.runInTransaction {
            val settings = database.settings().read()?.let { LibraryJson.parseToJsonElement(it).jsonObject } ?: JsonObject(emptyMap())
            val zones = settings["sharePrivacyZones"]?.jsonArray ?: JsonArray(emptyList())
            val fixtureZone = LibraryJson.parseToJsonElement("""{"latitude":40.005,"longitude":-3.0,"radiusM":200.0}""")
            if (fixtureZone !in zones) {
                database.settings().write(
                    AppSettingsRow(payload = JsonObject(settings + ("sharePrivacyZones" to JsonArray(zones + fixtureZone))).toString()),
                )
            }
            repeat(2000) { index ->
                val id = "qa-sprint-$index"
                if (database.openHelper.readableDatabase.query("SELECT 1 FROM training_results WHERE id = ?", arrayOf(id)).use {
                        it.moveToFirst()
                    }
                ) {
                    return@repeat
                }
                val template = templates[index % templates.size]
                val workout =
                    template.copy(
                        id = "qa-${template.id}",
                        name = "QA \u00b7 ${template.name}",
                        benchmarkKey = "qa-${template.id}",
                    )
                val date = if (index < 4) today else start.plusDays(random.nextInt(days + 1).toLong())
                val zone = ZoneId.systemDefault()
                val savedAt =
                    date.atTime(
                        if (index == 0) 23 else 10,
                        if (index == 0) 50 else index % 60,
                    ).atZone(zone).toInstant().toEpochMilli()
                val trackId = if (index in 14..15) "qa-track-$index" else null
                val result =
                    TrainingResult(
                        id = id, workout = workout, profile = LocalProfile("QA athlete", bodyweightKg = 75.0),
                        blocks =
                            workout.blocks.map { block ->
                                val count = ScoreRules.rowCount(block) ?: 3
                                BlockResult(
                                    when (block.effectiveScoreType) {
                                        ScoreType.TIME -> PerformedScore.Time(300 + index % 300L)
                                        ScoreType.TIME_OR_REPS -> PerformedScore.Capped(false, reps = 120)
                                        ScoreType.ROUNDS_REPS -> PerformedScore.RoundsReps(3, 0)
                                        ScoreType.ROUNDS -> PerformedScore.Count(1)
                                        ScoreType.REPS -> PerformedScore.Count(100)
                                        ScoreType.LOAD -> PerformedScore.Load(60.0 + index % 40)
                                        ScoreType.LOAD_SETS -> PerformedScore.LoadSets(List(count) { 60.0 })
                                        ScoreType.DISTANCE -> PerformedScore.Distance(1500.0)
                                        ScoreType.DISTANCE_TIME -> PerformedScore.DistanceTime(1500.0, 600)
                                        ScoreType.CALORIES -> PerformedScore.Count(40)
                                        ScoreType.EACH_ROUND_REPS -> PerformedScore.RoundReps(List(count) { 10 })
                                        ScoreType.EACH_ROUND_TIME -> PerformedScore.RoundTimes(List(count) { 60 })
                                        ScoreType.COMPLETION -> PerformedScore.Completion(true)
                                    },
                                    Division.RX,
                                )
                            },
                        date = date.toString(), savedAt = savedAt, trackId = trackId,
                        notes = "Deterministic debug QA fixture",
                        startedAt = savedAt,
                        endedAt = savedAt + if (index == 0) 2_400_000L else 600_000L,
                        zoneId = if (index == 1) "Pacific/Auckland" else zone.id,
                    )
                ScoreRules.validate(result, checkFutureDate = false)
                database.training().insertResult(TrainingResultRow(id, savedAt, LibraryJson.encodeToString(result)))
                if (trackId != null) {
                    database.tracking().write(
                        LiveTrackRow(
                            trackId,
                            LibraryJson.encodeToString(workout),
                            savedAt,
                            600_000,
                            1500.0,
                            "FINISHED",
                            resultId = id,
                        ),
                    )
                    repeat(30) { point ->
                        database.tracking().insertPoint(
                            TrackPointRow(
                                trackId,
                                point,
                                40.0 + point * 0.0005,
                                -3.0 + kotlin.math.sin(point / 5.0) * 0.001,
                                5f,
                                (point + 1L) * 10_000_000_000,
                                altitudeM = 100.0 + point,
                            ),
                        )
                    }
                }
            }
        }
    }
}

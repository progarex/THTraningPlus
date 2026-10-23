package dev.trainingplus.core.database

import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.SessionFacts
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.TrainingResult
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object SessionIndex {
    /** Call inside the same transaction as inserts/deletes; safe to rerun after interruption. */
    fun rebuild(database: JournalDatabase) {
        database.runInTransaction {
            val dao = database.training()
            val rows = dao.results()
            val results =
                rows.map { row ->
                    LibraryJson.decodeFromString<TrainingResult>(row.payload).also {
                        require(it.id == row.id) { "Session payload ID does not match row ${row.id}" }
                        ScoreRules.validate(it, checkFutureDate = false)
                    }.let { result ->
                        val track = result.trackId?.let { database.tracking().track(it) }
                        val zone = ZoneId.of(result.zoneId ?: row.zoneId ?: track?.zoneId ?: ZoneId.systemDefault().id)
                        val start = result.startedAt
                        if (start == null) result else result.copy(date = Instant.ofEpochMilli(start).atZone(zone).toLocalDate().toString())
                    }
                }
            database.dashboard().clearSports()
            rows.zip(results).forEach { (row, result) ->
                val track = result.trackId?.let { database.tracking().track(it) }
                val zone = result.zoneId ?: row.zoneId ?: track?.zoneId ?: ZoneId.systemDefault().id
                ZoneId.of(zone)
                val facts =
                    SessionFacts.calculate(
                        result,
                        gpsDurationSec = track?.elapsedMs?.div(1000),
                        gpsDistanceM = track?.distanceM,
                        gpsMovingSec = track?.movingMs?.div(1000),
                        gpsSport = track?.sport,
                    )
                dao.updateFacts(
                    id = row.id,
                    localDate = LocalDate.parse(result.date).toString(),
                    zoneId = zone,
                    startedAt = result.startedAt ?: row.startedAt ?: track?.startedAt,
                    endedAt = result.endedAt ?: row.endedAt ?: track?.endedAt,
                    durationSec = facts.durationSec,
                    distanceM = facts.distanceM,
                    prCount = result.blocks.indices.count { ScoreRules.isPr(result, it, results) },
                    workoutId = result.workout.id,
                    metadataDerived = result.zoneId == null || result.startedAt == null,
                )
                database.dashboard().insertSports(
                    SessionFacts.sports(result, track?.distanceM, track?.sport).filterValues { it > 0 }.map { (sport, distance) ->
                        SessionSportRow(row.id, sport, distance)
                    },
                )
            }
        }
    }
}

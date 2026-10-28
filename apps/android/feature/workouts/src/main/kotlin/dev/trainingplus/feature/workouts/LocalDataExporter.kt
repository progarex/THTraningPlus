package dev.trainingplus.feature.workouts

import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.TrainingResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

class LocalDataExporter {
    fun assemble(
        profile: LocalProfile?,
        results: List<TrainingResult>,
        tracks: List<LiveTrackRow>,
    ): String =
        buildJsonObject {
            put("schemaVersion", JsonPrimitive(1))
            put("profile", profile?.let { LibraryJson.parseToJsonElement(LibraryJson.encodeToString(it)) } ?: JsonNull)
            put("results", LibraryJson.parseToJsonElement(LibraryJson.encodeToString(results.filterNot { it.isHealthConnect })))
            put(
                "liveTracks",
                JsonArray(
                    tracks.map { track ->
                        buildJsonObject {
                            put("id", JsonPrimitive(track.id))
                            put("startedAt", JsonPrimitive(track.startedAt))
                            put("endedAt", track.endedAt?.let(::JsonPrimitive) ?: JsonNull)
                            put("elapsedMs", JsonPrimitive(track.elapsedMs))
                            put("distanceM", JsonPrimitive(track.distanceM))
                            put("status", JsonPrimitive(track.status))
                            put("sport", track.sport?.let(::JsonPrimitive) ?: JsonNull)
                            put("title", track.title?.let(::JsonPrimitive) ?: JsonNull)
                            put("notes", JsonPrimitive(track.notes))
                        }
                    },
                ),
            )
        }.toString()
}

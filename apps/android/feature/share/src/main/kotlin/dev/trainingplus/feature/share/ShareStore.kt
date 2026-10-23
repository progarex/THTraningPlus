package dev.trainingplus.feature.share

import android.content.Context
import androidx.room.InvalidationTracker
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.TrainingResult
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal class ShareStore(context: Context) : AutoCloseable {
    private val database = JournalDatabase.open(context)

    fun changes() =
        callbackFlow {
            val observer =
                object : InvalidationTracker.Observer("training_results", "track_points", "live_tracks", "app_settings") {
                    override fun onInvalidated(tables: Set<String>) {
                        trySend(Unit)
                    }
                }
            database.invalidationTracker.addObserver(observer)
            trySend(Unit)
            awaitClose { database.invalidationTracker.removeObserver(observer) }
        }.conflate()

    fun results(): List<TrainingResult> = database.training().results().map { LibraryJson.decodeFromString<TrainingResult>(it.payload) }

    fun track(id: String) = database.tracking().track(id)

    fun choices(gps: Boolean): StudioChoices {
        val saved = settings()[if (gps) "shareStudioGps" else "shareStudioWod"] as? JsonObject
        return StudioChoices(
            layout =
                saved?.get("layout")?.jsonPrimitive?.content?.let { name -> ShareLayout.entries.find { it.name == name } }
                    ?: if (gps) ShareLayout.ROUTE else ShareLayout.SCORE_HERO,
            ratio =
                saved?.get("ratio")?.jsonPrimitive?.content?.let {
                        name ->
                    AspectRatio.entries.find { it.name == name }
                } ?: AspectRatio.STORY,
            background =
                saved?.get("background")?.jsonPrimitive?.content?.let {
                        name ->
                    BackgroundKind.entries.find { it.name == name }
                } ?: BackgroundKind.INK,
        )
    }

    fun saveChoices(
        gps: Boolean,
        choices: StudioChoices,
    ) {
        database.runInTransaction {
            val payload = settings().toMutableMap()
            payload[if (gps) "shareStudioGps" else "shareStudioWod"] =
                JsonObject(
                    mapOf(
                        "layout" to JsonPrimitive(choices.layout.name),
                        "ratio" to JsonPrimitive(choices.ratio.name),
                        "background" to JsonPrimitive(choices.background.name),
                    ),
                )
            database.settings().write(AppSettingsRow(payload = JsonObject(payload).toString()))
        }
    }

    fun privacyZones(): List<PrivacyZone> = decodeZones(settings())

    fun addPrivacyZone(zone: PrivacyZone) = updateZones { (it + zone).distinct() }

    fun removePrivacyZone(zone: PrivacyZone) = updateZones { it.filterNot { saved -> saved == zone } }

    private fun settings(): JsonObject =
        database.settings().read()?.let { Json.parseToJsonElement(it).jsonObject } ?: JsonObject(emptyMap())

    private fun decodeZones(settings: JsonObject): List<PrivacyZone> =
        settings["sharePrivacyZones"]?.jsonArray?.map { element ->
            val zone = element.jsonObject
            PrivacyZone(
                requireNotNull(zone["latitude"]).jsonPrimitive.double,
                requireNotNull(zone["longitude"]).jsonPrimitive.double,
                requireNotNull(zone["radiusM"]).jsonPrimitive.double,
            )
        }.orEmpty()

    // Merge inside the Room transaction so unrelated settings and concurrent zone edits survive.
    private fun updateZones(transform: (List<PrivacyZone>) -> List<PrivacyZone>) {
        database.runInTransaction {
            val latest = settings()
            val updated = transform(decodeZones(latest))
            val payload = latest.toMutableMap()
            payload["sharePrivacyZones"] =
                JsonArray(
                    updated.map {
                        JsonObject(
                            mapOf(
                                "latitude" to JsonPrimitive(it.latitude),
                                "longitude" to JsonPrimitive(it.longitude),
                                "radiusM" to JsonPrimitive(it.radiusM),
                            ),
                        )
                    },
                )
            database.settings().write(AppSettingsRow(payload = JsonObject(payload).toString()))
        }
    }

    fun route(trackId: String): List<RoutePoint> =
        database.openHelper.readableDatabase
            .query(
                "SELECT latitude, longitude, sequence, elapsedNanos, altitudeM, segment, distanceM, movingMs " +
                    "FROM track_points WHERE trackId = ? ORDER BY sequence",
                arrayOf(trackId),
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            RoutePoint(
                                cursor.getDouble(0),
                                cursor.getDouble(1),
                                cursor.getInt(2),
                                cursor.getLong(3),
                                if (cursor.isNull(4)) null else cursor.getDouble(4),
                                cursor.getInt(5),
                                if (cursor.isNull(6)) null else cursor.getDouble(6),
                                if (cursor.isNull(7)) null else cursor.getLong(7),
                            ),
                        )
                    }
                }
            }

    override fun close() = database.close()
}

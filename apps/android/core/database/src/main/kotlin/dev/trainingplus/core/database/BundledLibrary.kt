package dev.trainingplus.core.database

import dev.trainingplus.core.domain.ContentLocalization
import dev.trainingplus.core.domain.ExpansionLibrary
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.domain.MovementKnowledge
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.WorkoutLibrary
import kotlinx.serialization.encodeToString

object BundledLibrary {
    fun importOnce(
        database: JournalDatabase,
        source: () -> String,
    ): Boolean {
        val dao = database.library()
        refreshSearch(database)
        if (dao.seedVersion() != null) return false
        val library = LibraryRules.decode(source())
        val movements = library.movements.associateBy { it.key }
        val movementRows = library.movements.map { LibraryMovementRow(it.key, LibraryJson.encodeToString(it)) }
        val workoutRows = library.workouts.map { row(it, movements) }
        database.runInTransaction {
            if (dao.seedVersion() == null) {
                dao.insertMovements(movementRows)
                dao.insertWorkouts(workoutRows)
                dao.markImported(LibraryMetadataRow("bundled", library.schemaVersion))
            }
        }
        return true
    }

    /** Adds the expansion catalogue once per version without touching existing or user-hidden rows. */
    fun importExpansion(database: JournalDatabase): Boolean {
        val dao = database.library()
        if (dao.seedVersion() == null || (dao.markerVersion(ExpansionLibrary.MARKER) ?: 0) >= ExpansionLibrary.VERSION) return false
        val base = dao.movements().map { LibraryJson.decodeFromString<CatalogMovement>(it.payload) }
        val library = ExpansionLibrary.validated(base)
        val movements = library.movements.associateBy { it.key }
        val movementRows = ExpansionLibrary.movements.map { LibraryMovementRow(it.key, LibraryJson.encodeToString(it)) }
        val workoutRows = library.workouts.map { row(it, movements) }
        database.runInTransaction {
            dao.insertMissingMovements(movementRows)
            dao.insertMissingWorkouts(workoutRows)
            // Version 1 routine sessions were superseded by the rs2- catalogue; hide, never delete, so past logs stay valid.
            dao.hideByPrefix("rs-")
            dao.markVersion(LibraryMetadataRow(ExpansionLibrary.MARKER, ExpansionLibrary.VERSION))
        }
        return true
    }

    internal fun row(
        workout: LibraryWorkout,
        movements: Map<String, CatalogMovement>,
    ): LibraryWorkoutRow {
        return LibraryWorkoutRow(workout.id, LibraryJson.encodeToString(workout), ContentLocalization.searchText(workout, movements))
    }

    /** Upgrade only the derived index on existing installs, never payloads, visibility or snapshots. */
    fun refreshSearch(database: JournalDatabase): Boolean {
        val dao = database.library()
        if (dao.seedVersion() == null || (dao.markerVersion("content-search") ?: 0) >= ContentLocalization.SEARCH_VERSION) return false
        val movements =
            dao.movements().associate { row ->
                val movement = LibraryJson.decodeFromString<CatalogMovement>(row.payload)
                movement.key to movement
            }
        // Translation and tokenization must not hold SQLite's writer lock while other screens subscribe.
        val indexed =
            dao.allWorkouts().map { row ->
                val workout = LibraryJson.decodeFromString<LibraryWorkout>(row.payload)
                row to ContentLocalization.searchText(workout, movements)
            }
        var complete = true
        database.runInTransaction {
            indexed.forEach { (row, searchText) ->
                if (dao.updateSearchText(row.id, row.payload, searchText) == 0) complete = false
            }
            if (complete) dao.markVersion(LibraryMetadataRow("content-search", ContentLocalization.SEARCH_VERSION))
        }
        return complete
    }

    fun read(database: JournalDatabase): WorkoutLibrary =
        WorkoutLibrary(
            schemaVersion = requireNotNull(database.library().seedVersion()) { "Workout library has not been imported." },
            units = mapOf("load" to "kg", "distance" to "m", "duration" to "s", "box" to "cm"),
            notes = "",
            scoreTypes = dev.trainingplus.core.model.ScoreType.entries,
            movements =
                database.library().movements().map {
                    MovementKnowledge.withLocalDetail(LibraryJson.decodeFromString(it.payload))
                },
            workouts = database.library().workouts().map { LibraryJson.decodeFromString(it.payload) },
        )
}

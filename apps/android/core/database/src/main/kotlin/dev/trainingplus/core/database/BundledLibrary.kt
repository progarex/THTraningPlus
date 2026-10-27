package dev.trainingplus.core.database

import dev.trainingplus.core.domain.ExpansionLibrary
import dev.trainingplus.core.domain.LibraryRules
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
        if (dao.seedVersion() != null) return false
        val library = LibraryRules.decode(source())
        database.runInTransaction {
            if (dao.seedVersion() == null) {
                val movements = library.movements.associateBy { it.key }
                dao.insertMovements(library.movements.map { LibraryMovementRow(it.key, LibraryJson.encodeToString(it)) })
                dao.insertWorkouts(
                    library.workouts.map { workout ->
                        val names = workout.blocks.flatMap { it.items }.map { movements.getValue(it.movement) }
                        val search =
                            listOf(
                                workout.name,
                                workout.description.orEmpty(),
                                names.joinToString(" ") { "${it.nameEn} ${it.nameEs}" },
                            ).joinToString(" ")
                        LibraryWorkoutRow(workout.id, LibraryJson.encodeToString(workout), LibraryRules.searchable(search))
                    },
                )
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
        database.runInTransaction {
            dao.insertMissingMovements(ExpansionLibrary.movements.map { LibraryMovementRow(it.key, LibraryJson.encodeToString(it)) })
            dao.insertMissingWorkouts(library.workouts.map { row(it, movements) })
            dao.markVersion(LibraryMetadataRow(ExpansionLibrary.MARKER, ExpansionLibrary.VERSION))
        }
        return true
    }

    internal fun row(
        workout: LibraryWorkout,
        movements: Map<String, CatalogMovement>,
    ): LibraryWorkoutRow {
        val names = workout.blocks.flatMap { it.items }.mapNotNull { movements[it.movement] }
        val search =
            listOf(
                workout.name,
                workout.description.orEmpty(),
                workout.category,
                names.joinToString(" ") { "${it.nameEn} ${it.nameEs}" },
            ).joinToString(" ")
        return LibraryWorkoutRow(workout.id, LibraryJson.encodeToString(workout), LibraryRules.searchable(search))
    }

    fun read(database: JournalDatabase): WorkoutLibrary =
        WorkoutLibrary(
            schemaVersion = requireNotNull(database.library().seedVersion()) { "Workout library has not been imported." },
            units = mapOf("load" to "kg", "distance" to "m", "duration" to "s", "box" to "cm"),
            notes = "",
            scoreTypes = dev.trainingplus.core.model.ScoreType.entries,
            movements = database.library().movements().map { LibraryJson.decodeFromString(it.payload) },
            workouts = database.library().workouts().map { LibraryJson.decodeFromString(it.payload) },
        )
}

package dev.trainingplus.core.database

import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.model.LibraryJson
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

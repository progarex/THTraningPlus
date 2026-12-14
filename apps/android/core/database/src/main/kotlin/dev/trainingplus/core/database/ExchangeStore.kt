package dev.trainingplus.core.database

import dev.trainingplus.core.domain.EXCHANGE_FORMAT
import dev.trainingplus.core.domain.EXCHANGE_SCHEMA_VERSION
import dev.trainingplus.core.domain.ExchangeApp
import dev.trainingplus.core.domain.ExchangeContents
import dev.trainingplus.core.domain.ExchangeConverter
import dev.trainingplus.core.domain.ExchangeEnvelope
import dev.trainingplus.core.domain.ExchangeJson
import dev.trainingplus.core.domain.ExchangeMetadata
import dev.trainingplus.core.domain.ExchangeMovements
import dev.trainingplus.core.domain.ExchangeText
import dev.trainingplus.core.domain.ExistingData
import dev.trainingplus.core.domain.ImportPlan
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.Enrollment
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramSource
import dev.trainingplus.core.model.SessionCompletion
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.isHealthConnect
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.util.UUID

/**
 * What an applied import changed, so it can be reverted within 24 hours. Imported user movements are deliberately not
 * tracked: undo leaves them in the catalogue because later results or workouts may already use them.
 */
@Serializable
data class ImportUndo(
    val insertedWorkoutIds: List<String> = emptyList(),
    val insertedWorkouts: List<LibraryWorkout> = emptyList(),
    val replacedWorkouts: List<LibraryWorkout> = emptyList(),
    val insertedProgramIds: List<String> = emptyList(),
    val insertedPrograms: List<Program> = emptyList(),
    val replacedPrograms: List<Program> = emptyList(),
    val resultIds: List<String> = emptyList(),
    val enrollmentIds: List<String> = emptyList(),
    val completionIds: List<String> = emptyList(),
    val insertedEnrollments: List<Enrollment> = emptyList(),
    val insertedCompletions: List<SessionCompletion> = emptyList(),
    val profileChanged: Boolean = false,
    val previousProfile: String? = null,
    val settingsChanged: Boolean = false,
    val previousSettings: String? = null,
)

data class ImportSummary(val batchId: String, val text: String)

object ExchangeStore {
    const val PROGRAMS_MARKER = "programs"
    const val UNDO_WINDOW_MS = 24 * 60 * 60 * 1000L

    fun catalog(database: JournalDatabase): List<CatalogMovement> =
        (database.library().movements().map { LibraryJson.decodeFromString<CatalogMovement>(it.payload) } + TrackingRules.movements)
            .distinctBy { it.key }

    fun converter(database: JournalDatabase) = ExchangeConverter(catalog(database))

    fun existing(database: JournalDatabase): ExistingData {
        val library = database.library().allWorkouts().map { LibraryJson.decodeFromString<LibraryWorkout>(it.payload) }
        val custom = database.tracking().customWorkouts().map { LibraryJson.decodeFromString<LibraryWorkout>(it.payload) }
        val sessions = database.programs().sessions()
        val completions = database.programs().completions()
        return ExistingData(
            workouts = (library + custom).associateBy { it.id },
            customWorkoutIds = custom.map { it.id }.toSet(),
            programs = database.readPrograms().associateBy { it.id },
            sessionOwners = sessions.associate { it.id to it.programId },
            resultIds = database.training().results().map { it.id }.toSet(),
            enrollmentIds = database.programs().enrollments().map { it.id }.toSet(),
            enrollments = database.programs().enrollments().map { it.toModel() }.associateBy { it.id },
            completionIds = completions.map { it.id }.toSet(),
            completionKeys = completions.map { it.enrollmentId to it.programSessionId }.toSet(),
        )
    }

    /** Applies [plan] in one transaction and records an undo batch. [validateSettings] rejects unusable settings payloads. */
    fun apply(
        database: JournalDatabase,
        plan: ImportPlan,
        now: Long = System.currentTimeMillis(),
        validateSettings: (JsonObject) -> String = { it.toString() },
    ): ImportSummary {
        require(plan.canImport) { plan.errors.firstOrNull() ?: "Nothing to import." }
        val batchId = UUID.randomUUID().toString()
        val settingsPayload = plan.settings?.let(validateSettings)
        database.runInTransaction {
            val tracking = database.tracking()
            val programs = database.programs()
            plan.replacedPrograms.forEach { replacement ->
                requireProgramReplacementIsSafe(database, replacement)
            }
            // Before workouts and results so everything imported resolves its movements; existing keys are never overwritten.
            database.library().insertMissingMovements(
                plan.movements.mapNotNull(ExchangeMovements::sanitize).map { LibraryMovementRow(it.key, LibraryJson.encodeToString(it)) },
            )
            val replacedWorkouts =
                plan.replacedWorkouts.mapNotNull { workout ->
                    tracking.customWorkout(workout.id)?.let { LibraryJson.decodeFromString<LibraryWorkout>(it.payload) }
                }
            (plan.newWorkouts + plan.replacedWorkouts).forEach {
                tracking.upsertWorkout(CustomWorkoutRow(it.id, LibraryJson.encodeToString(it)))
            }
            val replacedPrograms =
                plan.replacedPrograms.mapNotNull {
                        program ->
                    database.readPrograms().firstOrNull { it.id == program.id }
                }
            (plan.newPrograms + plan.replacedPrograms).forEach { database.writeProgram(it) }
            plan.results.forEach { result ->
                val stored = result.trackId?.takeIf { tracking.track(it) == null }?.let { result.copy(trackId = null) } ?: result
                database.training().insertResult(TrainingResultRow(stored.id, stored.savedAt, LibraryJson.encodeToString(stored)))
            }
            val hadPrimary = programs.enrollments().any { it.isPrimary }
            val insertedEnrollments = mutableListOf<Enrollment>()
            plan.enrollments.forEachIndexed { index, enrollment ->
                val primary = !hadPrimary && enrollment.isPrimary && plan.enrollments.indexOfFirst { it.isPrimary } == index
                val inserted = enrollment.copy(isPrimary = primary)
                programs.upsertEnrollment(inserted.toRow())
                insertedEnrollments += inserted
            }
            if (programs.enrollments().none { it.isPrimary }) {
                programs.enrollments().firstOrNull { it.status == "ACTIVE" }?.let { programs.upsertEnrollment(it.copy(isPrimary = true)) }
            }
            plan.completions.forEach { programs.upsertCompletion(it.toRow()) }
            val previousProfile = database.training().profile()
            plan.profile?.let { database.training().saveProfile(LocalProfileRow(payload = LibraryJson.encodeToString(it))) }
            val previousSettings = database.settings().read()
            settingsPayload?.let { database.settings().write(AppSettingsRow(payload = it)) }
            if (plan.results.isNotEmpty()) SessionIndex.rebuild(database)
            val undo =
                ImportUndo(
                    insertedWorkoutIds = plan.newWorkouts.map { it.id },
                    insertedWorkouts = plan.newWorkouts,
                    replacedWorkouts = replacedWorkouts,
                    insertedProgramIds = plan.newPrograms.map { it.id },
                    insertedPrograms = plan.newPrograms,
                    replacedPrograms = replacedPrograms,
                    resultIds = plan.results.map { it.id },
                    enrollmentIds = plan.enrollments.map { it.id },
                    completionIds = plan.completions.map { it.id },
                    insertedEnrollments = insertedEnrollments,
                    insertedCompletions = plan.completions,
                    profileChanged = plan.profile != null,
                    previousProfile = previousProfile,
                    settingsChanged = settingsPayload != null,
                    previousSettings = previousSettings,
                )
            programs.deleteBatch("", now)
            programs.insertBatch(ImportBatchRow(batchId, now, now + UNDO_WINDOW_MS, summary(plan), LibraryJson.encodeToString(undo)))
        }
        return ImportSummary(batchId, summary(plan))
    }

    fun summary(plan: ImportPlan): String =
        listOfNotNull(
            (plan.newWorkouts.size + plan.replacedWorkouts.size).takeIf { it > 0 }?.let { "$it workout(s)" },
            (plan.newPrograms.size + plan.replacedPrograms.size).takeIf { it > 0 }?.let { "$it program(s)" },
            plan.results.size.takeIf { it > 0 }?.let { "$it result(s)" },
            plan.enrollments.size.takeIf { it > 0 }?.let { "$it enrollment(s)" },
            plan.movements.size.takeIf { it > 0 }?.let { "$it movement(s)" },
        ).joinToString(", ").ifEmpty { "settings" }

    /** Reverts the latest import if it is still inside the undo window. Returns false when there is nothing to undo. */
    fun undo(
        database: JournalDatabase,
        batchId: String,
        now: Long = System.currentTimeMillis(),
    ): Boolean =
        database.runInTransaction(
            java.util.concurrent.Callable {
                val programs = database.programs()
                val batch = programs.latestBatch()?.takeIf { it.id == batchId && it.undoUntil >= now } ?: return@Callable false
                val undo = LibraryJson.decodeFromString<ImportUndo>(batch.payload)
                if (!canUndoProgramChanges(database, undo)) return@Callable false
                undo.completionIds.forEach(programs::deleteCompletion)
                undo.enrollmentIds.forEach(programs::deleteEnrollment)
                undo.insertedProgramIds.forEach { database.deleteProgram(it) }
                undo.replacedPrograms.forEach { database.writeProgram(it) }
                undo.insertedWorkoutIds.forEach(database.tracking()::deleteWorkout)
                undo.replacedWorkouts.forEach {
                    database.tracking().upsertWorkout(CustomWorkoutRow(it.id, LibraryJson.encodeToString(it)))
                }
                undo.resultIds.forEach(database.training()::deleteResult)
                if (undo.profileChanged) {
                    undo.previousProfile?.let { database.training().saveProfile(LocalProfileRow(payload = it)) }
                }
                if (undo.settingsChanged) {
                    undo.previousSettings?.let { database.settings().write(AppSettingsRow(payload = it)) }
                }
                programs.deleteOrphanCompletions()
                if (programs.enrollments().none { it.isPrimary }) {
                    programs.enrollments().firstOrNull { it.status == "ACTIVE" }?.let {
                        programs.upsertEnrollment(
                            it.copy(isPrimary = true),
                        )
                    }
                }
                if (undo.resultIds.isNotEmpty()) SessionIndex.rebuild(database)
                programs.deleteBatch(batchId, now)
                true
            },
        )

    /**
     * Seeds built-in programs from bundled exchange files (the same path as imports). Program workouts go into the read-only
     * library tagged `program:<id>`; existing enrollments and completions are kept.
     */
    fun seedPrograms(
        database: JournalDatabase,
        version: Int,
        files: () -> List<String>,
        now: Long = System.currentTimeMillis(),
        additionalPrograms: List<dev.trainingplus.core.model.Program> = emptyList(),
    ): Boolean {
        val library = database.library()
        if ((library.markerVersion(PROGRAMS_MARKER) ?: 0) >= version) return false
        val catalog = catalog(database)
        val converter = ExchangeConverter(catalog)
        val movements = catalog.associateBy { it.key }
        val envelopes = files().map(ExchangeText::parse)
        database.runInTransaction {
            val known = library.allWorkouts().map { it.id }.toMutableSet()
            envelopes.forEach { envelope ->
                val reviewed = envelope.metadata?.reviewed ?: false
                envelope.contents.programs.forEach { source ->
                    val workouts =
                        envelope.contents.workouts.map {
                            val converted = converter.workout(it, it.id, "FUNCTIONAL", listOf("program:${source.id}"))
                            check(converted.warnings.isEmpty()) { "Built-in program ${source.id}: ${converted.warnings.first()}" }
                            converted.workout
                        }
                    library.upsertWorkouts(workouts.map { BundledLibrary.row(it, movements) })
                    known += workouts.map { it.id }
                    val existing = database.programs().program(source.id)
                    val program =
                        converter.program(
                            source,
                            source.id,
                            ProgramSource.BUILT_IN,
                            source.reviewed ?: reviewed,
                            now,
                            sessionId = { it.id ?: "${source.id}-w${it.week}-s${it.index}" },
                            workoutRef = { ref -> ref.takeIf { it in known } },
                        )
                    if (existing != null) requireProgramReplacementIsSafe(database, program)
                    database.writeProgram(program.copy(createdAt = existing?.createdAt ?: now))
                }
            }
            additionalPrograms.forEach { program ->
                check(program.sessions.all { it.workoutId in known }) { "Routine program has an unavailable workout." }
                val existing = database.programs().program(program.id)
                if (existing != null) requireProgramReplacementIsSafe(database, program)
                database.writeProgram(program.copy(createdAt = existing?.createdAt ?: now, updatedAt = now))
            }
            library.markVersion(LibraryMetadataRow(PROGRAMS_MARKER, version))
        }
        return true
    }

    private fun requireProgramReplacementIsSafe(
        database: JournalDatabase,
        replacement: dev.trainingplus.core.model.Program,
    ) {
        val programs = database.programs()
        programs.enrollments().filter { it.programId == replacement.id }.forEach { row ->
            val enrollment = row.toModel()
            val completionIds = programs.completions(enrollment.id).map { it.programSessionId }
            require(
                dev.trainingplus.core.domain.ProgramSchedule.replacementPreservesProgress(
                    replacement,
                    enrollment,
                    completionIds,
                ),
            ) {
                "Program \"${replacement.name}\" cannot be replaced while its followed progress uses sessions that would be removed."
            }
        }
    }

    private fun canUndoProgramChanges(
        database: JournalDatabase,
        undo: ImportUndo,
    ): Boolean {
        val programs = database.programs()
        val insertedWorkoutSnapshots = undo.insertedWorkouts.associateBy { it.id }
        undo.insertedWorkoutIds.forEach { id ->
            val current =
                database.tracking().customWorkout(id)?.let {
                    LibraryJson.decodeFromString<LibraryWorkout>(it.payload)
                }
            if (current != null && current != insertedWorkoutSnapshots[id]) return false
        }
        val insertedProgramSnapshots = undo.insertedPrograms.associateBy { it.id }
        undo.insertedProgramIds.forEach { id ->
            val current =
                programs.program(id)?.let { row ->
                    row.toModel(programs.sessions(id))
                }
            if (current != null && current != insertedProgramSnapshots[id]) return false
        }
        val insertedEnrollmentSnapshots = undo.insertedEnrollments.associateBy { it.id }
        val insertedCompletionSnapshots = undo.insertedCompletions.associateBy { it.id }

        undo.enrollmentIds.forEach { id ->
            val snapshot = insertedEnrollmentSnapshots[id] ?: return false
            if (programs.enrollment(id)?.toModel() != snapshot) return false
            val expectedCompletions =
                insertedCompletionSnapshots.values.filter { it.enrollmentId == id }.associateBy { it.id }
            if (programs.completions(id).map { it.toModel() }.associateBy { it.id } != expectedCompletions) return false
        }
        undo.completionIds.forEach { id ->
            val snapshot = insertedCompletionSnapshots[id] ?: return false
            programs.completions().firstOrNull { it.id == id }?.toModel()?.takeIf { it != snapshot }?.let { return false }
        }

        val importedEnrollmentIds = undo.insertedEnrollments.map { it.id }.toSet()
        val importedCompletionIds = undo.insertedCompletions.map { it.id }.toSet()
        undo.insertedProgramIds.forEach { programId ->
            val currentEnrollmentRows = programs.enrollments().filter { it.programId == programId }
            if (currentEnrollmentRows.any { it.id !in importedEnrollmentIds }) return false
            currentEnrollmentRows.forEach { row ->
                val current = row.toModel()
                if (insertedEnrollmentSnapshots[row.id] != current) return false
                val completions = programs.completions(row.id).map { it.toModel() }
                val expectedCompletionIds =
                    importedCompletionIds.filter { id ->
                        insertedCompletionSnapshots[id]?.enrollmentId == row.id
                    }.toSet()
                if (completions.map { it.id }.toSet() != expectedCompletionIds) {
                    return false
                }
            }
        }

        undo.replacedPrograms.forEach { previous ->
            programs.enrollments().filter { it.programId == previous.id }.forEach { row ->
                val enrollment = row.toModel()
                val completionIds = programs.completions(row.id).map { it.programSessionId }
                if (!dev.trainingplus.core.domain.ProgramSchedule.replacementPreservesProgress(previous, enrollment, completionIds)) {
                    return false
                }
            }
        }
        return true
    }

    fun envelope(
        contents: ExchangeContents,
        appVersion: String,
        title: String? = null,
        now: Long = System.currentTimeMillis(),
    ) = ExchangeEnvelope(
        format = EXCHANGE_FORMAT,
        schemaVersion = EXCHANGE_SCHEMA_VERSION,
        exportedAt = Instant.ofEpochMilli(now).toString(),
        app = ExchangeApp("dev.trainingplus", appVersion),
        metadata = ExchangeMetadata(reviewed = true, source = "export", title = title),
        contents = contents,
    )

    /** Every user-created movement (`user-…` keys) in the local catalogue, ready to export. */
    fun userMovements(database: JournalDatabase): List<CatalogMovement> =
        database.library().movements()
            .filter { ExchangeMovements.isUser(it.id) }
            .mapNotNull { row -> runCatching { LibraryJson.decodeFromString<CatalogMovement>(row.payload) }.getOrNull() }
            .mapNotNull(ExchangeMovements::sanitize)

    /** Adds the user movements that [contents]' workouts and results reference, so shared files stay importable elsewhere. */
    fun withUserMovements(
        database: JournalDatabase,
        contents: ExchangeContents,
    ): ExchangeContents {
        val referenced = ExchangeMovements.referenced(contents) - contents.movements.map { it.key }.toSet()
        if (referenced.isEmpty()) return contents
        return contents.copy(movements = contents.movements + userMovements(database).filter { it.key in referenced })
    }

    /** Local journal backup, excluding health-derived results, templates and their dependent program metadata. */
    fun backup(database: JournalDatabase): ExchangeContents =
        database.runInTransaction(
            java.util.concurrent.Callable {
                val converter = converter(database)
                val custom = database.tracking().customWorkouts().map { LibraryJson.decodeFromString<LibraryWorkout>(it.payload) }
                val privateWorkouts = custom.filter { it.isHealthConnect }.map { it.id }.toSet()
                val programs = database.readPrograms()
                val privatePrograms =
                    programs.filter { program ->
                        program.sessions.any { it.workoutId in privateWorkouts }
                    }.map { it.id }.toSet()
                val results = database.training().results().map { LibraryJson.decodeFromString<TrainingResult>(it.payload) }
                val privateResults = results.filter { it.isHealthConnect }.map { it.id }.toSet()
                val enrollments = database.programs().enrollments().filterNot { it.programId in privatePrograms }
                val enrollmentIds = enrollments.map { it.id }.toSet()
                ExchangeContents(
                    workouts = custom.filterNot { it.isHealthConnect }.map(converter::export),
                    programs = programs.filter { it.source != ProgramSource.BUILT_IN && it.id !in privatePrograms }.map(converter::export),
                    results = results.filterNot { it.isHealthConnect },
                    enrollments = enrollments.map { it.toModel() },
                    sessionCompletions =
                        database.programs().completions().filter {
                            it.enrollmentId in enrollmentIds && it.resultId !in privateResults
                        }.map { it.toModel() },
                    profile = database.training().profile()?.let { LibraryJson.decodeFromString<LocalProfile>(it) },
                    settings =
                        database.settings().read()?.let {
                            runCatching {
                                ExchangeJson.parseToJsonElement(
                                    it,
                                ) as? JsonObject
                            }.getOrNull()
                        },
                    // All of them, so movements created but not used yet also survive a restore.
                    movements = userMovements(database),
                )
            },
        )

    /** A program with the custom workouts it references (library workouts are referenced by id). */
    fun programContents(
        database: JournalDatabase,
        programId: String,
    ): ExchangeContents {
        val converter = converter(database)
        val program = requireNotNull(database.readPrograms().firstOrNull { it.id == programId }) { "Program not found." }
        val ids = program.sessions.mapNotNull { it.workoutId }.toSet()
        val custom =
            database.tracking().customWorkouts().filter { it.id in ids }.map { LibraryJson.decodeFromString<LibraryWorkout>(it.payload) }
        return withUserMovements(
            database,
            ExchangeContents(workouts = custom.map(converter::export), programs = listOf(converter.export(program))),
        )
    }
}

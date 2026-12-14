package dev.trainingplus.core.domain

import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.Enrollment
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramSource
import dev.trainingplus.core.model.SessionCompletion
import dev.trainingplus.core.model.TrainingResult
import kotlinx.serialization.json.JsonObject

enum class ConflictChoice { SKIP, COPY, REPLACE }

enum class ConflictKind { SAME_ID, SAME_NAME }

data class ImportConflict(
    /** Stable key for the user's choice: "workout:<file id>" or "program:<file id>". */
    val key: String,
    val kind: ConflictKind,
    val label: String,
    val existingId: String,
    val replaceAllowed: Boolean,
    val default: ConflictChoice,
)

/** What is already on the device; built by the database layer. */
data class ExistingData(
    val workouts: Map<String, LibraryWorkout> = emptyMap(),
    val customWorkoutIds: Set<String> = emptySet(),
    val programs: Map<String, Program> = emptyMap(),
    val sessionOwners: Map<String, String> = emptyMap(),
    val resultIds: Set<String> = emptySet(),
    val enrollmentIds: Set<String> = emptySet(),
    val enrollments: Map<String, Enrollment> = emptyMap(),
    val completionIds: Set<String> = emptySet(),
    val completionKeys: Set<Pair<String, String>> = emptySet(),
)

data class ImportPlan(
    val newWorkouts: List<LibraryWorkout> = emptyList(),
    val replacedWorkouts: List<LibraryWorkout> = emptyList(),
    val newPrograms: List<Program> = emptyList(),
    val replacedPrograms: List<Program> = emptyList(),
    val results: List<TrainingResult> = emptyList(),
    val enrollments: List<Enrollment> = emptyList(),
    val completions: List<SessionCompletion> = emptyList(),
    val profile: LocalProfile? = null,
    val settings: JsonObject? = null,
    /** User movements from the file that this device doesn't have yet; inserted before workouts and results. */
    val movements: List<CatalogMovement> = emptyList(),
    val conflicts: List<ImportConflict> = emptyList(),
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    /** Results/progress present in the file but excluded because "Include results" is off. */
    val availableResults: Int = 0,
    val skipped: Int = 0,
) {
    val writes: Int
        get() =
            newWorkouts.size + replacedWorkouts.size + newPrograms.size + replacedPrograms.size + results.size +
                enrollments.size + completions.size + (if (profile != null) 1 else 0) + (if (settings != null) 1 else 0) +
                movements.size

    val canImport: Boolean get() = errors.isEmpty() && writes > 0
}

object ImportPlanner {
    private val safeId = Regex("[A-Za-z0-9_-]{1,90}")

    fun plan(
        envelope: ExchangeEnvelope,
        existing: ExistingData,
        converter: ExchangeConverter,
        choices: Map<String, ConflictChoice> = emptyMap(),
        includeResults: Boolean = false,
        now: Long = System.currentTimeMillis(),
        newId: () -> String = { java.util.UUID.randomUUID().toString() },
    ): ImportPlan {
        val contents = envelope.contents
        val limitErrors =
            listOfNotNull(
                "This file has ${contents.workouts.size} workouts; the limit is ${ExchangeLimits.MAX_WORKOUTS} per import."
                    .takeIf { contents.workouts.size > ExchangeLimits.MAX_WORKOUTS },
                "This file has ${contents.programs.size} programs; the limit is ${ExchangeLimits.MAX_PROGRAMS} per import."
                    .takeIf { contents.programs.size > ExchangeLimits.MAX_PROGRAMS },
                "This file has ${contents.results.size} results; the limit is ${ExchangeLimits.MAX_RESULTS}."
                    .takeIf { contents.results.size > ExchangeLimits.MAX_RESULTS },
                "This file has ${contents.movements.size} custom movements; the limit is ${ExchangeLimits.MAX_MOVEMENTS}."
                    .takeIf { contents.movements.size > ExchangeLimits.MAX_MOVEMENTS },
                "Workout ids must be unique within the file."
                    .takeIf { contents.workouts.map { it.id }.distinct().size != contents.workouts.size },
                "Program ids must be unique within the file."
                    .takeIf { contents.programs.map { it.id }.distinct().size != contents.programs.size },
            )
        if (limitErrors.isNotEmpty()) return ImportPlan(errors = limitErrors)

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val conflicts = mutableListOf<ImportConflict>()
        // Movements already on the device win; only new, valid user movements are added (and kept by undo).
        val fileMovements = contents.movements.mapNotNull(ExchangeMovements::sanitize).distinctBy { it.key }
        if (fileMovements.size < contents.movements.size) {
            warnings += "${contents.movements.size - fileMovements.size} custom movement(s) were skipped because they are invalid."
        }
        val newMovements = fileMovements.filter { converter.resolver.movement(it.key) == null }
        val fileConverter = converter.withMovements(newMovements)
        val newWorkouts = mutableListOf<LibraryWorkout>()
        val replacedWorkouts = mutableListOf<LibraryWorkout>()
        val refs = mutableMapOf<String, String>()
        var skipped = 0
        val namesToIds = existing.workouts.values.groupBy { it.name.trim().lowercase() }.mapValues { it.value.first().id }

        contents.workouts.forEach { source ->
            val finalId =
                when {
                    source.id.startsWith("custom-") && source.id.matches(safeId) -> source.id
                    source.id.matches(safeId) -> "custom-${source.id}"
                    else -> "custom-${newId()}"
                }
            val converted =
                try {
                    fileConverter.workout(source, finalId, "CUSTOM")
                } catch (error: ExchangeException) {
                    errors += error.message.orEmpty()
                    return@forEach
                }
            warnings += converted.warnings
            val workout = converted.workout
            val sameId = existing.workouts[finalId]
            val sameName = namesToIds[workout.name.trim().lowercase()]?.takeIf { it != finalId }
            val conflict =
                when {
                    sameId != null && sameId == workout -> {
                        refs[source.id] = finalId
                        skipped++
                        return@forEach
                    }
                    sameId != null ->
                        ImportConflict(
                            "workout:${source.id}",
                            ConflictKind.SAME_ID,
                            workout.name,
                            finalId,
                            finalId in existing.customWorkoutIds,
                            ConflictChoice.SKIP,
                        )
                    sameName != null ->
                        ImportConflict(
                            "workout:${source.id}",
                            ConflictKind.SAME_NAME,
                            workout.name,
                            sameName,
                            sameName in existing.customWorkoutIds,
                            ConflictChoice.COPY,
                        )
                    else -> null
                }
            if (conflict == null) {
                newWorkouts += workout
                refs[source.id] = finalId
                return@forEach
            }
            conflicts += conflict
            when (choices[conflict.key]?.takeIf { it != ConflictChoice.REPLACE || conflict.replaceAllowed } ?: conflict.default) {
                ConflictChoice.SKIP -> {
                    refs[source.id] = conflict.existingId
                    skipped++
                }
                ConflictChoice.COPY -> {
                    val copy = workout.copy(id = "custom-${newId()}")
                    newWorkouts += copy
                    refs[source.id] = copy.id
                }
                ConflictChoice.REPLACE -> {
                    replacedWorkouts += workout.copy(id = conflict.existingId)
                    refs[source.id] = conflict.existingId
                }
            }
        }

        val workoutRef: (String) -> String? = { ref -> refs[ref] ?: ref.takeIf { it in existing.workouts } }
        val newPrograms = mutableListOf<Program>()
        val replacedPrograms = mutableListOf<Program>()
        val programRefs = mutableMapOf<String, String>()
        val sessionRefs = mutableMapOf<Pair<String, String>, String>()
        val sessionOwners = existing.sessionOwners.toMutableMap()
        val programNames = existing.programs.values.groupBy { it.name.trim().lowercase() }.mapValues { it.value.first() }

        fun preservesExistingProgress(program: Program): Boolean =
            existing.enrollments.values
                .filter { it.programId == program.id }
                .all { enrollment ->
                    ProgramSchedule.replacementPreservesProgress(
                        program,
                        enrollment,
                        existing.completionKeys.filter { it.first == enrollment.id }.map { it.second },
                    )
                }

        fun rememberSessionRefs(
            source: ExchangeProgram,
            target: Program,
        ) {
            val bySlot = target.sessions.associateBy { it.week to it.index }
            source.sessions.forEach { exchangeSession ->
                val sourceId = exchangeSession.id ?: return@forEach
                bySlot[exchangeSession.week to exchangeSession.index]?.let { targetSession ->
                    sessionRefs[source.id to sourceId] = targetSession.id
                }
            }
            target.sessions.forEach { sessionOwners[it.id] = target.id }
        }

        val reviewedDefault = envelope.metadata?.reviewed ?: true
        contents.programs.forEach { source ->
            val fileId = if (source.id.matches(safeId)) source.id else newId()

            fun build(
                id: String,
                positional: Boolean,
            ): Program? {
                val fileSessionIds = source.sessions.mapNotNull { it.id }
                return try {
                    fileConverter.program(
                        source,
                        id,
                        ProgramSource.IMPORTED,
                        source.reviewed ?: reviewedDefault,
                        now,
                        sessionId = { session ->
                            val given = session.id
                            val owner = given?.let(sessionOwners::get)
                            if (!positional && given != null && given.matches(safeId) && fileSessionIds.count { it == given } == 1 &&
                                (owner == null || owner == id)
                            ) {
                                given
                            } else {
                                "$id-w${session.week}-s${session.index}"
                            }
                        },
                        workoutRef = workoutRef,
                    )
                } catch (error: ExchangeException) {
                    errors += error.message.orEmpty()
                    null
                }
            }
            val candidate = build(fileId, positional = false) ?: return@forEach
            val sameId = existing.programs[fileId]
            val sameName = programNames[candidate.name.trim().lowercase()]?.takeIf { it.id != fileId }
            val conflict =
                when {
                    sameId != null && sameId.copy(createdAt = 0, updatedAt = 0, source = ProgramSource.IMPORTED) ==
                        candidate.copy(createdAt = 0, updatedAt = 0) -> {
                        programRefs[source.id] = fileId
                        rememberSessionRefs(source, sameId)
                        skipped++
                        return@forEach
                    }
                    sameId != null ->
                        ImportConflict(
                            "program:${source.id}",
                            ConflictKind.SAME_ID,
                            candidate.name,
                            fileId,
                            sameId.source != ProgramSource.BUILT_IN && preservesExistingProgress(candidate),
                            ConflictChoice.SKIP,
                        )
                    sameName != null ->
                        ImportConflict(
                            "program:${source.id}",
                            ConflictKind.SAME_NAME,
                            candidate.name,
                            sameName.id,
                            sameName.source != ProgramSource.BUILT_IN,
                            ConflictChoice.COPY,
                        )
                    else -> null
                }
            if (conflict == null) {
                newPrograms += candidate
                programRefs[source.id] = fileId
                rememberSessionRefs(source, candidate)
                return@forEach
            }
            conflicts += conflict
            when (choices[conflict.key]?.takeIf { it != ConflictChoice.REPLACE || conflict.replaceAllowed } ?: conflict.default) {
                ConflictChoice.SKIP -> {
                    programRefs[source.id] = conflict.existingId
                    existing.programs[conflict.existingId]?.let { rememberSessionRefs(source, it) }
                    skipped++
                }
                ConflictChoice.COPY ->
                    build(newId(), positional = true)?.let {
                        newPrograms += it
                        programRefs[source.id] = it.id
                        rememberSessionRefs(source, it)
                    }
                ConflictChoice.REPLACE ->
                    build(conflict.existingId, positional = false)?.let {
                        if (preservesExistingProgress(it)) {
                            replacedPrograms += it.copy(createdAt = existing.programs[conflict.existingId]?.createdAt ?: now)
                            rememberSessionRefs(source, it)
                        } else {
                            warnings +=
                                "Program ${candidate.name} was not replaced because existing progress uses sessions " +
                                "that would be removed."
                            existing.programs[conflict.existingId]?.let { current ->
                                rememberSessionRefs(source, current)
                            }
                            skipped++
                        }
                        programRefs[source.id] = conflict.existingId
                    }
            }
        }

        val progressCount = contents.results.size + contents.enrollments.size + contents.sessionCompletions.size
        var results = emptyList<TrainingResult>()
        var enrollments = emptyList<Enrollment>()
        var completions = emptyList<SessionCompletion>()
        if (includeResults) {
            results =
                contents.results.filter { it.id !in existing.resultIds }.mapNotNull { result ->
                    val unknownMovement =
                        result.workout.blocks.any { block ->
                            block.items.any {
                                ExchangeMovements.isUser(it.movement) && fileConverter.resolver.movement(it.movement) == null
                            }
                        }
                    if (unknownMovement) warnings += "Some results use custom movements that aren't in this file or on this device."
                    try {
                        ScoreRules.validate(result, checkFutureDate = false)
                        result
                    } catch (error: IllegalArgumentException) {
                        errors += "Result \"${ExchangeText.clean(result.workout.name, 80)}\" on ${result.date}: ${error.message}"
                        null
                    }
                }
            val finalPrograms =
                (existing.programs + (newPrograms + replacedPrograms).associateBy { it.id }).toMutableMap()
            val programIds = finalPrograms.keys

            fun remapSessionId(
                sourceProgramId: String,
                sourceSessionId: String,
            ): String {
                sessionRefs[sourceProgramId to sourceSessionId]?.let { return it }
                val repeated =
                    sessionRefs
                        .entries
                        .asSequence()
                        .filter { it.key.first == sourceProgramId && sourceSessionId.endsWith("--${it.key.second}") }
                        .sortedByDescending { it.key.second.length }
                        .firstOrNull()
                return repeated?.let {
                    sourceSessionId.dropLast(it.key.second.length) + it.value
                } ?: sourceSessionId
            }

            enrollments =
                contents.enrollments.filter { it.id !in existing.enrollmentIds }.mapNotNull { enrollment ->
                    val programId = programRefs[enrollment.programId] ?: enrollment.programId
                    val adjusted =
                        enrollment.copy(
                            programId = programId,
                            adjustments =
                                enrollment.adjustments.map { adjustment ->
                                    adjustment.copy(
                                        programSessionId =
                                            adjustment.programSessionId?.let {
                                                remapSessionId(enrollment.programId, it)
                                            },
                                        workoutId = adjustment.workoutId?.let { workoutRef(it) ?: it },
                                    )
                                },
                        )
                    val program = finalPrograms[programId]
                    if (programId !in programIds || program == null) {
                        warnings += "A program enrollment was skipped because its program is missing."
                        null
                    } else {
                        try {
                            ProgramSchedule.validate(program, adjusted)
                            adjusted
                        } catch (error: IllegalArgumentException) {
                            warnings += "A program enrollment was skipped because its schedule is invalid: ${error.message}"
                            null
                        }
                    }
                }
            val enrollmentIds = existing.enrollmentIds + enrollments.map { it.id }
            val sourceEnrollmentPrograms = contents.enrollments.associate { it.id to it.programId }
            val importedEnrollments = enrollments.associateBy { it.id }
            val completionCandidates =
                contents.sessionCompletions
                    .asSequence()
                    .filter { it.id !in existing.completionIds && it.enrollmentId in enrollmentIds }
                    .map { completion ->
                        val sourceProgramId = sourceEnrollmentPrograms[completion.enrollmentId]
                        val remapped =
                            if (sourceProgramId == null) {
                                completion
                            } else {
                                completion.copy(
                                    programSessionId = remapSessionId(sourceProgramId, completion.programSessionId),
                                )
                            }
                        remapped.copy(
                            performedWorkoutId = remapped.performedWorkoutId?.let { workoutRef(it) ?: it },
                        )
                    }.toList()
            val acceptedCompletionKeys = existing.completionKeys.toMutableSet()
            completions =
                completionCandidates.filter { completion ->
                    val completionKey = completion.enrollmentId to completion.programSessionId
                    if (completionKey in acceptedCompletionKeys) return@filter false
                    val importedEnrollment = importedEnrollments[completion.enrollmentId]
                    val enrollment =
                        importedEnrollment
                            ?: existing.enrollments[completion.enrollmentId]
                            ?: return@filter false
                    if (importedEnrollment == null) {
                        val sourceProgramId = sourceEnrollmentPrograms[completion.enrollmentId]
                        if (sourceProgramId != null && (programRefs[sourceProgramId] ?: sourceProgramId) != enrollment.programId) {
                            return@filter false
                        }
                    }
                    val program = finalPrograms[enrollment.programId] ?: return@filter false
                    val valid =
                        runCatching {
                            ProgramSchedule.scheduled(program, enrollment).any {
                                it.id == completion.programSessionId
                            }
                        }.getOrDefault(false)
                    if (valid) acceptedCompletionKeys += completionKey
                    valid
                }
            val rejectedCompletions = completionCandidates.size - completions.size
            if (rejectedCompletions > 0) {
                warnings += "$rejectedCompletions program completion(s) were skipped because the enrollment or session no longer matches."
            }
        }
        val profile = contents.profile?.takeIf { includeResults }
        val settings = contents.settings?.takeIf { includeResults }
        val plan =
            ImportPlan(
                newWorkouts = newWorkouts,
                replacedWorkouts = replacedWorkouts,
                newPrograms = newPrograms,
                replacedPrograms = replacedPrograms,
                results = results,
                enrollments = enrollments,
                completions = completions,
                profile = profile,
                settings = settings,
                movements = newMovements,
                conflicts = conflicts,
                errors = errors,
                warnings = warnings.distinct(),
                availableResults =
                    if (includeResults) {
                        0
                    } else {
                        progressCount + (if (contents.profile != null) 1 else 0) + (if (contents.settings != null) 1 else 0)
                    },
                skipped = skipped,
            )
        return if (errors.isEmpty() && plan.writes == 0 && plan.availableResults == 0 && skipped == 0) {
            plan.copy(errors = listOf("Nothing to import: the file has no workouts or programs."))
        } else {
            plan
        }
    }
}

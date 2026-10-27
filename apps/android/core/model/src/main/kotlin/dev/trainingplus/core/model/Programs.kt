package dev.trainingplus.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ProgramDiscipline { RUNNING, GYMNASTICS, HYROX, STRENGTH, HYBRID, OTHER }

@Serializable
enum class ProgramLevel { BEGINNER, INTERMEDIATE, ADVANCED }

@Serializable
enum class ProgramSource { BUILT_IN, USER, IMPORTED }

@Serializable
enum class EnrollmentStatus { ACTIVE, PAUSED, COMPLETED, ABANDONED }

/** One slot (week, index) of a program. A null [workoutId] is a rest / note-only slot. */
@Serializable
data class ProgramSession(
    val id: String,
    val week: Int,
    val index: Int,
    val workoutId: String? = null,
    val title: String? = null,
    val notes: String? = null,
    /** ISO day of week, 1 = Monday … 7 = Sunday. */
    val suggestedDay: Int? = null,
) {
    val rest: Boolean get() = workoutId == null
}

/** A multi-week plan. Sessions reference library or custom workouts by id and never copy their content. */
@Serializable
data class Program(
    val id: String,
    val name: String,
    val description: String = "",
    val discipline: ProgramDiscipline,
    val level: ProgramLevel,
    val weeks: Int,
    val sessionsPerWeek: Int,
    val source: ProgramSource,
    val sessions: List<ProgramSession>,
    /** False for seeded content that a coach has not reviewed yet. */
    val reviewed: Boolean = true,
    /** Saved from the builder with empty slots; cannot be started until finished. */
    val draft: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

@Serializable
data class Enrollment(
    val id: String,
    val programId: String,
    /** ISO local date. */
    val startDate: String,
    val status: EnrollmentStatus,
    val isPrimary: Boolean,
    val createdAt: Long = 0,
)

@Serializable
data class SessionCompletion(
    val id: String,
    val enrollmentId: String,
    val programSessionId: String,
    val resultId: String? = null,
    val completedAt: Long,
    val skipped: Boolean = false,
)

/** Carried by a log draft started from a program so saving the result completes the session. */
@Serializable
data class ProgramContext(
    val enrollmentId: String,
    val programSessionId: String,
)

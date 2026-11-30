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

@Serializable
enum class ProgramScheduleMode { CALENDAR, FLEXIBLE_WEEK, ROLLING_SEQUENCE }

/** A prescription-level target. It deliberately does not depend on the movement catalogue or strength history. */
@Serializable
enum class ProgramTargetMetric {
    DISTANCE_M,
    DURATION_SEC,
    REPETITIONS,
    LOAD_KG,
    CALORIES,
    POWER_W,
    HEART_RATE,
    RPE,
    PERCENT,
    SESSIONS,
}

@Serializable
enum class ProgramTargetComparison { AT_LEAST, AT_MOST, EXACTLY, BETWEEN }

@Serializable
data class ProgramTarget(
    val metric: ProgramTargetMetric,
    val value: Double,
    val comparison: ProgramTargetComparison = ProgramTargetComparison.AT_LEAST,
    val upperValue: Double? = null,
    val label: String? = null,
)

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
    /** Optional prescriptions shown separately from free-form notes. */
    val targets: List<ProgramTarget> = emptyList(),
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
    /** CALENDAR preserves the original start-date/suggested-day behavior. */
    val scheduleMode: ProgramScheduleMode = ProgramScheduleMode.CALENDAR,
    /** Used by ROLLING_SEQUENCE; calendar and flexible schedules ignore it. */
    val restDaysBetweenSessions: Int = 0,
    /** Outcome targets for the whole program; an empty list is the legacy-compatible form. */
    val targets: List<ProgramTarget> = emptyList(),
)

@Serializable
enum class EnrollmentAdjustmentType {
    RESCHEDULE,
    MOVE,
    SWAP_WORKOUT,
    REPEAT_WEEK,
    RECOVERY_WEEK,
}

/**
 * One enrollment-local, reversible schedule change. The original program remains immutable, which keeps shares and
 * other enrollments stable.
 */
@Serializable
data class EnrollmentAdjustment(
    val id: String,
    val type: EnrollmentAdjustmentType,
    val createdAt: Long,
    val programSessionId: String? = null,
    /** ISO local date, shifted with the enrollment when a pause is resumed. */
    val scheduledDate: String? = null,
    val targetWeek: Int? = null,
    val targetIndex: Int? = null,
    val workoutId: String? = null,
    val sourceWeek: Int? = null,
    val insertAfterWeek: Int? = null,
    val notes: String? = null,
    /** Existing pause-day shift when an absolute reschedule date was picked. */
    val scheduleShiftDaysAtCreation: Int = 0,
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
    /** Epoch millis for an active pause. Resuming shifts pending dates by the elapsed local days. */
    val pausedAt: Long? = null,
    /** Accumulated local-day shift applied to dates in this enrollment's remaining schedule. */
    val scheduleShiftDays: Int = 0,
    val adjustments: List<EnrollmentAdjustment> = emptyList(),
    val updatedAt: Long = 0,
)

@Serializable
enum class SessionCompletionStatus { COMPLETED, MODIFIED, SKIPPED, MISSED }

@Serializable
data class SessionCompletion(
    val id: String,
    val enrollmentId: String,
    val programSessionId: String,
    val resultId: String? = null,
    val completedAt: Long,
    val skipped: Boolean = false,
    /** [skipped] remains serialized for old backups and is normalized into [status]. */
    val status: SessionCompletionStatus =
        if (skipped) SessionCompletionStatus.SKIPPED else SessionCompletionStatus.COMPLETED,
    /** The actual workout when it differed from the program occurrence. */
    val performedWorkoutId: String? = null,
    val notes: String? = null,
)

/** Carried by a log draft started from a program so saving the result completes the session. */
@Serializable
data class ProgramContext(
    val enrollmentId: String,
    val programSessionId: String,
)

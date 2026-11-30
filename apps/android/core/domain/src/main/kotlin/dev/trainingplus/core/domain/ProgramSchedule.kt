package dev.trainingplus.core.domain

import dev.trainingplus.core.model.Enrollment
import dev.trainingplus.core.model.EnrollmentAdjustment
import dev.trainingplus.core.model.EnrollmentAdjustmentType
import dev.trainingplus.core.model.EnrollmentStatus
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramScheduleMode
import dev.trainingplus.core.model.ProgramSession
import dev.trainingplus.core.model.ProgramTarget
import dev.trainingplus.core.model.ProgramTargetComparison
import dev.trainingplus.core.model.ProgramTargetMetric
import dev.trainingplus.core.model.SessionCompletion
import dev.trainingplus.core.model.SessionCompletionStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** What Home shows for an enrollment on a given day. */
sealed interface TodayPlan {
    data class Workout(
        val session: ProgramSession,
        val plannedWeek: Int,
        val behind: Boolean,
        val timing: SessionTiming = SessionTiming.TODAY,
        val recovery: Boolean = false,
    ) : TodayPlan

    data class RestDay(val next: ProgramSession, val nextDate: LocalDate) : TodayPlan

    data class NotStarted(val first: ProgramSession, val startDate: LocalDate) : TodayPlan

    data object Paused : TodayPlan

    data object Completed : TodayPlan

    data object Inactive : TodayPlan
}

enum class SessionTiming { TODAY, TOMORROW, NEXT_SESSION }

data class ProgramProgress(val done: Int, val total: Int) {
    /** Completed or modified sessions over non-rest sessions, rounded down. */
    val percent: Int get() = if (total == 0) 0 else done * 100 / total
}

/**
 * One materialized occurrence. Repeated/recovery weeks get stable synthetic ids while ordinary occurrences retain the
 * original [ProgramSession.id].
 */
data class ScheduledProgramSession(
    val session: ProgramSession,
    val sourceSessionId: String,
    val recovery: Boolean = false,
    val scheduledDate: LocalDate? = null,
    val adjustmentId: String? = null,
    val scheduleShiftDaysAtCreation: Int = 0,
) {
    val id: String get() = session.id
}

object ProgramSchedule {
    val order: Comparator<ProgramSession> = compareBy({ it.week }, { it.index })

    fun ordered(program: Program): List<ProgramSession> = program.sessions.sortedWith(order)

    /** Applies only enrollment-local changes; the source program is never rewritten. */
    fun scheduled(
        program: Program,
        enrollment: Enrollment,
    ): List<ScheduledProgramSession> =
        applyAdjustments(
            ordered(program).map {
                ScheduledProgramSession(it, sourceSessionId = it.id)
            },
            program,
            enrollment.adjustments,
        )

    fun progress(
        program: Program,
        completions: List<SessionCompletion>,
    ): ProgramProgress = progress(ordered(program), completions)

    fun progress(
        program: Program,
        enrollment: Enrollment,
        completions: List<SessionCompletion>,
    ): ProgramProgress = progress(scheduled(program, enrollment).map { it.session }, completions)

    private fun progress(
        sessions: List<ProgramSession>,
        completions: List<SessionCompletion>,
    ): ProgramProgress {
        val trained = sessions.filterNot { it.rest }.map { it.id }.toSet()
        val done =
            completions
                .filter { it.countsAsDone && it.programSessionId in trained }
                .map { it.programSessionId }
                .toSet()
        return ProgramProgress(done.size, trained.size)
    }

    /** The first non-rest session that is neither completed, modified, skipped nor missed. */
    fun next(
        program: Program,
        completions: List<SessionCompletion>,
    ): ProgramSession? = next(ordered(program), completions)

    fun next(
        program: Program,
        enrollment: Enrollment,
        completions: List<SessionCompletion>,
    ): ScheduledProgramSession? {
        val handled = completions.map { it.programSessionId }.toSet()
        return scheduled(program, enrollment).firstOrNull { !it.session.rest && it.id !in handled }
    }

    /** The one original week represented by a materialized UI week, or null when a move mixed source weeks. */
    fun singleSourceWeek(
        program: Program,
        sessions: List<ScheduledProgramSession>,
    ): Int? =
        sessions.mapNotNull { occurrence ->
            program.sessions.firstOrNull { it.id == occurrence.sourceSessionId }?.week
        }.toSet().singleOrNull()

    private fun next(
        sessions: List<ProgramSession>,
        completions: List<SessionCompletion>,
    ): ProgramSession? {
        val handled = completions.map { it.programSessionId }.toSet()
        return sessions.firstOrNull { !it.rest && it.id !in handled }
    }

    fun isFinished(
        program: Program,
        completions: List<SessionCompletion>,
    ): Boolean = program.sessions.any { !it.rest } && next(program, completions) == null

    fun isFinished(
        program: Program,
        enrollment: Enrollment,
        completions: List<SessionCompletion>,
    ): Boolean = scheduled(program, enrollment).any { !it.session.rest } && next(program, enrollment, completions) == null

    /** 1-based planned week for [today]; 0 before the start date. */
    fun plannedWeek(
        startDate: LocalDate,
        today: LocalDate,
    ): Int {
        val days = ChronoUnit.DAYS.between(startDate, today)
        return if (days < 0) 0 else (days / 7).toInt() + 1
    }

    fun today(
        program: Program,
        enrollment: Enrollment,
        completions: List<SessionCompletion>,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): TodayPlan {
        when (enrollment.status) {
            EnrollmentStatus.PAUSED -> return TodayPlan.Paused
            EnrollmentStatus.COMPLETED -> return TodayPlan.Completed
            EnrollmentStatus.ABANDONED -> return TodayPlan.Inactive
            EnrollmentStatus.ACTIVE -> Unit
        }
        val next = next(program, enrollment, completions) ?: return TodayPlan.Completed
        val start = LocalDate.parse(enrollment.startDate).plusDays(enrollment.scheduleShiftDays.toLong())
        if (today < start) return TodayPlan.NotStarted(next.session, start)
        val dates = scheduledDates(program, enrollment, completions, zone)
        val nextDate = dates[next.id] ?: sessionDate(start, next.session)
        val week = plannedWeek(start, today)
        val completedToday =
            completions.any { completion ->
                if (!completion.countsAsDone) {
                    false
                } else {
                    val planned = dates[completion.programSessionId]
                    planned == today ||
                        (
                            completion.completedAt > 0 &&
                                Instant.ofEpochMilli(completion.completedAt).atZone(zone).toLocalDate() == today
                        )
                }
            }
        val behind =
            next.session.week < week ||
                (program.scheduleMode != ProgramScheduleMode.FLEXIBLE_WEEK && nextDate < today)
        if (completedToday) {
            val timing =
                when (nextDate) {
                    today.plusDays(1) -> SessionTiming.TOMORROW
                    else -> SessionTiming.NEXT_SESSION
                }
            return TodayPlan.Workout(next.session, week, behind, timing, next.recovery)
        }
        if (nextDate > today) return TodayPlan.RestDay(next.session, nextDate)
        return TodayPlan.Workout(next.session, week, behind, recovery = next.recovery)
    }

    fun scheduledDate(
        program: Program,
        enrollment: Enrollment,
        occurrence: ScheduledProgramSession,
        completions: List<SessionCompletion>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): LocalDate =
        scheduledDates(program, enrollment, completions, zone)[occurrence.id] ?: sessionDate(
            LocalDate.parse(enrollment.startDate).plusDays(enrollment.scheduleShiftDays.toLong()),
            occurrence.session,
        )

    /** The first day of the session's week, moved to its suggested weekday when set. Legacy calendar calculation. */
    fun sessionDate(
        startDate: LocalDate,
        session: ProgramSession,
    ): LocalDate {
        val weekStart = startDate.plusWeeks((session.week - 1).toLong())
        val day = session.suggestedDay ?: return weekStart
        val offset = Math.floorMod(day - weekStart.dayOfWeek.value, 7)
        return weekStart.plusDays(offset.toLong())
    }

    /**
     * Shifts an active enrollment's remaining calendar once. Called with the pause/resume instants by persistence/UI code.
     */
    fun pauseShiftDays(
        pausedAt: Long,
        resumedAt: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Int {
        val pausedDate = Instant.ofEpochMilli(pausedAt).atZone(zone).toLocalDate()
        val resumedDate = Instant.ofEpochMilli(resumedAt).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(pausedDate, resumedDate).coerceAtLeast(0).toInt()
    }

    fun addAdjustment(
        enrollment: Enrollment,
        program: Program,
        adjustment: EnrollmentAdjustment,
    ): Enrollment {
        val withBaseline =
            if (adjustment.type == EnrollmentAdjustmentType.RESCHEDULE) {
                adjustment.copy(scheduleShiftDaysAtCreation = enrollment.scheduleShiftDays)
            } else {
                adjustment
            }
        validateAdjustment(program, enrollment, withBaseline)
        return enrollment.copy(adjustments = enrollment.adjustments + withBaseline)
    }

    /**
     * Safely restores the previous plan by removing only the latest adjustment. Completed occurrences are not allowed
     * to disappear from the schedule, so their last change must remain until the completion is explicitly undone.
     */
    fun undoLastAdjustment(
        enrollment: Enrollment,
        completions: List<SessionCompletion>,
    ): Enrollment {
        val last = enrollment.adjustments.lastOrNull() ?: error("There is no schedule change to undo.")
        val affects =
            when (last.type) {
                EnrollmentAdjustmentType.REPEAT_WEEK,
                EnrollmentAdjustmentType.RECOVERY_WEEK,
                EnrollmentAdjustmentType.MOVE,
                -> completions.isNotEmpty()
                else -> completions.any { it.programSessionId == last.programSessionId }
            }
        check(!affects) { "Undo this session's completion before undoing the schedule change." }
        return enrollment.copy(adjustments = enrollment.adjustments.dropLast(1))
    }

    /** Structural rules shared by the builder, seeding and import. */
    fun validate(program: Program) {
        require(program.name.trim().length in 1..80) { "Program name must be 1-80 characters." }
        require(program.description.length <= 2000) { "Program description must be at most 2000 characters." }
        require(program.weeks in 1..52) { "Programs last 1-52 weeks." }
        require(program.sessionsPerWeek in 1..7) { "Programs have 1-7 sessions per week." }
        require(program.restDaysBetweenSessions in 0..14) { "Rest between rolling sessions must be 0-14 days." }
        require(program.targets.size <= 8) { "Programs can have at most 8 structured targets." }
        program.targets.forEach(::validateTarget)
        require(program.sessions.size <= program.weeks * program.sessionsPerWeek) { "Too many sessions for the program size." }
        require(program.sessions.map { it.id }.distinct().size == program.sessions.size) { "Duplicate session ids." }
        require(program.sessions.map { it.week to it.index }.distinct().size == program.sessions.size) {
            "Each week/session slot can only be used once."
        }
        program.sessions.forEach {
            require(it.week in 1..program.weeks) { "Session week ${it.week} is outside 1-${program.weeks}." }
            require(it.index in 1..program.sessionsPerWeek) { "Session ${it.index} is outside 1-${program.sessionsPerWeek}." }
            require(it.suggestedDay == null || it.suggestedDay in 1..7) { "Suggested day must be 1-7." }
            require((it.title?.length ?: 0) <= 80) { "Session titles must be at most 80 characters." }
            require((it.notes?.length ?: 0) <= 500) { "Session notes must be at most 500 characters." }
            require(it.targets.size <= 8) { "Sessions can have at most 8 structured targets." }
            it.targets.forEach(::validateTarget)
        }
        if (!program.draft) require(program.sessions.any { !it.rest }) { "Add at least one workout to the program." }
    }

    fun validate(
        program: Program,
        enrollment: Enrollment,
    ) {
        require(runCatching { LocalDate.parse(enrollment.startDate) }.isSuccess) { "Enrollment start date is invalid." }
        require(enrollment.scheduleShiftDays in 0..3650) { "Enrollment schedule shift must be 0-3650 days." }
        require(enrollment.adjustments.map { it.id }.distinct().size == enrollment.adjustments.size) {
            "Duplicate enrollment adjustment ids."
        }
        var partial = enrollment.copy(adjustments = emptyList())
        enrollment.adjustments.forEach { adjustment ->
            validateAdjustment(program, partial, adjustment)
            partial = partial.copy(adjustments = partial.adjustments + adjustment)
        }
    }

    fun replacementPreservesProgress(
        program: Program,
        enrollment: Enrollment,
        completedSessionIds: Collection<String>,
    ): Boolean =
        runCatching {
            validate(program, enrollment)
            scheduled(program, enrollment).map { it.id }.toSet().containsAll(completedSessionIds) &&
                (
                    enrollment.status != EnrollmentStatus.COMPLETED ||
                        isFinished(
                            program,
                            enrollment,
                            completedSessionIds.mapIndexed { index, id ->
                                SessionCompletion("preserve-$index", enrollment.id, id, completedAt = 0)
                            },
                        )
                )
        }.getOrDefault(false)

    /** Empty (unplanned) slots, used by the builder to warn before saving. */
    fun emptySlots(program: Program): List<Pair<Int, Int>> {
        val used = program.sessions.map { it.week to it.index }.toSet()
        return (1..program.weeks).flatMap { week -> (1..program.sessionsPerWeek).map { week to it } }.filterNot { it in used }
    }

    private val SessionCompletion.countsAsDone: Boolean
        get() =
            !skipped &&
                when (status) {
                    SessionCompletionStatus.COMPLETED, SessionCompletionStatus.MODIFIED -> true
                    SessionCompletionStatus.SKIPPED, SessionCompletionStatus.MISSED -> false
                }

    private fun scheduledDates(
        program: Program,
        enrollment: Enrollment,
        completions: List<SessionCompletion>,
        zone: ZoneId,
    ): Map<String, LocalDate> {
        val occurrences = scheduled(program, enrollment)
        val shiftedStart = LocalDate.parse(enrollment.startDate).plusDays(enrollment.scheduleShiftDays.toLong())
        val byId = completions.associateBy { it.programSessionId }
        val dates = mutableMapOf<String, LocalDate>()
        var previousTrainingDate: LocalDate? = null
        var previousTrainingId: String? = null
        occurrences.forEach { occurrence ->
            val session = occurrence.session
            val explicit =
                occurrence.scheduledDate?.plusDays(
                    (enrollment.scheduleShiftDays - occurrence.scheduleShiftDaysAtCreation).coerceAtLeast(0).toLong(),
                )
            val planned =
                explicit
                    ?: when (program.scheduleMode) {
                        ProgramScheduleMode.CALENDAR -> sessionDate(shiftedStart, session)
                        ProgramScheduleMode.FLEXIBLE_WEEK -> shiftedStart.plusWeeks((session.week - 1).toLong())
                        ProgramScheduleMode.ROLLING_SEQUENCE ->
                            if (session.rest) {
                                previousTrainingDate ?: shiftedStart
                            } else {
                                val priorCompleted =
                                    previousTrainingId?.let { id ->
                                        byId[id]?.takeIf { it.completedAt > 0 && it.countsAsDone }?.let {
                                            Instant.ofEpochMilli(it.completedAt).atZone(zone).toLocalDate()
                                        }
                                    }
                                maxOf(
                                    previousTrainingDate?.plusDays(program.restDaysBetweenSessions.toLong()) ?: shiftedStart,
                                    priorCompleted?.plusDays(program.restDaysBetweenSessions.toLong()) ?: LocalDate.MIN,
                                )
                            }
                    }
            dates[session.id] = planned
            if (!session.rest) {
                previousTrainingDate = planned
                previousTrainingId = session.id
            }
        }
        return dates
    }

    private fun applyAdjustments(
        initial: List<ScheduledProgramSession>,
        program: Program,
        adjustments: List<EnrollmentAdjustment>,
    ): List<ScheduledProgramSession> {
        val sessions = initial.toMutableList()
        adjustments.forEach { adjustment ->
            when (adjustment.type) {
                EnrollmentAdjustmentType.RESCHEDULE -> {
                    val index = sessions.indexOfFirst { it.id == adjustment.programSessionId }
                    require(index >= 0) { "Reschedule refers to a session that is not in the enrollment." }
                    sessions[index] =
                        sessions[index].copy(
                            scheduledDate = LocalDate.parse(requireNotNull(adjustment.scheduledDate)),
                            adjustmentId = adjustment.id,
                            scheduleShiftDaysAtCreation = adjustment.scheduleShiftDaysAtCreation,
                        )
                }
                EnrollmentAdjustmentType.SWAP_WORKOUT -> {
                    val index = sessions.indexOfFirst { it.id == adjustment.programSessionId }
                    require(index >= 0) { "Workout swap refers to a session that is not in the enrollment." }
                    sessions[index] =
                        sessions[index].copy(
                            session =
                                sessions[index].session.copy(
                                    workoutId = requireNotNull(adjustment.workoutId),
                                    title = null,
                                ),
                            adjustmentId = adjustment.id,
                        )
                }
                EnrollmentAdjustmentType.MOVE -> {
                    val index = sessions.indexOfFirst { it.id == adjustment.programSessionId }
                    require(index >= 0) { "Move refers to a session that is not in the enrollment." }
                    val targetWeek = requireNotNull(adjustment.targetWeek)
                    val targetIndex = requireNotNull(adjustment.targetIndex)
                    val moving = sessions[index]
                    val occupantIndex =
                        sessions.indexOfFirst {
                            it.id != moving.id && it.session.week == targetWeek && it.session.index == targetIndex
                        }
                    if (occupantIndex >= 0) {
                        sessions[occupantIndex] =
                            sessions[occupantIndex].copy(
                                session =
                                    sessions[occupantIndex].session.copy(
                                        week = moving.session.week,
                                        index = moving.session.index,
                                    ),
                            )
                    }
                    sessions[index] =
                        moving.copy(
                            session = moving.session.copy(week = targetWeek, index = targetIndex),
                            adjustmentId = adjustment.id,
                        )
                }
                EnrollmentAdjustmentType.REPEAT_WEEK, EnrollmentAdjustmentType.RECOVERY_WEEK -> {
                    val sourceWeek = requireNotNull(adjustment.sourceWeek)
                    val insertAfter = requireNotNull(adjustment.insertAfterWeek)
                    val copies =
                        sessions
                            .filter { occurrence ->
                                occurrence.id == occurrence.sourceSessionId &&
                                    program.sessions.first { it.id == occurrence.sourceSessionId }.week == sourceWeek
                            }.map { occurrence ->
                                val id = repeatedSessionId(adjustment.id, occurrence.sourceSessionId)
                                ScheduledProgramSession(
                                    session = occurrence.session.copy(id = id, week = insertAfter + 1),
                                    sourceSessionId = occurrence.sourceSessionId,
                                    recovery = adjustment.type == EnrollmentAdjustmentType.RECOVERY_WEEK,
                                    adjustmentId = adjustment.id,
                                )
                            }
                    sessions.forEachIndexed { idx, occurrence ->
                        if (occurrence.session.week > insertAfter) {
                            sessions[idx] =
                                occurrence.copy(
                                    session = occurrence.session.copy(week = occurrence.session.week + 1),
                                )
                        }
                    }
                    sessions += copies
                }
            }
        }
        return sessions.sortedWith(
            compareBy<ScheduledProgramSession>({ it.session.week }, { it.session.index }, { it.sourceSessionId }),
        )
    }

    private fun validateAdjustment(
        program: Program,
        enrollment: Enrollment,
        adjustment: EnrollmentAdjustment,
    ) {
        require(adjustment.id.isNotBlank()) { "Schedule change id is required." }
        require(adjustment.createdAt >= 0) { "Schedule change timestamp is invalid." }
        require(adjustment.id.matches(Regex("[A-Za-z0-9_-]{1,90}"))) { "Schedule change id is invalid." }
        require(adjustment.scheduleShiftDaysAtCreation in 0..enrollment.scheduleShiftDays) {
            "Schedule change shift baseline is invalid."
        }
        require((adjustment.notes?.length ?: 0) <= 500) { "Schedule change notes must be at most 500 characters." }
        require(enrollment.adjustments.none { it.id == adjustment.id }) { "Schedule change id is already used." }
        when (adjustment.type) {
            EnrollmentAdjustmentType.RESCHEDULE -> {
                require(!adjustment.programSessionId.isNullOrBlank()) { "Choose a session to reschedule." }
                requireNotNull(adjustment.scheduledDate) { "A reschedule needs a date." }
                require(runCatching { LocalDate.parse(adjustment.scheduledDate) }.isSuccess) { "Reschedule date is invalid." }
                require(scheduled(program, enrollment).any { it.id == adjustment.programSessionId }) {
                    "The session is no longer in this enrollment."
                }
            }
            EnrollmentAdjustmentType.MOVE -> {
                require(!adjustment.programSessionId.isNullOrBlank()) { "Choose a session to move." }
                require(adjustment.targetWeek in 1..104) { "Moved week must be 1-104." }
                require(adjustment.targetIndex in 1..program.sessionsPerWeek) { "Moved session must fit the program week." }
                require(scheduled(program, enrollment).any { it.id == adjustment.programSessionId }) {
                    "The session is no longer in this enrollment."
                }
            }
            EnrollmentAdjustmentType.SWAP_WORKOUT -> {
                require(!adjustment.programSessionId.isNullOrBlank()) { "Choose a session to swap." }
                require(!adjustment.workoutId.isNullOrBlank()) { "Choose a replacement workout." }
                require(scheduled(program, enrollment).any { it.id == adjustment.programSessionId }) {
                    "The session is no longer in this enrollment."
                }
            }
            EnrollmentAdjustmentType.REPEAT_WEEK, EnrollmentAdjustmentType.RECOVERY_WEEK -> {
                val sourceWeek = adjustment.sourceWeek
                val insertAfter = adjustment.insertAfterWeek
                require(sourceWeek != null && sourceWeek in 1..program.weeks) { "Choose a program week to repeat." }
                require(insertAfter != null && insertAfter in 1..103) { "Choose where to insert the week (1-103)." }
                val currentMax = scheduled(program, enrollment).maxOfOrNull { it.session.week } ?: program.weeks
                require(insertAfter <= currentMax) {
                    "The insertion point is outside the enrollment schedule."
                }
                require(currentMax + (if (currentMax > insertAfter) 1 else 0) <= 104) {
                    "This enrollment cannot add another schedule week."
                }
            }
        }
    }

    private fun validateTarget(target: ProgramTarget) {
        require(target.value.isFinite()) { "Target values must be finite." }
        require(target.value > 0) { "Target values must be greater than zero." }
        require((target.label?.length ?: 0) <= 80) { "Target labels must be at most 80 characters." }
        val upper = target.upperValue
        if (target.comparison == ProgramTargetComparison.BETWEEN) {
            require(upper != null && upper.isFinite() && upper >= target.value) {
                "A between target needs an upper value at least as large as its lower value."
            }
        } else {
            require(upper == null) { "Upper target values are only valid for between targets." }
        }
        when (target.metric) {
            ProgramTargetMetric.RPE ->
                require(target.value <= 10 && (upper ?: target.value) <= 10) {
                    "RPE targets must be 1-10."
                }
            ProgramTargetMetric.PERCENT ->
                require(target.value <= 100 && (upper ?: target.value) <= 100) {
                    "Percent targets must be at most 100."
                }
            else -> Unit
        }
    }

    private fun repeatedSessionPrefix(adjustmentId: String) = "${adjustmentId.take(32)}--"

    private fun repeatedSessionId(
        adjustmentId: String,
        sessionId: String,
    ) = repeatedSessionPrefix(adjustmentId) + sessionId.take(90 - repeatedSessionPrefix(adjustmentId).length)
}

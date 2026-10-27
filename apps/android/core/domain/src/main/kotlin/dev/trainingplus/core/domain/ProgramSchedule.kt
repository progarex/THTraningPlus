package dev.trainingplus.core.domain

import dev.trainingplus.core.model.Enrollment
import dev.trainingplus.core.model.EnrollmentStatus
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramSession
import dev.trainingplus.core.model.SessionCompletion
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
    ) : TodayPlan

    data class RestDay(val next: ProgramSession, val nextDate: LocalDate) : TodayPlan

    data class NotStarted(val first: ProgramSession, val startDate: LocalDate) : TodayPlan

    data object Paused : TodayPlan

    data object Completed : TodayPlan

    data object Inactive : TodayPlan
}

enum class SessionTiming { TODAY, TOMORROW, NEXT_SESSION }

data class ProgramProgress(val done: Int, val total: Int) {
    /** Completed (not skipped) sessions over non-rest sessions, rounded down. */
    val percent: Int get() = if (total == 0) 0 else done * 100 / total
}

object ProgramSchedule {
    val order: Comparator<ProgramSession> = compareBy({ it.week }, { it.index })

    fun ordered(program: Program): List<ProgramSession> = program.sessions.sortedWith(order)

    fun progress(
        program: Program,
        completions: List<SessionCompletion>,
    ): ProgramProgress {
        val trained = program.sessions.filterNot { it.rest }.map { it.id }.toSet()
        val done = completions.filter { !it.skipped && it.programSessionId in trained }.map { it.programSessionId }.toSet()
        return ProgramProgress(done.size, trained.size)
    }

    /** The first non-rest session that is neither completed nor skipped, in week/index order. */
    fun next(
        program: Program,
        completions: List<SessionCompletion>,
    ): ProgramSession? {
        val handled = completions.map { it.programSessionId }.toSet()
        return ordered(program).firstOrNull { !it.rest && it.id !in handled }
    }

    fun isFinished(
        program: Program,
        completions: List<SessionCompletion>,
    ): Boolean = program.sessions.any { !it.rest } && next(program, completions) == null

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
        val next = next(program, completions) ?: return TodayPlan.Completed
        val start = LocalDate.parse(enrollment.startDate)
        if (today < start) return TodayPlan.NotStarted(next, start)
        val week = plannedWeek(start, today)
        val nextDate = sessionDate(start, next)
        val sessions = program.sessions.associateBy { it.id }
        val completedToday =
            completions.any { completion ->
                !completion.skipped && sessions[completion.programSessionId]?.let { session ->
                    sessionDate(start, session) == today ||
                        Instant.ofEpochMilli(completion.completedAt).atZone(zone).toLocalDate() == today
                } == true
            }
        if (completedToday) {
            val timing = if (nextDate == today.plusDays(1)) SessionTiming.TOMORROW else SessionTiming.NEXT_SESSION
            return TodayPlan.Workout(next, week, behind = next.week < week, timing = timing)
        }
        if (nextDate > today) return TodayPlan.RestDay(next, nextDate)
        return TodayPlan.Workout(next, week, behind = next.week < week)
    }

    /** The first day of the session's week, moved to its suggested weekday when set. */
    fun sessionDate(
        startDate: LocalDate,
        session: ProgramSession,
    ): LocalDate {
        val weekStart = startDate.plusWeeks((session.week - 1).toLong())
        val day = session.suggestedDay ?: return weekStart
        val offset = Math.floorMod(day - weekStart.dayOfWeek.value, 7)
        return weekStart.plusDays(offset.toLong())
    }

    /** Structural rules shared by the builder, seeding and import. */
    fun validate(program: Program) {
        require(program.name.trim().length in 1..80) { "Program name must be 1-80 characters." }
        require(program.description.length <= 2000) { "Program description must be at most 2000 characters." }
        require(program.weeks in 1..52) { "Programs last 1-52 weeks." }
        require(program.sessionsPerWeek in 1..7) { "Programs have 1-7 sessions per week." }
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
        }
        if (!program.draft) require(program.sessions.any { !it.rest }) { "Add at least one workout to the program." }
    }

    /** Empty (unplanned) slots, used by the builder to warn before saving. */
    fun emptySlots(program: Program): List<Pair<Int, Int>> {
        val used = program.sessions.map { it.week to it.index }.toSet()
        return (1..program.weeks).flatMap { week -> (1..program.sessionsPerWeek).map { week to it } }.filterNot { it in used }
    }
}

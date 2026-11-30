package dev.trainingplus.core.domain

import dev.trainingplus.core.model.Enrollment
import dev.trainingplus.core.model.EnrollmentAdjustment
import dev.trainingplus.core.model.EnrollmentAdjustmentType
import dev.trainingplus.core.model.EnrollmentStatus
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramDiscipline
import dev.trainingplus.core.model.ProgramLevel
import dev.trainingplus.core.model.ProgramScheduleMode
import dev.trainingplus.core.model.ProgramSession
import dev.trainingplus.core.model.ProgramSource
import dev.trainingplus.core.model.ProgramTarget
import dev.trainingplus.core.model.ProgramTargetMetric
import dev.trainingplus.core.model.SessionCompletion
import dev.trainingplus.core.model.SessionCompletionStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate

class ProgramScheduleTest {
    // 2025-01-06 is a Monday.
    private val monday = LocalDate.of(2025, 1, 6)

    private fun session(
        week: Int,
        index: Int,
        workout: String? = "w$week$index",
        day: Int? = null,
    ) = ProgramSession("s$week$index", week, index, workout, suggestedDay = day)

    private val program =
        Program(
            id = "p",
            name = "Plan",
            description = "",
            discipline = ProgramDiscipline.STRENGTH,
            level = ProgramLevel.BEGINNER,
            weeks = 2,
            sessionsPerWeek = 3,
            source = ProgramSource.USER,
            sessions =
                listOf(
                    session(1, 1, day = 1),
                    session(1, 2, workout = null),
                    session(1, 3, day = 5),
                    session(2, 1, day = 1),
                    session(2, 2, day = 3),
                    session(2, 3, day = 5),
                ),
            createdAt = 0,
            updatedAt = 0,
        )

    private fun enrollment(status: EnrollmentStatus = EnrollmentStatus.ACTIVE) =
        Enrollment("e", "p", monday.toString(), status, isPrimary = true, createdAt = 0)

    private fun done(
        vararg ids: String,
        skipped: Boolean = false,
    ) = ids.map { SessionCompletion("c$it", "e", it, null, 0, skipped) }

    @Test
    fun pendingTodayKeepsTodayLabel() {
        val plan = ProgramSchedule.today(program, enrollment(), emptyList(), monday) as TodayPlan.Workout
        assertEquals(SessionTiming.TODAY, plan.timing)
        assertEquals("s11", plan.session.id)
    }

    @Test
    fun completedTodayPreviewsTomorrowAndStartsTheNextPendingSession() {
        val tomorrow = program.copy(sessions = listOf(session(1, 1, day = 1), session(1, 2, day = 2)))
        val plan = ProgramSchedule.today(tomorrow, enrollment(), done("s11"), monday) as TodayPlan.Workout
        assertEquals(SessionTiming.TOMORROW, plan.timing)
        assertEquals("s12", plan.session.id)
    }

    @Test
    fun completedTodayPreviewsLaterSessionWithoutCallingItToday() {
        val plan = ProgramSchedule.today(program, enrollment(), done("s11"), monday) as TodayPlan.Workout
        assertEquals(SessionTiming.NEXT_SESSION, plan.timing)
        assertEquals("s13", plan.session.id)
    }

    @Test
    fun completionLoggedTodayAlsoAdvancesUndatedSessions() {
        val undated = program.copy(sessions = listOf(session(1, 1), session(1, 2)))
        val timestamp = monday.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val completed = done("s11").map { it.copy(completedAt = timestamp) }
        val plan = ProgramSchedule.today(undated, enrollment(), completed, monday.plusDays(1), java.time.ZoneOffset.UTC)
        assertEquals(SessionTiming.NEXT_SESSION, (plan as TodayPlan.Workout).timing)
        assertEquals("s12", plan.session.id)
    }

    @Test
    fun finishedProgramHasNoPendingWorkout() {
        val all = done("s11", "s13", "s21", "s22", "s23")
        assertEquals(TodayPlan.Completed, ProgramSchedule.today(program, enrollment(), all, monday))
    }

    @Test
    fun futureSessionOnRestDayIsNotDueToday() {
        assertEquals(
            TodayPlan.RestDay(program.sessions[2], monday.plusDays(4)),
            ProgramSchedule.today(program, enrollment(), done("s11"), monday.plusDays(2)),
        )
    }

    @Test
    fun onScheduleDayShowsTheSuggestedSession() {
        val plan = ProgramSchedule.today(program, enrollment(), emptyList(), monday)
        assertEquals(TodayPlan.Workout(program.sessions[0], 1, behind = false), plan)
        val friday = ProgramSchedule.today(program, enrollment(), done("s11"), monday.plusDays(4))
        assertEquals("s13", (friday as TodayPlan.Workout).session.id)
    }

    @Test
    fun aheadOfScheduleIsARestDayWithTheNextDate() {
        val plan = ProgramSchedule.today(program, enrollment(), done("s11", "s13"), monday.plusDays(5))
        assertEquals(TodayPlan.RestDay(program.sessions[3], monday.plusWeeks(1)), plan)
    }

    @Test
    fun missedSessionsCarryOverAndAreFlaggedBehind() {
        val plan = ProgramSchedule.today(program, enrollment(), emptyList(), monday.plusDays(9))
        plan as TodayPlan.Workout
        assertEquals(2, plan.plannedWeek)
        assertTrue(plan.behind)
        assertEquals("s11", plan.session.id)
    }

    @Test
    fun statusesAndStartDateAreRespected() {
        assertEquals(TodayPlan.Paused, ProgramSchedule.today(program, enrollment(EnrollmentStatus.PAUSED), emptyList(), monday))
        assertEquals(TodayPlan.Inactive, ProgramSchedule.today(program, enrollment(EnrollmentStatus.ABANDONED), emptyList(), monday))
        assertEquals(
            TodayPlan.NotStarted(program.sessions[0], monday),
            ProgramSchedule.today(program, enrollment(), emptyList(), monday.minusDays(2)),
        )
        val all = done("s11", "s13", "s21", "s22") + done("s23", skipped = true)
        assertEquals(TodayPlan.Completed, ProgramSchedule.today(program, enrollment(), all, monday.plusDays(20)))
        assertTrue(ProgramSchedule.isFinished(program, all))
    }

    @Test
    fun progressCountsCompletedTrainingSessionsRoundedDown() {
        val progress = ProgramSchedule.progress(program, done("s11", "s12", "s13") + done("s21", skipped = true))
        assertEquals(ProgramProgress(2, 5), progress)
        assertEquals(40, progress.percent)
        assertEquals(33, ProgramProgress(1, 3).percent)
        assertEquals(0, ProgramProgress(0, 0).percent)
    }

    @Test
    fun sessionDatesFollowSuggestedDays() {
        val wednesdayStart = monday.plusDays(2)
        assertEquals(monday.plusDays(4), ProgramSchedule.sessionDate(wednesdayStart, session(1, 1, day = 5)))
        assertEquals(monday.plusDays(7), ProgramSchedule.sessionDate(wednesdayStart, session(1, 1, day = 1)))
        assertEquals(wednesdayStart.plusWeeks(1), ProgramSchedule.sessionDate(wednesdayStart, session(2, 1)))
        assertEquals(0, ProgramSchedule.plannedWeek(monday, monday.minusDays(1)))
        assertEquals(2, ProgramSchedule.plannedWeek(monday, monday.plusDays(7)))
    }

    @Test
    fun validationRejectsBrokenStructures() {
        ProgramSchedule.validate(program)
        assertThrows<IllegalArgumentException> { ProgramSchedule.validate(program.copy(name = " ")) }
        assertThrows<IllegalArgumentException> { ProgramSchedule.validate(program.copy(weeks = 53)) }
        assertThrows<IllegalArgumentException> {
            ProgramSchedule.validate(program.copy(sessions = program.sessions + session(2, 3).copy(id = "x")))
        }
        assertThrows<IllegalArgumentException> { ProgramSchedule.validate(program.copy(sessions = listOf(session(3, 1)))) }
        assertThrows<IllegalArgumentException> { ProgramSchedule.validate(program.copy(sessions = listOf(session(1, 1, workout = null)))) }
        ProgramSchedule.validate(program.copy(sessions = emptyList(), draft = true))
        assertEquals(
            listOf(1 to 1, 1 to 2, 1 to 3, 2 to 1, 2 to 2, 2 to 3),
            ProgramSchedule.emptySlots(program.copy(sessions = emptyList())),
        )
        assertFalse(ProgramSchedule.isFinished(program.copy(sessions = emptyList()), emptyList()))
    }

    @Test
    fun structuredTargetsRoundTripAsValidatedModelData() {
        val targeted =
            program.copy(
                targets = listOf(ProgramTarget(ProgramTargetMetric.DISTANCE_M, 5000.0, label = "5K finish")),
                sessions =
                    program.sessions.mapIndexed { index, session ->
                        if (index == 0) {
                            session.copy(targets = listOf(ProgramTarget(ProgramTargetMetric.DURATION_SEC, 1800.0)))
                        } else {
                            session
                        }
                    },
            )

        ProgramSchedule.validate(targeted)
        assertEquals(5000.0, targeted.targets.single().value)
        assertEquals(1800.0, targeted.sessions.first().targets.single().value)
        assertThrows<IllegalArgumentException> {
            ProgramSchedule.validate(targeted.copy(targets = listOf(ProgramTarget(ProgramTargetMetric.RPE, 11.0))))
        }
    }

    @Test
    fun flexibleWeeksCarryAnyOutstandingSessionWithoutWeekdayLocking() {
        val flexible = program.copy(scheduleMode = ProgramScheduleMode.FLEXIBLE_WEEK)
        val plan = ProgramSchedule.today(flexible, enrollment(), emptyList(), monday.plusDays(4))

        assertEquals("s11", (plan as TodayPlan.Workout).session.id)
        assertFalse(plan.behind)
    }

    @Test
    fun rollingSequenceWaitsForRestAfterThePreviousCompletion() {
        val rolling =
            program.copy(
                scheduleMode = ProgramScheduleMode.ROLLING_SEQUENCE,
                restDaysBetweenSessions = 2,
                sessions = listOf(session(1, 1), session(1, 2)),
            )
        val completedAt = monday.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val completed = listOf(SessionCompletion("c", "e", "s11", completedAt = completedAt))
        val plan = ProgramSchedule.today(rolling, enrollment(), completed, monday.plusDays(1), java.time.ZoneOffset.UTC)

        assertEquals(TodayPlan.RestDay(rolling.sessions[1], monday.plusDays(2)), plan)
    }

    @Test
    fun rollingSequenceDoesNotCountSkippedOrMissedSessionsAsCompletedTraining() {
        val rolling =
            program.copy(
                scheduleMode = ProgramScheduleMode.ROLLING_SEQUENCE,
                restDaysBetweenSessions = 2,
                sessions = listOf(session(1, 1), session(1, 2)),
            )
        val skippedAt = monday.plusDays(3).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val skipped =
            listOf(
                SessionCompletion(
                    "c",
                    "e",
                    "s11",
                    completedAt = skippedAt,
                    status = SessionCompletionStatus.SKIPPED,
                ),
            )

        val plan = ProgramSchedule.today(rolling, enrollment(), skipped, monday.plusDays(3), java.time.ZoneOffset.UTC)

        assertTrue(plan is TodayPlan.Workout)
        assertEquals("s12", (plan as TodayPlan.Workout).session.id)
    }

    @Test
    fun movedMixedSourceWeeksCannotBeRepeatedAsOneOriginalWeek() {
        val adjusted =
            enrollment().copy(
                adjustments =
                    listOf(
                        EnrollmentAdjustment(
                            "move",
                            EnrollmentAdjustmentType.MOVE,
                            1,
                            programSessionId = "s11",
                            targetWeek = 2,
                            targetIndex = 1,
                        ),
                    ),
            )
        val materialized = ProgramSchedule.scheduled(program, adjusted)

        assertEquals(
            null,
            ProgramSchedule.singleSourceWeek(program, materialized.filter { it.session.week == 1 }),
        )
    }

    @Test
    fun replacementRejectsEnrollmentsAndCompletionsThatReferenceRemovedSessions() {
        val existingEnrollment =
            enrollment().copy(
                adjustments =
                    listOf(
                        EnrollmentAdjustment(
                            "move",
                            EnrollmentAdjustmentType.RESCHEDULE,
                            1,
                            programSessionId = "s11",
                            scheduledDate = monday.plusDays(3).toString(),
                        ),
                    ),
            )
        val invalid = program.copy(sessions = program.sessions.filterNot { it.id == "s11" })

        assertFalse(ProgramSchedule.replacementPreservesProgress(invalid, existingEnrollment, listOf("s11")))
        assertTrue(ProgramSchedule.replacementPreservesProgress(program, existingEnrollment, listOf("s11")))
    }

    @Test
    fun replacementKeepsCompletedEnrollmentsFinished() {
        val completed = enrollment(EnrollmentStatus.COMPLETED)
        val replacement =
            program.copy(
                sessions = program.sessions + ProgramSession("new-session", 3, 1, workoutId = "w31"),
                weeks = 3,
            )
        val handled = listOf("s11", "s13", "s21", "s22", "s23")

        assertFalse(ProgramSchedule.replacementPreservesProgress(replacement, completed, handled))
        assertTrue(ProgramSchedule.replacementPreservesProgress(program, completed, handled))
    }

    @Test
    fun pauseAndResumeShiftRemainingCalendarAndExplicitDates() {
        val paused = monday.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val resumed = monday.plusDays(5).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        assertEquals(4, ProgramSchedule.pauseShiftDays(paused, resumed, java.time.ZoneOffset.UTC))

        val rescheduled = enrollment().copy(scheduleShiftDays = 4)
        val plan = ProgramSchedule.today(program, rescheduled, emptyList(), monday.plusDays(3)) as TodayPlan.NotStarted
        assertEquals(monday.plusDays(4), plan.startDate)
    }

    @Test
    fun aPreviouslyRescheduledDateOnlyShiftsForPausesThatFollowIt() {
        val existing = enrollment().copy(scheduleShiftDays = 3)
        val adjustment =
            EnrollmentAdjustment(
                "date",
                EnrollmentAdjustmentType.RESCHEDULE,
                1,
                programSessionId = "s11",
                scheduledDate = monday.plusDays(10).toString(),
            )
        val added = ProgramSchedule.addAdjustment(existing, program, adjustment)
        val afterAnotherPause = added.copy(scheduleShiftDays = 5)
        val occurrence = ProgramSchedule.scheduled(program, afterAnotherPause).first { it.id == "s11" }

        assertEquals(3, added.adjustments.single().scheduleShiftDaysAtCreation)
        assertEquals(
            monday.plusDays(12),
            ProgramSchedule.scheduledDate(program, afterAnotherPause, occurrence, emptyList()),
        )
    }

    @Test
    fun enrollmentCanRescheduleMoveSwapAndRepeatWithoutMutatingProgram() {
        val adjusted =
            enrollment().copy(
                adjustments =
                    listOf(
                        EnrollmentAdjustment(
                            "reschedule",
                            EnrollmentAdjustmentType.RESCHEDULE,
                            1,
                            programSessionId = "s11",
                            scheduledDate = monday.plusDays(2).toString(),
                        ),
                        EnrollmentAdjustment(
                            "swap",
                            EnrollmentAdjustmentType.SWAP_WORKOUT,
                            2,
                            programSessionId = "s11",
                            workoutId = "replacement",
                        ),
                        EnrollmentAdjustment(
                            "move",
                            EnrollmentAdjustmentType.MOVE,
                            3,
                            programSessionId = "s11",
                            targetWeek = 2,
                            targetIndex = 1,
                        ),
                        EnrollmentAdjustment(
                            "repeat",
                            EnrollmentAdjustmentType.RECOVERY_WEEK,
                            4,
                            sourceWeek = 1,
                            insertAfterWeek = 1,
                        ),
                    ),
            )

        ProgramSchedule.validate(program, adjusted)
        val scheduled = ProgramSchedule.scheduled(program, adjusted)
        assertEquals("w11", program.sessions.first().workoutId)
        assertEquals(9, scheduled.size)
        assertTrue(scheduled.all { it.id.matches(Regex("[A-Za-z0-9_-]{1,90}")) })
        assertTrue(
            scheduled.any {
                it.recovery && it.sourceSessionId == "s11" && it.session.workoutId == "replacement"
            },
        )
        assertTrue(scheduled.any { it.id == "s11" && it.session.workoutId == "replacement" && it.session.week == 3 })
    }

    @Test
    fun completedRepeatedWeekCannotBeUndoneUntilItsCompletionIsReopened() {
        val enrollment =
            enrollment().copy(
                adjustments =
                    listOf(
                        EnrollmentAdjustment(
                            "repeat",
                            EnrollmentAdjustmentType.REPEAT_WEEK,
                            1,
                            sourceWeek = 1,
                            insertAfterWeek = 1,
                        ),
                    ),
            )
        val repeatedId = "repeat--s11"
        val blocked =
            assertThrows<IllegalStateException> {
                ProgramSchedule.undoLastAdjustment(
                    enrollment,
                    listOf(SessionCompletion("c", "e", repeatedId, completedAt = 1)),
                )
            }
        assertTrue(blocked.message!!.contains("completion"))
        assertTrue(ProgramSchedule.undoLastAdjustment(enrollment, emptyList()).adjustments.isEmpty())
    }

    @Test
    fun modifiedCountsWhileSkippedAndMissedStayHandledWithoutCounting() {
        val completions =
            listOf(
                SessionCompletion("a", "e", "s11", completedAt = 1, status = SessionCompletionStatus.MODIFIED),
                SessionCompletion("b", "e", "s13", completedAt = 2, status = SessionCompletionStatus.SKIPPED),
                SessionCompletion("c", "e", "s21", completedAt = 3, status = SessionCompletionStatus.MISSED),
            )
        assertEquals(ProgramProgress(1, 5), ProgramSchedule.progress(program, completions))
        assertEquals("s22", ProgramSchedule.next(program, completions)?.id)
    }
}

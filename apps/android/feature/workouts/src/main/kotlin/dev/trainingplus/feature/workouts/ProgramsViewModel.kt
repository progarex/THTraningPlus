package dev.trainingplus.feature.workouts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.completeProgramSession
import dev.trainingplus.core.database.deleteProgram
import dev.trainingplus.core.database.toModel
import dev.trainingplus.core.database.toRow
import dev.trainingplus.core.database.writeProgram
import dev.trainingplus.core.domain.ProgramProgress
import dev.trainingplus.core.domain.ProgramSchedule
import dev.trainingplus.core.domain.TodayPlan
import dev.trainingplus.core.model.Enrollment
import dev.trainingplus.core.model.EnrollmentAdjustment
import dev.trainingplus.core.model.EnrollmentAdjustmentType
import dev.trainingplus.core.model.EnrollmentStatus
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramSource
import dev.trainingplus.core.model.SessionCompletion
import dev.trainingplus.core.model.SessionCompletionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.UUID

/** One enrollment with everything the UI needs to render it. */
data class FollowedProgram(
    val program: Program,
    val enrollment: Enrollment,
    val completions: List<SessionCompletion>,
    val progress: ProgramProgress,
    val today: TodayPlan,
)

data class ProgramsState(
    val loading: Boolean = true,
    val programs: List<Program> = emptyList(),
    val followed: List<FollowedProgram> = emptyList(),
    val error: String? = null,
    val message: String? = null,
) {
    /** The primary active enrollment, falling back to the most recent active one. */
    val primary: FollowedProgram?
        get() =
            followed.filter { it.enrollment.status == EnrollmentStatus.ACTIVE || it.enrollment.status == EnrollmentStatus.PAUSED }
                .let { active -> active.firstOrNull { it.enrollment.isPrimary } ?: active.firstOrNull() }

    fun program(id: String) = programs.firstOrNull { it.id == id }

    /** The live (not left) enrollment for a program, if any. */
    fun following(programId: String) =
        followed.firstOrNull { it.program.id == programId && it.enrollment.status != EnrollmentStatus.ABANDONED }
}

class ProgramsViewModel(application: Application) : AndroidViewModel(application) {
    private val database = JournalDatabase.open(application)
    private val mutableState = MutableStateFlow(ProgramsState())
    val state = mutableState.asStateFlow()
    private val mutex = Mutex()
    private val today = MutableStateFlow(LocalDate.now())

    init {
        val dao = database.programs()
        viewModelScope.launch {
            try {
                combine(
                    combine(dao.observePrograms(), dao.observeSessions()) { programs, sessions -> programs to sessions },
                    dao.observeEnrollments(),
                    dao.observeCompletions(),
                    today,
                ) { (programRows, sessionRows), enrollments, completions, day ->
                    val sessions = sessionRows.groupBy { it.programId }
                    val programs = programRows.map { it.toModel(sessions[it.id].orEmpty()) }
                    val byId = programs.associateBy { it.id }
                    val byEnrollment = completions.map { it.toModel() }.groupBy { it.enrollmentId }
                    val followed =
                        enrollments.mapNotNull { row ->
                            val program = byId[row.programId] ?: return@mapNotNull null
                            val enrollment = row.toModel()
                            val done = byEnrollment[row.id].orEmpty()
                            FollowedProgram(
                                program,
                                enrollment,
                                done,
                                ProgramSchedule.progress(program, enrollment, done),
                                ProgramSchedule.today(program, enrollment, done, day),
                            )
                        }
                    programs to followed
                }.collect { (programs, followed) ->
                    mutableState.value = mutableState.value.copy(loading = false, programs = programs, followed = followed)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(loading = false, error = error.message ?: error.javaClass.simpleName)
            }
        }
    }

    /** Call when the screen resumes so "today" follows the calendar. */
    fun refreshDay() {
        today.value = LocalDate.now()
    }

    fun clearMessage() {
        mutableState.value = mutableState.value.copy(error = null, message = null)
    }

    fun showError(message: String?) {
        mutableState.value = mutableState.value.copy(error = message ?: "Something went wrong.")
    }

    private fun write(
        message: String? = null,
        action: () -> Unit,
    ) {
        viewModelScope.launch {
            mutex.withLock {
                try {
                    withContext(Dispatchers.IO) { database.runInTransaction(action) }
                    mutableState.value = mutableState.value.copy(error = null, message = message)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(error = error.message ?: error.javaClass.simpleName)
                }
            }
        }
    }

    fun start(
        programId: String,
        startDate: LocalDate,
        primary: Boolean,
    ) = write {
        val dao = database.programs()
        val program = requireNotNull(dao.program(programId)) { "Program not found." }
        require(!program.draft) { "Finish the draft program before starting it." }
        val existing = dao.enrollments().filter { it.programId == programId && it.status != EnrollmentStatus.ABANDONED.name }
        require(existing.isEmpty()) { "You already follow this program." }
        val id = UUID.randomUUID().toString()
        val makePrimary = primary || dao.enrollments().none { it.isPrimary && it.status == EnrollmentStatus.ACTIVE.name }
        val now = System.currentTimeMillis()
        dao.upsertEnrollment(
            Enrollment(
                id,
                programId,
                startDate.toString(),
                EnrollmentStatus.ACTIVE,
                makePrimary,
                createdAt = now,
                updatedAt = now,
            ).toRow(),
        )
        if (makePrimary) dao.clearPrimaryExcept(id)
    }

    fun pause(enrollmentId: String) =
        write {
            val dao = database.programs()
            val row = requireNotNull(dao.enrollment(enrollmentId)) { "Enrollment not found." }
            require(row.status == EnrollmentStatus.ACTIVE.name) { "Only an active program can be paused." }
            val now = System.currentTimeMillis()
            dao.upsertEnrollment(row.copy(status = EnrollmentStatus.PAUSED.name, pausedAt = now, updatedAt = now))
        }

    /** Resuming advances every remaining date by the number of local calendar days spent paused. */
    fun resume(enrollmentId: String) =
        write {
            val dao = database.programs()
            val row = requireNotNull(dao.enrollment(enrollmentId)) { "Enrollment not found." }
            require(row.status == EnrollmentStatus.PAUSED.name) { "Only a paused program can be resumed." }
            val now = System.currentTimeMillis()
            val pausedAt = row.pausedAt
            val shift = pausedAt?.let { ProgramSchedule.pauseShiftDays(it, now) } ?: 0
            dao.upsertEnrollment(
                row.copy(
                    status = EnrollmentStatus.ACTIVE.name,
                    pausedAt = null,
                    scheduleShiftDays = row.scheduleShiftDays + shift,
                    updatedAt = now,
                ),
            )
        }

    /** Leaving keeps the history (completions stay linked to results) but hides the program from Following. */
    fun leave(enrollmentId: String) =
        write {
            val dao = database.programs()
            val row = requireNotNull(dao.enrollment(enrollmentId)) { "Enrollment not found." }
            dao.upsertEnrollment(
                row.copy(
                    status = EnrollmentStatus.ABANDONED.name,
                    isPrimary = false,
                    pausedAt = null,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }

    /** Clears progress and starts again from [startDate]. Logged results are kept. */
    fun restart(
        enrollmentId: String,
        startDate: LocalDate = LocalDate.now(),
    ) = write {
        val dao = database.programs()
        val row = requireNotNull(dao.enrollment(enrollmentId)) { "Enrollment not found." }
        dao.deleteCompletionsFor(enrollmentId)
        dao.upsertEnrollment(
            row.copy(
                status = EnrollmentStatus.ACTIVE.name,
                startDate = startDate.toString(),
                pausedAt = null,
                scheduleShiftDays = 0,
                adjustmentsJson = "[]",
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    fun makePrimary(enrollmentId: String) =
        write {
            val dao = database.programs()
            val row = requireNotNull(dao.enrollment(enrollmentId)) { "Enrollment not found." }
            dao.upsertEnrollment(row.copy(isPrimary = true, updatedAt = System.currentTimeMillis()))
            dao.clearPrimaryExcept(enrollmentId)
        }

    /** Marks a session done without a logged result, or skipped. */
    fun mark(
        enrollmentId: String,
        sessionId: String,
        skipped: Boolean,
    ) = mark(
        enrollmentId,
        sessionId,
        if (skipped) SessionCompletionStatus.SKIPPED else SessionCompletionStatus.COMPLETED,
    )

    fun mark(
        enrollmentId: String,
        sessionId: String,
        status: SessionCompletionStatus,
    ) = write {
        check(database.completeProgramSession(enrollmentId, sessionId, null, status, System.currentTimeMillis())) {
            "This session is no longer part of the program."
        }
    }

    /** Reopens a done or skipped session. A finished enrollment becomes active again. */
    fun reopen(
        enrollmentId: String,
        sessionId: String,
    ) = write {
        val dao = database.programs()
        dao.completions(enrollmentId).filter { it.programSessionId == sessionId }.forEach { dao.deleteCompletion(it.id) }
        val row = dao.enrollment(enrollmentId)
        if (row != null && row.status == EnrollmentStatus.COMPLETED.name) {
            dao.upsertEnrollment(row.copy(status = EnrollmentStatus.ACTIVE.name, updatedAt = System.currentTimeMillis()))
        }
    }

    fun reschedule(
        enrollmentId: String,
        sessionId: String,
        date: LocalDate,
    ) = addAdjustment(
        enrollmentId,
        EnrollmentAdjustment(
            id = UUID.randomUUID().toString(),
            type = EnrollmentAdjustmentType.RESCHEDULE,
            createdAt = System.currentTimeMillis(),
            programSessionId = sessionId,
            scheduledDate = date.toString(),
        ),
    )

    fun move(
        enrollmentId: String,
        sessionId: String,
        targetWeek: Int,
        targetIndex: Int,
    ) = addAdjustment(
        enrollmentId,
        EnrollmentAdjustment(
            id = UUID.randomUUID().toString(),
            type = EnrollmentAdjustmentType.MOVE,
            createdAt = System.currentTimeMillis(),
            programSessionId = sessionId,
            targetWeek = targetWeek,
            targetIndex = targetIndex,
        ),
    )

    fun swapWorkout(
        enrollmentId: String,
        sessionId: String,
        workoutId: String,
    ) = addAdjustment(
        enrollmentId,
        EnrollmentAdjustment(
            id = UUID.randomUUID().toString(),
            type = EnrollmentAdjustmentType.SWAP_WORKOUT,
            createdAt = System.currentTimeMillis(),
            programSessionId = sessionId,
            workoutId = workoutId,
        ),
    )

    fun repeatWeek(
        enrollmentId: String,
        sourceWeek: Int,
        recovery: Boolean = false,
        insertAfterWeek: Int = sourceWeek,
    ) = addAdjustment(
        enrollmentId,
        EnrollmentAdjustment(
            id = UUID.randomUUID().toString(),
            type = if (recovery) EnrollmentAdjustmentType.RECOVERY_WEEK else EnrollmentAdjustmentType.REPEAT_WEEK,
            createdAt = System.currentTimeMillis(),
            sourceWeek = sourceWeek,
            insertAfterWeek = insertAfterWeek,
        ),
    )

    fun undoScheduleChange(enrollmentId: String) =
        write {
            val dao = database.programs()
            val row = requireNotNull(dao.enrollment(enrollmentId)) { "Enrollment not found." }
            val enrollment = row.toModel()
            val updated =
                ProgramSchedule.undoLastAdjustment(
                    enrollment,
                    dao.completions(enrollmentId).map { it.toModel() },
                ).copy(updatedAt = System.currentTimeMillis())
            dao.upsertEnrollment(updated.toRow())
        }

    private fun addAdjustment(
        enrollmentId: String,
        adjustment: EnrollmentAdjustment,
    ) = write {
        val dao = database.programs()
        val row = requireNotNull(dao.enrollment(enrollmentId)) { "Enrollment not found." }
        require(row.status == EnrollmentStatus.ACTIVE.name) { "Resume the program before changing its schedule." }
        val enrollment = row.toModel()
        val programRow = requireNotNull(dao.program(enrollment.programId)) { "Program not found." }
        val program = programRow.toModel(dao.sessions(enrollment.programId))
        ProgramSchedule
            .addAdjustment(enrollment, program, adjustment)
            .copy(updatedAt = System.currentTimeMillis())
            .let { dao.upsertEnrollment(it.toRow()) }
    }

    /** Validates and saves a user program from the builder. */
    fun save(
        program: Program,
        saved: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            mutex.withLock {
                try {
                    val now = System.currentTimeMillis()
                    val final =
                        program.copy(
                            name = program.name.trim(),
                            description = program.description.trim(),
                            source = if (program.source == ProgramSource.BUILT_IN) ProgramSource.USER else program.source,
                            createdAt = if (program.createdAt == 0L) now else program.createdAt,
                            updatedAt = now,
                        )
                    ProgramSchedule.validate(final)
                    withContext(Dispatchers.IO) {
                        database.runInTransaction {
                            val existing = database.programs().program(final.id)
                            require(
                                existing == null || existing.source != ProgramSource.BUILT_IN.name,
                            ) { "Built-in programs cannot be edited." }
                            database.programs().enrollments().filter { it.programId == final.id }.forEach { enrollment ->
                                val model = enrollment.toModel()
                                val completed =
                                    database.programs().completions(enrollment.id).map { it.programSessionId }
                                require(ProgramSchedule.replacementPreservesProgress(final, model, completed)) {
                                    "This edit removes sessions from existing program progress. Copy the program before restructuring it."
                                }
                            }
                            database.writeProgram(final)
                        }
                    }
                    mutableState.value = mutableState.value.copy(error = null)
                    saved(final.id)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(error = error.message ?: error.javaClass.simpleName)
                }
            }
        }
    }

    /** A user-owned copy that can be edited. */
    fun copyOf(
        program: Program,
        suffix: String,
    ): Program {
        val id = "user-${UUID.randomUUID()}"
        return program.copy(
            id = id,
            name = "${program.name} $suffix".take(80),
            source = ProgramSource.USER,
            reviewed = true,
            createdAt = 0,
            updatedAt = 0,
            sessions = program.sessions.map { it.copy(id = "$id-w${it.week}-s${it.index}") },
        )
    }

    fun delete(programId: String) =
        write {
            val row = requireNotNull(database.programs().program(programId)) { "Program not found." }
            require(row.source != ProgramSource.BUILT_IN.name) { "Built-in programs cannot be deleted." }
            database.deleteProgram(programId)
        }
}

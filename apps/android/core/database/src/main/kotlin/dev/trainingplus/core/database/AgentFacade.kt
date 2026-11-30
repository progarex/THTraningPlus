package dev.trainingplus.core.database

import dev.trainingplus.core.domain.ExchangeContents
import dev.trainingplus.core.domain.ExchangeException
import dev.trainingplus.core.domain.ExchangeMetadata
import dev.trainingplus.core.domain.ExchangeText
import dev.trainingplus.core.domain.ImportPlanner
import dev.trainingplus.core.domain.ProgramSchedule
import dev.trainingplus.core.domain.TodayPlan
import dev.trainingplus.core.domain.encode
import dev.trainingplus.core.model.EnrollmentStatus
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import java.time.LocalDate
import java.util.UUID

/**
 * Tools for on-device agents (the Android 16 AppFunctions layer calls these). Queries are read-only and proposals only
 * land in the Inbox: nothing reaches the journal until the user opens the proposal and confirms the import preview.
 */
class AgentFacade(
    private val database: JournalDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class WorkoutSummary(val id: String, val name: String, val category: String, val description: String, val tags: List<String>)

    data class TodaySummary(
        val programId: String,
        val programName: String,
        val sessionId: String,
        val week: Int,
        val index: Int,
        val title: String?,
        val behindSchedule: Boolean,
        val workout: WorkoutSummary?,
    )

    data class ProgramSummary(
        val id: String,
        val name: String,
        val discipline: String,
        val level: String,
        val weeks: Int,
        val sessionsPerWeek: Int,
        /** Enrollment status, or null when the program isn't being followed. */
        val status: String?,
        val completionPercent: Int?,
    )

    enum class ProposalKind { WORKOUT, PROGRAM }

    private fun workouts(): List<LibraryWorkout> =
        (database.library().allWorkouts().map { it.payload } + database.tracking().customWorkouts().map { it.payload })
            .map { LibraryJson.decodeFromString<LibraryWorkout>(it) }

    private fun LibraryWorkout.summary() = WorkoutSummary(id, name, category, description.orEmpty().take(300), tags.take(10))

    /** Workouts whose name, category or tags contain [query] (case-insensitive); an empty query lists the first [limit]. */
    fun searchLibrary(
        query: String,
        category: String? = null,
        limit: Int = 20,
    ): List<WorkoutSummary> {
        val needle = query.trim().lowercase()
        return workouts()
            .asSequence()
            .filter { category == null || it.category.equals(category, ignoreCase = true) }
            .filter { workout ->
                needle.isEmpty() || workout.name.lowercase().contains(needle) || workout.category.lowercase().contains(needle) ||
                    workout.tags.any { it.lowercase().contains(needle) }
            }.sortedBy { it.name.lowercase() }
            .take(limit.coerceIn(1, 50))
            .map { it.summary() }
            .toList()
    }

    /** The primary program's session for [today], or null on rest days, when paused or when nothing is followed. */
    fun getTodaysWorkout(today: LocalDate = LocalDate.now()): TodaySummary? {
        val dao = database.programs()
        val enrollments = dao.enrollments().map { it.toModel() }.filter { it.status != EnrollmentStatus.ABANDONED }
        val enrollment = enrollments.firstOrNull { it.isPrimary } ?: enrollments.firstOrNull() ?: return null
        val program = database.readPrograms().firstOrNull { it.id == enrollment.programId } ?: return null
        val plan =
            ProgramSchedule.today(program, enrollment, dao.completions(enrollment.id).map { it.toModel() }, today) as? TodayPlan.Workout
                ?: return null
        val workout = plan.session.workoutId?.let { id -> workouts().firstOrNull { it.id == id } }
        return TodaySummary(
            program.id,
            program.name,
            plan.session.id,
            plan.session.week,
            plan.session.index,
            plan.session.title,
            plan.behind,
            workout?.summary(),
        )
    }

    fun listPrograms(status: EnrollmentStatus? = null): List<ProgramSummary> {
        val dao = database.programs()
        val enrollments = dao.enrollments().map { it.toModel() }.filter { it.status != EnrollmentStatus.ABANDONED }
        return database.readPrograms().mapNotNull { program ->
            val enrollment = enrollments.firstOrNull { it.programId == program.id }
            if (status != null && enrollment?.status != status) return@mapNotNull null
            ProgramSummary(
                program.id,
                program.name,
                program.discipline.name,
                program.level.name,
                program.weeks,
                program.sessionsPerWeek,
                enrollment?.status?.name,
                enrollment?.let {
                    ProgramSchedule.progress(program, it, dao.completions(it.id).map { c -> c.toModel() }).percent
                },
            )
        }
    }

    /**
     * Validates [json] (any text the lenient importer accepts) and stores it in the Inbox. Only workouts and programs are
     * kept; results, profile and settings are dropped. Throws [ExchangeException] with an agent-readable reason.
     */
    fun propose(
        kind: ProposalKind,
        json: String,
        source: String,
    ): String {
        val dao = database.programs()
        if (dao.inboxCount() >= MAX_INBOX) throw ExchangeException("The Inbox is full. Ask the user to review pending proposals first.")
        val parsed = ExchangeText.parse(json)
        val contents = ExchangeContents(workouts = parsed.contents.workouts, programs = parsed.contents.programs)
        when (kind) {
            ProposalKind.WORKOUT ->
                if (contents.workouts.isEmpty() || contents.programs.isNotEmpty()) {
                    throw ExchangeException("A workout proposal needs at least one workout and no programs.")
                }
            ProposalKind.PROGRAM ->
                if (contents.programs.size != 1) throw ExchangeException("A program proposal needs exactly one program.")
        }
        val sourceLabel = ExchangeText.clean(source, 60) ?: "agent"
        val envelope =
            parsed.copy(
                contents = contents,
                metadata =
                    ExchangeMetadata(
                        reviewed = false,
                        source = "ai:$sourceLabel",
                        title = ExchangeText.clean(parsed.metadata?.title, 80),
                    ),
            )
        val plan = ImportPlanner.plan(envelope, ExchangeStore.existing(database), ExchangeStore.converter(database))
        if (plan.errors.isNotEmpty()) throw ExchangeException(plan.errors.first())
        val title =
            envelope.metadata?.title
                ?: contents.programs.firstOrNull()?.name?.let { ExchangeText.clean(it, 80) }
                ?: contents.workouts.firstNotNullOfOrNull { ExchangeText.clean(it.name, 80) }
                ?: "Proposal"
        val id = UUID.randomUUID().toString()
        dao.insertProposal(InboxProposalRow(id, clock(), kind.name, title, sourceLabel, envelope.encode()))
        return id
    }

    companion object {
        const val MAX_INBOX = 50
    }
}

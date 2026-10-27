package dev.trainingplus.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import dev.trainingplus.core.model.Enrollment
import dev.trainingplus.core.model.EnrollmentStatus
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramDiscipline
import dev.trainingplus.core.model.ProgramLevel
import dev.trainingplus.core.model.ProgramSession
import dev.trainingplus.core.model.ProgramSource
import dev.trainingplus.core.model.SessionCompletion
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "programs")
data class ProgramRow(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val discipline: String,
    val level: String,
    val weeks: Int,
    val sessionsPerWeek: Int,
    val source: String,
    val reviewed: Boolean,
    val draft: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

/** `slot` is the 1-based session index within the week ("index" is an SQL keyword). */
@Entity(tableName = "program_sessions", indices = [Index("programId"), Index("workoutId")])
data class ProgramSessionRow(
    @PrimaryKey val id: String,
    val programId: String,
    val week: Int,
    val slot: Int,
    val workoutId: String?,
    val title: String?,
    val notes: String?,
    val suggestedDay: Int?,
)

@Entity(tableName = "enrollments", indices = [Index("programId")])
data class EnrollmentRow(
    @PrimaryKey val id: String,
    val programId: String,
    val startDate: String,
    val status: String,
    val isPrimary: Boolean,
    val createdAt: Long,
)

@Entity(
    tableName = "session_completions",
    indices = [Index(value = ["enrollmentId", "programSessionId"], unique = true), Index("resultId")],
)
data class SessionCompletionRow(
    @PrimaryKey val id: String,
    val enrollmentId: String,
    val programSessionId: String,
    val resultId: String?,
    val completedAt: Long,
    val skipped: Boolean,
)

/** One applied import, kept for a 24-hour undo. [payload] is an encoded [ImportUndo]. */
@Entity(tableName = "import_batches")
data class ImportBatchRow(
    @PrimaryKey val id: String,
    val createdAt: Long,
    val undoUntil: Long,
    val summary: String,
    val payload: String,
)

/** Agent proposals waiting for the user's review. [payload] is an exchange envelope. */
@Entity(tableName = "inbox_proposals")
data class InboxProposalRow(
    @PrimaryKey val id: String,
    val createdAt: Long,
    val kind: String,
    val title: String,
    val source: String,
    val payload: String,
)

@Dao
interface ProgramDao {
    @Query("SELECT * FROM programs ORDER BY name COLLATE NOCASE")
    fun observePrograms(): Flow<List<ProgramRow>>

    @Query("SELECT * FROM program_sessions ORDER BY programId, week, slot")
    fun observeSessions(): Flow<List<ProgramSessionRow>>

    @Query("SELECT * FROM enrollments ORDER BY createdAt DESC")
    fun observeEnrollments(): Flow<List<EnrollmentRow>>

    @Query("SELECT * FROM session_completions ORDER BY completedAt")
    fun observeCompletions(): Flow<List<SessionCompletionRow>>

    @Query("SELECT * FROM programs")
    fun programs(): List<ProgramRow>

    @Query("SELECT * FROM programs WHERE id = :id")
    fun program(id: String): ProgramRow?

    @Query("SELECT * FROM program_sessions")
    fun sessions(): List<ProgramSessionRow>

    @Query("SELECT * FROM program_sessions WHERE programId = :programId ORDER BY week, slot")
    fun sessions(programId: String): List<ProgramSessionRow>

    @Query("SELECT * FROM program_sessions WHERE id = :id")
    fun session(id: String): ProgramSessionRow?

    @Query("SELECT * FROM enrollments")
    fun enrollments(): List<EnrollmentRow>

    @Query("SELECT * FROM enrollments WHERE id = :id")
    fun enrollment(id: String): EnrollmentRow?

    @Query("SELECT * FROM session_completions")
    fun completions(): List<SessionCompletionRow>

    @Query("SELECT * FROM session_completions WHERE enrollmentId = :enrollmentId")
    fun completions(enrollmentId: String): List<SessionCompletionRow>

    @Query("SELECT DISTINCT programId FROM program_sessions WHERE workoutId = :workoutId")
    fun programsUsing(workoutId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertProgram(row: ProgramRow)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertSessions(rows: List<ProgramSessionRow>)

    @Query("DELETE FROM program_sessions WHERE programId = :programId")
    fun deleteSessions(programId: String)

    @Query("DELETE FROM programs WHERE id = :id")
    fun deleteProgramRow(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertEnrollment(row: EnrollmentRow)

    @Query("UPDATE enrollments SET isPrimary = 0 WHERE id != :id")
    fun clearPrimaryExcept(id: String)

    @Query("DELETE FROM enrollments WHERE id = :id")
    fun deleteEnrollment(id: String)

    @Query("DELETE FROM enrollments WHERE programId = :programId")
    fun deleteEnrollmentsFor(programId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertCompletion(row: SessionCompletionRow)

    @Query("DELETE FROM session_completions WHERE id = :id")
    fun deleteCompletion(id: String)

    @Query("DELETE FROM session_completions WHERE enrollmentId = :enrollmentId")
    fun deleteCompletionsFor(enrollmentId: String)

    @Query("DELETE FROM session_completions WHERE enrollmentId NOT IN (SELECT id FROM enrollments)")
    fun deleteOrphanCompletions()

    @Query("UPDATE session_completions SET resultId = NULL WHERE resultId = :resultId")
    fun unlinkResult(resultId: String)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertBatch(row: ImportBatchRow)

    @Query("SELECT * FROM import_batches ORDER BY createdAt DESC LIMIT 1")
    fun latestBatch(): ImportBatchRow?

    @Query("SELECT * FROM import_batches ORDER BY createdAt DESC LIMIT 1")
    fun observeLatestBatch(): Flow<ImportBatchRow?>

    @Query("DELETE FROM import_batches WHERE id = :id OR undoUntil < :now")
    fun deleteBatch(
        id: String,
        now: Long,
    )

    @Query("SELECT * FROM inbox_proposals ORDER BY createdAt DESC")
    fun observeInbox(): Flow<List<InboxProposalRow>>

    @Query("SELECT * FROM inbox_proposals WHERE id = :id")
    fun proposal(id: String): InboxProposalRow?

    @Query("SELECT count(*) FROM inbox_proposals")
    fun inboxCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertProposal(row: InboxProposalRow)

    @Query("DELETE FROM inbox_proposals WHERE id = :id")
    fun deleteProposal(id: String)
}

/** Writes a program and replaces its sessions. Call inside a transaction. */
fun JournalDatabase.writeProgram(program: Program) {
    val dao = programs()
    dao.upsertProgram(program.toRow())
    dao.deleteSessions(program.id)
    dao.upsertSessions(program.sessions.map { it.toRow(program.id) })
}

/** Removes a program with its sessions, enrollments and completions. Call inside a transaction. */
fun JournalDatabase.deleteProgram(id: String) {
    val dao = programs()
    dao.enrollments().filter { it.programId == id }.forEach { dao.deleteCompletionsFor(it.id) }
    dao.deleteEnrollmentsFor(id)
    dao.deleteSessions(id)
    dao.deleteProgramRow(id)
}

fun JournalDatabase.readPrograms(): List<Program> {
    val sessions = programs().sessions().groupBy { it.programId }
    return programs().programs().map { it.toModel(sessions[it.id].orEmpty()) }
}

/**
 * Marks a program session done (or skipped) and completes the enrollment when nothing is left. Ignores stale contexts
 * (enrollment left or session removed) so logging a result never fails because of program edits. Call inside a transaction.
 */
fun JournalDatabase.completeProgramSession(
    enrollmentId: String,
    programSessionId: String,
    resultId: String?,
    skipped: Boolean,
    now: Long,
): Boolean {
    val dao = programs()
    val enrollment = dao.enrollment(enrollmentId) ?: return false
    val session = dao.session(programSessionId)?.takeIf { it.programId == enrollment.programId } ?: return false
    if (enrollment.status == EnrollmentStatus.ABANDONED.name) return false
    val existing = dao.completions(enrollmentId).firstOrNull { it.programSessionId == session.id }
    dao.upsertCompletion(
        SessionCompletionRow(existing?.id ?: java.util.UUID.randomUUID().toString(), enrollmentId, session.id, resultId, now, skipped),
    )
    val program = dao.program(enrollment.programId)?.toModel(dao.sessions(enrollment.programId)) ?: return true
    val completions = dao.completions(enrollmentId).map { it.toModel() }
    if (dev.trainingplus.core.domain.ProgramSchedule.isFinished(program, completions)) {
        dao.upsertEnrollment(enrollment.copy(status = EnrollmentStatus.COMPLETED.name))
    }
    return true
}

fun Program.toRow() =
    ProgramRow(
        id = id,
        name = name,
        description = description,
        discipline = discipline.name,
        level = level.name,
        weeks = weeks,
        sessionsPerWeek = sessionsPerWeek,
        source = source.name,
        reviewed = reviewed,
        draft = draft,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

fun ProgramSession.toRow(programId: String) = ProgramSessionRow(id, programId, week, index, workoutId, title, notes, suggestedDay)

fun ProgramRow.toModel(sessions: List<ProgramSessionRow>) =
    Program(
        id = id,
        name = name,
        description = description,
        discipline = enumValueOrDefault(discipline, ProgramDiscipline.OTHER),
        level = enumValueOrDefault(level, ProgramLevel.BEGINNER),
        weeks = weeks,
        sessionsPerWeek = sessionsPerWeek,
        source = enumValueOrDefault(source, ProgramSource.USER),
        sessions = sessions.sortedWith(compareBy({ it.week }, { it.slot })).map { it.toModel() },
        reviewed = reviewed,
        draft = draft,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

fun ProgramSessionRow.toModel() = ProgramSession(id, week, slot, workoutId, title, notes, suggestedDay)

fun Enrollment.toRow() = EnrollmentRow(id, programId, startDate, status.name, isPrimary, createdAt)

fun EnrollmentRow.toModel() =
    Enrollment(
        id,
        programId,
        startDate,
        enumValueOrDefault(status, EnrollmentStatus.ACTIVE),
        isPrimary,
        createdAt,
    )

fun SessionCompletion.toRow() = SessionCompletionRow(id, enrollmentId, programSessionId, resultId, completedAt, skipped)

fun SessionCompletionRow.toModel() = SessionCompletion(id, enrollmentId, programSessionId, resultId, completedAt, skipped)

private inline fun <reified T : Enum<T>> enumValueOrDefault(
    value: String,
    default: T,
): T = enumValues<T>().firstOrNull { it.name == value } ?: default

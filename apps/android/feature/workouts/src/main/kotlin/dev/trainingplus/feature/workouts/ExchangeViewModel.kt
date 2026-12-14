package dev.trainingplus.feature.workouts

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.database.ExchangeStore
import dev.trainingplus.core.database.InboxProposalRow
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.domain.AiInstructions
import dev.trainingplus.core.domain.ConflictChoice
import dev.trainingplus.core.domain.ExchangeContents
import dev.trainingplus.core.domain.ExchangeEnvelope
import dev.trainingplus.core.domain.ExchangeException
import dev.trainingplus.core.domain.ExchangeLimits
import dev.trainingplus.core.domain.ExchangeLink
import dev.trainingplus.core.domain.ExchangeText
import dev.trainingplus.core.domain.ImportPlan
import dev.trainingplus.core.domain.ImportPlanner
import dev.trainingplus.core.domain.ResultsCsv
import dev.trainingplus.core.domain.encode
import dev.trainingplus.core.featureflags.FeatureFlags
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.TrainingResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A parsed file waiting for the user's confirmation. */
data class PendingImport(
    val source: String,
    val envelope: ExchangeEnvelope,
    val plan: ImportPlan,
    val choices: Map<String, ConflictChoice> = emptyMap(),
    val includeResults: Boolean = false,
    /** Set when the import came from the agent Inbox; the proposal is removed once imported or dismissed. */
    val proposalId: String? = null,
)

enum class ExchangeMessage { IMPORTED, UNDONE }

data class UndoableImport(val id: String, val summary: String, val undoUntil: Long)

data class ExchangeState(
    val pending: PendingImport? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val message: ExchangeMessage? = null,
    val undo: UndoableImport? = null,
    /** Bumped when an import arrives from outside the app so the UI can open the preview. */
    val incoming: Int = 0,
    val inbox: List<InboxProposalRow> = emptyList(),
)

class ExchangeViewModel(application: Application) : AndroidViewModel(application) {
    private val database = JournalDatabase.open(application)
    private val mutableState = MutableStateFlow(ExchangeState())
    val state = mutableState.asStateFlow()
    private val mutex = Mutex()

    init {
        if (FeatureFlags.APP_FUNCTIONS_ENABLED) {
            viewModelScope.launch {
                database.programs().observeInbox().collect { mutableState.value = mutableState.value.copy(inbox = it) }
            }
        }
        viewModelScope.launch {
            database.programs().observeLatestBatch().collect { batch ->
                mutableState.value =
                    mutableState.value.copy(
                        undo =
                            batch
                                ?.takeIf { it.undoUntil > System.currentTimeMillis() }
                                ?.let { UndoableImport(it.id, it.summary, it.undoUntil) },
                    )
            }
        }
    }

    private val appVersion: String
        get() =
            runCatching {
                val app = getApplication<Application>()
                app.packageManager.getPackageInfo(app.packageName, 0).versionName
            }.getOrNull() ?: "unknown"

    fun clearMessage() {
        mutableState.value = mutableState.value.copy(error = null, message = null)
    }

    /** Pasted text, a shared text/plain intent or a decoded link. */
    fun openText(
        text: String,
        source: String,
        external: Boolean = false,
    ) = launch(external) { plan(ExchangeText.parse(text), source) }

    fun openUri(
        uri: Uri,
        source: String,
        external: Boolean = false,
    ) = launch(external) {
        val text =
            checkNotNull(getApplication<Application>().contentResolver.openInputStream(uri)) { "The file could not be opened." }.use {
                    input ->
                val bytes = input.readNBytesCompat(ExchangeLimits.MAX_BYTES + 1)
                if (bytes.size > ExchangeLimits.MAX_BYTES) throw ExchangeException("This file is larger than 5 MB.")
                bytes.toString(Charsets.UTF_8)
            }
        plan(ExchangeText.parse(text), source)
    }

    fun openLink(
        data: String,
        external: Boolean = true,
    ) = launch(external) { plan(ExchangeText.parse(ExchangeLink.decode(data)), "link") }

    /** Text shared from another app: an `opentraining://import` link or any text containing the JSON. */
    fun openShared(text: String) {
        val trimmed = text.trim()
        if (trimmed.startsWith(ExchangeLink.PREFIX) && trimmed.none { it.isWhitespace() }) {
            openLink(trimmed.removePrefix(ExchangeLink.PREFIX))
        } else {
            openText(trimmed, "share", external = true)
        }
    }

    private fun launch(
        external: Boolean,
        block: suspend () -> PendingImport,
    ) {
        viewModelScope.launch {
            mutex.withLock {
                mutableState.value = mutableState.value.copy(busy = true, error = null, message = null)
                try {
                    val pending = withContext(Dispatchers.IO) { block() }
                    mutableState.value =
                        mutableState.value.copy(
                            pending = pending,
                            busy = false,
                            incoming = if (external) mutableState.value.incoming + 1 else mutableState.value.incoming,
                        )
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.value =
                        mutableState.value.copy(
                            busy = false,
                            pending = null,
                            error = error.userMessage(),
                            incoming = if (external) mutableState.value.incoming + 1 else mutableState.value.incoming,
                        )
                }
            }
        }
    }

    private fun plan(
        envelope: ExchangeEnvelope,
        source: String,
        choices: Map<String, ConflictChoice> = emptyMap(),
        includeResults: Boolean = false,
        proposalId: String? = null,
    ): PendingImport {
        val plan =
            ImportPlanner.plan(
                envelope,
                ExchangeStore.existing(database),
                ExchangeStore.converter(database),
                choices,
                includeResults,
            )
        return PendingImport(source, envelope, plan, choices, includeResults, proposalId)
    }

    fun choose(
        key: String,
        choice: ConflictChoice,
    ) = replan { it.copy(choices = it.choices + (key to choice)) }

    fun includeResults(include: Boolean) = replan { it.copy(includeResults = include) }

    private fun replan(change: (PendingImport) -> PendingImport) {
        val current = mutableState.value.pending ?: return
        viewModelScope.launch {
            mutex.withLock {
                try {
                    val next = change(current)
                    val pending =
                        withContext(Dispatchers.IO) { plan(next.envelope, next.source, next.choices, next.includeResults, next.proposalId) }
                    mutableState.value = mutableState.value.copy(pending = pending, error = null)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(error = error.userMessage())
                }
            }
        }
    }

    fun cancel() {
        mutableState.value = mutableState.value.copy(pending = null, error = null)
    }

    /** Applies the pending import; [done] runs after a successful write so callers can reload the library. */
    fun confirm(done: (ImportPlan) -> Unit) {
        val pending = mutableState.value.pending ?: return
        viewModelScope.launch {
            mutex.withLock {
                mutableState.value = mutableState.value.copy(busy = true, error = null)
                try {
                    withContext(Dispatchers.IO) {
                        ExchangeStore.apply(database, pending.plan) { settings ->
                            AppPreferences.decode(settings.toString()).values.toString()
                        }
                        pending.proposalId?.let { database.programs().deleteProposal(it) }
                    }
                    mutableState.value = mutableState.value.copy(pending = null, busy = false, message = ExchangeMessage.IMPORTED)
                    done(pending.plan)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(busy = false, error = error.userMessage())
                }
            }
        }
    }

    fun undo(done: () -> Unit) {
        val undo = mutableState.value.undo ?: return
        viewModelScope.launch {
            mutex.withLock {
                try {
                    val reverted = withContext(Dispatchers.IO) { ExchangeStore.undo(database, undo.id) }
                    mutableState.value =
                        mutableState.value.copy(
                            undo = null,
                            message = if (reverted) ExchangeMessage.UNDONE else null,
                            error = if (reverted) null else "This import can no longer be undone.",
                        )
                    if (reverted) done()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(error = error.userMessage())
                }
            }
        }
    }

    /** Opens an Inbox proposal in the normal import preview. */
    fun openProposal(id: String) =
        launch(external = false) {
            val row = database.programs().proposal(id) ?: throw ExchangeException("This proposal was already handled.")
            plan(ExchangeText.parse(row.payload), "Inbox · ${row.source}", proposalId = row.id)
        }

    fun dismissProposal(id: String) {
        viewModelScope.launch(Dispatchers.IO) { database.programs().deleteProposal(id) }
        if (mutableState.value.pending?.proposalId == id) cancel()
    }

    /** The prompt users paste into an AI chat, optionally listing their library so the AI can reference workout ids. */
    suspend fun aiInstructions(
        workouts: List<LibraryWorkout>,
        movementKeys: Collection<String>,
        includeWorkouts: Boolean,
        request: String = "",
        spanish: Boolean = false,
    ): String =
        withContext(Dispatchers.IO) {
            val template =
                getApplication<Application>().assets.open(
                    "ai/instructions.md",
                ).bufferedReader(Charsets.UTF_8).use { it.readText() }
            AiInstructions.fill(template, workouts, movementKeys, includeWorkouts, request, spanish)
        }

    suspend fun backupJson(): String =
        withContext(Dispatchers.IO) {
            ExchangeStore.envelope(ExchangeStore.backup(database), appVersion, "OpenTraining+ backup").encode()
        }

    suspend fun resultsJson(): String =
        withContext(Dispatchers.IO) {
            val backup = ExchangeStore.backup(database)
            ExchangeStore.envelope(
                ExchangeStore.withUserMovements(
                    database,
                    ExchangeContents(
                        results = backup.results,
                        enrollments = backup.enrollments,
                        sessionCompletions = backup.sessionCompletions,
                    ),
                ),
                appVersion,
                "OpenTraining+ results",
            ).encode()
        }

    suspend fun resultsCsv(pounds: Boolean): String =
        withContext(Dispatchers.IO) {
            ResultsCsv.encode(database.training().results().map { LibraryJson.decodeFromString<TrainingResult>(it.payload) }, pounds)
        }

    suspend fun programJson(programId: String): String =
        withContext(Dispatchers.IO) {
            val contents = ExchangeStore.programContents(database, programId)
            ExchangeStore.envelope(contents, appVersion, contents.programs.firstOrNull()?.name).encode()
        }

    suspend fun workoutJson(workout: LibraryWorkout): String =
        withContext(Dispatchers.IO) {
            ExchangeStore.envelope(
                ExchangeStore.withUserMovements(
                    database,
                    ExchangeContents(workouts = listOf(ExchangeStore.converter(database).export(workout))),
                ),
                appVersion,
                workout.name,
            ).encode()
        }

    private fun Exception.userMessage(): String =
        when (this) {
            is ExchangeException -> message.orEmpty()
            is IllegalArgumentException, is IllegalStateException -> message ?: "This data could not be imported."
            is java.io.IOException -> "The file could not be read."
            else -> message ?: javaClass.simpleName
        }
}

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

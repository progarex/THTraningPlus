package dev.trainingplus.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.trainingplus.data.JournalRepository
import dev.trainingplus.data.JournalState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

class JournalViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = JournalRepository.getInstance(application)
    val state: StateFlow<JournalState> = repository.state

    init {
        viewModelScope.launch { repository.initialize() }
        viewModelScope.launch {
            var seconds = 0
            while (true) {
                delay(1_000)
                repository.checkClock()
                seconds++
                if (seconds % 15 == 0) {
                    try {
                        repository.checkpoint()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // The repository has already published the storage error.
                    }
                }
            }
        }
    }

    private fun run(action: suspend () -> Unit): Job = viewModelScope.launch {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            repository.reportError(e.message ?: "Could not update local data.")
        }
    }

    private fun withSnapshot(value: JSONObject, action: suspend (JSONObject) -> Unit): Job {
        val snapshot = JSONObject(value.toString())
        return run { action(snapshot) }
    }

    fun clearError(): Job = run { repository.clearError() }
    fun reportError(message: String): Job = run { repository.reportError(message) }
    fun retryOpen(): Job = run { repository.initialize() }
    fun preferences(values: JSONObject): Job = withSnapshot(values) { repository.preferences(it) }
    fun addMovement(name: String, onSuccess: (String) -> Unit = {}): Job =
        run { onSuccess(repository.addMovement(name)) }
    fun renameMovement(id: String, name: String): Job = run { repository.renameMovement(id, name) }
    fun archiveMovement(id: String): Job = run { repository.archiveMovement(id) }
    fun saveDraft(draft: JSONObject): Job = withSnapshot(draft) { repository.saveDraft(it) }
    fun discardDraft(id: String, onSuccess: () -> Unit = {}): Job = run {
        repository.discardDraft(id)
        onSuccess()
    }
    fun saveWorkout(workout: JSONObject, onSuccess: () -> Unit = {}): Job = withSnapshot(workout) {
        repository.saveWorkout(it)
        onSuccess()
    }
    fun duplicateWorkout(id: String, onSuccess: (String) -> Unit = {}): Job =
        run { onSuccess(repository.duplicateWorkout(id)) }
    fun archiveWorkout(id: String): Job = run { repository.archiveWorkout(id) }
    fun deleteWorkout(id: String, onSuccess: () -> Unit = {}): Job = run {
        repository.deleteWorkout(id)
        onSuccess()
    }
    fun start(workoutId: String, onSuccess: (String) -> Unit = {}): Job =
        run { onSuccess(repository.start(workoutId)) }
    fun checkpoint(): Job = run { repository.checkpoint() }
    fun onBackground(): Job = checkpoint()
    fun recover(includeGap: Boolean): Job = run { repository.recover(includeGap) }
    fun sessionStatus(id: String, status: String): Job = run { repository.sessionStatus(id, status) }
    fun startSectionTimer(sessionId: String, sectionId: String): Job =
        run { repository.startSectionTimer(sessionId, sectionId) }
    fun saveLog(sessionId: String, log: JSONObject): Job =
        withSnapshot(log) { repository.saveLog(sessionId, it) }
    fun deleteLog(sessionId: String, id: String): Job = run { repository.deleteLog(sessionId, id) }
    fun setSessionOutcome(sessionId: String, passed: Boolean?): Job =
        run { repository.setSessionOutcome(sessionId, passed) }
    fun exportBackup(): String = repository.exportBackup()
    fun parseBackup(text: String): JSONObject = repository.parseBackup(text)
    fun importBackup(text: String): Job = run { repository.importBackup(text) }
    fun importBackup(data: JSONObject): Job = withSnapshot(data) { repository.importBackup(it) }
    fun elapsed(session: JSONObject): Long = repository.elapsed(session)
}

package dev.trainingplus.feature.workouts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.domain.TrainingToolsData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class TrainingToolsState(
    val data: TrainingToolsData = TrainingToolsData(),
    val busy: Boolean = true,
    val error: String? = null,
    val readable: Boolean = false,
)

internal class TrainingToolsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = TrainingToolsRepository(application.noBackupFilesDir)
    private val mutable = MutableStateFlow(TrainingToolsState())
    val state = mutable.asStateFlow()
    private var job: kotlinx.coroutines.Job? = null

    init {
        reload()
    }

    fun reload() = run { repository.read() }

    fun update(transform: (TrainingToolsData) -> TrainingToolsData) = run { repository.update(transform) }

    fun showError(error: String) {
        mutable.value = mutable.value.copy(error = error)
    }

    private fun run(action: () -> TrainingToolsData) {
        if (job?.isActive == true) return
        mutable.value = state.value.copy(busy = true, error = null)
        job =
            viewModelScope.launch {
                try {
                    val data = withContext(Dispatchers.IO) { action() }
                    mutable.value = TrainingToolsState(data, busy = false, readable = true)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    mutable.value = state.value.copy(busy = false, error = e.message ?: e.javaClass.simpleName)
                }
            }
    }
}

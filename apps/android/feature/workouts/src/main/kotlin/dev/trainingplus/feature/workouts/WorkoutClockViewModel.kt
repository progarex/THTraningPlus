package dev.trainingplus.feature.workouts

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.domain.WorkoutClock
import dev.trainingplus.core.domain.WorkoutClockConfig
import dev.trainingplus.core.domain.WorkoutClockPhase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class WorkoutClockViewModel : ViewModel() {
    var config by mutableStateOf<WorkoutClockConfig?>(null)
        private set
    var elapsedMs by mutableStateOf(0L)
        private set
    var running by mutableStateOf(false)
        private set
    private var anchor = 0L
    private var accumulated = 0L
    private var ticker: Job? = null

    fun start(value: WorkoutClockConfig) {
        reset()
        config = value
        resume()
    }

    fun resume() {
        val value = config ?: return
        if (running || elapsedMs >= value.totalMs) return
        anchor = SystemClock.elapsedRealtime()
        running = true
        ticker =
            viewModelScope.launch {
                while (running) {
                    update()
                    delay(40)
                }
            }
    }

    private fun update() {
        val value = config ?: return
        elapsedMs = (accumulated + SystemClock.elapsedRealtime() - anchor).coerceAtMost(value.totalMs)
        if (WorkoutClock.frame(value, elapsedMs).phase == WorkoutClockPhase.FINISHED) {
            accumulated = elapsedMs
            running = false
        }
    }

    fun pause() {
        if (!running) return
        update()
        accumulated = elapsedMs
        running = false
        ticker?.cancel()
    }

    fun reset() {
        ticker?.cancel()
        running = false
        config = null
        elapsedMs = 0
        accumulated = 0
    }
}

package dev.trainingplus.core.domain

enum class WorkoutClockMode { COUNT_UP, COUNT_DOWN, TABATA, INTERVALS, EMOM }

enum class WorkoutClockPhase { PREPARE, WORK, REST, FINISHED }

data class WorkoutClockConfig(
    val mode: WorkoutClockMode,
    val workSeconds: Int,
    val restSeconds: Int = 0,
    val rounds: Int = 1,
    val prepareSeconds: Int = 10,
) {
    init {
        require(workSeconds in 1..5999) { "Work duration must be 1-5999 seconds." }
        require(restSeconds in 0..5999) { "Rest duration must be 0-5999 seconds." }
        require(rounds in 1..999) { "Rounds must be 1-999." }
        require(prepareSeconds in 0..120) { "Preparation must be 0-120 seconds." }
    }

    val intervalMode get() = mode in setOf(WorkoutClockMode.TABATA, WorkoutClockMode.INTERVALS, WorkoutClockMode.EMOM)
    val effectiveRounds get() = if (intervalMode) rounds else 1
    val effectiveRest get() = if (mode == WorkoutClockMode.TABATA || mode == WorkoutClockMode.INTERVALS) restSeconds else 0
    val trainingMs: Long get() = (workSeconds.toLong() * effectiveRounds + effectiveRest.toLong() * (effectiveRounds - 1)) * 1000
    val totalMs: Long get() = prepareSeconds * 1000L + trainingMs
}

data class WorkoutClockFrame(
    val phase: WorkoutClockPhase,
    val round: Int,
    val displaySeconds: Long,
    val progress: Float,
    /** Exact time left in the current phase; drives tenth-of-second displays such as the competition overlay. */
    val phaseRemainingMs: Long = 0,
)

object WorkoutClock {
    fun frame(
        config: WorkoutClockConfig,
        elapsedMs: Long,
    ): WorkoutClockFrame {
        require(elapsedMs >= 0) { "Elapsed time cannot be negative." }
        val preparation = config.prepareSeconds * 1000L
        if (elapsedMs < preparation) {
            return WorkoutClockFrame(
                WorkoutClockPhase.PREPARE,
                1,
                remaining(preparation - elapsedMs),
                elapsedMs.toFloat() / preparation,
                preparation - elapsedMs,
            )
        }
        val training = elapsedMs - preparation
        if (training >= config.trainingMs) {
            return WorkoutClockFrame(
                WorkoutClockPhase.FINISHED,
                config.effectiveRounds,
                if (config.mode == WorkoutClockMode.COUNT_UP) config.workSeconds.toLong() else 0,
                1f,
            )
        }
        val cycle = (config.workSeconds + config.effectiveRest) * 1000L
        val round = (training / cycle).toInt() + 1
        val inCycle = training % cycle
        val workMs = config.workSeconds * 1000L
        val resting = inCycle >= workMs
        val phaseElapsed = if (resting) inCycle - workMs else inCycle
        val duration = if (resting) config.effectiveRest * 1000L else workMs
        return WorkoutClockFrame(
            if (resting) WorkoutClockPhase.REST else WorkoutClockPhase.WORK,
            round,
            if (config.mode == WorkoutClockMode.COUNT_UP) training / 1000 else remaining(duration - phaseElapsed),
            phaseElapsed.toFloat() / duration,
            duration - phaseElapsed,
        )
    }

    private fun remaining(milliseconds: Long) = (milliseconds + 999) / 1000

    fun preset(mode: WorkoutClockMode): WorkoutClockConfig =
        when (mode) {
            WorkoutClockMode.COUNT_UP, WorkoutClockMode.COUNT_DOWN -> WorkoutClockConfig(mode, 600)
            WorkoutClockMode.TABATA -> WorkoutClockConfig(mode, 20, 10, 8)
            WorkoutClockMode.INTERVALS -> WorkoutClockConfig(mode, 40, 20, 5)
            WorkoutClockMode.EMOM -> WorkoutClockConfig(mode, 60, 0, 10)
        }
}

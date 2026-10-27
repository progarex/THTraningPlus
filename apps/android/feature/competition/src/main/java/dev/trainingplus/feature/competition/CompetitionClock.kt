package dev.trainingplus.feature.competition

import dev.trainingplus.core.domain.WorkoutClock
import dev.trainingplus.core.domain.WorkoutClockConfig
import dev.trainingplus.core.domain.WorkoutClockMode
import dev.trainingplus.core.domain.WorkoutClockPhase

/** Runs a main-timer configuration (count up/down, Tabata, work/rest, EMOM) on the frame-accurate competition clock. */
internal object CompetitionClock {
    fun encode(config: WorkoutClockConfig): String =
        listOf(config.mode.name, config.workSeconds, config.restSeconds, config.rounds, config.prepareSeconds).joinToString("|")

    fun decode(value: String?): WorkoutClockConfig? =
        value?.split('|')?.takeIf { it.size == 5 }?.let { parts ->
            runCatching {
                WorkoutClockConfig(
                    WorkoutClockMode.valueOf(parts[0]),
                    parts[1].toInt(),
                    parts[2].toInt(),
                    parts[3].toInt(),
                    parts[4].toInt(),
                )
            }.getOrNull()
        }

    fun timerKind(config: WorkoutClockConfig): CompetitionTimerKind =
        if (config.mode == WorkoutClockMode.COUNT_UP) CompetitionTimerKind.COUNT_UP else CompetitionTimerKind.COUNT_DOWN

    /** Whole workout length; the pre-start countdown is handled separately by the frame clock. */
    fun durationMillis(config: WorkoutClockConfig): Long = config.trainingMs

    fun fitsRecording(config: WorkoutClockConfig): Boolean =
        config.trainingMs in 1..MAX_RECORDING_MILLIS && config.prepareSeconds * 1000L <= MAX_COUNTDOWN_MILLIS

    private fun frame(
        config: WorkoutClockConfig,
        elapsedMillis: Long,
    ) = WorkoutClock.frame(config.copy(prepareSeconds = 0), elapsedMillis.coerceAtLeast(0))

    /** Changes at every phase/round boundary and at the finish, matching the main timer's sound cues. */
    fun phaseKey(
        config: WorkoutClockConfig,
        elapsedMillis: Long,
    ): String = frame(config, elapsedMillis).let { "${it.phase}-${it.round}" }

    /**
     * Interval modes show the current phase's time left (like the main timer) plus "Round r/n · Work"; single-phase
     * modes keep the frame clock's own count up / count down.
     */
    fun overlay(
        config: WorkoutClockConfig,
        reading: ClockReading,
        intervalLabels: List<String>,
    ): Pair<ClockReading, String?> {
        if (!config.intervalMode || reading.phase !in setOf(ClockPhase.RUNNING, ClockPhase.FINISHED)) return reading to null
        val frame = frame(config, reading.elapsedMillis)
        val label =
            when (frame.phase) {
                WorkoutClockPhase.REST -> intervalLabels[2]
                WorkoutClockPhase.FINISHED -> intervalLabels[3]
                else -> intervalLabels[1]
            }
        val finished = reading.phase == ClockPhase.FINISHED || frame.phase == WorkoutClockPhase.FINISHED
        return reading.copy(displayMillis = if (finished) 0 else frame.phaseRemainingMs) to
            "${intervalLabels[0]} ${frame.round}/${config.effectiveRounds} · $label"
    }
}

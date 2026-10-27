package dev.trainingplus.feature.competition

internal enum class IntervalPhase { WORK, REST, COMPLETE }

internal data class IntervalReading(val round: Int, val rounds: Int, val phase: IntervalPhase)

/** Fixed single-block intervals only; [workMillis] is work time, not work+rest. */
internal data class IntervalTimeline(
    val workMillis: Long,
    val restMillis: Long,
    val rounds: Int,
) {
    val durationMillis = (workMillis + restMillis) * rounds

    init {
        require(workMillis in 1..MAX_RECORDING_MILLIS) { "Interval work duration must be 1 ms–60 min" }
        require(restMillis in 0..MAX_RECORDING_MILLIS) { "Interval rest duration must be 0–60 min" }
        require(rounds in 1..10_000) { "Interval rounds must be 1–10000" }
        require(durationMillis <= MAX_RECORDING_MILLIS) { "Interval timeline exceeds 60 minutes" }
    }

    fun at(elapsedMillis: Long): IntervalReading {
        val elapsed = elapsedMillis.coerceAtLeast(0)
        if (elapsed >= durationMillis) return IntervalReading(rounds, rounds, IntervalPhase.COMPLETE)
        val cycle = workMillis + restMillis
        val round = (elapsed / cycle).toInt() + 1
        val phase = if (elapsed % cycle < workMillis) IntervalPhase.WORK else IntervalPhase.REST
        return IntervalReading(round, rounds, phase)
    }

    companion object {
        fun from(snapshot: CompetitionWorkoutSnapshot): IntervalTimeline? {
            if (snapshot.intervalMillis == null && snapshot.restMillis == null && snapshot.rounds == null) return null
            require(snapshot.intervalMillis != null && snapshot.restMillis != null && snapshot.rounds != null) {
                "Interval timing requires work duration, explicit rest duration and rounds"
            }
            return IntervalTimeline(snapshot.intervalMillis, snapshot.restMillis, snapshot.rounds)
        }
    }
}

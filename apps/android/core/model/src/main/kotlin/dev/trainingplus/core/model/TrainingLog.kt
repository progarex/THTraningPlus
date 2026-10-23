package dev.trainingplus.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class RxSex { MALE, FEMALE }

@Serializable
data class LocalProfile(
    val name: String,
    val rxSex: RxSex = RxSex.MALE,
    val bodyweightKg: Double? = null,
    val metabolicSex: MetabolicSex? = null,
    val ageYears: Int? = null,
    val ageAsOf: String? = null,
    val heightCm: Double? = null,
    val trainingIntensity: TrainingIntensity? = null,
) {
    init {
        require(name.trim().length in 1..80) { "Enter a name (1-80 characters)." }
        require(bodyweightKg == null || (bodyweightKg.isFinite() && bodyweightKg in 1.0..500.0)) {
            "Bodyweight must be between 1 and 500 kg."
        }
        require(ageYears == null || ageYears in 1..120) { "Age must be between 1 and 120." }
        require(heightCm == null || (heightCm.isFinite() && heightCm in 50.0..250.0)) {
            "Height must be between 50 and 250 cm."
        }
        require(ageAsOf == null || runCatching { java.time.LocalDate.parse(ageAsOf) }.isSuccess) {
            "Age date must use YYYY-MM-DD."
        }
    }
}

@Serializable
sealed class PerformedScore {
    @Serializable
    data class Time(val seconds: Long) : PerformedScore()

    @Serializable
    data class Capped(val finished: Boolean, val seconds: Long? = null, val reps: Int? = null) : PerformedScore()

    @Serializable
    data class RoundsReps(val rounds: Int, val extraReps: Int) : PerformedScore()

    @Serializable
    data class Count(val value: Int) : PerformedScore()

    @Serializable
    data class Load(val kg: Double) : PerformedScore()

    @Serializable
    data class LoadSets(val kg: List<Double>) : PerformedScore()

    @Serializable
    data class Distance(val metres: Double) : PerformedScore()

    @Serializable
    data class DistanceTime(val metres: Double, val seconds: Long) : PerformedScore()

    @Serializable
    data class RoundReps(val reps: List<Int>) : PerformedScore()

    @Serializable
    data class RoundTimes(val seconds: List<Long>) : PerformedScore()

    @Serializable
    data class Completion(val done: Boolean) : PerformedScore()
}

@Serializable
data class ScoreDraft(
    val primary: String = "",
    val secondary: String = "",
    val rows: List<String> = emptyList(),
    val finished: Boolean = true,
    val division: Division = Division.RX,
    val modifications: String = "",
    val distanceUnit: String = "m",
)

@Serializable
data class LogDraft(
    val workout: LibraryWorkout,
    val blocks: List<ScoreDraft> = workout.blocks.map { ScoreDraft(finished = it.effectiveScoreType != ScoreType.COMPLETION) },
    val date: String,
    val rpe: String = "",
    val notes: String = "",
    val pounds: Boolean = false,
    val trackId: String? = null,
    val startedAt: Long? = null,
    val endedAt: Long? = null,
    val zoneId: String? = null,
    val performedDurationMinutes: String = "",
    val clubProvenance: ClubProvenance? = workout.clubProvenance,
) {
    init {
        require(clubProvenance == workout.clubProvenance) { "Draft club attribution must match its workout snapshot." }
    }
}

@Serializable
data class BlockResult(
    val score: PerformedScore,
    val division: Division,
    val modifications: String = "",
)

@Serializable
data class TrainingResult(
    val id: String,
    val workout: LibraryWorkout,
    val profile: LocalProfile,
    val blocks: List<BlockResult>,
    val date: String,
    val savedAt: Long,
    val rpe: Int? = null,
    val notes: String = "",
    val trackId: String? = null,
    val startedAt: Long? = null,
    val endedAt: Long? = null,
    val zoneId: String? = null,
    val energyEstimate: EnergyEstimate? = null,
    val performedDurationSec: Long? = null,
    val clubProvenance: ClubProvenance? = workout.clubProvenance,
) {
    init {
        require(clubProvenance == workout.clubProvenance) { "Result club attribution must match its workout snapshot." }
    }
}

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
    /** Optional ISO birthdate from the calendar picker; [ageYears] and [ageAsOf] are derived from it on save. */
    val birthDate: String? = null,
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
        require(
            birthDate == null ||
                runCatching { java.time.LocalDate.parse(birthDate) }.getOrNull()
                    ?.let { it <= java.time.LocalDate.now().plusDays(1) } == true,
        ) { "Birthdate must be a past date (YYYY-MM-DD)." }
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
enum class StrengthSetStatus { PENDING, COMPLETED, SKIPPED }

@Serializable
data class StrengthSetDraft(
    val load: String = "",
    val reps: String = "",
    val rir: String = "",
    val warmUp: Boolean = false,
    val status: StrengthSetStatus = StrengthSetStatus.PENDING,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val notes: String = "",
)

@Serializable
data class PerformedStrengthSet(
    val loadKg: Double? = null,
    val reps: Int? = null,
    val rir: Int? = null,
    val warmUp: Boolean = false,
    val status: StrengthSetStatus = StrengthSetStatus.COMPLETED,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val notes: String = "",
)

@Serializable
data class ScoreDraft(
    val primary: String = "",
    val secondary: String = "",
    val rows: List<String> = emptyList(),
    val finished: Boolean = true,
    val division: Division = Division.RX,
    val modifications: String = "",
    val distanceUnit: String = "m",
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val sets: List<StrengthSetDraft> = emptyList(),
)

@Serializable
data class LogDraft(
    val workout: LibraryWorkout,
    val blocks: List<ScoreDraft> =
        workout.blocks.map {
            ScoreDraft(
                finished = it.effectiveScoreType != ScoreType.COMPLETION,
                sets = if (it.recordActualSets) List(it.rounds ?: 3) { StrengthSetDraft() } else emptyList(),
            )
        },
    val date: String,
    val rpe: String = "",
    val notes: String = "",
    val pounds: Boolean = false,
    val trackId: String? = null,
    val startedAt: Long? = null,
    val endedAt: Long? = null,
    val zoneId: String? = null,
    /** Legacy decimal minutes from drafts saved before the MM:SS entry; read only when [performedDuration] is blank. */
    val performedDurationMinutes: String = "",
    /** Performed session time as time digits (e.g. "4530" = 45:30, "10930" = 01:09:30). */
    val performedDuration: String = "",
    val clubProvenance: ClubProvenance? = workout.clubProvenance,
    val competitionAttemptId: String? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val programContext: ProgramContext? = null,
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
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val performedSets: List<PerformedStrengthSet> = emptyList(),
)

@Serializable
data class HealthRunningEffort(
    val targetId: String,
    val seconds: Long,
    val estimated: Boolean = false,
)

@Serializable
data class HealthConnectSource(
    val recordId: String,
    val origin: String,
    val name: String,
    val exerciseType: Int,
    val averageHeartRate: Long? = null,
    val maximumHeartRate: Long? = null,
    val activeKilocalories: Double? = null,
    val steps: Long? = null,
    val runningEfforts: List<HealthRunningEffort> = emptyList(),
) {
    companion object {
        const val WORKOUT_TAG = "health-connect"
    }
}

val LibraryWorkout.isHealthConnect: Boolean get() = HealthConnectSource.WORKOUT_TAG in tags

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
    val competitionAttemptId: String? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val programContext: ProgramContext? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val healthConnect: HealthConnectSource? = null,
) {
    val isHealthConnect: Boolean get() = healthConnect != null || workout.isHealthConnect

    init {
        require(clubProvenance == workout.clubProvenance) { "Result club attribution must match its workout snapshot." }
    }
}

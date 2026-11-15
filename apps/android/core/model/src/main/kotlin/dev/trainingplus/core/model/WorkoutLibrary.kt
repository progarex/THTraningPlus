package dev.trainingplus.core.model

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class ScoreType {
    TIME,
    TIME_OR_REPS,
    ROUNDS_REPS,
    ROUNDS,
    REPS,
    LOAD,
    LOAD_SETS,
    DISTANCE,
    DISTANCE_TIME,
    CALORIES,
    EACH_ROUND_REPS,
    EACH_ROUND_TIME,
    COMPLETION,
}

@Serializable
enum class WorkoutFormat {
    FOR_TIME,
    AMRAP,
    EMOM,
    INTERVALS,
    TABATA,
    STRENGTH,
    MAX_REPS,
    DEATH_BY,
    ENDURANCE,
}

@Serializable
enum class Division { RX, SCALED, RX_PLUS }

@Serializable
enum class Measure { REPS, DISTANCE, CALORIES, TIME }

@Serializable
data class CatalogMovement(
    val key: String,
    val nameEn: String,
    val nameEs: String,
    val measure: Measure,
    val category: String,
    val nameCa: String? = null,
    val nameIt: String? = null,
) {
    fun name(spanish: Boolean): String = if (spanish) nameEs else nameEn

    fun name(language: AppLanguage): String =
        when (language) {
            AppLanguage.ENGLISH -> nameEn
            AppLanguage.SPANISH -> nameEs
            AppLanguage.CATALAN -> nameCa ?: MovementTranslations.name(this, language) ?: nameEn
            AppLanguage.ITALIAN -> nameIt ?: MovementTranslations.name(this, language) ?: nameEn
        }

    val supportsLoad: Boolean get() = category in setOf("WEIGHTLIFTING", "STRONGMAN")
}

@Serializable
data class RxLoad(val male: Double, val female: Double)

@Serializable
data class RelativeLoad(val of: String, val factor: Double)

@Serializable
data class Prescription(
    val movement: String,
    val reps: Int? = null,
    val distanceM: Double? = null,
    val calories: Int? = null,
    val durationSec: Int? = null,
    val rxLoadKg: RxLoad? = null,
    val rxBoxCm: RxLoad? = null,
    val relativeLoad: RelativeLoad? = null,
    val note: String? = null,
)

@Serializable
data class WorkoutBlock(
    val format: WorkoutFormat,
    val scoreType: ScoreType,
    val items: List<Prescription>,
    val rounds: Int? = null,
    val repScheme: List<Int>? = null,
    val timeCapSec: Int? = null,
    val durationSec: Int? = null,
    val intervalSec: Int? = null,
    val restBetweenRoundsSec: Int? = null,
    val splitsOptional: Boolean = false,
    val autoFillFromGps: Boolean = false,
    val label: String? = null,
    val note: String? = null,
    // Scanned "quick log" block: no movement rows, the workout text lives in the description and results are never ranked.
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val freeform: Boolean = false,
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val recordActualSets: Boolean = false,
) {
    val effectiveScoreType: ScoreType
        get() = if (format == WorkoutFormat.FOR_TIME && timeCapSec != null) ScoreType.TIME_OR_REPS else scoreType

    fun repsInRound(completedRounds: Int): Int? =
        if (format == WorkoutFormat.DEATH_BY) {
            completedRounds + 1
        } else {
            val schemeReps = repScheme?.getOrNull(completedRounds)
            if (repScheme != null && schemeReps == null) {
                null
            } else {
                items.takeIf { rows ->
                    rows.all { it.reps != null || (schemeReps != null && it.usesRepScheme) }
                }?.sumOf {
                    if (schemeReps != null && it.usesRepScheme) {
                        schemeReps
                    } else {
                        requireNotNull(it.reps)
                    }
                }
            }
        }
}

val Prescription.usesRepScheme: Boolean
    get() = distanceM == null && calories == null && durationSec == null

@Serializable
data class LibraryWorkout(
    val id: String,
    val name: String,
    val category: String,
    val benchmarkKey: String? = null,
    val blocks: List<WorkoutBlock>,
    val tags: List<String>,
    val description: String? = null,
    val optionalVestKg: RxLoad? = null,
    val gpsTracking: Boolean = false,
    val clubProvenance: ClubProvenance? = null,
) {
    val supportsGps: Boolean get() = gpsTracking || blocks.any { it.autoFillFromGps }
}

@Serializable
data class WorkoutLibrary(
    val schemaVersion: Int,
    val units: Map<String, String>,
    val notes: String,
    val scoreTypes: List<ScoreType>,
    val movements: List<CatalogMovement>,
    val workouts: List<LibraryWorkout>,
)

val LibraryJson =
    Json {
        encodeDefaults = true
        ignoreUnknownKeys = false
    }

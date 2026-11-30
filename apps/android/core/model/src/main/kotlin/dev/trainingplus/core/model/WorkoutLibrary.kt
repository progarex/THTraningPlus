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
    @OptIn(ExperimentalSerializationApi::class)
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val detail: MovementDetail? = null,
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
enum class MovementReviewStatus {
    DRAFT,
    NEEDS_REVIEW,
    REVIEWED,
}

@Serializable
data class MovementContentProvenance(
    val source: String,
    val method: String,
    val original: Boolean,
    val copiedText: Boolean,
    val copiedMedia: Boolean,
    val notes: String,
)

@Serializable
data class MovementMusclesDetail(
    val primary: List<String>,
    val secondary: List<String>,
)

@Serializable
data class LocalizedMovementDetail(
    val description: String,
    val setup: String,
    val steps: List<String>,
    val cues: List<String>,
    val mistakes: List<String>,
    val breathing: String,
    val prerequisites: List<String>,
    val aliases: List<String>,
) {
    fun problems(language: AppLanguage): List<String> =
        buildList {
            if (description.isBlank()) add("${language.tag}: description")
            if (setup.isBlank()) add("${language.tag}: setup")
            if (steps.size < 3 || steps.any(String::isBlank)) add("${language.tag}: steps")
            if (cues.size < 2 || cues.any(String::isBlank)) add("${language.tag}: cues")
            if (mistakes.size < 2 || mistakes.any(String::isBlank)) add("${language.tag}: mistakes")
            if (breathing.isBlank()) add("${language.tag}: breathing")
            if (prerequisites.isEmpty() || prerequisites.any(String::isBlank)) add("${language.tag}: prerequisites")
            if (aliases.isEmpty() || aliases.any(String::isBlank)) add("${language.tag}: aliases")
        }
}

@Serializable
data class MovementDetailLocalizations(
    val en: LocalizedMovementDetail,
    val es: LocalizedMovementDetail,
    val ca: LocalizedMovementDetail,
    val it: LocalizedMovementDetail,
) {
    fun forLanguage(language: AppLanguage): LocalizedMovementDetail =
        when (language) {
            AppLanguage.ENGLISH -> en
            AppLanguage.SPANISH -> es
            AppLanguage.CATALAN -> ca
            AppLanguage.ITALIAN -> it
        }

    fun problems(): List<String> =
        listOf(
            AppLanguage.ENGLISH to en,
            AppLanguage.SPANISH to es,
            AppLanguage.CATALAN to ca,
            AppLanguage.ITALIAN to it,
        ).flatMap { (language, detail) -> detail.problems(language) }
}

/**
 * Optional, offline movement education. The null default keeps version-1 catalogues and persisted workout snapshots readable.
 */
@Serializable
data class MovementDetail(
    val schemaVersion: Int = 1,
    val contentVersion: Int,
    val reviewStatus: MovementReviewStatus,
    val provenance: MovementContentProvenance,
    val muscles: MovementMusclesDetail,
    val equipment: List<String>,
    val localized: MovementDetailLocalizations,
) {
    fun problems(): List<String> =
        buildList {
            if (schemaVersion != 1) add("schemaVersion")
            if (contentVersion < 1) add("contentVersion")
            if (provenance.source.isBlank() || provenance.method.isBlank() || provenance.notes.isBlank()) add("provenance")
            if (!provenance.original || provenance.copiedText || provenance.copiedMedia) add("provenanceOriginality")
            if (muscles.primary.isEmpty() || muscles.primary.any(String::isBlank)) add("primaryMuscles")
            if (muscles.secondary.any(String::isBlank)) add("secondaryMuscles")
            if (muscles.primary.intersect(muscles.secondary.toSet()).isNotEmpty()) add("muscleRoles")
            if (equipment.isEmpty() || equipment.any(String::isBlank)) add("equipment")
            addAll(localized.problems())
        }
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

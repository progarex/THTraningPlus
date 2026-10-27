package dev.trainingplus.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class MetabolicSex { MALE, FEMALE }

@Serializable
enum class TrainingIntensity { GENERAL, VIGOROUS }

@Serializable
enum class EnergyStatus { ESTIMATE, REFERENCE, UNAVAILABLE, LINKED_ACTIVITY, UNSUPPORTED_AGE }

@Serializable
data class EnergyInputs(
    val bodyweightKg: Double? = null,
    val referenceWeightKg: Double? = null,
    val durationSec: Long? = null,
    val met: Double? = null,
    val activityCode: String? = null,
    val metabolicSex: MetabolicSex? = null,
    val ageYears: Int? = null,
    val ageAsOf: String? = null,
    val heightCm: Double? = null,
    val intensity: TrainingIntensity? = null,
    val distanceM: Double? = null,
    val runningKcalPerKgKm: Double? = null,
)

@Serializable
data class EnergyEstimate(
    val methodVersion: String = "met-net-v1/mifflin-v1",
    val status: EnergyStatus = EnergyStatus.UNAVAILABLE,
    val activeKcal: Double? = null,
    val grossKcal: Double? = null,
    val restingKcalPerDay: Double? = null,
    val inputs: EnergyInputs = EnergyInputs(),
    val assumptions: List<String> = emptyList(),
    val missing: List<String> = emptyList(),
    val sources: List<String> = emptyList(),
)

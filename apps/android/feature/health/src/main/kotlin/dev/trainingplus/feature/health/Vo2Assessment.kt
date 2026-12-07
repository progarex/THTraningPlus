package dev.trainingplus.feature.health

/** A deliberate Cooper test, never a pace-based conversion of an ordinary workout. */
data class Vo2AssessmentSource(
    val id: String,
    val origin: String,
    val startMillis: Long,
    val endMillis: Long,
    val distanceMeters: Double?,
    val outdoorRunning: Boolean,
)

data class Vo2AssessmentAccess(
    val enabled: Boolean,
    val exerciseGranted: Boolean,
    val distanceGranted: Boolean,
    val sourceDataReady: Boolean,
) {
    val allowed: Boolean get() = enabled && exerciseGranted && distanceGranted && sourceDataReady
}

enum class Vo2AssessmentMethod { COOPER_12_MIN_V1 }

data class Vo2AssessmentResult(
    val sourceId: String,
    val sourceOrigin: String,
    val startMillis: Long,
    val endMillis: Long,
    val distanceMeters: Double,
    val savedAtMillis: Long,
    val method: Vo2AssessmentMethod = Vo2AssessmentMethod.COOPER_12_MIN_V1,
) {
    val predictedVo2Max: Double get() = CooperVo2Assessment.predict(distanceMeters)
}

data class Vo2AssessmentChange(
    val latest: Vo2AssessmentResult,
    val previous: Vo2AssessmentResult,
) {
    val delta: Double get() = latest.predictedVo2Max - previous.predictedVo2Max
}

object CooperVo2Assessment {
    const val DURATION_MILLIS = 12L * 60 * 1000

    // Recording start/stop latency only; the user must still confirm an exact 12-minute distance.
    const val RECORDING_TOLERANCE_MILLIS = 5_000L
    const val RESEARCH_URL = "https://pmc.ncbi.nlm.nih.gov/articles/PMC4314605/"

    /**
     * Cooper's original distance equation, not the paper's population-specific replacement.
     * A prediction is not a laboratory measurement and is not validated for every population.
     */
    fun predict(distanceMeters: Double): Double {
        require(distanceMeters.isFinite() && distanceMeters > 0)
        val result = 22.351 * (distanceMeters / 1000.0) - 11.288
        require(result.isFinite() && result > 0)
        return result
    }

    fun eligible(
        source: Vo2AssessmentSource,
        access: Vo2AssessmentAccess,
        nowMillis: Long,
    ): Boolean {
        if (!access.allowed || source.id.isBlank() || source.origin.isBlank() || !source.outdoorRunning) return false
        if (source.startMillis < 0 || source.endMillis <= source.startMillis || source.endMillis > nowMillis) return false
        val duration = source.endMillis - source.startMillis
        if (duration !in (DURATION_MILLIS - RECORDING_TOLERANCE_MILLIS)..(DURATION_MILLIS + RECORDING_TOLERANCE_MILLIS)) {
            return false
        }
        val distance = source.distanceMeters ?: return false
        return runCatching { predict(distance) }.isSuccess
    }

    fun create(
        source: Vo2AssessmentSource,
        access: Vo2AssessmentAccess,
        protocolConfirmed: Boolean,
        nowMillis: Long,
    ): Vo2AssessmentResult {
        require(protocolConfirmed) { "A completed Cooper protocol must be explicitly confirmed" }
        require(eligible(source, access, nowMillis)) { "This source is not an eligible completed Cooper test" }
        return Vo2AssessmentResult(
            source.id,
            source.origin,
            source.startMillis,
            source.endMillis,
            requireNotNull(source.distanceMeters),
            nowMillis,
        )
    }

    /** Re-check source identity and all calculation inputs; edited or deleted sources hide old results. */
    fun eligibleHistory(
        results: List<Vo2AssessmentResult>,
        sources: List<Vo2AssessmentSource>,
        access: Vo2AssessmentAccess,
        nowMillis: Long,
    ): List<Vo2AssessmentResult> {
        if (!access.allowed) return emptyList()
        val byId = sources.associateBy { it.id }
        return results.filter { saved ->
            val source = byId[saved.sourceId]
            source != null &&
                eligible(source, access, nowMillis) &&
                saved.method == Vo2AssessmentMethod.COOPER_12_MIN_V1 &&
                source.origin == saved.sourceOrigin &&
                source.startMillis == saved.startMillis &&
                source.endMillis == saved.endMillis &&
                source.distanceMeters == saved.distanceMeters
        }.sortedWith(compareByDescending<Vo2AssessmentResult> { it.startMillis }.thenBy { it.sourceId })
    }

    fun change(history: List<Vo2AssessmentResult>): Vo2AssessmentChange? {
        val ordered = history.distinctBy { it.sourceId }.sortedByDescending { it.startMillis }
        return if (ordered.size >= 2) Vo2AssessmentChange(ordered[0], ordered[1]) else null
    }
}

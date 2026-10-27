package dev.trainingplus.core.model

import kotlinx.serialization.Serializable

@Serializable
data class WorkoutScanDraft(
    val name: String = "",
    val sourceText: String = "",
    val blocks: List<ScanBlock> = listOf(ScanBlock()),
    val detailed: Boolean = false,
    val quickType: String = "",
    val quickDurationSec: String = "",
)

@Serializable
data class ScanBlock(
    val format: String = "",
    val score: String = "",
    val rounds: String = "",
    val scheme: String = "",
    val durationSec: String = "",
    val capSec: String = "",
    val intervalSec: String = "",
    val restSec: String = "",
    val items: List<ScanMovement> = emptyList(),
    val unresolved: List<String> = emptyList(),
)

@Serializable
data class ScanMovement(
    val source: String = "",
    val movement: String = "",
    val candidates: List<String> = emptyList(),
    val quantity: String = "",
    val load: String = "",
    val femaleLoad: String = "",
    val loadUnit: String = "",
    val note: String = "",
    val needsReview: Boolean = false,
)

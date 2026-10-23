package dev.trainingplus.core.model

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.UUID

/** Authorized image bytes live in the private journal payload, not a public URL/cache. */
@Serializable
data class ClubLogoSnapshot(val base64: String, val contentType: String = "image/webp") {
    init {
        require(contentType == "image/webp")
        require(base64.length in 16..136536 && base64.matches(Regex("[A-Za-z0-9+/]+={0,2}")))
    }
}

@Serializable
data class ClubProvenance(
    val clubId: String,
    val clubName: String,
    val wodId: String,
    val date: String,
    val clubVersion: String,
    val wodVersion: String,
    val sourceWorkoutId: String,
    val logoReference: String? = null,
    val logoSnapshot: ClubLogoSnapshot? = null,
) {
    init {
        UUID.fromString(clubId)
        UUID.fromString(wodId)
        LocalDate.parse(date)
        require(clubName.isNotBlank() && clubName.length <= 120)
        require(clubVersion.isNotBlank() && clubVersion.length <= 100 && wodVersion.isNotBlank() && wodVersion.length <= 100)
        require(sourceWorkoutId.isNotBlank() && sourceWorkoutId.length <= 128)
        require(logoReference == null || logoReference == "/clubs/$clubId/logo")
        require((logoSnapshot == null) == (logoReference == null)) { "An advertised club logo must retain its authorized snapshot." }
    }
}

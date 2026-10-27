package dev.trainingplus.core.database

import dev.trainingplus.core.domain.EnergyEstimates
import dev.trainingplus.core.model.EnergyEstimate
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LocalProfile
import kotlinx.serialization.encodeToString

/** Never substitutes today's account for a missing historical snapshot. */
fun LiveTrackRow.energyEstimate(): EnergyEstimate =
    energyEstimatePayload?.let { LibraryJson.decodeFromString<EnergyEstimate>(it) }
        ?: EnergyEstimates.forActivity(
            sport,
            movingMs?.takeIf { it > 0 }?.div(1000),
            profileSnapshotPayload?.let { LibraryJson.decodeFromString<LocalProfile>(it) },
            distanceM = distanceM,
        )

fun LiveTrackRow.freezeEnergyEstimate(): LiveTrackRow =
    if (status == "FINISHED" && energyEstimatePayload == null) {
        copy(energyEstimatePayload = LibraryJson.encodeToString(energyEstimate()))
    } else {
        this
    }

package dev.trainingplus.core.domain

import kotlin.math.max

// Role: Location Engineer. Pure policies shared by service recovery and deterministic replay.
enum class GpsState { ACTIVE, PAUSED, AUTO_PAUSED, FINISHED, DISCARDED }

enum class GpsEvent { PAUSE, RESUME, AUTO_PAUSE, AUTO_RESUME, FINISH, DISCARD, UNDO_DISCARD }

object GpsStateMachine {
    fun transition(
        state: GpsState,
        event: GpsEvent,
        restore: GpsState = GpsState.PAUSED,
    ): GpsState =
        when {
            state == GpsState.FINISHED -> state
            state == GpsState.DISCARDED ->
                if (event == GpsEvent.UNDO_DISCARD && restore in liveStates) restore else state
            event == GpsEvent.FINISH -> GpsState.FINISHED
            event == GpsEvent.DISCARD -> GpsState.DISCARDED
            event == GpsEvent.PAUSE -> GpsState.PAUSED
            event == GpsEvent.RESUME -> GpsState.ACTIVE
            state == GpsState.ACTIVE && event == GpsEvent.AUTO_PAUSE -> GpsState.AUTO_PAUSED
            state == GpsState.AUTO_PAUSED && event == GpsEvent.AUTO_RESUME -> GpsState.ACTIVE
            else -> state
        }

    val liveStates = setOf(GpsState.ACTIVE, GpsState.PAUSED, GpsState.AUTO_PAUSED)
}

data class GpsSportPolicy(
    val intervalMs: Long,
    val minimumDistanceM: Float,
    val maximumSpeedMps: Double,
    val stationarySpeedMps: Double,
    val resumeSpeedMps: Double,
    val dwellMs: Long = 10_000,
) {
    companion object {
        fun forSport(sport: String?): GpsSportPolicy =
            when (sport) {
                "bike" -> GpsSportPolicy(2_000, 3f, 35.0, 1.0, 1.8)
                "hike", "walk" -> GpsSportPolicy(1_000, 2f, 8.0, 0.35, 0.8)
                else -> GpsSportPolicy(1_000, 2f, 15.0, 0.5, 1.2)
            }
    }
}

data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyM: Float,
    val elapsedNanos: Long,
    val timestampMs: Long,
    val speedMps: Double? = null,
    val altitudeM: Double? = null,
)

data class GpsStep(
    val fix: GpsFix,
    val distanceM: Double,
    val movingMs: Long,
    val startsSegment: Boolean,
    val speedMps: Double?,
)

object GpsFilter {
    const val MAXIMUM_GAP_MS = 15_000L

    fun accept(
        fix: GpsFix,
        previous: GpsFix?,
        nowNanos: Long,
        policy: GpsSportPolicy,
        startAnyway: Boolean = false,
    ): GpsStep? {
        val maximumAccuracy = if (startAnyway) 50f else 20f
        if (!TrackingRules.accepted(fix.latitude, fix.longitude, fix.accuracyM, fix.elapsedNanos, nowNanos) ||
            fix.accuracyM > maximumAccuracy || nowNanos - fix.elapsedNanos > 10_000_000_000L
        ) {
            return null
        }
        if (fix.speedMps != null && (!fix.speedMps.isFinite() || fix.speedMps < 0 || fix.speedMps > policy.maximumSpeedMps)) return null
        if (previous == null) return GpsStep(fix, 0.0, 0, true, fix.speedMps)
        // An in-process callback must be strictly monotonic. Recovery drops its old anchor instead.
        if (fix.elapsedNanos <= previous.elapsedNanos) return null
        val dt = (fix.elapsedNanos - previous.elapsedNanos) / 1_000_000
        if (dt <= 0) return null
        if (dt > MAXIMUM_GAP_MS) return GpsStep(fix, 0.0, 0, true, fix.speedMps)
        val distance = TrackingRules.distance(previous.latitude, previous.longitude, fix.latitude, fix.longitude)
        val speed = distance / (dt / 1000.0)
        if (speed > policy.maximumSpeedMps) return null
        // Use displacement plus sensor speed to reject stationary jitter without accumulating drift.
        val threshold =
            if (fix.speedMps != null && fix.speedMps > policy.stationarySpeedMps) {
                0.5
            } else {
                max(policy.minimumDistanceM.toDouble(), max(previous.accuracyM, fix.accuracyM) * 0.25)
            }
        val moving = distance >= threshold && (fix.speedMps ?: speed) > policy.stationarySpeedMps
        return GpsStep(fix, if (moving) distance else 0.0, if (moving) dt else 0, false, fix.speedMps ?: speed)
    }
}

class GpsAutoPause {
    private var stationarySince: Long? = null

    fun reset() {
        stationarySince = null
    }

    fun event(
        state: GpsState,
        speedMps: Double?,
        nowMs: Long,
        policy: GpsSportPolicy,
        enabled: Boolean,
    ): GpsEvent? {
        if (!enabled || state == GpsState.PAUSED || state !in GpsStateMachine.liveStates || speedMps == null) {
            reset()
            return null
        }
        if (state == GpsState.AUTO_PAUSED) {
            return if (speedMps >= policy.resumeSpeedMps) {
                reset()
                GpsEvent.AUTO_RESUME
            } else {
                null
            }
        }
        if (speedMps > policy.stationarySpeedMps) {
            reset()
            return null
        }
        val since = stationarySince ?: nowMs.also { stationarySince = it }
        return if (nowMs - since >= policy.dwellMs) GpsEvent.AUTO_PAUSE else null
    }
}

object GpsPausePolicy {
    const val REMINDER_MS = 2 * 60 * 60 * 1000L
    const val FINISH_MS = 24 * 60 * 60 * 1000L
    const val UNDO_MS = 10_000L

    fun shouldFinish(
        pausedAt: Long?,
        now: Long,
    ): Boolean = pausedAt != null && now - pausedAt >= FINISH_MS

    fun elapsedAtPause(
        elapsedMs: Long,
        accountedAt: Long?,
        pausedAt: Long,
    ): Long = (elapsedMs - ((accountedAt ?: pausedAt) - pausedAt).coerceAtLeast(0)).coerceAtLeast(0)

    fun recoveryDelta(
        state: GpsState,
        accountedAt: Long?,
        now: Long,
    ): Long =
        if (state == GpsState.PAUSED || state == GpsState.AUTO_PAUSED) {
            (now - (accountedAt ?: now)).coerceAtLeast(0)
        } else {
            0
        }
}

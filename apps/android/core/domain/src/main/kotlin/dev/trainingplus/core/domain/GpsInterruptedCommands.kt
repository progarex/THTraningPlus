package dev.trainingplus.core.domain

// Role: Location Engineer. Offline controls never infer recording time or restart a sensor.
data class GpsInterruptedTransition(
    val state: GpsState,
    val pausedAt: Long?,
    val endedAt: Long?,
)

object GpsInterruptedCommands {
    fun apply(
        state: GpsState,
        event: GpsEvent,
        now: Long,
        pausedAt: Long? = null,
        undoUntil: Long? = null,
    ): GpsInterruptedTransition? {
        if (event !in setOf(GpsEvent.PAUSE, GpsEvent.FINISH, GpsEvent.DISCARD, GpsEvent.UNDO_DISCARD)) return null
        if (event == GpsEvent.UNDO_DISCARD) {
            if (state != GpsState.DISCARDED || undoUntil == null || now >= undoUntil) return null
            // Without a live provider, even an originally ACTIVE/AUTO_PAUSED activity is manually paused.
            return GpsInterruptedTransition(GpsState.PAUSED, now, null)
        }
        if (state !in GpsStateMachine.liveStates) return null
        val next = GpsStateMachine.transition(state, event)
        return GpsInterruptedTransition(
            next,
            if (next == GpsState.PAUSED) {
                if (state == GpsState.PAUSED) pausedAt ?: now else now
            } else if (next == GpsState.DISCARDED) {
                pausedAt
            } else {
                null
            },
            if (next == GpsState.FINISHED) now else null,
        )
    }
}

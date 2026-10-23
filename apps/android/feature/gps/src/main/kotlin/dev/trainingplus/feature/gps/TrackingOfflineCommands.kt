package dev.trainingplus.feature.gps

import android.content.Context
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.domain.GpsEvent
import dev.trainingplus.core.domain.GpsInterruptedCommands
import dev.trainingplus.core.domain.GpsPausePolicy
import dev.trainingplus.core.domain.GpsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Role: Location Engineer. Does not create/start any Android service or request location.
internal object TrackingOfflineCommands {
    suspend fun execute(
        context: Context,
        event: GpsEvent,
        databaseName: String = "journal.db",
    ) {
        val database = JournalDatabase.open(context, databaseName)
        var updated: LiveTrackRow? = null
        try {
            withContext(Dispatchers.IO) {
                database.runInTransaction {
                    val dao = database.tracking()
                    val current =
                        if (event == GpsEvent.UNDO_DISCARD) {
                            check(dao.active() == null) { context.getString(R.string.gps_other_activity) }
                            dao.discarded()
                        } else {
                            dao.active()
                        }
                    if (current == null) return@runInTransaction
                    val now = System.currentTimeMillis()
                    val transition =
                        GpsInterruptedCommands.apply(
                            GpsState.valueOf(current.status),
                            event,
                            now,
                            current.pausedAt,
                            current.discardUndoUntil,
                        )
                    if (transition == null) {
                        check(event != GpsEvent.UNDO_DISCARD) { context.getString(R.string.gps_undo_expired) }
                        return@runInTransaction
                    }
                    val discarded = transition.state == GpsState.DISCARDED
                    val row =
                        current.copy(
                            status = transition.state.name,
                            pausedAt = transition.pausedAt,
                            endedAt = transition.endedAt,
                            accountedAt = if (event == GpsEvent.PAUSE && current.status == "PAUSED") current.accountedAt else now,
                            segment = current.segment + 1,
                            error = null,
                            discardedAt = if (discarded) now else null,
                            discardUndoUntil = if (discarded) now + GpsPausePolicy.UNDO_MS else null,
                            discardPreviousStatus = if (discarded) current.status else null,
                        )
                    // Schedule first: delayed workers verify the matching durable status/anchor.
                    if (row.status == "PAUSED") TrackingMaintenance.schedulePause(context, row)
                    if (discarded) TrackingMaintenance.scheduleDiscard(context, row)
                    dao.write(row)
                    updated = row
                }
            }
            updated?.let { row ->
                if (row.status == "PAUSED") {
                    TrackingIdentity.setActive(context, row.id)
                    TrackingMaintenance.cancelDiscard(context, row.id)
                } else {
                    TrackingIdentity.clearIf(context, row.id)
                    TrackingMaintenance.cancelPause(context, row.id)
                }
                TrackingRuntime.currentState.value = row.status
                TrackingRuntime.failure.value = null
            }
        } finally {
            database.close()
        }
    }
}

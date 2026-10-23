package dev.trainingplus.feature.gps

import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.database.TrackPointRow
import dev.trainingplus.core.domain.GpsEvent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

// Role: Location Engineer. No location grant, location provider or foreground service is used.
class InterruptedControlsTest {
    @Test
    fun permissionIndependentControlsKeepEveryRecordedFactAndUndoOnlyToManualPause() =
        runBlocking {
            val originalContext = InstrumentationRegistry.getInstrumentation().targetContext
            val context =
                object : ContextWrapper(originalContext) {
                    override fun startService(service: Intent): ComponentName? = error("Room-only controls must not start a service")

                    override fun startForegroundService(service: Intent): ComponentName? = error("Room-only controls must not start a FGS")
                }
            val name = "interrupted-controls-${UUID.randomUUID()}.db"
            val id = "interrupted-${UUID.randomUUID()}"
            val previousIdentity = TrackingIdentity.active(context)
            val previousRuntime = TrackingRuntime.active.value
            val previousState = TrackingRuntime.currentState.value
            val previousError = TrackingRuntime.failure.value
            TrackingRuntime.active.value = false
            val initial =
                LiveTrackRow(
                    id, "unchanged-workout", 100, elapsedMs = 60_000, movingMs = 35_000, distanceM = 111.0,
                    manualPausedMs = 10_000, autoPausedMs = 5_000, accountedAt = 60_100,
                )

            fun read(): LiveTrackRow? {
                val database = JournalDatabase.open(context, name)
                return try {
                    database.tracking().track(id)
                } finally {
                    database.close()
                }
            }

            fun assertFacts(row: LiveTrackRow) {
                assertEquals(initial.elapsedMs, row.elapsedMs)
                assertEquals(initial.movingMs, row.movingMs)
                assertEquals(initial.distanceM, row.distanceM, 0.0)
                assertEquals(initial.manualPausedMs, row.manualPausedMs)
                assertEquals(initial.autoPausedMs, row.autoPausedMs)
                assertEquals(initial.workoutPayload, row.workoutPayload)
            }
            val database = JournalDatabase.open(context, name)
            try {
                database.tracking().write(initial)
                database.tracking().insertPoint(TrackPointRow(id, 0, 0.0, 0.001, 5f, 1_000_000, distanceM = 111.0))
                TrackingOfflineCommands.execute(context, GpsEvent.PAUSE, name)
                val paused = requireNotNull(read())
                assertEquals("PAUSED", paused.status)
                assertFacts(paused)
                TrackingOfflineCommands.execute(context, GpsEvent.PAUSE, name)
                assertEquals(paused.accountedAt, read()?.accountedAt)
                TrackingOfflineCommands.execute(context, GpsEvent.DISCARD, name)
                assertEquals("DISCARDED", read()?.status)
                assertNull(database.tracking().active())
                TrackingOfflineCommands.execute(context, GpsEvent.UNDO_DISCARD, name)
                val restored = requireNotNull(read())
                assertEquals("PAUSED", restored.status)
                assertFacts(restored)
                assertFalse(TrackingRuntime.running.value)
                TrackingOfflineCommands.execute(context, GpsEvent.FINISH, name)
                val finished = requireNotNull(read())
                assertEquals("FINISHED", finished.status)
                assertFacts(finished)
                assertEquals(1, database.tracking().pointCount(id))
                assertNull(TrackingIdentity.active(context))
            } finally {
                database.close()
                TrackingMaintenance.cancelPause(context, id)
                TrackingMaintenance.cancelDiscard(context, id)
                TrackingIdentity.setActive(context, previousIdentity)
                TrackingRuntime.active.value = previousRuntime
                TrackingRuntime.currentState.value = previousState
                TrackingRuntime.failure.value = previousError
                context.deleteDatabase(name)
            }
        }
}

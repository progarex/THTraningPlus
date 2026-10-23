package dev.trainingplus.core.database

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

// Role: Location Engineer.
class GpsPersistenceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "gps-v8-${UUID.randomUUID()}.db"

    @After
    fun cleanup() {
        context.deleteDatabase(name)
    }

    @Test
    fun freshBaselineRetainsGpsMetadataAndDoesNotInventUnmeasuredValues() {
        val database = JournalDatabase.open(context, name)
        try {
            database.openHelper.writableDatabase.execSQL(
                "INSERT INTO live_tracks (id,workoutPayload,startedAt,elapsedMs,distanceM,status,error,resultId,zoneId,endedAt) " +
                    "VALUES ('track','workout-json',10,1000,12.5,'FINISHED','saved-error','result','Europe/Madrid',20)",
            )
            database.openHelper.writableDatabase.execSQL(
                "INSERT INTO track_points (trackId,sequence,latitude,longitude,accuracyM,elapsedNanos,altitudeM) " +
                    "VALUES ('track',0,1.0,2.0,5.0,999,150.0)",
            )
            val track = requireNotNull(database.tracking().track("track"))
            assertNull(track.movingMs)
            assertNull(track.pausedAt)
            assertNull(track.sport)
            assertNull(track.title)
            assertEquals("", track.notes)
            assertEquals(0L, track.manualPausedMs)
            assertEquals(0L, track.autoPausedMs)
            assertEquals(false, track.autoPauseEnabled)
            assertEquals("Europe/Madrid", track.zoneId)
            assertEquals("result", track.resultId)
            assertEquals("saved-error", track.error)
            assertEquals(20L, track.endedAt)
            val point = database.tracking().points("track").single()
            assertEquals(150.0, point.altitudeM)
            assertEquals(0, point.segment)
            assertNull(point.timestampMs)
            assertNull(point.movingMs)
            assertNull(point.distanceM)
        } finally {
            database.close()
        }
        val reopened = JournalDatabase.open(context, name)
        try {
            assertEquals("Europe/Madrid", reopened.tracking().track("track")?.zoneId)
            assertEquals(150.0, reopened.tracking().points("track").single().altitudeM)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun pausedRecoveryAndUndoTombstonesRetainSegmentsAndDeleteOnlyTheirOwnPoints() {
        val database = JournalDatabase.open(context, name)
        try {
            val paused = LiveTrackRow("paused", "workout", 1, status = "PAUSED", movingMs = 4000, pausedAt = 10, segment = 2)
            database.tracking().write(paused)
            assertEquals(paused, database.tracking().active())
            database.tracking().insertPoint(TrackPointRow("paused", 3, 1.0, 2.0, 5f, 9000, segment = 2))
            database.tracking().insertPoint(TrackPointRow("paused", 1, 1.0, 2.0, 5f, 8000, segment = 1))
            assertEquals(listOf(1, 3), database.tracking().points("paused").map { it.sequence })
            database.tracking().write(paused.copy(status = "AUTO_PAUSED"))
            assertEquals("AUTO_PAUSED", database.tracking().active()?.status)
            database.tracking().write(paused.copy(status = "DISCARDED", discardedAt = 10, discardUndoUntil = 10_010))
            assertNull(database.tracking().active())
            assertEquals("paused", database.tracking().discarded()?.id)
            database.tracking().write(LiveTrackRow("keep", "workout", 2, status = "FINISHED"))
            database.tracking().insertPoint(TrackPointRow("keep", 0, 1.0, 2.0, 5f, 20))
            database.runInTransaction {
                database.tracking().expiredDiscards(10_010).forEach {
                    database.tracking().deletePoints(it.id)
                    database.tracking().deleteTrack(it.id)
                }
            }
            assertNull(database.tracking().track("paused"))
            assertEquals(0, database.tracking().pointCount("paused"))
            assertEquals(1, database.tracking().pointCount("keep"))
        } finally {
            database.close()
        }
    }
}

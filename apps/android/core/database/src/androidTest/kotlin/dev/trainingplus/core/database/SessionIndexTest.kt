package dev.trainingplus.core.database

import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class SessionIndexTest {
    private inline fun <T> JournalDatabase.use(block: (JournalDatabase) -> T): T =
        try {
            block(this)
        } finally {
            close()
        }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "session-${UUID.randomUUID()}.db"

    private val workout =
        LibraryWorkout(
            "run",
            "Run",
            "ENDURANCE",
            blocks = listOf(WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(Prescription("run", distanceM = 400.0)))),
            tags = emptyList(),
        )

    private fun result(
        id: String,
        date: String,
        time: Long,
        saved: Long,
    ) = TrainingResult(id, workout, LocalProfile("Athlete"), listOf(BlockResult(PerformedScore.Time(time), Division.RX)), date, saved)

    private fun TrainingResult.row() = TrainingResultRow(id, savedAt, LibraryJson.encodeToString(this))

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun freshBaselineIndexesManualDatesWithoutRewritingPayloads() {
        val original = result("manual", "1999-12-31", 120, 1_700_000_000_000)
        JournalDatabase.open(context, name).use { db ->
            db.training().insertResult(original.row())
            SessionIndex.rebuild(db)
            val row = db.training().results().single()
            assertEquals("1999-12-31", row.localDate)
            assertEquals(LibraryJson.encodeToString(original), row.payload)
            db.openHelper.readableDatabase.query(
                "EXPLAIN QUERY PLAN SELECT * FROM training_results WHERE localDate BETWEEN '1999-12-01' AND '1999-12-31'",
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue(cursor.getString(3).contains("index_training_results_localDate"))
            }
        }
        JournalDatabase.open(context, name).use { db ->
            assertEquals("1999-12-31", db.training().results().single().localDate)
        }
    }

    @Test
    fun optionalMeasuredAltitudePersistsAndLegacyConstructorsRemainUnknown() {
        JournalDatabase.open(context, name).use { db ->
            db.tracking().insertPoint(TrackPointRow("track", 0, 1.0, 2.0, 5f, 100))
            assertNull(db.tracking().lastPoint("track")?.altitudeM)
            db.tracking().insertPoint(TrackPointRow("track", 1, 1.0, 2.0, 5f, 200, altitudeM = 123.5))
        }
        JournalDatabase.open(context, name).use { db ->
            assertEquals(123.5, requireNotNull(db.tracking().lastPoint("track")?.altitudeM), 0.0)
        }
    }

    @Test
    fun historicalPrBackdatingDeletionAndAggregatesAreExactAndIdempotent() =
        runBlocking {
            JournalDatabase.open(context, name).use { db ->
                db.runInTransaction {
                    db.training().insertResult(result("first", "2026-10-19", 100, 1).row())
                    db.training().insertResult(result("tie", "2026-10-19", 100, 2).row())
                    db.training().insertResult(result("better", "2026-10-21", 90, 3).row())
                    SessionIndex.rebuild(db)
                }
                val aggregate = db.dashboard().period("2026-10-19", "2026-10-21").first()
                assertEquals(PeriodAggregate(3, 2, 290, 1200.0, 2, 0), aggregate)
                assertEquals(listOf(SportAggregate("run", 1200.0)), db.dashboard().sports("2026-10-19", "2026-10-21").first())
                assertEquals("better", db.dashboard().latest().first()?.id)
                assertEquals("2026-10-19", db.dashboard().firstDate().first())
                assertEquals(listOf("first", "tie"), db.dashboard().day("2026-10-19").first().map { it.id })
                assertEquals(2, db.dashboard().days("2026-10-01", "2026-10-31").first().size)
                val before = db.training().results()
                SessionIndex.rebuild(db)
                assertEquals(before, db.training().results())
                db.runInTransaction {
                    db.training().insertResult(result("backdated", "2026-10-18", 80, 4).row())
                    SessionIndex.rebuild(db)
                }
                assertEquals(0, db.dashboard().period("2026-10-19", "2026-10-21").first().prCount)
                db.runInTransaction {
                    db.training().deleteResult("backdated")
                    SessionIndex.rebuild(db)
                }
                assertEquals(aggregate, db.dashboard().period("2026-10-19", "2026-10-21").first())
                assertEquals(3, db.training().observeResults().first().size)
                assertNull(db.training().result("deleted").first())
                assertEquals(PeriodAggregate(0, 0, 0, 0.0, 0, 0), db.dashboard().period("2000-01-01", "2000-01-31").first())
            }
        }

    @Test
    fun invalidPayloadRollsBackInsteadOfSilentlySkipping() {
        JournalDatabase.open(context, name).use { db ->
            db.training().insertResult(result("valid", "2026-10-19", 100, 1).row())
            SessionIndex.rebuild(db)
            assertThrows(IllegalArgumentException::class.java) {
                db.runInTransaction {
                    db.training().insertResult(TrainingResultRow("bad", 2, "broken"))
                    SessionIndex.rebuild(db)
                }
            }
            assertEquals(listOf("valid"), db.training().results().map { it.id })
        }
    }

    @Test
    fun frozenZoneMidnightAndGpsFactsSurviveRebuild() =
        runBlocking {
            JournalDatabase.open(context, name).use { db ->
                val gps =
                    result("gps", "2020-01-01", 100, 9).copy(
                        trackId = "track",
                        startedAt = 1_577_923_140_000,
                        endedAt = 1_577_923_260_000,
                        zoneId = "Pacific/Honolulu",
                    )
                db.tracking().write(LiveTrackRow("track", "unused", requireNotNull(gps.startedAt), 120_000, 425.0, "FINISHED"))
                db.training().insertResult(gps.row())
                SessionIndex.rebuild(db)
                val row = db.training().results().single()
                assertEquals("2020-01-01", row.localDate)
                assertEquals("Pacific/Honolulu", row.zoneId)
                assertEquals(120L, row.durationSec)
                assertEquals(425.0, row.distanceM, 0.0)
                assertFalse(row.metadataDerived)
                assertEquals(425.0, db.dashboard().period("2020-01-01", "2020-01-01").first().distanceM, 0.0)
            }
        }

    @Test
    fun explicitStartControlsLocalDateAndChronologicalDayOrderWhileLatestUsesEnd() =
        runBlocking {
            JournalDatabase.open(context, name).use { db ->
                val midnightUtc = 1_577_923_200_000L
                val laterStart =
                    result("laterStart", "1999-12-31", 100, 999).copy(
                        startedAt = midnightUtc + 2000,
                        endedAt = midnightUtc + 3000,
                        zoneId = "Pacific/Honolulu",
                    )
                val laterEnd =
                    result("laterEnd", "1999-12-31", 100, 1).copy(
                        startedAt = midnightUtc + 1000,
                        endedAt = midnightUtc + 4000,
                        zoneId = "Pacific/Honolulu",
                    )
                db.training().insertResult(laterStart.row())
                db.training().insertResult(laterEnd.row())
                SessionIndex.rebuild(db)
                assertEquals(setOf("2020-01-01"), db.training().results().map { it.localDate }.toSet())
                assertEquals("laterEnd", db.dashboard().latest().first()?.id)
                assertEquals(listOf("laterEnd", "laterStart"), db.dashboard().day("2020-01-01").first().map { it.id })
                assertEquals("1999-12-31", LibraryJson.decodeFromString<TrainingResult>(db.training().results().first().payload).date)
            }
        }

    @Test
    fun liveTrackFrozenZoneAndEndAreIndexedWithoutRelabelingLegacyManualDate() {
        JournalDatabase.open(context, name).use { db ->
            val legacy = result("legacy", "1999-12-31", 100, 5).copy(trackId = "legacyTrack")
            db.tracking().write(
                LiveTrackRow(
                    "legacyTrack",
                    "unused",
                    1_577_923_200_000,
                    elapsedMs = 100_000,
                    distanceM = 400.0,
                    status = "FINISHED",
                    zoneId = "Pacific/Auckland",
                    endedAt = 1_577_923_300_000,
                ),
            )
            db.training().insertResult(legacy.row())
            SessionIndex.rebuild(db)
            val row = db.training().results().single()
            assertEquals("1999-12-31", row.localDate)
            assertEquals("Pacific/Auckland", row.zoneId)
            assertEquals(1_577_923_300_000L, row.endedAt)
            assertTrue(row.metadataDerived)
            SessionIndex.rebuild(db)
            assertEquals(row, db.training().results().single())
        }
    }

    @Test
    fun gpsMetadataEditsReindexMovingTimeAndSportWithoutChangingTypedResult() =
        runBlocking {
            JournalDatabase.open(context, name).use { db ->
                val original = result("gps-edit", "2026-10-21", 100, 5).copy(trackId = "edited-track")
                val track =
                    LiveTrackRow(
                        "edited-track",
                        "unused",
                        1,
                        elapsedMs = 100_000,
                        distanceM = 400.0,
                        status = "FINISHED",
                        movingMs = 70_000,
                        sport = "free-run",
                    )
                db.tracking().write(track)
                db.training().insertResult(original.row())
                SessionIndex.rebuild(db)
                assertEquals(70L, db.training().results().single().durationSec)
                assertEquals(listOf(SportAggregate("run", 400.0)), db.dashboard().sports("2026-10-21", "2026-10-21").first())
                db.runInTransaction {
                    db.tracking().write(track.copy(sport = "bike", title = "Ride", notes = "Saved offline"))
                    SessionIndex.rebuild(db)
                }
                assertEquals(70L, db.training().results().single().durationSec)
                assertEquals(listOf(SportAggregate("outdoor-bike", 400.0)), db.dashboard().sports("2026-10-21", "2026-10-21").first())
                assertEquals(LibraryJson.encodeToString(original), db.training().results().single().payload)
            }
        }
}

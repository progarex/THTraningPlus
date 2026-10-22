package dev.trainingplus.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "custom_workouts")
data class CustomWorkoutRow(
    @PrimaryKey val id: String,
    val payload: String,
)

@Entity(tableName = "live_tracks")
data class LiveTrackRow(
    @PrimaryKey val id: String,
    val workoutPayload: String,
    val startedAt: Long,
    val elapsedMs: Long = 0,
    val distanceM: Double = 0.0,
    val status: String = "ACTIVE",
    val error: String? = null,
    val resultId: String? = null,
)

@Entity(tableName = "track_points", primaryKeys = ["trackId", "sequence"])
data class TrackPointRow(
    val trackId: String,
    val sequence: Int,
    val latitude: Double,
    val longitude: Double,
    val accuracyM: Float,
    val elapsedNanos: Long,
)

@Dao
interface TrackingDao {
    @Query("SELECT * FROM custom_workouts ORDER BY id")
    fun customWorkouts(): List<CustomWorkoutRow>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertWorkout(row: CustomWorkoutRow)

    @Query("SELECT * FROM live_tracks ORDER BY startedAt DESC")
    fun observe(): Flow<List<LiveTrackRow>>

    @Query("SELECT * FROM live_tracks WHERE id = :id")
    fun track(id: String): LiveTrackRow?

    @Query("SELECT * FROM live_tracks WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
    fun active(): LiveTrackRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun write(row: LiveTrackRow)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertPoint(row: TrackPointRow)

    @Query("SELECT * FROM track_points WHERE trackId = :id ORDER BY sequence DESC LIMIT 1")
    fun lastPoint(id: String): TrackPointRow?

    @Query("SELECT count(*) FROM track_points WHERE trackId = :id")
    fun pointCount(id: String): Int

    @Query("UPDATE live_tracks SET resultId = :resultId WHERE id = :id AND resultId IS NULL AND status = 'FINISHED'")
    fun linkResult(
        id: String,
        resultId: String,
    ): Int

    @Query("DELETE FROM track_points WHERE trackId = :id")
    fun deletePoints(id: String)

    @Query("DELETE FROM live_tracks WHERE id = :id")
    fun deleteTrack(id: String)
}

package dev.trainingplus.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class PeriodAggregate(
    val sessions: Int,
    val activeDays: Int,
    val durationSec: Long,
    val distanceM: Double,
    val prCount: Int,
    val missingTime: Int,
)

data class DayAggregate(val localDate: String, val sessions: Int, val prCount: Int)

data class SportAggregate(val sport: String, val distanceM: Double)

@Entity(tableName = "session_sports", primaryKeys = ["sessionId", "sport"])
data class SessionSportRow(val sessionId: String, val sport: String, val distanceM: Double)

@Dao
interface DashboardDao {
    @Query(
        "SELECT s.sport, SUM(s.distanceM) AS distanceM FROM session_sports s " +
            "INNER JOIN training_results r ON r.id=s.sessionId WHERE r.localDate BETWEEN :start AND :end " +
            "GROUP BY s.sport ORDER BY distanceM DESC, s.sport",
    )
    fun sports(
        start: String,
        end: String,
    ): Flow<List<SportAggregate>>

    @Query("DELETE FROM session_sports")
    fun clearSports()

    @Insert
    fun insertSports(rows: List<SessionSportRow>)

    @Query("SELECT * FROM training_results ORDER BY COALESCE(endedAt, savedAt) DESC, id DESC LIMIT 1")
    fun latest(): Flow<TrainingResultRow?>

    @Query(
        "SELECT COUNT(*) AS sessions, COUNT(DISTINCT localDate) AS activeDays, " +
            "COALESCE(SUM(durationSec), 0) AS durationSec, COALESCE(SUM(distanceM), 0.0) AS distanceM, " +
            "COALESCE(SUM(prCount), 0) AS prCount, " +
            "COALESCE(SUM(CASE WHEN durationSec IS NULL THEN 1 ELSE 0 END), 0) AS missingTime " +
            "FROM training_results WHERE localDate BETWEEN :start AND :end",
    )
    fun period(
        start: String,
        end: String,
    ): Flow<PeriodAggregate>

    @Query(
        "SELECT localDate, COUNT(*) AS sessions, SUM(prCount) AS prCount FROM training_results " +
            "WHERE localDate BETWEEN :start AND :end GROUP BY localDate ORDER BY localDate",
    )
    fun days(
        start: String,
        end: String,
    ): Flow<List<DayAggregate>>

    @Query("SELECT * FROM training_results WHERE localDate=:date ORDER BY COALESCE(startedAt, savedAt) ASC, id ASC")
    fun day(date: String): Flow<List<TrainingResultRow>>

    @Query("SELECT MIN(localDate) FROM training_results WHERE localDate != ''")
    fun firstDate(): Flow<String?>
}

package dev.trainingplus.core.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Health caches are deliberately separate from journal results, exports and program completions. */
@Entity(tableName = "health_activities", indices = [Index(value = ["manualResultId"], unique = true)])
data class HealthActivityRow(
    @PrimaryKey val id: String,
    val origin: String,
    val device: String?,
    val title: String?,
    val exerciseType: Int,
    val startMillis: Long,
    val endMillis: Long,
    val distanceMeters: Double?,
    val averageHeartRate: Long?,
    val maximumHeartRate: Long?,
    val activeKilocalories: Double?,
    val steps: Long?,
    val manualResultId: String? = null,
    @ColumnInfo(defaultValue = "NULL") val runningEffortsPayload: String? = null,
)

/** Only near-identical sessions from different writers are treated as mirrored records. */
fun HealthActivityRow.isMirrorOf(other: HealthActivityRow): Boolean {
    if (origin == other.origin || exerciseType != other.exerciseType) return false
    if (manualResultId != null && other.manualResultId != null && manualResultId != other.manualResultId) return false
    val duration = endMillis - startMillis
    val otherDuration = other.endMillis - other.startMillis
    if (duration <= 0 || otherDuration <= 0) return false
    if (minOf(duration, otherDuration).toDouble() / maxOf(duration, otherDuration) < 0.9) return false
    val tolerance = minOf(120_000L, minOf(duration, otherDuration) / 10)
    if (kotlin.math.abs(startMillis - other.startMillis) > tolerance ||
        kotlin.math.abs(endMillis - other.endMillis) > tolerance
    ) {
        return false
    }
    val distance = distanceMeters
    val otherDistance = other.distanceMeters
    return distance == null || otherDistance == null ||
        kotlin.math.abs(distance - otherDistance) <= maxOf(100.0, maxOf(distance, otherDistance) * 0.05)
}

@Entity(tableName = "health_suppressions")
data class HealthSuppressionRow(
    @PrimaryKey val id: String,
)

@Entity(tableName = "health_sync")
data class HealthSyncRow(
    @PrimaryKey val id: Int = 1,
    val enabled: Boolean = false,
    val token: String? = null,
    val permissions: String = "",
    val lastRefreshMillis: Long? = null,
    val readFromMillis: Long? = null,
)

@Dao
abstract class HealthDao {
    @Query("SELECT * FROM health_activities ORDER BY startMillis DESC, id")
    abstract fun activities(): List<HealthActivityRow>

    @Query("SELECT * FROM health_activities ORDER BY startMillis DESC, id")
    abstract fun observeActivities(): Flow<List<HealthActivityRow>>

    @Query("SELECT * FROM health_sync WHERE id = 1")
    abstract fun sync(): HealthSyncRow?

    @Query("SELECT * FROM health_sync WHERE id = 1")
    abstract fun observeSync(): Flow<HealthSyncRow?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun saveSync(row: HealthSyncRow)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract fun insertActivity(row: HealthActivityRow)

    @Query("SELECT EXISTS(SELECT 1 FROM health_suppressions WHERE id = :id)")
    abstract fun suppressed(id: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract fun suppress(row: HealthSuppressionRow)

    @Query("DELETE FROM health_activities WHERE id = :id")
    abstract fun deleteActivity(id: String)

    @Query("DELETE FROM health_activities")
    protected abstract fun clearActivities()

    @Query("DELETE FROM health_suppressions")
    protected abstract fun clearSuppressions()

    @Query(
        "UPDATE health_activities SET averageHeartRate = CASE WHEN :heartRate THEN averageHeartRate ELSE NULL END, " +
            "maximumHeartRate = CASE WHEN :heartRate THEN maximumHeartRate ELSE NULL END, " +
            "steps = CASE WHEN :steps THEN steps ELSE NULL END, " +
            "activeKilocalories = CASE WHEN :energy THEN activeKilocalories ELSE NULL END, " +
            "distanceMeters = CASE WHEN :distance THEN distanceMeters ELSE NULL END, " +
            "runningEffortsPayload = CASE WHEN :distance THEN runningEffortsPayload ELSE NULL END",
    )
    abstract fun clearRevokedMetrics(
        heartRate: Boolean,
        energy: Boolean,
        steps: Boolean,
        distance: Boolean,
    )

    @Query("SELECT EXISTS(SELECT 1 FROM training_results WHERE id = :id)")
    abstract fun manualResultExists(id: String): Boolean

    @Query("UPDATE health_activities SET manualResultId = :resultId WHERE id = :id")
    protected abstract fun setLink(
        id: String,
        resultId: String?,
    )

    @Transaction
    open fun link(
        id: String,
        resultId: String?,
    ) {
        require(resultId == null || manualResultExists(resultId)) { "Manual result no longer exists" }
        require(activities().any { it.id == id }) { "Health activity no longer exists" }
        setLink(id, resultId)
    }

    @Transaction
    open fun remove(id: String) {
        val rows = activities()
        val removed = rows.find { it.id == id }
        val ids =
            rows.filter { row ->
                if (removed == null) {
                    row.id == id
                } else {
                    row.id == id || row.isMirrorOf(removed)
                }
            }.map { it.id } + id
        ids.distinct().forEach {
            suppress(HealthSuppressionRow(it))
            deleteActivity(it)
        }
    }

    @Transaction
    open fun applySync(
        rows: List<HealthActivityRow>,
        deleted: Set<String>,
        replace: Boolean,
        state: HealthSyncRow,
    ) {
        val links = activities().associate { it.id to it.manualResultId }
        if (replace) clearActivities()
        deleted.forEach(::deleteActivity)
        rows.forEach { row ->
            if (!suppressed(row.id)) {
                insertActivity(
                    row.copy(
                        manualResultId = links[row.id]?.takeIf(::manualResultExists),
                    ),
                )
            }
        }
        saveSync(state)
    }

    @Transaction
    open fun disconnect(deleteData: Boolean) {
        saveSync(HealthSyncRow(readFromMillis = if (deleteData) null else sync()?.readFromMillis))
        if (deleteData) {
            clearActivities()
            clearSuppressions()
        }
    }
}

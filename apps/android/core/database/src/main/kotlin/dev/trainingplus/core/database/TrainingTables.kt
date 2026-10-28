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

@Entity(tableName = "local_profile")
data class LocalProfileRow(
    @PrimaryKey val id: Int = 1,
    val payload: String,
)

@Entity(tableName = "training_results", indices = [Index("localDate")])
data class TrainingResultRow(
    @PrimaryKey val id: String,
    val savedAt: Long,
    val payload: String,
    @ColumnInfo(defaultValue = "''") val localDate: String = "",
    val zoneId: String? = null,
    val startedAt: Long? = null,
    val endedAt: Long? = null,
    val durationSec: Long? = null,
    @ColumnInfo(defaultValue = "0") val distanceM: Double = 0.0,
    @ColumnInfo(defaultValue = "0") val prCount: Int = 0,
    @ColumnInfo(defaultValue = "''") val workoutId: String = "",
    @ColumnInfo(defaultValue = "1") val metadataDerived: Boolean = true,
)

@Entity(tableName = "log_drafts")
data class LogDraftRow(
    @PrimaryKey val id: String,
    val payload: String,
)

@Dao
abstract class TrainingDao {
    @Query("SELECT payload FROM local_profile WHERE id = 1")
    abstract fun profile(): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun saveProfile(row: LocalProfileRow)

    @Query("SELECT * FROM training_results ORDER BY savedAt DESC, id DESC")
    abstract fun results(): List<TrainingResultRow>

    @Query("SELECT * FROM training_results ORDER BY localDate DESC, savedAt DESC, id DESC")
    abstract fun observeResults(): Flow<List<TrainingResultRow>>

    @Query("SELECT * FROM training_results WHERE id = :id")
    abstract fun result(id: String): Flow<TrainingResultRow?>

    @Query(
        "UPDATE training_results SET localDate=:localDate, zoneId=:zoneId, startedAt=:startedAt, " +
            "endedAt=:endedAt, durationSec=:durationSec, distanceM=:distanceM, prCount=:prCount, " +
            "workoutId=:workoutId, metadataDerived=:metadataDerived WHERE id=:id",
    )
    abstract fun updateFacts(
        id: String,
        localDate: String,
        zoneId: String,
        startedAt: Long?,
        endedAt: Long?,
        durationSec: Long?,
        distanceM: Double,
        prCount: Int,
        workoutId: String,
        metadataDerived: Boolean,
    )

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract fun insertResult(row: TrainingResultRow)

    @Query("UPDATE training_results SET payload = :payload WHERE id = :id")
    abstract fun updateResultPayload(
        id: String,
        payload: String,
    )

    @Query("SELECT * FROM log_drafts ORDER BY id")
    abstract fun drafts(): List<LogDraftRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun saveDraft(row: LogDraftRow)

    @Query("DELETE FROM log_drafts WHERE id = :id")
    abstract fun deleteDraft(id: String)

    @Query("DELETE FROM training_results WHERE id = :id")
    abstract fun deleteResult(id: String)

    @Transaction
    open fun complete(
        row: TrainingResultRow,
        draftId: String,
    ) {
        insertResult(row)
        deleteDraft(draftId)
    }
}

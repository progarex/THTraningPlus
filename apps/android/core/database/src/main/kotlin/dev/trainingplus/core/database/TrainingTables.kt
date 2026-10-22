package dev.trainingplus.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction

@Entity(tableName = "local_profile")
data class LocalProfileRow(
    @PrimaryKey val id: Int = 1,
    val payload: String,
)

@Entity(tableName = "training_results")
data class TrainingResultRow(
    @PrimaryKey val id: String,
    val savedAt: Long,
    val payload: String,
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

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract fun insertResult(row: TrainingResultRow)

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

package dev.trainingplus.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * The Quick Journal canvas for one day (ISO `yyyy-MM-dd`). [payload] is an encoded `JournalDay`; [resultId] links the
 * saved `TrainingResult` so deleting that result also removes the canvas. Canvases are local drafts and are not exported.
 */
@Entity(tableName = "journal_days", indices = [Index("resultId")])
data class JournalDayRow(
    @PrimaryKey val date: String,
    val payload: String,
    val updatedAt: Long,
    val resultId: String? = null,
)

@Dao
interface JournalDao {
    @Query("SELECT * FROM journal_days WHERE date = :date")
    fun observe(date: String): Flow<JournalDayRow?>

    @Query("SELECT * FROM journal_days WHERE date = :date")
    fun day(date: String): JournalDayRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(row: JournalDayRow)

    @Query("DELETE FROM journal_days WHERE date = :date")
    fun delete(date: String)

    @Query("DELETE FROM journal_days WHERE resultId = :resultId")
    fun deleteForResult(resultId: String)
}

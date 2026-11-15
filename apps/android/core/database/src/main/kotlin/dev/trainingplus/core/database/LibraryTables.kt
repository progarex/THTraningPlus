package dev.trainingplus.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(tableName = "library_movements")
data class LibraryMovementRow(
    @PrimaryKey val id: String,
    val payload: String,
)

@Entity(tableName = "library_workouts")
data class LibraryWorkoutRow(
    @PrimaryKey val id: String,
    val payload: String,
    val searchText: String,
    val hidden: Boolean = false,
)

@Entity(tableName = "library_metadata")
data class LibraryMetadataRow(
    @PrimaryKey val id: String,
    val version: Int,
)

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library_workouts WHERE hidden = 0 ORDER BY id")
    fun workouts(): List<LibraryWorkoutRow>

    @Query("SELECT * FROM library_movements ORDER BY id")
    fun movements(): List<LibraryMovementRow>

    @Query("SELECT version FROM library_metadata WHERE id = 'bundled'")
    fun seedVersion(): Int?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertWorkouts(rows: List<LibraryWorkoutRow>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertMovements(rows: List<LibraryMovementRow>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun markImported(row: LibraryMetadataRow)

    @Query("SELECT version FROM library_metadata WHERE id = :id")
    fun markerVersion(id: String): Int?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertMissingWorkouts(rows: List<LibraryWorkoutRow>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertMissingMovements(rows: List<LibraryMovementRow>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun markVersion(row: LibraryMetadataRow)

    @Query("SELECT * FROM library_workouts ORDER BY id")
    fun allWorkouts(): List<LibraryWorkoutRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertWorkouts(rows: List<LibraryWorkoutRow>)

    @Query("UPDATE library_workouts SET hidden = 1 WHERE id LIKE :prefix || '%'")
    fun hideByPrefix(prefix: String): Int

    @Query("UPDATE library_workouts SET searchText = :searchText WHERE id = :id AND payload = :payload")
    fun updateSearchText(
        id: String,
        payload: String,
        searchText: String,
    ): Int
}

package dev.trainingplus.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

@Entity(tableName = "app_settings")
data class AppSettingsRow(
    @PrimaryKey val id: Int = 1,
    val payload: String,
)

@Dao
interface AppSettingsDao {
    @Query("SELECT payload FROM app_settings WHERE id = 1")
    fun read(): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun write(settings: AppSettingsRow)
}

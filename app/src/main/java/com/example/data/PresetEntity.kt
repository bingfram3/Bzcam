package com.example.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "custom_presets")
data class PresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val description: String,
    val isFavorite: Boolean,
    val accentHex: Long,
    val settingsJson: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Dao
interface PresetDao {
    @Query("SELECT * FROM custom_presets ORDER BY updatedAtMs DESC")
    fun observeCustomPresets(): Flow<List<PresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PresetEntity)

    @Query("DELETE FROM custom_presets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE custom_presets SET name = :newName, updatedAtMs = :now WHERE id = :id")
    suspend fun rename(id: String, newName: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE custom_presets SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)
}

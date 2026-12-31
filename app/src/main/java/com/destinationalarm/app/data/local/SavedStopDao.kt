package com.destinationalarm.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedStopDao {
    @Query("SELECT * FROM saved_stops ORDER BY isFavorite DESC, lastUsedAt DESC")
    fun observeAllStops(): Flow<List<SavedStopEntity>>

    @Query(
        "SELECT * FROM saved_stops " +
            "WHERE ABS(latitude - :lat) < 0.001 AND ABS(longitude - :lon) < 0.001 " +
            "LIMIT 1"
    )
    suspend fun findNearbyStop(lat: Double, lon: Double): SavedStopEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(stop: SavedStopEntity): Long

    @Update
    suspend fun update(stop: SavedStopEntity)

    @Query("UPDATE saved_stops SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, isFavorite: Boolean)

    @Query("UPDATE saved_stops SET name = :newName WHERE id = :id")
    suspend fun updateName(id: Long, newName: String)

    @Query("DELETE FROM saved_stops WHERE id = :id")
    suspend fun deleteById(id: Long)
}

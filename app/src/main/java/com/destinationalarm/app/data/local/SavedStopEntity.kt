package com.destinationalarm.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_stops")
data class SavedStopEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val radiusKm: Float = 3.0f,
    val earphoneOnly: Boolean = false,
    val etaTriggerEnabled: Boolean = false,
    val etaTriggerMinutes: Int = 10,
    val isFavorite: Boolean = false,
    val lastUsedAt: Long = System.currentTimeMillis()
)

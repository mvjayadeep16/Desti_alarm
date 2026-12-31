package com.destinationalarm.app.data.repository

import com.destinationalarm.app.data.local.SavedStopDao
import com.destinationalarm.app.data.local.SavedStopEntity
import com.destinationalarm.app.data.local.TrackingPreferences
import com.destinationalarm.app.data.model.DestinationTarget
import com.destinationalarm.app.data.model.PlaceSearchResult
import com.destinationalarm.app.data.remote.PhotonApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class DestinationRepository(
    private val savedStopDao: SavedStopDao,
    private val photonApi: PhotonApiService,
    val preferences: TrackingPreferences
) {
    val savedStops: Flow<List<SavedStopEntity>> = savedStopDao.observeAllStops()

    suspend fun searchPlaces(
        query: String,
        biasLat: Double? = null,
        biasLon: Double? = null
    ): Result<List<PlaceSearchResult>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())
        runCatching {
            val response = photonApi.searchPlaces(
                query = trimmed,
                limit = 5,
                lat = biasLat,
                lon = biasLon
            )
            response.features.mapNotNull { it.toPlaceResult() }
                .distinctBy { "${it.name}|${"%.4f".format(it.latitude)}|${"%.4f".format(it.longitude)}" }
        }
    }

    suspend fun reverseGeocode(lat: Double, lon: Double): Result<PlaceSearchResult?> =
        withContext(Dispatchers.IO) {
            runCatching {
                photonApi.reverseGeocode(lat = lat, lon = lon)
                    .features
                    .firstOrNull()
                    ?.toPlaceResult()
            }
        }

    suspend fun saveOrUpdateStop(
        target: DestinationTarget,
        markFavorite: Boolean? = null
    ): Long = withContext(Dispatchers.IO) {
        val existing = savedStopDao.findNearbyStop(target.latitude, target.longitude)
        val now = System.currentTimeMillis()
        if (existing != null) {
            val updated = existing.copy(
                name = target.name,
                subtitle = target.subtitle,
                radiusKm = target.radiusKm,
                earphoneOnly = target.earphoneOnly,
                etaTriggerEnabled = target.etaTriggerEnabled,
                etaTriggerMinutes = target.etaTriggerMinutes,
                isFavorite = markFavorite ?: existing.isFavorite,
                lastUsedAt = now
            )
            savedStopDao.update(updated)
            updated.id
        } else {
            savedStopDao.insert(
                SavedStopEntity(
                    name = target.name,
                    subtitle = target.subtitle,
                    latitude = target.latitude,
                    longitude = target.longitude,
                    radiusKm = target.radiusKm,
                    earphoneOnly = target.earphoneOnly,
                    etaTriggerEnabled = target.etaTriggerEnabled,
                    etaTriggerMinutes = target.etaTriggerMinutes,
                    isFavorite = markFavorite ?: false,
                    lastUsedAt = now
                )
            )
        }
    }

    suspend fun toggleFavorite(stop: SavedStopEntity) = withContext(Dispatchers.IO) {
        savedStopDao.updateFavorite(stop.id, !stop.isFavorite)
    }

    suspend fun renameStop(id: Long, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isNotEmpty()) {
            savedStopDao.updateName(id, trimmed)
        }
    }

    suspend fun renameNearbyStop(latitude: Double, longitude: Double, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return@withContext
        val existing = savedStopDao.findNearbyStop(latitude, longitude)
        if (existing != null) {
            savedStopDao.updateName(existing.id, trimmed)
        }
    }

    suspend fun deleteStop(id: Long) = withContext(Dispatchers.IO) {
        savedStopDao.deleteById(id)
    }
}

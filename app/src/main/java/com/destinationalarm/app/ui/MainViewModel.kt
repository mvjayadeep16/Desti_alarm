package com.destinationalarm.app.ui

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.destinationalarm.app.DestinationAlarmApp
import com.destinationalarm.app.data.local.SavedStopEntity
import com.destinationalarm.app.data.model.DestinationTarget
import com.destinationalarm.app.data.model.PlaceSearchResult
import com.destinationalarm.app.data.model.TrackingStatus
import com.destinationalarm.app.service.TrackingService
import com.destinationalarm.app.service.TrackingStateHolder
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

enum class HomeTab {
    MAP,
    SAVED_STOPS
}

sealed interface StopNameDialogState {
    val initialName: String

    data class ConfirmNewLocation(val target: DestinationTarget) : StopNameDialogState {
        override val initialName: String get() = target.name
    }

    data class RenameSelectedTarget(val target: DestinationTarget) : StopNameDialogState {
        override val initialName: String get() = target.name
    }

    data class RenameSavedStop(val stop: SavedStopEntity) : StopNameDialogState {
        override val initialName: String get() = stop.name
    }
}

data class MainUiState(
    val activeTab: HomeTab = HomeTab.MAP,
    val searchQuery: String = "",
    val searchResults: List<PlaceSearchResult> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val selectedTarget: DestinationTarget? = null,
    val radiusKm: Float = 3.0f,
    val earphoneOnly: Boolean = false,
    val etaTriggerEnabled: Boolean = false,
    val etaTriggerMinutes: Int = 10,
    val currentUserLocation: Pair<Double, Double>? = null,
    val mapCenterPoint: Pair<Double, Double> = 28.6139 to 77.2090, // New Delhi default before GPS fix
    val cameraCenter: Pair<Double, Double> = 28.6139 to 77.2090,
    val mapCenterNonce: Int = 0,
    val darkMapFilter: Boolean = true,
    val isCurrentTargetFavorited: Boolean = false,
    val isPickingLocation: Boolean = true,
    val isMapDragging: Boolean = false,
    val livePinPlace: PlaceSearchResult? = null,
    val isResolvingPinAddress: Boolean = false,
    val nameDialog: StopNameDialogState? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as DestinationAlarmApp).repository
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(application)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val savedStops: StateFlow<List<SavedStopEntity>> = repository.savedStops.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val trackingStatus: StateFlow<TrackingStatus> = TrackingStateHolder.status

    private var searchJob: Job? = null
    private var reverseGeocodeJob: Job? = null

    init {
        val cached = repository.preferences.getCachedTarget()
        if (cached != null) {
            _uiState.update {
                it.copy(
                    selectedTarget = cached,
                    radiusKm = cached.radiusKm,
                    earphoneOnly = cached.earphoneOnly,
                    etaTriggerEnabled = cached.etaTriggerEnabled,
                    etaTriggerMinutes = cached.etaTriggerMinutes,
                    mapCenterPoint = cached.latitude to cached.longitude,
                    cameraCenter = cached.latitude to cached.longitude,
                    mapCenterNonce = it.mapCenterNonce + 1,
                    isPickingLocation = false
                )
            }
        }
        viewModelScope.launch {
            savedStops.collect { stops ->
                val target = _uiState.value.selectedTarget
                val fav = if (target != null) {
                    stops.any {
                        kotlin.math.abs(it.latitude - target.latitude) < 0.001 &&
                            kotlin.math.abs(it.longitude - target.longitude) < 0.001 &&
                            it.isFavorite
                    }
                } else {
                    false
                }
                _uiState.update { it.copy(isCurrentTargetFavorited = fav) }
            }
        }
    }

    fun selectTab(tab: HomeTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleDarkMapFilter() {
        _uiState.update { it.copy(darkMapFilter = !it.darkMapFilter) }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query, searchError = null) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(350)
            executeSearch(query)
        }
    }

    fun submitSearchNow() {
        searchJob?.cancel()
        val query = _uiState.value.searchQuery
        if (query.trim().length < 2) return
        searchJob = viewModelScope.launch {
            executeSearch(query)
        }
    }

    private suspend fun executeSearch(query: String) {
        _uiState.update { it.copy(isSearching = true, searchError = null) }
        val userLoc = _uiState.value.currentUserLocation
        val result = repository.searchPlaces(
            query = query,
            biasLat = userLoc?.first,
            biasLon = userLoc?.second
        )
        result.onSuccess { places ->
            _uiState.update {
                it.copy(
                    searchResults = places,
                    isSearching = false,
                    searchError = if (places.isEmpty()) "No matching stops or places found." else null
                )
            }
        }.onFailure { err ->
            _uiState.update {
                it.copy(
                    searchResults = emptyList(),
                    isSearching = false,
                    searchError = "Offline or search unavailable (${err.localizedMessage ?: "network error"})"
                )
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(searchQuery = "", searchResults = emptyList(), isSearching = false, searchError = null)
        }
    }

    fun onSearchResultSelected(place: PlaceSearchResult) {
        val state = _uiState.value
        val target = DestinationTarget(
            name = place.name,
            subtitle = place.subtitle,
            latitude = place.latitude,
            longitude = place.longitude,
            radiusKm = state.radiusKm,
            earphoneOnly = state.earphoneOnly,
            etaTriggerEnabled = state.etaTriggerEnabled,
            etaTriggerMinutes = state.etaTriggerMinutes
        )
        _uiState.update {
            it.copy(
                selectedTarget = target,
                searchQuery = place.name,
                searchResults = emptyList(),
                searchError = null,
                mapCenterPoint = place.latitude to place.longitude,
                cameraCenter = place.latitude to place.longitude,
                mapCenterNonce = it.mapCenterNonce + 1,
                isPickingLocation = false,
                livePinPlace = place
            )
        }
    }

    fun onCameraCenterChanged(latitude: Double, longitude: Double, isDragging: Boolean) {
        _uiState.update {
            it.copy(
                cameraCenter = latitude to longitude,
                isMapDragging = isDragging
            )
        }
        if (!_uiState.value.isPickingLocation || trackingStatus.value.isTracking) return

        reverseGeocodeJob?.cancel()
        reverseGeocodeJob = viewModelScope.launch {
            delay(450)
            _uiState.update { it.copy(isResolvingPinAddress = true) }
            val result = repository.reverseGeocode(latitude, longitude)
            _uiState.update { state ->
                state.copy(
                    livePinPlace = result.getOrNull(),
                    isResolvingPinAddress = false
                )
            }
        }
    }

    fun startRepickingLocation() {
        if (trackingStatus.value.isTracking) return
        val current = _uiState.value.selectedTarget
        _uiState.update {
            it.copy(
                isPickingLocation = true,
                mapCenterPoint = current?.let { t -> t.latitude to t.longitude } ?: it.cameraCenter,
                mapCenterNonce = it.mapCenterNonce + 1
            )
        }
    }

    fun confirmCenterPin() {
        if (trackingStatus.value.isTracking) return
        val state = _uiState.value
        val (lat, lon) = state.cameraCenter
        val resolved = state.livePinPlace
        val target = DestinationTarget(
            name = resolved?.name ?: "Dropped Pin",
            subtitle = resolved?.subtitle ?: String.format(Locale.US, "%.4f, %.4f", lat, lon),
            latitude = lat,
            longitude = lon,
            radiusKm = state.radiusKm,
            earphoneOnly = state.earphoneOnly,
            etaTriggerEnabled = state.etaTriggerEnabled,
            etaTriggerMinutes = state.etaTriggerMinutes
        )
        _uiState.update {
            it.copy(
                selectedTarget = target,
                searchResults = emptyList(),
                isPickingLocation = false
            )
        }
        viewModelScope.launch {
            repository.saveOrUpdateStop(target)
        }
    }

    fun openRenameSelectedTarget() {
        val target = _uiState.value.selectedTarget ?: return
        _uiState.update { it.copy(nameDialog = StopNameDialogState.RenameSelectedTarget(target)) }
    }

    fun openRenameSavedStop(stop: SavedStopEntity) {
        _uiState.update { it.copy(nameDialog = StopNameDialogState.RenameSavedStop(stop)) }
    }

    fun dismissStopNameDialog() {
        _uiState.update { it.copy(nameDialog = null) }
    }

    fun confirmStopName(rawName: String) {
        val dialog = _uiState.value.nameDialog ?: return
        val finalName = rawName.trim().ifEmpty { dialog.initialName }
        when (dialog) {
            is StopNameDialogState.ConfirmNewLocation -> {
                val updated = dialog.target.copy(name = finalName)
                _uiState.update { it.copy(selectedTarget = updated, nameDialog = null) }
                viewModelScope.launch {
                    repository.saveOrUpdateStop(updated)
                }
            }

            is StopNameDialogState.RenameSelectedTarget -> {
                val updated = dialog.target.copy(name = finalName)
                _uiState.update { it.copy(selectedTarget = updated, nameDialog = null) }
                viewModelScope.launch {
                    repository.renameNearbyStop(updated.latitude, updated.longitude, finalName)
                }
            }

            is StopNameDialogState.RenameSavedStop -> {
                _uiState.update { state ->
                    val current = state.selectedTarget
                    val matchesSelected = current != null &&
                        kotlin.math.abs(current.latitude - dialog.stop.latitude) < 0.001 &&
                        kotlin.math.abs(current.longitude - dialog.stop.longitude) < 0.001
                    state.copy(
                        selectedTarget = if (matchesSelected) current?.copy(name = finalName) else current,
                        nameDialog = null
                    )
                }
                viewModelScope.launch {
                    repository.renameStop(dialog.stop.id, finalName)
                }
            }
        }
    }

    fun onSavedStopSelected(stop: SavedStopEntity, autoStartContext: Context? = null) {
        val target = DestinationTarget(
            name = stop.name,
            subtitle = stop.subtitle,
            latitude = stop.latitude,
            longitude = stop.longitude,
            radiusKm = stop.radiusKm,
            earphoneOnly = stop.earphoneOnly,
            etaTriggerEnabled = stop.etaTriggerEnabled,
            etaTriggerMinutes = stop.etaTriggerMinutes
        )
        _uiState.update {
            it.copy(
                activeTab = HomeTab.MAP,
                selectedTarget = target,
                radiusKm = stop.radiusKm,
                earphoneOnly = stop.earphoneOnly,
                etaTriggerEnabled = stop.etaTriggerEnabled,
                etaTriggerMinutes = stop.etaTriggerMinutes,
                mapCenterPoint = stop.latitude to stop.longitude,
                cameraCenter = stop.latitude to stop.longitude,
                mapCenterNonce = it.mapCenterNonce + 1,
                isCurrentTargetFavorited = stop.isFavorite,
                isPickingLocation = false
            )
        }
        if (autoStartContext != null) {
            startTracking(autoStartContext)
        }
    }

    fun updateRadiusKm(km: Float) {
        val snapped = (kotlin.math.round(km * 2f) / 2f).coerceIn(1.0f, 15.0f)
        _uiState.update { state ->
            state.copy(
                radiusKm = snapped,
                selectedTarget = state.selectedTarget?.copy(radiusKm = snapped)
            )
        }
    }

    fun toggleEarphoneOnly(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                earphoneOnly = enabled,
                selectedTarget = state.selectedTarget?.copy(earphoneOnly = enabled)
            )
        }
    }

    fun toggleEtaTrigger(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                etaTriggerEnabled = enabled,
                selectedTarget = state.selectedTarget?.copy(etaTriggerEnabled = enabled)
            )
        }
    }

    fun updateEtaMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(3, 30)
        _uiState.update { state ->
            state.copy(
                etaTriggerMinutes = clamped,
                selectedTarget = state.selectedTarget?.copy(etaTriggerMinutes = clamped)
            )
        }
    }

    fun toggleFavoriteSelectedTarget() {
        val target = _uiState.value.selectedTarget ?: return
        val newFav = !_uiState.value.isCurrentTargetFavorited
        viewModelScope.launch {
            repository.saveOrUpdateStop(target, markFavorite = newFav)
            _uiState.update { it.copy(isCurrentTargetFavorited = newFav) }
        }
    }

    fun toggleFavoriteStop(stop: SavedStopEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(stop)
        }
    }

    fun deleteSavedStop(stop: SavedStopEntity) {
        viewModelScope.launch {
            repository.deleteStop(stop.id)
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshCurrentLocation(recenterMap: Boolean = false) {
        val lm = getApplication<Application>().getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager
        val fallbackBest = listOf(
            android.location.LocationManager.GPS_PROVIDER,
            android.location.LocationManager.NETWORK_PROVIDER
        ).mapNotNull { provider ->
            runCatching { lm?.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }

        if (fallbackBest != null) {
            applyUserLocation(fallbackBest.latitude, fallbackBest.longitude, recenterMap)
        }

        runCatching {
            fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) {
                    applyUserLocation(loc.latitude, loc.longitude, recenterMap)
                }
            }
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        applyUserLocation(loc.latitude, loc.longitude, recenterMap)
                    }
                }
        }
    }

    private fun applyUserLocation(lat: Double, lon: Double, recenterMap: Boolean) {
        _uiState.update { state ->
            val shouldRecenter = recenterMap || (state.selectedTarget == null && state.currentUserLocation == null)
            state.copy(
                currentUserLocation = lat to lon,
                mapCenterPoint = if (shouldRecenter) lat to lon else state.mapCenterPoint,
                mapCenterNonce = if (shouldRecenter) state.mapCenterNonce + 1 else state.mapCenterNonce
            )
        }
    }

    fun startTracking(context: Context) {
        val target = _uiState.value.selectedTarget ?: return
        val currentTarget = target.copy(
            radiusKm = _uiState.value.radiusKm,
            earphoneOnly = _uiState.value.earphoneOnly,
            etaTriggerEnabled = _uiState.value.etaTriggerEnabled,
            etaTriggerMinutes = _uiState.value.etaTriggerMinutes
        )
        repository.preferences.saveActiveTarget(currentTarget, isTracking = true)
        viewModelScope.launch {
            repository.saveOrUpdateStop(currentTarget)
        }
        val intent = TrackingService.startIntent(context, currentTarget)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopTracking(context: Context) {
        val intent = android.content.Intent(context, TrackingService::class.java).apply {
            action = TrackingService.ACTION_STOP_TRACKING
        }
        context.startService(intent)
    }
}

package com.destinationalarm.app.data.model

data class PlaceSearchResult(
    val name: String,
    val subtitle: String,
    val category: String,
    val latitude: Double,
    val longitude: Double
)

data class DestinationTarget(
    val name: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val radiusKm: Float = 3.0f,
    val earphoneOnly: Boolean = false,
    val etaTriggerEnabled: Boolean = false,
    val etaTriggerMinutes: Int = 10
)

enum class PollingTier(val label: String, val intervalMs: Long) {
    FAR("> 20 km • 5m poll", 300_000L),
    MEDIUM("5–20 km • 1m poll", 60_000L),
    NEAR("< 5 km • 20s poll", 20_000L)
}

enum class AlarmTriggerReason {
    RADIUS_REACHED,
    ETA_REACHED,
    OVERSHOOT_DETECTED
}

data class TrackingStatus(
    val isTracking: Boolean = false,
    val target: DestinationTarget? = null,
    val distanceMeters: Float? = null,
    val speedMps: Float = 0f,
    val etaMinutes: Int? = null,
    val pollingTier: PollingTier = PollingTier.MEDIUM,
    val minDistanceMeters: Float? = null,
    val lastUpdatedMs: Long = 0L,
    val batteryPercent: Int = 100,
    val lowBatteryWarned: Boolean = false,
    val isAlarmActive: Boolean = false,
    val alarmReason: AlarmTriggerReason? = null,
    val alarmMessage: String? = null,
    val earphoneConnected: Boolean = false
)

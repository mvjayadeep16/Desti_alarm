package com.destinationalarm.app.service

import com.destinationalarm.app.data.model.AlarmTriggerReason
import com.destinationalarm.app.data.model.DestinationTarget
import com.destinationalarm.app.data.model.PollingTier
import com.destinationalarm.app.data.model.TrackingStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object TrackingStateHolder {
    private val _status = MutableStateFlow(TrackingStatus())
    val status: StateFlow<TrackingStatus> = _status.asStateFlow()

    fun setTrackingStarted(target: DestinationTarget, earphoneConnected: Boolean) {
        _status.value = TrackingStatus(
            isTracking = true,
            target = target,
            pollingTier = PollingTier.MEDIUM,
            lastUpdatedMs = System.currentTimeMillis(),
            earphoneConnected = earphoneConnected
        )
    }

    fun updateTelemetry(
        distanceMeters: Float,
        speedMps: Float,
        etaMinutes: Int?,
        pollingTier: PollingTier,
        minDistanceMeters: Float,
        earphoneConnected: Boolean
    ) {
        _status.update { current ->
            current.copy(
                distanceMeters = distanceMeters,
                speedMps = speedMps,
                etaMinutes = etaMinutes,
                pollingTier = pollingTier,
                minDistanceMeters = minDistanceMeters,
                lastUpdatedMs = System.currentTimeMillis(),
                earphoneConnected = earphoneConnected
            )
        }
    }

    fun updateBattery(percent: Int, lowBatteryWarned: Boolean) {
        _status.update { it.copy(batteryPercent = percent, lowBatteryWarned = lowBatteryWarned) }
    }

    fun updateEarphoneConnected(connected: Boolean) {
        _status.update { it.copy(earphoneConnected = connected) }
    }

    fun setAlarmTriggered(reason: AlarmTriggerReason, message: String) {
        _status.update {
            it.copy(
                isAlarmActive = true,
                alarmReason = reason,
                alarmMessage = message
            )
        }
    }

    fun clearAlarm() {
        _status.update {
            it.copy(
                isAlarmActive = false,
                alarmReason = null,
                alarmMessage = null
            )
        }
    }

    fun setTrackingStopped() {
        _status.value = TrackingStatus(isTracking = false)
    }
}

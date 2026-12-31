package com.destinationalarm.app.service

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import com.destinationalarm.app.DestinationAlarmApp
import com.destinationalarm.app.data.model.AlarmTriggerReason
import com.destinationalarm.app.data.model.DestinationTarget
import com.destinationalarm.app.data.model.PollingTier
import com.destinationalarm.app.ui.alarm.AlarmActivity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlin.math.roundToInt

class TrackingService : Service() {

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationManager: LocationManager
    private lateinit var alarmAudioController: AlarmAudioController
    private lateinit var notificationManager: NotificationManager
    private var wakeLock: PowerManager.WakeLock? = null

    private var activeTarget: DestinationTarget? = null
    private var evaluator: TrackingEvaluator? = null
    private var currentPollingTier: PollingTier? = null
    private var usingNativeLocationFallback = false
    private var lowBatteryWarnedThisSession = false
    private var alarmTriggered = false

    private val fusedLocationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            handleNewLocation(location)
        }

        override fun onLocationAvailability(availability: LocationAvailability) {
            if (!availability.isLocationAvailable && !usingNativeLocationFallback) {
                startNativeLocationFallback(currentPollingTier ?: PollingTier.MEDIUM)
            }
        }
    }

    private val nativeLocationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleNewLocation(location)
        }

        @Deprecated("Deprecated in Android API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_BATTERY_CHANGED) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

            if (level >= 0) {
                val pct = (level * 100f / scale).roundToInt().coerceIn(0, 100)
                if (pct < 15 && !isCharging && !lowBatteryWarnedThisSession && !alarmTriggered) {
                    lowBatteryWarnedThisSession = true
                    val destName = activeTarget?.name ?: "destination"
                    NotificationHelper.showLowBatteryNotification(this@TrackingService, pct, destName)
                    alarmAudioController.playLowBatteryWarningBeep()
                }
                TrackingStateHolder.updateBattery(pct, lowBatteryWarnedThisSession)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        alarmAudioController = AlarmAudioController(this)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        alarmAudioController.registerAudioDeviceListener()
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_TRACKING -> {
                stopTrackingAndSelf()
                return START_NOT_STICKY
            }
            ACTION_DISMISS_ALARM -> {
                dismissAlarmAndStop()
                return START_NOT_STICKY
            }
            ACTION_START_TRACKING, null -> {
                val prefs = (application as DestinationAlarmApp).repository.preferences
                val target = extractTargetFromIntent(intent) ?: prefs.getCachedTarget()
                if (target == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                val isRestart = intent == null
                activeTarget = target
                prefs.saveActiveTarget(target, isTracking = true)

                val initialMinDistance = if (isRestart) {
                    prefs.getMinDistanceSeen()
                } else {
                    prefs.saveMinDistanceSeen(null)
                    lowBatteryWarnedThisSession = false
                    alarmTriggered = false
                    null
                }

                evaluator = TrackingEvaluator(
                    target = target,
                    initialMinDistanceMeters = initialMinDistance,
                    distanceCalculator = ::androidDistanceBetween
                )
                currentPollingTier = null

                TrackingStateHolder.setTrackingStarted(
                    target = target,
                    earphoneConnected = alarmAudioController.isEarphoneConnected()
                )

                val initialNotification = NotificationHelper.buildTrackingNotification(
                    context = this,
                    destinationName = target.name,
                    distanceMeters = null,
                    etaMinutes = null,
                    pollingTier = PollingTier.MEDIUM,
                    earphoneOnly = target.earphoneOnly
                )
                startForeground(NotificationHelper.NOTIFICATION_ID_TRACKING, initialNotification)

                requestInitialFixAndStartPolling(PollingTier.MEDIUM)
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun extractTargetFromIntent(intent: Intent?): DestinationTarget? {
        if (intent == null || !intent.hasExtra(EXTRA_LATITUDE)) return null
        return DestinationTarget(
            name = intent.getStringExtra(EXTRA_NAME) ?: "Pinned Stop",
            subtitle = intent.getStringExtra(EXTRA_SUBTITLE) ?: "",
            latitude = intent.getDoubleExtra(EXTRA_LATITUDE, 0.0),
            longitude = intent.getDoubleExtra(EXTRA_LONGITUDE, 0.0),
            radiusKm = intent.getFloatExtra(EXTRA_RADIUS_KM, 3.0f),
            earphoneOnly = intent.getBooleanExtra(EXTRA_EARPHONE_ONLY, false),
            etaTriggerEnabled = intent.getBooleanExtra(EXTRA_ETA_ENABLED, false),
            etaTriggerMinutes = intent.getIntExtra(EXTRA_ETA_MINUTES, 10)
        )
    }

    @SuppressLint("MissingPermission")
    private fun requestInitialFixAndStartPolling(initialTier: PollingTier) {
        updateLocationPollingTier(initialTier)

        // Immediate last-known fix if fresh (< 2 min) so UI & notification don't wait
        runCatching {
            fusedLocationClient.lastLocation.addOnSuccessListener { lastLoc ->
                if (lastLoc != null && System.currentTimeMillis() - lastLoc.time <= 120_000L) {
                    handleNewLocation(lastLoc)
                }
            }
        }

        // Immediate fresh current location request
        runCatching {
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { location ->
                    if (location != null) handleNewLocation(location)
                }
                .addOnFailureListener {
                    startNativeLocationFallback(initialTier)
                }
        }.onFailure {
            startNativeLocationFallback(initialTier)
        }
    }

    @SuppressLint("MissingPermission")
    private fun updateLocationPollingTier(newTier: PollingTier) {
        if (currentPollingTier == newTier) return
        currentPollingTier = newTier

        val playServicesOk = GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(this) == ConnectionResult.SUCCESS

        if (!playServicesOk) {
            startNativeLocationFallback(newTier)
            return
        }

        fusedLocationClient.removeLocationUpdates(fusedLocationCallback)

        val priority = when (newTier) {
            PollingTier.FAR -> Priority.PRIORITY_BALANCED_POWER_ACCURACY
            PollingTier.MEDIUM, PollingTier.NEAR -> Priority.PRIORITY_HIGH_ACCURACY
        }

        val request = LocationRequest.Builder(priority, newTier.intervalMs)
            .setMinUpdateIntervalMillis((newTier.intervalMs / 2L).coerceAtLeast(5_000L))
            .setMaxUpdateDelayMillis(0L)
            .setWaitForAccurateLocation(false)
            .build()

        runCatching {
            fusedLocationClient.requestLocationUpdates(
                request,
                fusedLocationCallback,
                Looper.getMainLooper()
            )
        }.onFailure {
            startNativeLocationFallback(newTier)
        }

        if (usingNativeLocationFallback) {
            startNativeLocationFallback(newTier)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startNativeLocationFallback(tier: PollingTier) {
        usingNativeLocationFallback = true
        runCatching { locationManager.removeUpdates(nativeLocationListener) }
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        for (provider in providers) {
            runCatching {
                if (locationManager.isProviderEnabled(provider)) {
                    locationManager.requestLocationUpdates(
                        provider,
                        tier.intervalMs,
                        25f,
                        nativeLocationListener,
                        Looper.getMainLooper()
                    )
                }
            }
        }
    }

    private fun stopLocationUpdates() {
        runCatching { fusedLocationClient.removeLocationUpdates(fusedLocationCallback) }
        if (usingNativeLocationFallback) {
            runCatching { locationManager.removeUpdates(nativeLocationListener) }
            usingNativeLocationFallback = false
        }
    }

    private fun handleNewLocation(location: Location) {
        val target = activeTarget ?: return
        val currentEvaluator = evaluator ?: return
        if (alarmTriggered) return

        val sample = LocationSample(
            latitude = location.latitude,
            longitude = location.longitude,
            speedMps = if (location.hasSpeed()) location.speed else null,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
            timeMs = location.time.takeIf { it > 0L } ?: System.currentTimeMillis()
        )

        val out = currentEvaluator.evaluate(sample)
        (application as DestinationAlarmApp).repository.preferences.saveMinDistanceSeen(out.minDistanceMeters)

        updateLocationPollingTier(out.pollingTier)

        TrackingStateHolder.updateTelemetry(
            distanceMeters = out.distanceMeters,
            speedMps = out.speedMps,
            etaMinutes = out.etaMinutes,
            pollingTier = out.pollingTier,
            minDistanceMeters = out.minDistanceMeters,
            earphoneConnected = alarmAudioController.isEarphoneConnected()
        )

        val updatedNotification = NotificationHelper.buildTrackingNotification(
            context = this,
            destinationName = target.name,
            distanceMeters = out.distanceMeters,
            etaMinutes = out.etaMinutes,
            pollingTier = out.pollingTier,
            earphoneOnly = target.earphoneOnly
        )
        notificationManager.notify(NotificationHelper.NOTIFICATION_ID_TRACKING, updatedNotification)

        val reason = out.triggerReason
        val message = out.triggerMessage
        if (reason != null && message != null) {
            triggerAlarm(reason, message, forceMaxVolume = out.forceMaxVolume)
        }
    }

    private fun androidDistanceBetween(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Float {
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        return results[0]
    }

    private fun triggerAlarm(
        reason: AlarmTriggerReason,
        message: String,
        forceMaxVolume: Boolean
    ) {
        val target = activeTarget ?: return
        alarmTriggered = true

        stopLocationUpdates()
        acquireAlarmWakeLock()

        TrackingStateHolder.setAlarmTriggered(reason, message)

        alarmAudioController.startAlarm(
            earphoneOnly = target.earphoneOnly,
            forceMaxVolume = forceMaxVolume
        )

        val alarmNotification = NotificationHelper.buildAlarmNotification(
            context = this,
            destinationName = target.name,
            reason = reason,
            message = message
        )
        notificationManager.notify(NotificationHelper.NOTIFICATION_ID_ALARM, alarmNotification)

        val launchIntent = Intent(this, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmActivity.EXTRA_DESTINATION_NAME, target.name)
            putExtra(AlarmActivity.EXTRA_ALARM_MESSAGE, message)
            putExtra(AlarmActivity.EXTRA_ALARM_REASON, reason.name)
        }
        runCatching { startActivity(launchIntent) }
    }

    private fun acquireAlarmWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        @Suppress("DEPRECATION")
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "DestinationAlarm::AlarmWakeLock"
        ).apply {
            acquire(10 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun dismissAlarmAndStop() {
        alarmAudioController.stopAlarm()
        notificationManager.cancel(NotificationHelper.NOTIFICATION_ID_ALARM)
        TrackingStateHolder.clearAlarm()
        stopTrackingAndSelf()
    }

    private fun stopTrackingAndSelf() {
        stopLocationUpdates()
        alarmAudioController.stopAlarm()
        notificationManager.cancel(NotificationHelper.NOTIFICATION_ID_ALARM)
        notificationManager.cancel(NotificationHelper.NOTIFICATION_ID_BATTERY)
        releaseWakeLock()
        (application as DestinationAlarmApp).repository.preferences.setTrackingActive(false)
        TrackingStateHolder.setTrackingStopped()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        alarmAudioController.unregisterAudioDeviceListener()
        runCatching { unregisterReceiver(batteryReceiver) }
        stopLocationUpdates()
        alarmAudioController.stopAlarm()
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START_TRACKING = "com.destinationalarm.app.START_TRACKING"
        const val ACTION_STOP_TRACKING = "com.destinationalarm.app.STOP_TRACKING"
        const val ACTION_DISMISS_ALARM = "com.destinationalarm.app.DISMISS_ALARM"

        const val EXTRA_NAME = "extra_name"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_LATITUDE = "extra_latitude"
        const val EXTRA_LONGITUDE = "extra_longitude"
        const val EXTRA_RADIUS_KM = "extra_radius_km"
        const val EXTRA_EARPHONE_ONLY = "extra_earphone_only"
        const val EXTRA_ETA_ENABLED = "extra_eta_enabled"
        const val EXTRA_ETA_MINUTES = "extra_eta_minutes"

        fun startIntent(context: Context, target: DestinationTarget): Intent {
            return Intent(context, TrackingService::class.java).apply {
                action = ACTION_START_TRACKING
                putExtra(EXTRA_NAME, target.name)
                putExtra(EXTRA_SUBTITLE, target.subtitle)
                putExtra(EXTRA_LATITUDE, target.latitude)
                putExtra(EXTRA_LONGITUDE, target.longitude)
                putExtra(EXTRA_RADIUS_KM, target.radiusKm)
                putExtra(EXTRA_EARPHONE_ONLY, target.earphoneOnly)
                putExtra(EXTRA_ETA_ENABLED, target.etaTriggerEnabled)
                putExtra(EXTRA_ETA_MINUTES, target.etaTriggerMinutes)
            }
        }
    }
}

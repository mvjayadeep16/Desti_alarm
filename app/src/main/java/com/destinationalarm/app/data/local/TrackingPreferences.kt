package com.destinationalarm.app.data.local

import android.content.Context
import android.content.SharedPreferences
import com.destinationalarm.app.data.model.DestinationTarget

class TrackingPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveActiveTarget(target: DestinationTarget, isTracking: Boolean) {
        prefs.edit()
            .putBoolean(KEY_IS_TRACKING, isTracking)
            .putString(KEY_NAME, target.name)
            .putString(KEY_SUBTITLE, target.subtitle)
            .putLong(KEY_LAT_BITS, java.lang.Double.doubleToRawLongBits(target.latitude))
            .putLong(KEY_LON_BITS, java.lang.Double.doubleToRawLongBits(target.longitude))
            .putFloat(KEY_RADIUS_KM, target.radiusKm)
            .putBoolean(KEY_EARPHONE_ONLY, target.earphoneOnly)
            .putBoolean(KEY_ETA_ENABLED, target.etaTriggerEnabled)
            .putInt(KEY_ETA_MINUTES, target.etaTriggerMinutes)
            .apply()
    }

    fun getCachedTarget(): DestinationTarget? {
        if (!prefs.contains(KEY_LAT_BITS) || !prefs.contains(KEY_LON_BITS)) return null
        val name = prefs.getString(KEY_NAME, null) ?: return null
        val subtitle = prefs.getString(KEY_SUBTITLE, "") ?: ""
        val lat = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_LAT_BITS, 0L))
        val lon = java.lang.Double.longBitsToDouble(prefs.getLong(KEY_LON_BITS, 0L))
        return DestinationTarget(
            name = name,
            subtitle = subtitle,
            latitude = lat,
            longitude = lon,
            radiusKm = prefs.getFloat(KEY_RADIUS_KM, 3.0f),
            earphoneOnly = prefs.getBoolean(KEY_EARPHONE_ONLY, false),
            etaTriggerEnabled = prefs.getBoolean(KEY_ETA_ENABLED, false),
            etaTriggerMinutes = prefs.getInt(KEY_ETA_MINUTES, 10)
        )
    }

    fun isTrackingActive(): Boolean = prefs.getBoolean(KEY_IS_TRACKING, false)

    fun setTrackingActive(active: Boolean) {
        prefs.edit().putBoolean(KEY_IS_TRACKING, active).apply()
    }

    fun saveMinDistanceSeen(meters: Float?) {
        val editor = prefs.edit()
        if (meters == null) {
            editor.remove(KEY_MIN_DISTANCE)
        } else {
            editor.putFloat(KEY_MIN_DISTANCE, meters)
        }
        editor.apply()
    }

    fun getMinDistanceSeen(): Float? {
        return if (prefs.contains(KEY_MIN_DISTANCE)) {
            prefs.getFloat(KEY_MIN_DISTANCE, Float.MAX_VALUE)
        } else {
            null
        }
    }

    fun setOemPromptDismissed(dismissed: Boolean) {
        prefs.edit().putBoolean(KEY_OEM_DISMISSED, dismissed).apply()
    }

    fun isOemPromptDismissed(): Boolean = prefs.getBoolean(KEY_OEM_DISMISSED, false)

    companion object {
        private const val PREFS_NAME = "destination_alarm_offline_cache"
        private const val KEY_IS_TRACKING = "is_tracking"
        private const val KEY_NAME = "target_name"
        private const val KEY_SUBTITLE = "target_subtitle"
        private const val KEY_LAT_BITS = "target_lat_bits"
        private const val KEY_LON_BITS = "target_lon_bits"
        private const val KEY_RADIUS_KM = "target_radius_km"
        private const val KEY_EARPHONE_ONLY = "target_earphone_only"
        private const val KEY_ETA_ENABLED = "target_eta_enabled"
        private const val KEY_ETA_MINUTES = "target_eta_minutes"
        private const val KEY_MIN_DISTANCE = "min_distance_seen"
        private const val KEY_OEM_DISMISSED = "oem_prompt_dismissed"
    }
}
